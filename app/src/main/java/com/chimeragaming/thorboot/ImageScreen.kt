package com.chimeragaming.thorboot

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kept outside the screen so switching tabs does not lose the edit. */
@Stable
class ImageEditor {
    var image by mutableStateOf<Bitmap?>(null)
    var edit by mutableStateOf(ImageEdit())
    var ending by mutableStateOf(Ending.INTERRUPT)
    var seconds by mutableStateOf(3.0)
    var fadeIn by mutableStateOf(false)
    var fadeOut by mutableStateOf(false)
}

private val Swatches = listOf(0xFF000000, 0xFF202428, 0xFFFFFFFF, 0xFF12314F, 0xFF5A1F1F).map { it.toInt() }

@Composable
fun ImageScreen(
    editor: ImageEditor,
    canApply: Boolean,
    applied: Boolean,
    applyError: String?,
    apply: (File) -> Unit,
    restart: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var previewing by remember { mutableStateOf<File?>(null) }
    val openFailed = stringResource(R.string.image_failed)
    val saved = stringResource(R.string.saved_copy)

    fun open(uri: Uri?) {
        if (uri == null) return
        working = true
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { ImageBoot.load(context.contentResolver, uri) } }
            loaded.onSuccess {
                editor.image = it
                editor.edit = ImageEdit(background = editor.edit.background)
            }
            message = if (loaded.isFailure) openFailed else null
            working = false
        }
    }

    /** Builds and checks the archive, then hands it on only if it is safe. */
    fun build(then: suspend (File) -> Unit) {
        val image = editor.image ?: return
        val edit = editor.edit
        val plan = ImagePlan.create(editor.seconds, editor.ending, editor.fadeIn, editor.fadeOut, ImageBoot.WIDTH, ImageBoot.HEIGHT)
        working = true
        message = null
        scope.launch {
            val file = File(context.cacheDir, "image.zip")
            val problem = withContext(Dispatchers.IO) {
                runCatching {
                    ImageBoot.write(image, edit, plan, file)
                    AnimationReader(file).use { it.problem() }
                }.getOrElse { it.message ?: it.toString() }
            }
            if (problem == null) then(file) else message = problem
            working = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument(), ::open)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            build { file ->
                val result = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } } }
                }
                message = result.exceptionOrNull()?.let { it.message ?: it.toString() } ?: saved
            }
        }
    }

    previewing?.let { file -> Simulator(file) { previewing = null } }

    val image = editor.image
    if (image == null) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Body(stringResource(R.string.image_intro), Modifier.padding(bottom = 12.dp))
            Button(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !working) { Text(stringResource(R.string.choose_image)) }
            message?.let { Notice(it) }
        }
        return
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Column(Modifier.weight(1.2f).verticalScroll(rememberScrollState()).padding(top = 14.dp)) {
            Editor(editor, image)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Body(stringResource(R.string.drag_hint), Modifier.weight(1f))
                TextButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !working) { Text(stringResource(R.string.change_image)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { build { previewing = it } }, enabled = !working) { Text(stringResource(R.string.preview)) }
                Button(onClick = { build { apply(it) } }, enabled = !working && canApply) { Text(stringResource(R.string.use_it)) }
                OutlinedButton(onClick = { saver.launch("bootanimation.zip") }, enabled = !working) { Text(stringResource(R.string.save_copy)) }
            }
            if (working) Body(stringResource(R.string.working))
            message?.let { Notice(it) }
            applyError?.let { Notice(stringResource(R.string.failed, it)) }
            if (applied) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.pending), Modifier.weight(1f), color = Amber, fontSize = 15.sp)
                    Button(onClick = restart) { Text(stringResource(R.string.restart)) }
                }
            } else if (!canApply) {
                Body(stringResource(R.string.use_needs_root), Modifier.padding(top = 6.dp))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 10.dp)) { Settings(editor) }
    }
}

@Composable
private fun Editor(editor: ImageEditor, image: Bitmap) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ImageBoot.WIDTH.toFloat() / ImageBoot.HEIGHT)
            .border(1.dp, Colours.outline)
            .clipToBounds()
            .pointerInput(image) {
                detectTransformGestures { centre, pan, zoom, _ ->
                    val toOutput = ImageBoot.WIDTH.toFloat() / size.width
                    val edit = editor.edit
                    val next = (edit.zoom * zoom).coerceIn(0.1f, 20f)
                    val change = next / edit.zoom
                    // Keep the point under the fingers still while zooming.
                    val x = centre.x * toOutput - ImageBoot.WIDTH / 2f
                    val y = centre.y * toOutput - ImageBoot.HEIGHT / 2f
                    editor.edit = edit.copy(
                        zoom = next,
                        offsetX = x - (x - edit.offsetX) * change + pan.x * toOutput,
                        offsetY = y - (y - edit.offsetY) * change + pan.y * toOutput,
                    )
                }
            },
    ) {
        val scale = size.width / ImageBoot.WIDTH
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.scale(scale, scale)
            editor.edit.draw(canvas, image, ImageBoot.WIDTH, ImageBoot.HEIGHT)
            canvas.restore()
        }
    }
}

