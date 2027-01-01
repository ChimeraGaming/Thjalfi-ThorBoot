package com.chimeragaming.thorboot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kept outside the screen so a conversion carries on when switching tabs. */
@Stable
class VideoEditor(val screen: ThorScreen) {
    var info by mutableStateOf<VideoInfo?>(null)
    var thumbnails by mutableStateOf<List<Bitmap>>(emptyList())
    var bytesPerFrame by mutableStateOf(250_000L)
    var edit by mutableStateOf(ImageEdit())
    var start by mutableStateOf(0.0)
    var end by mutableStateOf(0.0)
    var position by mutableStateOf(0.0)
    var playing by mutableStateOf(false)
    var speed by mutableStateOf(1.0)
    var fps by mutableStateOf<Int?>(30)
    var customFps by mutableStateOf(false)
    var ending by mutableStateOf(if (screen == ThorScreen.BOTTOM) VideoEnding.HOLD_LAST else VideoEnding.FINISH)
    var fadeIn by mutableStateOf(false)
    var fadeOut by mutableStateOf(false)

    var loading by mutableStateOf(false)
    var done by mutableStateOf<Int?>(null)
    var startedAt by mutableStateOf(0L)
    var problem by mutableStateOf<Throwable?>(null)
    private var converter: VideoConverter? = null
    private var finished: Pair<VideoJob, File>? = null
    private val scope: CoroutineScope = MainScope()

    fun job(): VideoJob? {
        val info = info ?: return null
        val rate = (fps ?: info.fps.roundToInt()).coerceIn(1, VideoPlan.MAX_FPS)
        return VideoJob(screen, info, edit, VideoPlan.create(end - start, speed, rate, ending), start, end, speed, fadeIn, fadeOut)
    }

    fun open(context: Context, uri: Uri) {
        loading = true
        problem = null
        playing = false
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { VideoSource.inspect(context, uri) }
                info = found
                thumbnails = emptyList()
                edit = ImageEdit(background = edit.background)
                start = 0.0
                end = found.seconds
                position = 0.0
                loading = false
                bytesPerFrame = withContext(Dispatchers.IO) { VideoSource.frameSize(context, found, screen) }
                thumbnails = withContext(Dispatchers.IO) { VideoSource.thumbnails(context, found, 8, 90) }
            } catch (e: Exception) {
                problem = e
            }
            loading = false
        }
    }

    fun convert(context: Context, then: (File) -> Unit) {
        val job = job() ?: return
        finished?.let { (made, file) -> if (made == job && file.exists()) return then(file) }
        playing = false
        problem = null
        done = 0
        startedAt = SystemClock.elapsedRealtime()
        val file = File(context.cacheDir, "video-${screen.name}.zip")
        val work = VideoConverter(context.applicationContext, job) { done = it }
        converter = work
        finished = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    work.convert(file)
                    AnimationReader(file).use { it.problem() }?.let { throw java.io.IOException(it) }
                }
            }
            done = null
            if (result.isSuccess) {
                finished = job to file
                then(file)
            } else {
                file.delete()
                if (!work.cancelled) problem = result.exceptionOrNull()
            }
        }
    }

    fun cancel() {
        converter?.cancelled = true
    }
}

private const val STOCK_BYTES = 130_000_000L

@Composable
private fun describe(problem: Throwable) =
    if (problem is VideoProblem) stringResource(problem.text, problem.detail) else stringResource(R.string.failed, problem.message ?: problem.toString())

