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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { naming = true }, enabled = !working && canApply && config?.showsOwn == true) { Text(stringResource(R.string.save_current)) }
            OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }, enabled = !working) { Text(stringResource(R.string.import_file)) }
        }
        Body(stringResource(R.string.saved_intro), Modifier.padding(vertical = 8.dp))
        (message ?: applyError?.let { stringResource(R.string.failed, it) })?.let { Notice(it) }
        if (applied) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pending), Modifier.weight(1f), color = Amber, fontSize = 15.sp)
                Button(onClick = restart, enabled = canApply) { Text(stringResource(R.string.restart)) }
            }
        }
        all.forEach { saved ->
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Pair(saved) { previewing = it }
                Column(Modifier.weight(1f)) {
                    Text(saved.name, color = Colours.onBackground, fontSize = 18.sp)
                    FlowRow(verticalArrangement = Arrangement.Center) {
                        Button(onClick = { message = null; use(saved) }, enabled = canApply && !working, modifier = Modifier.padding(end = 8.dp)) {
                            Text(stringResource(R.string.use_it))
                        }
                        Link(R.string.share, !working) { share(saved) }
                        Link(R.string.export, !working) { exporting = saved; exporter.launch(SavedScreens.fileName(saved)) }
                        Link(R.string.rename, !working) { renaming = saved }
                        Link(R.string.delete, !working) { deleting = saved }
                    }
                }
            }
        }
    }
}

private fun nameOf(cursor: android.database.Cursor?) =
    cursor?.use { if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null }

@Composable
private fun Link(text: Int, enabled: Boolean, onClick: () -> Unit) = TextButton(onClick = onClick, enabled = enabled) { Text(stringResource(text)) }

/** The two screens stacked the way they sit on the Thor. Tapping one previews it. */
@Composable
private fun Pair(saved: SavedScreen, onPreview: (File) -> Unit) {
    val height = 64.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ThorScreen.entries.forEach { Thumbnail(saved, it, height, onPreview) }
    }
}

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