@Composable
private fun Settings(editor: ImageEditor) {
    val edit = editor.edit
    Label(R.string.size)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Sizing.FIT to R.string.fit, Sizing.FILL to R.string.fill, Sizing.STRETCH to R.string.stretch, Sizing.ORIGINAL to R.string.original)
            .forEach { (sizing, name) ->
                val chosen = edit.sizing == sizing
                OutlinedButton(
                    onClick = { editor.edit = edit.copy(sizing = sizing, zoom = 1f, offsetX = 0f, offsetY = 0f) },
                    border = BorderStroke(1.dp, if (chosen) Amber else Colours.outline),
                ) { Text(stringResource(name), color = if (chosen) Amber else Colours.onBackground) }
            }
        OutlinedButton(onClick = { editor.edit = edit.copy(quarterTurns = (edit.quarterTurns + 1) % 4) }) { Text(stringResource(R.string.rotate)) }
        OutlinedButton(onClick = { editor.edit = edit.copy(flipHorizontal = !edit.flipHorizontal) }) { Text(stringResource(R.string.flip_h)) }
        OutlinedButton(onClick = { editor.edit = edit.copy(flipVertical = !edit.flipVertical) }) { Text(stringResource(R.string.flip_v)) }
        OutlinedButton(onClick = { editor.edit = ImageEdit() }) { Text(stringResource(R.string.reset)) }
    }

    Label(R.string.background)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Swatches.forEach { colour ->
            Box(
                Modifier
                    .size(34.dp)
                    .background(Color(colour))
                    .border(if (edit.background == colour) 2.dp else 1.dp, if (edit.background == colour) Amber else Colours.outline)
                    .clickable { editor.edit = edit.copy(background = colour) },
            )
        }
        var hex by remember(edit.background) { mutableStateOf("%06X".format(edit.background and 0xFFFFFF)) }
        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                hex = text.filter { it.isLetterOrDigit() }.take(6).uppercase(Locale.ROOT)
                hex.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { editor.edit = edit.copy(background = it or (0xFF shl 24)) }
            },
            label = { Text(stringResource(R.string.background_hex)) },
            singleLine = true,
            modifier = Modifier.width(130.dp),
        )
    }

    Label(R.string.when_ready)
    Choice(editor, Ending.INTERRUPT, R.string.ending_interrupt, R.string.ending_interrupt_note)
    Choice(editor, Ending.HOLD, R.string.ending_hold, R.string.ending_hold_note)
    Choice(editor, Ending.FINISH, R.string.ending_finish, R.string.ending_finish_note)

    if (editor.ending != Ending.HOLD) {
        Label(R.string.duration)
        Slider(
            value = editor.seconds.toFloat(),
            onValueChange = { editor.seconds = (it * 10).roundToInt() / 10.0 },
            valueRange = 1f..10f,
        )
        var typed by remember(editor.seconds) { mutableStateOf(editor.seconds.toString()) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = typed,
                onValueChange = { text ->
                    typed = text
                    text.replace(',', '.').toDoubleOrNull()?.takeIf { it in 1.0..10.0 && !text.endsWith('.') }?.let { editor.seconds = it }
                },
                isError = typed.replace(',', '.').toDoubleOrNull()?.let { it in 1.0..10.0 } != true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.width(100.dp),
            )
            Body(stringResource(R.string.duration_unit), Modifier.padding(start = 12.dp))
        }
    }
    Toggle(R.string.fade_in, editor.fadeIn) { editor.fadeIn = it }
    Toggle(R.string.fade_out, editor.fadeOut) { editor.fadeOut = it }
}

@Composable
private fun Label(text: Int) =
    Text(stringResource(text), Modifier.padding(top = 14.dp, bottom = 6.dp), color = Colours.onBackground, fontSize = 16.sp)

@Composable
private fun Choice(editor: ImageEditor, ending: Ending, title: Int, note: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(editor.ending == ending, role = Role.RadioButton) { editor.ending = ending }
            .padding(vertical = 6.dp),
    ) {
        RadioButton(selected = editor.ending == ending, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(title), color = Colours.onBackground, fontSize = 15.sp)
            Body(stringResource(note))
        }
    }
}

@Composable
private fun Toggle(title: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), color = Colours.onBackground, fontSize = 15.sp)
        Switch(checked = on, onCheckedChange = null)
    }
}
