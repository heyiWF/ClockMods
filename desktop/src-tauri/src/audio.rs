use rodio::{source::Source, Decoder, OutputStream, Sink};
use serde::{Deserialize, Serialize};
use std::{
    collections::VecDeque,
    fs,
    io::BufReader,
    path::{Path, PathBuf},
    sync::{
        mpsc::{self, Receiver, RecvTimeoutError, Sender},
        OnceLock,
    },
    time::{Duration, Instant},
};
use tauri::{
    ipc::{InvokeBody, Request},
    Manager,
};

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct RingOptions {
    pub tone: String,
    pub low: f32,
    pub high: f32,
}
impl Default for RingOptions {
    fn default() -> Self {
        Self {
            tone: "default".into(),
            low: 1.,
            high: 1.,
        }
    }
}
struct Ring {
    event: String,
    path: Option<PathBuf>,
    options: RingOptions,
    since: Instant,
}
enum Command {
    Start(Ring),
    Stop(String),
}
static PLAYER: OnceLock<Sender<Command>> = OnceLock::new();
fn player() -> &'static Sender<Command> {
    PLAYER.get_or_init(|| {
        let (tx, rx) = mpsc::channel();
        std::thread::spawn(move || run(rx));
        tx
    })
}
fn tone_path(app: &tauri::AppHandle, kind: &str) -> Result<PathBuf, String> {
    if !kind.starts_with("alarm-")
        || kind.len() > 50
        || !kind.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'-')
    {
        return Err("invalid".into());
    }
    Ok(app
        .path()
        .app_data_dir()
        .map_err(|e| e.to_string())?
        .join("tones")
        .join(kind))
}
#[tauri::command]
pub fn save_ring_file(app: tauri::AppHandle, request: Request<'_>) -> Result<(), String> {
    let path = tone_path(
        &app,
        request
            .headers()
            .get("x-alarm-id")
            .and_then(|v| v.to_str().ok())
            .unwrap_or(""),
    )?;
    let InvokeBody::Raw(bytes) = request.body() else {
        return Err("invalid".into());
    };
    fs::create_dir_all(path.parent().unwrap()).map_err(|e| e.to_string())?;
    let temp = path.with_extension("tmp");
    fs::write(&temp, bytes)
        .and_then(|_| fs::rename(temp, path))
        .map_err(|e| e.to_string())
}
#[tauri::command]
pub fn has_ring_file(app: tauri::AppHandle, kind: String) -> Result<bool, String> {
    Ok(tone_path(&app, &kind)?.is_file())
}
#[tauri::command]
pub fn clear_ring_file(app: tauri::AppHandle, kind: String) -> Result<(), String> {
    let path = tone_path(&app, &kind)?;
    if path.exists() {
        fs::remove_file(path).map_err(|e| e.to_string())?;
    }
    Ok(())
}
pub fn begin(app: &tauri::AppHandle, event: String, kind: &str, options: RingOptions) {
    if options.tone == "silent" || std::env::var_os("CLOCKMODS_SMOKE").is_some() {
        return;
    }
    let path = if options.tone == "file" {
        tone_path(app, kind).ok()
    } else {
        None
    };
    let _ = player().send(Command::Start(Ring {
        event,
        path,
        options,
        since: Instant::now(),
    }));
}
#[tauri::command]
pub fn start_ring(app: tauri::AppHandle, event: String, kind: String, options: RingOptions) {
    begin(&app, event, &kind, options)
}
#[tauri::command]
pub fn stop_ring(event: String) {
    if let Some(tx) = PLAYER.get() {
        let _ = tx.send(Command::Stop(event));
    }
}
fn play(path: Option<&Path>, volume: f32) -> Option<(OutputStream, Sink)> {
    let (stream, handle) = OutputStream::try_default().ok()?;
    let sink = Sink::try_new(&handle).ok()?;
    sink.set_volume(volume.clamp(0., 1.));
    if let Some(decoder) = path
        .and_then(|p| fs::File::open(p).ok())
        .and_then(|f| Decoder::new(BufReader::new(f)).ok())
    {
        sink.append(decoder.repeat_infinite());
    } else {
        let samples = (0..44100)
            .map(|i| {
                let seconds = i as f32 / 22050.;
                let phase = seconds % 0.32;
                if seconds > 1.16 || phase > 0.2 {
                    return 0.;
                }
                let hz = if (seconds / 0.32) as usize % 2 == 0 {
                    987.77
                } else {
                    739.99
                };
                (std::f32::consts::TAU * hz * phase).sin()
                    * 0.35
                    * (phase / 0.02).min(1.)
                    * ((0.2 - phase) / 0.05).min(1.)
            })
            .collect::<Vec<f32>>();
        sink.append(rodio::buffer::SamplesBuffer::new(1, 22050, samples).repeat_infinite());
    }
    Some((stream, sink))
}
fn run(rx: Receiver<Command>) {
    let mut queue = VecDeque::<Ring>::new();
    let mut active: Option<(OutputStream, Sink)> = None;
    let mut playing = String::new();
    loop {
        let incoming = if queue.is_empty() {
            rx.recv().map_err(|_| RecvTimeoutError::Disconnected)
        } else {
            rx.recv_timeout(Duration::from_millis(200))
        };
        match incoming {
            Ok(Command::Start(r)) => {
                if !queue.iter().any(|e| e.event == r.event) {
                    queue.push_back(r);
                }
            }
            Ok(Command::Stop(id)) => queue.retain(|e| e.event != id),
            Err(RecvTimeoutError::Disconnected) => break,
            Err(RecvTimeoutError::Timeout) => {}
        }
        queue.retain(|r| r.since.elapsed() < Duration::from_secs(600));
        if let Some(r) = queue.front() {
            if playing != r.event {
                active.take();
                active = play(r.path.as_deref(), r.options.low);
                playing = r.event.clone();
            }
            if let Some((_, sink)) = &active {
                let fraction = (r.since.elapsed().as_secs_f32() / 20.).min(1.);
                sink.set_volume(
                    (r.options.low + (r.options.high - r.options.low) * fraction).clamp(0., 1.),
                );
            }
        } else {
            active.take();
            playing.clear();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    #[ignore = "requires a configured system audio output"]
    fn default_output_consumes_ring_audio() {
        let (_stream, sink) = play(None, 0.0).expect("system output device");
        let deadline = Instant::now() + Duration::from_secs(3);
        while sink.get_pos().is_zero() && Instant::now() < deadline {
            std::thread::sleep(Duration::from_millis(30));
        }
        assert!(!sink.get_pos().is_zero(), "device did not consume samples");
        sink.stop();
    }
}