@Composable
fun VideoScreen(
    editor: VideoEditor,
    canApply: Boolean,
    applied: Boolean,
    applyError: String?,
    apply: (File) -> Unit,
    restart: () -> Unit,
    screens: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewing by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val saved = stringResource(R.string.saved_copy)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { uri -> editor.open(context, uri) } }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) editor.convert(context) { file ->
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { out -> file.inputStream().use { it.copyTo(out) } } }
                }
                message = result.exceptionOrNull()?.let { it.message ?: it.toString() } ?: saved
            }
        }
    }
    fun pick() = picker.launch(arrayOf("video/*", "image/gif"))

    previewing?.let { file -> Simulator(file) { previewing = null } }

    val job = editor.job()
    if (job == null) {
        Column(Modifier.padding(vertical = 10.dp)) {
            screens()
            Body(stringResource(R.string.video_intro), Modifier.padding(top = 8.dp))
            Body(stringResource(R.string.video_formats), Modifier.padding(top = 4.dp, bottom = 12.dp))
            Button(onClick = ::pick, enabled = !editor.loading) { Text(stringResource(R.string.choose_video)) }
            editor.problem?.let { Notice(describe(it)) }
        }
        return
    }

    val converting = editor.done != null
    val view = LocalView.current
    DisposableEffect(converting) {
        view.keepScreenOn = converting
        onDispose { view.keepScreenOn = false }
    }
    val bytes = job.plan.frames * editor.bytesPerFrame
    val free = remember(job.plan.frames) { context.cacheDir.usableSpace }
    // The bottom screen has its own player, which reads frames as it goes.
    val tooLongToLoop = job.screen == ThorScreen.TOP && job.plan.ending == VideoEnding.LOOP && job.plan.frames > Description.LOOP_FRAMES
    // One copy is made in the app and a second when it is applied.
    val noSpace = free < bytes * 2 + 500_000_000
    val ready = !converting && !editor.loading && !tooLongToLoop && !noSpace

    Panes(
        actions = {
            if (converting) {
                Progress(editor, job.plan.frames)
            } else {
                Actions(
                    enabled = ready,
                    canApply = canApply,
                    applied = applied,
                    problem = editor.problem?.let { describe(it) } ?: message ?: applyError?.let { stringResource(R.string.failed, it) },
                    onPreview = { message = null; editor.convert(context) { previewing = it } },
                    onUse = { message = null; editor.convert(context, apply) },
                    onSave = { message = null; saver.launch("bootanimation.zip") },
                    onRestart = restart,
                )
            }
        },
        picker = screens,
        pages = if (converting) listOf(Page(R.string.trim) { Details(job, bytes, free) }) else settings(editor) { Details(job, bytes, free) },
        notices = { Warnings(job, bytes, noSpace, tooLongToLoop) },
    ) {
        Player(editor, job.info, Modifier.weight(1f, fill = false))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { editor.playing = !editor.playing }, enabled = !converting) {
                Text(stringResource(if (editor.playing) R.string.pause else R.string.play))
            }
            Body(stringResource(R.string.seconds, editor.position))
            Spacer(Modifier.weight(1f))
            TextButton(onClick = ::pick, enabled = !converting) { Text(stringResource(R.string.change_video)) }
        }
        Body(stringResource(R.string.drag_hint), Modifier.padding(bottom = 6.dp))
        Timeline(editor, job.info, !converting)
    }
}

@Composable
private fun Details(job: VideoJob, bytes: Long, free: Long) {
    val info = job.info
    val plan = job.plan
    Body(stringResource(R.string.source_line, info.width, info.height, info.seconds, info.fps, info.format))
    Body(stringResource(R.string.result_line, job.screen.width, job.screen.height, plan.seconds, plan.fps, plan.frames))
    Body(stringResource(R.string.size_line, bytes / 1e6, free / 1e9))
    val delay = plan.seconds - READY_SECONDS
    if (plan.ending in listOf(VideoEnding.FINISH, VideoEnding.HOLD_LAST) && delay >= 1) Body(stringResource(R.string.warn_delay, delay))
}

@Composable
private fun Warnings(job: VideoJob, bytes: Long, noSpace: Boolean, tooLongToLoop: Boolean) {
    val plan = job.plan
    if (noSpace) Notice(stringResource(R.string.warn_space))
    if (tooLongToLoop) Notice(stringResource(R.string.warn_loop, Description.LOOP_FRAMES))
    if (plan.seconds > LONGEST_SECONDS && plan.ending in listOf(VideoEnding.FINISH, VideoEnding.HOLD_LAST)) Notice(stringResource(R.string.warn_long, LONGEST_SECONDS))
    if (bytes > STOCK_BYTES) Notice(stringResource(R.string.warn_large))
    if (plan.fps > 30) Notice(stringResource(R.string.warn_fps))
}

// Measured on the Thor: Android is ready about this long after the animation appears.
private const val READY_SECONDS = 3.0

// Measured too: Android then stops waiting and ends the animation.
private const val LONGEST_SECONDS = 32

