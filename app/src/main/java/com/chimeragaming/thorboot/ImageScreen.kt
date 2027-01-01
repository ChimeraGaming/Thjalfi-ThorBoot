package com.chimeragaming.thorboot

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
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
class ImageEditor(val screen: ThorScreen) {
    var image by mutableStateOf<Bitmap?>(null)
    var edit by mutableStateOf(ImageEdit())
    var ending by mutableStateOf(if (screen == ThorScreen.BOTTOM) Ending.HOLD else Ending.INTERRUPT)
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
    screens: @Composable () -> Unit,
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
        val plan = ImagePlan.create(editor.seconds, editor.ending, editor.fadeIn, editor.fadeOut, editor.screen.width, editor.screen.height)
        working = true
        message = null
        scope.launch {
            val file = File(context.cacheDir, "image-${editor.screen.name}.zip")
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
        Column(Modifier.padding(vertical = 10.dp)) {
            screens()
            Body(stringResource(R.string.image_intro), Modifier.padding(top = 8.dp))
            Body(stringResource(R.string.image_formats), Modifier.padding(top = 4.dp, bottom = 12.dp))
            Button(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !working) { Text(stringResource(R.string.choose_image)) }
            message?.let { Notice(it) }
        }
        return
    }

    Panes(
        actions = {
            Actions(
                enabled = !working,
                canApply = canApply,
                applied = applied,
                problem = message ?: applyError?.let { stringResource(R.string.failed, it) },
                onPreview = { build { previewing = it } },
                onUse = { build { apply(it) } },
                onSave = { saver.launch("bootanimation.zip") },
                onRestart = restart,
            )
            if (working) Body(stringResource(R.string.working))
        },
        picker = screens,
        pages = settings(editor),
    ) {
        Editor(editor, image, Modifier.weight(1f, fill = false))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Body(stringResource(R.string.drag_hint), Modifier.weight(1f))
            TextButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !working) { Text(stringResource(R.string.change_image)) }
        }
    }
}

@Composable
private fun Editor(editor: ImageEditor, image: Bitmap, modifier: Modifier) {
    Canvas(
        modifier
            .padding(top = 8.dp)
            .aspectRatio(editor.screen.ratio)
            .border(1.dp, Colours.outline)
            .clipToBounds()
            .movable(image, editor.screen, { editor.edit }) { editor.edit = it },
    ) {
        val scale = size.width / editor.screen.width
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.scale(scale, scale)
            editor.edit.draw(canvas, image, editor.screen.width, editor.screen.height)
            canvas.restore()
        }
    }
}

/** Drag and pinch, in output pixels. */
fun Modifier.movable(key: Any, screen: ThorScreen, current: () -> ImageEdit, onChange: (ImageEdit) -> Unit) = pointerInput(key, screen) {
    detectTransformGestures { centre, pan, zoom, _ ->
        val toOutput = screen.width.toFloat() / size.width
        val edit = current()
        val next = (edit.zoom * zoom).coerceIn(0.1f, 20f)
        val change = next / edit.zoom
        // Keep the point under the fingers still while zooming.
        val x = centre.x * toOutput - screen.width / 2f
        val y = centre.y * toOutput - screen.height / 2f
        onChange(
            edit.copy(
                zoom = next,
                offsetX = x - (x - edit.offsetX) * change + pan.x * toOutput,
                offsetY = y - (y - edit.offsetY) * change + pan.y * toOutput,
            ),
        )
    }
}

@Composable
fun SizeSettings(edit: ImageEdit, onChange: (ImageEdit) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Sizing.FIT to R.string.fit, Sizing.FILL to R.string.fill, Sizing.STRETCH to R.string.stretch, Sizing.ORIGINAL to R.string.original)
            .forEach { (sizing, name) ->
                Pill(stringResource(name), edit.sizing == sizing) { onChange(edit.copy(sizing = sizing, zoom = 1f, offsetX = 0f, offsetY = 0f)) }
            }
    }
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill(stringResource(R.string.rotate)) { onChange(edit.copy(quarterTurns = (edit.quarterTurns + 1) % 4)) }
        Pill(stringResource(R.string.flip_h)) { onChange(edit.copy(flipHorizontal = !edit.flipHorizontal)) }
        Pill(stringResource(R.string.flip_v)) { onChange(edit.copy(flipVertical = !edit.flipVertical)) }
        Pill(stringResource(R.string.reset)) { onChange(ImageEdit()) }
    }
}

