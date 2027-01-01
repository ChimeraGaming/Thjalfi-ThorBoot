package com.chimeragaming.thorboot

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SavedTab(
    manager: BootManager,
    config: BootConfig?,
    canApply: Boolean,
    applied: Boolean,
    applyError: String?,
    use: (SavedScreen) -> Unit,
    restart: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SavedScreens(context.applicationContext) }
    var all by remember { mutableStateOf<List<SavedScreen>>(emptyList()) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var previewing by remember { mutableStateOf<File?>(null) }
    var page by remember { mutableStateOf(0) }
    var naming by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<SavedScreen?>(null) }
    var deleting by remember { mutableStateOf<SavedScreen?>(null) }
    var exporting by remember { mutableStateOf<SavedScreen?>(null) }
    val exported = stringResource(R.string.saved_copy)
    val untitled = stringResource(R.string.imported_name)
    val shareTitle = stringResource(R.string.share)

    fun work(done: String? = null, action: suspend () -> Unit) {
        if (working) return
        working = true
        message = null
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { action() }
            }
            all = withContext(Dispatchers.IO) { store.list() }
            message = result.exceptionOrNull()?.let { context.getString(R.string.failed, it.message ?: it.toString()) } ?: done
            working = false
        }
    }

    LaunchedEffect(Unit) { work { store.addStock() } }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work { store.import(uri, nameOf(context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)) ?: untitled) }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        val saved = exporting
        if (uri != null && saved != null) work(exported) { store.export(saved, context.contentResolver.openOutputStream(uri, "wt")!!) }
    }
    fun share(saved: SavedScreen) = work {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", store.shareable(saved))
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/octet-stream")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        withContext(Dispatchers.Main) { context.startActivity(Intent.createChooser(send, shareTitle)) }
    }

    previewing?.let { file -> Simulator(file) { previewing = null } }
    if (naming) {
        NameDialog("", { naming = false }) { name -> naming = false; work { manager.saveCurrent(store, name) } }
    }
    renaming?.let { saved ->
        NameDialog(saved.name, { renaming = null }) { name -> renaming = null; work { store.rename(saved, name) } }
    }
    deleting?.let { saved ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title, saved.name)) },
            text = { Text(stringResource(R.string.delete_note)) },
            confirmButton = { Button(onClick = { deleting = null; work { store.delete(saved) } }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
            containerColor = Colours.surfaceVariant,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (wideScreen()) 2 else 1
        val notice = message ?: applyError?.let { stringResource(R.string.failed, it) }
        // What is left under the buttons, the hint and any message decides how many fit on a page.
        val used = 76.dp + (if (applied) 44.dp else 0.dp) + (if (notice != null) 40.dp else 0.dp)
        val rows = ((maxHeight - used) / CARD).toInt().coerceAtLeast(1)
        val pages = all.chunked(rows * columns)
        val shown = page.coerceIn(0, (pages.size - 1).coerceAtLeast(0))

        Column(Modifier.padding(top = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { naming = true }, enabled = !working && canApply && config?.showsOwn == true) { Text(stringResource(R.string.save_current)) }
                OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }, enabled = !working) { Text(stringResource(R.string.import_file)) }
                Spacer(Modifier.weight(1f))
                if (pages.size > 1) {
                    Link(R.string.previous, shown > 0) { page = shown - 1 }
                    Body(stringResource(R.string.page, shown + 1, pages.size))
                    Link(R.string.next, shown < pages.lastIndex) { page = shown + 1 }
                }
            }
            Body(stringResource(R.string.saved_intro), Modifier.padding(vertical = 6.dp))
            notice?.let { Notice(it) }
            if (applied) {
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pending), Modifier.weight(1f), color = Amber, fontSize = 15.sp)
                    Button(onClick = restart, enabled = canApply) { Text(stringResource(R.string.restart)) }
                }
            }
            pages.getOrNull(shown)?.chunked(columns)?.forEach { row ->
                Row(Modifier.fillMaxWidth().height(CARD), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    row.forEach { saved ->
                        Column(Modifier.weight(1f)) {
                            HorizontalDivider()
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ThorScreen.entries.forEach { Thumbnail(saved, it, 48.dp) { file -> previewing = file } }
                                Text(saved.name, Modifier.padding(start = 8.dp), color = Colours.onBackground, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Row {
                                Link(R.string.use_it, canApply && !working) { message = null; use(saved) }
                                Link(R.string.share, !working) { share(saved) }
                                Link(R.string.export, !working) { exporting = saved; exporter.launch(SavedScreens.fileName(saved)) }
                                Link(R.string.rename, !working) { renaming = saved }
                                Link(R.string.delete, !working) { deleting = saved }
                            }
                        }
                    }
                    if (row.size < columns) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Divider, pictures and buttons. */
private val CARD = 100.dp

private fun nameOf(cursor: android.database.Cursor?) =
    cursor?.use { if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null }

@Composable
private fun Link(text: Int, enabled: Boolean, onClick: () -> Unit) =
    TextButton(onClick = onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(stringResource(text)) }

/** Tapping it previews it. */
@Composable
private fun Thumbnail(saved: SavedScreen, screen: ThorScreen, height: Dp, onPreview: (File) -> Unit) {
    val file = saved.file(screen)
    var picture by remember(file) { mutableStateOf<Bitmap?>(null) }
    var found by remember(file) { mutableStateOf(true) }
    LaunchedEffect(file) {
        found = saved.has(screen)
        if (found) picture = withContext(Dispatchers.IO) { SavedScreens.thumbnail(file, 200) }
    }
    Box(
        Modifier
            .height(height)
            .aspectRatio(screen.ratio)
            .background(Colours.surfaceVariant)
            .border(1.dp, Colours.outline)
            .clickable(enabled = found) { onPreview(file) },
        contentAlignment = Alignment.Center,
    ) {
        picture?.let { Image(it.asImageBitmap(), stringResource(screen.title), Modifier.fillMaxSize()) }
        if (!found) Body(stringResource(R.string.stock))
    }
}

@Composable
private fun NameDialog(name: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(name) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.name_title)) },
        text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true) },
        confirmButton = { Button(onClick = { onDone(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
        containerColor = Colours.surfaceVariant,
    )
}