@Composable
private fun Progress(editor: VideoEditor, frames: Int) {
    val done = editor.done ?: return
    val elapsed = (SystemClock.elapsedRealtime() - editor.startedAt) / 1000.0
    Column {
        LinearProgressIndicator(progress = { done.toFloat() / frames }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.converting, done * 100 / frames, done, frames), color = Colours.onBackground, fontSize = 15.sp)
                if (done > 0) Body(stringResource(R.string.converting_time, elapsed, elapsed / done * (frames - done)))
            }
            OutlinedButton(onClick = editor::cancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun Timeline(editor: VideoEditor, info: VideoInfo, enabled: Boolean) {
    Row(Modifier.fillMaxWidth().height(24.dp).background(Colours.surfaceVariant)) {
        editor.thumbnails.forEach {
            Image(it.asImageBitmap(), null, Modifier.weight(1f).height(24.dp), contentScale = ContentScale.Crop)
        }
    }
    val length = info.seconds.toFloat()
    Slider(
        value = editor.position.toFloat().coerceIn(0f, length),
        onValueChange = {
            editor.playing = false
            editor.position = it.toDouble()
        },
        valueRange = 0f..length,
        enabled = enabled,
    )
}

@Composable
private fun Player(editor: VideoEditor, info: VideoInfo, modifier: Modifier) {
    Box(
        modifier
            .padding(top = 8.dp)
            .aspectRatio(editor.screen.ratio)
            .border(1.dp, Colours.outline)
            .clipToBounds()
            .background(Color(editor.edit.background))
            .movable(info, editor.screen, { editor.edit }) { editor.edit = it },
    ) {
        if (info.gif) GifPlayer(editor, info) else FilePlayer(editor, info)
    }
}

@Composable
private fun GifPlayer(editor: VideoEditor, info: VideoInfo) {
    val context = LocalContext.current
    val movie = remember(info) { runCatching { VideoSource.gif(context, info.uri) }.getOrNull() } ?: return
    LaunchedEffect(editor.playing) {
        while (editor.playing) {
            delay(33)
            editor.position = (editor.position + 0.033 * editor.speed).let { if (it >= editor.end || it < editor.start) editor.start else it }
        }
    }
    val picture = VideoSource.draw(movie, editor.position, info.width, info.height)
    Canvas(Modifier.fillMaxSize()) {
        val scale = size.width / editor.screen.width
        drawIntoCanvas {
            it.nativeCanvas.save()
            it.nativeCanvas.scale(scale, scale)
            editor.edit.draw(it.nativeCanvas, picture, editor.screen.width, editor.screen.height)
            it.nativeCanvas.restore()
        }
    }
}

@Composable
private fun FilePlayer(editor: VideoEditor, info: VideoInfo) {
    val context = LocalContext.current
    var player by remember(info) { mutableStateOf<MediaPlayer?>(null) }
    var surface by remember { mutableStateOf<Surface?>(null) }

    DisposableEffect(info) {
        val created = MediaPlayer()
        created.setVolume(0f, 0f)
        created.setOnPreparedListener { player = created }
        created.setOnErrorListener { _, _, _ -> true }
        runCatching {
            created.setDataSource(context, info.uri)
            created.prepareAsync()
        }
        onDispose {
            player = null
            created.release()
            editor.playing = false
        }
    }
    LaunchedEffect(player, surface) { player?.setSurface(surface) }
    LaunchedEffect(player, surface, editor.playing, editor.speed) {
        val active = player ?: return@LaunchedEffect
        if (!editor.playing) {
            if (active.isPlaying) active.pause()
            return@LaunchedEffect
        }
        if (editor.position !in editor.start..editor.end - 0.1) editor.position = editor.start
        active.seekTo((editor.position * 1000).toLong(), MediaPlayer.SEEK_CLOSEST)
        active.playbackParams = active.playbackParams.setSpeed(editor.speed.toFloat())
        active.start()
        while (editor.playing) {
            delay(50)
            val now = active.currentPosition / 1000.0
            if (now >= editor.end || !active.isPlaying) {
                active.seekTo((editor.start * 1000).toLong(), MediaPlayer.SEEK_CLOSEST)
                active.start()
            }
            editor.position = now.coerceIn(0.0, info.seconds)
        }
    }
    // While paused, show the frame under the slider.
    LaunchedEffect(player, surface, editor.playing, if (editor.playing) 0.0 else editor.position) {
        if (!editor.playing) player?.seekTo((editor.position * 1000).toLong(), MediaPlayer.SEEK_CLOSEST)
    }

    val edit = editor.edit
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = {
            TextureView(it).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        surface = Surface(texture)
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        surface = null
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
        update = { view ->
            // The view stretches the video over itself, so undo that before placing it.
            view.post {
                if (view.width > 0) {
                    val matrix = Matrix()
                    matrix.setScale(info.width.toFloat() / view.width, info.height.toFloat() / view.height)
                    matrix.postConcat(edit.matrix(info.width, info.height, editor.screen.width, editor.screen.height))
                    matrix.postScale(view.width.toFloat() / editor.screen.width, view.height.toFloat() / editor.screen.height)
                    view.setTransform(matrix)
                    view.invalidate()
                }
            }
        },
    )
}

private fun settings(editor: VideoEditor, details: @Composable () -> Unit) = listOf(
    Page(R.string.trim) {
        Trim(editor)
        details()
    },
    Page(R.string.size) { SizeSettings(editor.edit) { editor.edit = it } },
    Page(R.string.look) {
        BackgroundSettings(editor.edit) { editor.edit = it }
        if (editor.ending != VideoEnding.LOOP) {
            Toggle(R.string.fade_in, editor.fadeIn) { editor.fadeIn = it }
            if (editor.ending != VideoEnding.HOLD_LAST) Toggle(R.string.fade_out, editor.fadeOut) { editor.fadeOut = it }
        }
    },
    Page(R.string.ending) { Endings(editor) },
    Page(R.string.playback) { Speed(editor) },
)

@Composable
private fun Trim(editor: VideoEditor) {
    val info = editor.info ?: return
    RangeSlider(
        value = editor.start.toFloat()..editor.end.toFloat(),
        onValueChange = {
            if (it.endInclusive - it.start >= SHORTEST) {
                editor.playing = false
                editor.position = if (it.start.toDouble() != editor.start) it.start.toDouble() else it.endInclusive.toDouble()
                editor.start = it.start.toDouble()
                editor.end = it.endInclusive.toDouble()
            }
        },
        valueRange = 0f..info.seconds.toFloat(),
    )
    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Number(R.string.trim_start, editor.start, 0.0..editor.end - SHORTEST) { editor.start = it; editor.position = it }
        Number(R.string.trim_end, editor.end, editor.start + SHORTEST..info.seconds) { editor.end = it; editor.position = it }
    }
}