@Composable
fun BackgroundSettings(edit: ImageEdit, onChange: (ImageEdit) -> Unit) {
    Body(stringResource(R.string.background))
    FlowRow(
        Modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Swatches.forEach { colour ->
            Box(
                Modifier
                    .size(34.dp)
                    .background(Color(colour))
                    .border(if (edit.background == colour) 2.dp else 1.dp, if (edit.background == colour) Amber else Colours.outline)
                    .clickable { onChange(edit.copy(background = colour)) },
            )
        }
        var hex by remember(edit.background) { mutableStateOf("%06X".format(edit.background and 0xFFFFFF)) }
        OutlinedTextField(
            value = hex,
            onValueChange = { text ->
                hex = text.filter { it.isLetterOrDigit() }.take(6).uppercase(Locale.ROOT)
                hex.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { onChange(edit.copy(background = it or (0xFF shl 24))) }
            },
            label = { Text(stringResource(R.string.background_hex)) },
            singleLine = true,
            modifier = Modifier.width(130.dp),
        )
    }
}

private fun settings(editor: ImageEditor): List<Page> {
    val bottom = editor.screen == ThorScreen.BOTTOM
    return listOfNotNull(
        Page(R.string.size) { SizeSettings(editor.edit) { editor.edit = it } },
        Page(R.string.look) {
            BackgroundSettings(editor.edit) { editor.edit = it }
            Toggle(R.string.fade_in, editor.fadeIn) { editor.fadeIn = it }
            if (bottom) Body(stringResource(R.string.bottom_note)) else Toggle(R.string.fade_out, editor.fadeOut) { editor.fadeOut = it }
        },
        Page(R.string.ending) { Endings(editor) }.takeIf { !bottom },
    )
}

@Composable
private fun Endings(editor: ImageEditor) {
    Body(stringResource(R.string.when_ready), Modifier.padding(vertical = 2.dp))
    Choice(editor.ending == Ending.INTERRUPT, { editor.ending = Ending.INTERRUPT }, R.string.ending_interrupt, R.string.ending_interrupt_note)
    Choice(editor.ending == Ending.HOLD, { editor.ending = Ending.HOLD }, R.string.ending_hold, R.string.ending_hold_note)
    Choice(editor.ending == Ending.FINISH, { editor.ending = Ending.FINISH }, R.string.ending_finish, R.string.ending_finish_note)
    if (editor.ending != Ending.HOLD) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Slider(
                value = editor.seconds.toFloat(),
                onValueChange = { editor.seconds = (it * 10).roundToInt() / 10.0 },
                valueRange = 1f..10f,
                modifier = Modifier.weight(1f),
            )
            Number(R.string.duration, editor.seconds, 1.0..10.0) { editor.seconds = it }
        }
    }
}

@Composable
fun Label(text: Int) =
    Text(stringResource(text), Modifier.padding(top = 6.dp, bottom = 4.dp), color = Colours.onBackground, fontSize = 15.sp)

/** Only the chosen one shows its note, to save room. */
@Composable
fun Choice(chosen: Boolean, onChoose: () -> Unit, title: Int, note: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(chosen, role = Role.RadioButton, onClick = onChoose)
            .padding(vertical = 6.dp),
    ) {
        RadioButton(selected = chosen, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(title), color = Colours.onBackground, fontSize = 15.sp)
            if (chosen) Body(stringResource(note))
        }
    }
}

@Composable
fun Toggle(title: Int, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(title), Modifier.weight(1f), color = Colours.onBackground, fontSize = 15.sp)
        Switch(checked = on, onCheckedChange = null)
    }
}
