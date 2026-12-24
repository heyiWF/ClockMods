package com.clockmods.ultimate.settings

import com.clockmods.ultimate.themes.StoreThemes
import com.clockmods.ultimate.navigation.predictiveBackProgress
import com.clockmods.ultimate.navigation.PredictiveDialogBack
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import com.clockmods.ultimate.navigation.PredictiveAlertDialog as AlertDialog
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.clockmods.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.clockmods.background.BackgroundRepository
import com.clockmods.background.ThemeLibrary
import com.clockmods.ultimate.clock.UltimateClockPreferences
import com.clockmods.ultimate.clock.UltimateClockStyles
import com.clockmods.ultimate.compose.CalendarThemeCatalog
import com.clockmods.ultimate.compose.CalendarThemeThumbnail
import com.clockmods.ultimate.compose.ClockStyleThumbnail
import com.clockmods.ultimate.compose.previewClockBackground

@Composable
internal fun ThemeLibrarySection(calendar: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    val catalog = remember(calendar) {
        if (calendar) CalendarThemeCatalog.presets().map { it.id }
        else UltimateClockStyles.builtIns().map { it.getMetadata().getId() }
    }
    val library = remember(context, calendar) { ThemeLibrary(context, calendar, catalog) }
    var revision by remember { mutableIntStateOf(0) }
    var storeTab by rememberSaveable { mutableIntStateOf(-1) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    fun changed() { revision++; onChanged() }
    val installed = remember(revision) { library.installed() }
    val editBackProgress = predictiveBackProgress(editingId != null && storeTab < 0 && deleting == null) { editingId = null }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("theme-library").semantics { testTagsAsResourceId = true }) {
        items(installed, key = { it }) { id ->
            Box(Modifier.width(190.dp).height(172.dp)) {
            Card(modifier = Modifier.fillMaxSize().testTag("theme-$id").combinedClickable(
                onClick = { if (editingId != null) editingId = null else { library.select(id); changed() } },
                onLongClick = { editingId = id }),
                colors = CardDefaults.cardColors(containerColor = if (library.selected() == id)
                    MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)) {
                key(revision) { ThemeTileContents(calendar, id) }
            }
            if (editingId == id) IconButton(onClick = { deleting = id },
                modifier = Modifier.align(Alignment.TopEnd).graphicsLayer { alpha = 1f - editBackProgress; scaleX = 1f - editBackProgress; scaleY = scaleX }.testTag("delete-$id")) {
                Box(Modifier.size(28.dp).background(Color(0xFFCF3038), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(androidx.compose.material.icons.Icons.Default.Remove,
                        stringResource(R.string.theme_delete_title, themeName(calendar, id)),
                        tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
            }
        }
        item(key = "store") {
            Card(onClick = { editingId = null; storeTab = 0 }, modifier = Modifier.width(190.dp).height(172.dp).testTag("theme-store-entry")) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                    Icon(Icons.Default.Add, null, Modifier.size(36.dp))
                    Text(stringResource(R.string.theme_store))
                }
            }
        }
    }
    Text(stringResource(R.string.theme_library_hint), modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    deleting?.let { id ->
        ThemeDeleteConfirmation(calendar, id, installed.size > 1, onDismiss = { deleting = null }) {
            library.remove(id); deleting = null; editingId = null; changed()
        }
    }
    val selected = library.selected()
    if (StoreThemes.studio(selected)) {
        val version = StoreThemes.version(selected)
        key(selected, version, revision) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { org.mods.themes.StudioStyles.panel(it, selected, version) { changed() } },
                modifier = Modifier.fillMaxWidth().testTag("studio-settings")
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val id = selected
        if (StoreThemes.studio(id)) TextButton(onClick = {
            org.mods.themes.StudioUi.fonts(context, id, com.clockmods.BuildConfig.THEME_ORIGIN, "clockmods") { changed() }
        }) { Text(stringResource(R.string.studio_theme_fonts)) }
        OutlinedButton(onClick = {
            org.mods.themes.StudioUi.confirmReset(context) { library.resetStyle(id); changed() }
        }, modifier = Modifier.testTag("reset-style")) { Text(stringResource(R.string.studio_defaults)) }
    }
    if (storeTab >= 0) {
        ThemeStoreDialog(calendar, library, storeTab, { storeTab = it },
            onChanged = { changed() }, onClose = { storeTab = -1 })
    }
}

@Composable
private fun themeName(calendar: Boolean, id: String): String = StoreThemes.find(id)?.title ?: stringResource(
    if (calendar) CalendarThemeCatalog.resolve(id).nameRes else UltimateClockStyles.styleNameRes(id))

@Composable
private fun ThemeTileContents(calendar: Boolean, id: String) {
    Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ThemePreview(calendar, id, Modifier.fillMaxWidth().height(88.dp).clip(MaterialTheme.shapes.small))
        Text(themeName(calendar, id), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall)
        val variant = StoreThemes.find(id)
        Text(variant?.let { it.author + " · v" + it.version }
            ?: stringResource(if (calendar) CalendarThemeCatalog.resolve(id).summaryRes
            else UltimateClockStyles.styleSummaryRes(id)), maxLines = 1,
            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ThemePreview(calendar: Boolean, id: String, modifier: Modifier) {
    val context = LocalContext.current
    if (calendar) CalendarThemeThumbnail(CalendarThemeCatalog.resolve(id), modifier)
    else {
        val preferences = remember(context) { UltimateClockPreferences(context) }
        val repository = remember(context) { BackgroundRepository(context) }
        ClockStyleThumbnail(styleId = id, palette = preferences.getPalette(id),
            background = previewClockBackground(repository, preferences, 0),
            repository = repository, modifier = modifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeStoreDialog(calendar: Boolean, library: ThemeLibrary, tab: Int,
    onTab: (Int) -> Unit, onChanged: () -> Unit, onClose: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    fun changed() { revision++; onChanged() }
    val installed = remember(revision) { library.installed() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var syncing by remember { mutableStateOf(false) }
    fun sync(manual: Boolean) {
        if (syncing) return
        syncing = true
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) { StoreThemes.refresh() }
                if (updated) changed()
                if (manual) android.widget.Toast.makeText(context,
                    if (updated) R.string.theme_sync_updated else R.string.theme_sync_current,
                    android.widget.Toast.LENGTH_SHORT).show()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                android.widget.Toast.makeText(context, R.string.theme_sync_failed, android.widget.Toast.LENGTH_SHORT).show()
            } finally { syncing = false }
        }
    }
    val online = com.clockmods.BuildConfig.THEME_ORIGIN.isNotEmpty()
    LaunchedEffect(library) { if (online) sync(false) }
    val ids = when (tab) {
        1 -> library.catalog().filter { library.isFavorite(it) }
        2 -> installed
        else -> library.catalog()
    }
    val window = LocalWindowInfo.current.containerSize
    val previewRatio = window.width.toFloat() / window.height.coerceAtLeast(1)
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PredictiveDialogBack(onClose)
        Surface(Modifier.fillMaxSize().testTag("theme-store")) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                TopAppBar(title = { Text(stringResource(R.string.theme_store)) }, navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.ultimate_back_to_settings)) }
                }, actions = {
                    if (online) TextButton(onClick = {
                        org.mods.themes.StudioUi.shelf(context, com.clockmods.BuildConfig.THEME_ORIGIN, "clockmods") { changed() }
                    }) { Text(stringResource(R.string.studio_fonts)) }
                    TextButton(onClick = {
                        org.mods.themes.StudioPreviewActivity.open(context, if (calendar) "calendar" else "clock")
                    }, modifier = Modifier.testTag("studio-preview")) {
                        Text(stringResource(R.string.studio_preview))
                    }
                    if (online) TextButton(enabled = !syncing, onClick = { sync(true) }) {
                        Text(stringResource(if (syncing) R.string.theme_sync_busy else R.string.theme_sync))
                    }
                }, windowInsets = WindowInsets(0))
                PrimaryTabRow(selectedTabIndex = tab) {
                    listOf(R.string.theme_recommended, R.string.theme_favorites, R.string.theme_installed)
                        .forEachIndexed { index, label ->
                            Tab(selected = tab == index, onClick = { onTab(index) },
                                text = { Text(stringResource(label)) })
                        }
                }
                if (ids.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.FavoriteBorder, null, Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.outline)
                        Text(stringResource(R.string.theme_no_favorites), style = MaterialTheme.typography.bodyMedium)
                    }
                } else LazyVerticalGrid(columns = GridCells.Fixed(3), modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    items(ids, key = { it }) { id ->
                        val present = id in installed
                        val favorite = library.isFavorite(id)
                        Column(Modifier.fillMaxWidth().testTag("store-$id"),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            val title = themeName(calendar, id)
                            Box(Modifier.fillMaxWidth().aspectRatio(previewRatio).clip(RoundedCornerShape(14.dp)).clickable {
                                val item = StoreThemes.find(id)
                                val version = StoreThemes.version(id)
                                val hero = if (org.mods.themes.StudioFiles.installed(context, id, version))
                                    org.mods.themes.StudioSurface(context,id,version)
                                else androidx.compose.ui.platform.ComposeView(context).apply {
                                    setContent { ThemePreview(calendar, id, Modifier.fillMaxSize()) }
                                }
                                org.mods.themes.ThemeDetails.show(context,hero,id,title,item?.author ?: "ClockMods",
                                    version,item?.entry?.details,item == null,0)
                            }) {
                                key(revision) {
                                    ThemePreview(calendar, id, Modifier.fillMaxSize())
                                    StoreThemes.find(id)?.entry?.takeIf { it.details.optString("design").isNotEmpty() }?.let { item ->
                                        androidx.compose.ui.viewinterop.AndroidView(
                                            factory = { org.mods.themes.StudioThumbnail(it,id,item.version,item.details) },
                                            modifier = Modifier.fillMaxSize())
                                    }
                                }
                                IconToggleButton(checked = favorite, onCheckedChange = { library.favorite(id); changed() },
                                    modifier = Modifier.align(Alignment.TopEnd).size(48.dp)) {
                                    Surface(shape = CircleShape, color = if (favorite) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface.copy(alpha = .94f)) {
                                        Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            stringResource(if (favorite) R.string.theme_unfavorite else R.string.theme_favorite),
                                            Modifier.padding(6.dp).size(22.dp), tint = if (favorite)
                                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                            key(revision) { Text(themeName(calendar, id), Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp, end = 4.dp),
                                style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
                                maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            val buttonModifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)
                            val action = {
                                if (tab == 2) { library.select(id); changed() }
                                else if (present) deleting = id
                                else { StoreThemes.install(context, library, id) { changed() } }
                            }
                            if (present) OutlinedButton(onClick = action, modifier = buttonModifier,
                                enabled = tab != 2 || library.selected() != id,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(stringResource(if (tab != 2) R.string.theme_installed else if (library.selected() == id)
                                    R.string.theme_in_use else R.string.theme_use), maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium)
                            } else Button(onClick = action, modifier = buttonModifier,
                                contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text(stringResource(R.string.theme_install), maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        deleting?.let { id ->
            ThemeDeleteConfirmation(calendar, id, installed.size > 1, onDismiss = { deleting = null }) {
                library.remove(id); deleting = null; changed()
            }
        }
    }
}

@Composable
private fun ThemeDeleteConfirmation(calendar: Boolean, id: String, canDelete: Boolean,
    onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.theme_delete_title, themeName(calendar, id))) },
        text = { Text(stringResource(if (canDelete) R.string.theme_delete_message else R.string.theme_keep_one)) },
        confirmButton = { TextButton(onClick = if (canDelete) onDelete else onDismiss) {
            Text(stringResource(if (canDelete) R.string.theme_delete else R.string.theme_done))
        } },
        dismissButton = { if (canDelete) TextButton(onClick = onDismiss) {
            Text(stringResource(R.string.ultimate_cancel))
        } })
}