@Composable
private fun Endings(editor: VideoEditor) {
    val bottom = editor.screen == ThorScreen.BOTTOM
    Body(stringResource(if (bottom) R.string.bottom_note else R.string.when_ready), Modifier.padding(vertical = 2.dp))
    listOf(
        Triple(VideoEnding.FINISH, R.string.video_finish, R.string.video_finish_note),
        Triple(VideoEnding.HOLD_LAST, R.string.video_hold, R.string.video_hold_note),
        Triple(VideoEnding.INTERRUPT, R.string.ending_interrupt, R.string.video_interrupt_note),
        Triple(VideoEnding.LOOP, R.string.video_loop, R.string.video_loop_note),
    ).filter { !bottom || it.first in BOTTOM_ENDINGS }.forEach { (ending, title, note) -> Choice(editor.ending == ending, { editor.ending = ending }, title, note) }
}

@Composable
private fun Speed(editor: VideoEditor) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0.5, 1.0, 1.5, 2.0).forEach { speed ->
            Pill("${speed.toString().removeSuffix(".0")}x", editor.speed == speed) { editor.speed = speed }
        }
    }
    Label(R.string.frame_rate)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Pill(stringResource(R.string.fps_original), editor.fps == null && !editor.customFps) { editor.customFps = false; editor.fps = null }
        listOf(15, 24, 30, 60).forEach { rate ->
            Pill(rate.toString(), editor.fps == rate && !editor.customFps) { editor.customFps = false; editor.fps = rate }
        }
        Pill(stringResource(R.string.custom), editor.customFps) { editor.customFps = true; editor.fps = editor.fps ?: 30 }
        if (editor.customFps) Number(R.string.custom, (editor.fps ?: 30).toDouble(), 1.0..VideoPlan.MAX_FPS.toDouble(), whole = true) { editor.fps = it.roundToInt() }
    }
}

private const val SHORTEST = 0.2

// Android takes the screen back when both have finished, so it always needs something to show until then.
private val BOTTOM_ENDINGS = listOf(VideoEnding.LOOP, VideoEnding.HOLD_LAST)
