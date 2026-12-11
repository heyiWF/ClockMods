use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    collections::BTreeMap,
    fs,
    path::PathBuf,
    sync::{Mutex, OnceLock},
};
use tauri::{
    ipc::{InvokeBody, Request, Response},
    Manager,
};
use ttf_parser::{Face, Tag};

const MAX: usize = 32 * 1024 * 1024;
static FILES: Mutex<()> = Mutex::new(());
static SYSTEM: OnceLock<Mutex<fontdb::Database>> = OnceLock::new();
#[derive(Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct FontFace {
    family: String,
    full_name: String,
    postscript_name: String,
    style: String,
    weight: u16,
    min: u16,
    max: u16,
    verified: bool,
    index: u32,
    file: Option<String>,
    languages: Vec<String>,
}
#[derive(Clone, Serialize, Deserialize)]
pub struct FontFile {
    id: String,
    name: String,
    size: usize,
    signature: String,
    faces: Vec<FontFace>,
}
type Library = BTreeMap<String, FontFile>;
fn root(app: &tauri::AppHandle) -> Result<PathBuf, String> {
    app.path()
        .app_data_dir()
        .map(|d| d.join("fonts"))
        .map_err(|e| e.to_string())
}
fn library(dir: &std::path::Path) -> Result<Library, String> {
    match fs::read(dir.join("library.json")) {
        Ok(bytes) => serde_json::from_slice(&bytes).map_err(|e| e.to_string()),
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(Library::new()),
        Err(e) => Err(e.to_string()),
    }
}
fn face_name(face: &Face, id: u16) -> Option<String> {
    face.names()
        .into_iter()
        .filter(|n| n.name_id == id)
        .find_map(|n| {
            n.to_string()
                .or_else(|| std::str::from_utf8(n.name).ok().map(str::to_owned))
        })
}
fn describe(bytes: &[u8], index: u32, file: Option<String>) -> Result<FontFace, String> {
    let face = Face::parse(bytes, index).map_err(|_| "invalid")?;
    let family = face_name(&face, 16)
        .or_else(|| face_name(&face, 1))
        .ok_or("invalid")?;
    let postscript_name = face_name(&face, 6).ok_or("invalid")?;
    let style = face_name(&face, 17)
        .or_else(|| face_name(&face, 2))
        .unwrap_or_else(|| "Regular".into());
    let full_name = face_name(&face, 4).unwrap_or_else(|| format!("{family} {style}"));
    let mut weight = face.weight().to_number().clamp(1, 1000);
    let (mut min, mut max) = (weight, weight);
    for axis in face.variation_axes() {
        if axis.tag == Tag::from_bytes(b"wght") {
            min = axis.min_value.round().clamp(1., 1000.) as u16;
            max = axis.max_value.round().clamp(1., 1000.) as u16;
            weight = axis.def_value.round().clamp(1., 1000.) as u16;
        }
    }
    let languages = [
        (
            "en",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789",
        ),
        ("zh-Hans", "年月日星期时间日期设置宜忌农历"),
        ("zh-Hant", "年月日星期時間日期設置宜忌農曆"),
        ("ja", "日本語年月日時分設定あいうえおアイウエオ"),
        ("ko", "시간날짜설정월화수목금토일"),
    ]
    .iter()
    .filter(|(_, sample)| sample.chars().all(|c| face.glyph_index(c).is_some()))
    .map(|(lang, _)| lang.to_string())
    .collect();
    Ok(FontFace {
        family,
        full_name,
        postscript_name,
        style,
        weight,
        min,
        max,
        verified: true,
        index,
        file,
        languages,
    })
}
#[tauri::command]
pub async fn system_fonts() -> Result<Vec<FontFace>, String> {
    let mut db = SYSTEM
        .get_or_init(Default::default)
        .lock()
        .map_err(|e| e.to_string())?;
    *db = fontdb::Database::new();
    db.load_system_fonts();
    Ok(db
        .faces()
        .filter_map(|f| {
            let family = f.families.first()?.0.clone();
            Some(FontFace {
                family,
                full_name: f.post_script_name.clone(),
                postscript_name: f.post_script_name.clone(),
                style: format!("{:?}", f.style),
                weight: f.weight.0,
                min: f.weight.0,
                max: f.weight.0,
                verified: false,
                index: f.index,
                file: None,
                languages: vec![],
            })
        })
        .collect())
}
#[tauri::command]
pub async fn system_font_bytes(name: String) -> Result<Response, String> {
    let mut db = SYSTEM
        .get_or_init(Default::default)
        .lock()
        .map_err(|e| e.to_string())?;
    if db.faces().next().is_none() {
        db.load_system_fonts();
    }
    let id = db
        .faces()
        .find(|f| f.post_script_name == name)
        .ok_or("missing")?
        .id;
    db.with_face_data(id, |data, _| Response::new(data.to_vec()))
        .ok_or("missing".into())
}
#[tauri::command]
pub async fn system_face(name: String) -> Result<FontFace, String> {
    let mut db = SYSTEM
        .get_or_init(Default::default)
        .lock()
        .map_err(|e| e.to_string())?;
    if db.faces().next().is_none() {
        db.load_system_fonts();
    }
    let id = db
        .faces()
        .find(|f| f.post_script_name == name)
        .ok_or("missing")?
        .id;
    db.with_face_data(id, |data, index| describe(data, index, None))
        .ok_or("missing")?
}
#[tauri::command]
pub fn imported_fonts(app: tauri::AppHandle) -> Result<Vec<FontFile>, String> {
    let _lock = FILES.lock().map_err(|e| e.to_string())?;
    Ok(library(&root(&app)?)?.into_values().collect())
}
#[tauri::command]
pub fn import_font(app: tauri::AppHandle, request: Request<'_>) -> Result<(), String> {
    let InvokeBody::Raw(bytes) = request.body() else {
        return Err("invalid".into());
    };
    if bytes.len() > MAX {
        return Err("limit".into());
    }
    let name = request
        .headers()
        .get("x-font-name")
        .and_then(|n| n.to_str().ok())
        .unwrap_or("Font");
    let _lock = FILES.lock().map_err(|e| e.to_string())?;
    let dir = root(&app)?;
    let mut entries = library(&dir)?;
    let id = format!("{:x}", Sha256::digest(bytes));
    if entries.contains_key(&id) {
        return Err("duplicate".into());
    }
    if entries.len() >= 64
        || entries.values().map(|e| e.size).sum::<usize>() + bytes.len() > 4 * MAX
    {
        return Err("limit".into());
    }
    let count = ttf_parser::fonts_in_collection(bytes).unwrap_or(1);
    if count == 0 || count > 1024 {
        return Err("invalid".into());
    }
    let mut faces = Vec::new();
    let mut digest = Sha256::new();
    for i in 0..count {
        let f = describe(bytes, i, Some(id.clone()))?;
        let parsed = Face::parse(bytes, i).map_err(|_| "invalid")?;
        for tag in [b"glyf", b"CFF ", b"CFF2", b"cmap", b"fvar"] {
            if let Some(data) = parsed.raw_face().table(Tag::from_bytes(tag)) {
                digest.update(data);
            }
        }
        digest.update(f.family.to_lowercase());
        digest.update(&f.style);
        digest.update(f.weight.to_be_bytes());
        faces.push(f);
    }
    if !faces.iter().any(|f| !f.languages.is_empty()) {
        return Err("language".into());
    }
    let signature = format!("{:x}", digest.finalize());
    if entries.values().any(|f| f.signature == signature) {
        return Err("duplicate".into());
    }
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    fs::write(dir.join(&id), bytes).map_err(|e| e.to_string())?;
    entries.insert(
        id.clone(),
        FontFile {
            id: id.clone(),
            name: name.to_owned(),
            size: bytes.len(),
            signature,
            faces,
        },
    );
    if let Err(e) = crate::scheduler::write_json(&dir.join("library.json"), &entries) {
        let _ = fs::remove_file(dir.join(id));
        return Err(e);
    }
    Ok(())
}
#[tauri::command]
pub fn delete_font(app: tauri::AppHandle, id: String) -> Result<(), String> {
    let _lock = FILES.lock().map_err(|e| e.to_string())?;
    let dir = root(&app)?;
    let mut entries = library(&dir)?;
    if entries.remove(&id).is_some() {
        crate::scheduler::write_json(&dir.join("library.json"), &entries)?;
        fs::remove_file(dir.join(id)).map_err(|e| e.to_string())?;
    }
    Ok(())
}
#[tauri::command]
pub fn font_bytes(app: tauri::AppHandle, id: String) -> Result<Response, String> {
    if id.len() != 64 || !id.bytes().all(|b| b.is_ascii_hexdigit()) {
        return Err("invalid".into());
    }
    fs::read(root(&app)?.join(id))
        .map(Response::new)
        .map_err(|e| e.to_string())
}
