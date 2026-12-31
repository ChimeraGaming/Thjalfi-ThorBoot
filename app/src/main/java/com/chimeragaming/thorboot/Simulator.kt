package com.chimeragaming.thorboot

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private class Result(
    val endless: Boolean,
    val expected: Double,
    val actual: Double,
    val frames: Int,
    val late: Int,
    val bytes: Long,
    val problem: String?,
)

/** Plays a finished archive full screen. Nothing here touches the startup settings. */
@Composable
fun Simulator(file: File, onClose: () -> Unit) {
    var run by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(3) }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Result?>(null) }
    var stop by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as DialogWindowProvider).window
        DisposableEffect(window) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { }
        }
        BackHandler { if (result == null && countdown == 0) stop = true else onClose() }

        LaunchedEffect(run) {
            result = null
            frame = null
            stop = false
            for (n in 3 downTo 1) {
                countdown = n
                delay(1000)
            }
            countdown = 0
            result = withContext(Dispatchers.IO) { play(file, { stop }, { frame = it }) }
        }

        Box(
            Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
                detectTapGestures { if (countdown == 0) stop = true }
            },
            contentAlignment = Alignment.Center,
        ) {
            val done = result
            when {
                done != null -> Summary(done, onClose) { run++ }
                countdown > 0 -> Text(countdown.toString(), color = Grey, fontSize = 64.sp)
                else -> frame?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
        }
    }
}

private suspend fun play(file: File, stopped: () -> Boolean, show: (Bitmap) -> Unit): Result {
    val reader = try {
        AnimationReader(file)
    } catch (e: Exception) {
        return Result(false, 0.0, 0.0, 0, 0, file.length(), e.message)
    }
    reader.use {
        val description = reader.description
        val endless = description.parts.any { it.count == 0 }
        val problem = reader.problem()
        if (problem != null) return Result(endless, reader.seconds, 0.0, reader.frameCount, 0, reader.size, problem)
        val frameTime = 1000.0 / description.fps
        val start = SystemClock.elapsedRealtime()
        var due = 0.0
        var late = 0
        description.parts.forEachIndexed { index, part ->
            val frames = reader.frames[index]
            // The player keeps repeated frames in memory, so a loop only decodes once.
            var kept: Bitmap? = null
            var round = 0
            while ((part.count == 0 || round < part.count) && !stopped()) {
                for (entry in frames) {
                    if (stopped()) break
                    val bitmap = kept ?: reader.decode(entry) ?: continue
                    if (frames.size == 1) kept = bitmap
                    val wait = start + due - SystemClock.elapsedRealtime()
                    if (wait > 0) delay(wait.toLong()) else if (wait < -frameTime) late++
                    show(bitmap)
                    due += frameTime
                }
                due += part.pause * frameTime
                round++
            }
        }
        while (!stopped()) {
            val wait = start + due - SystemClock.elapsedRealtime()
            if (wait <= 0) break
            delay(minOf(wait.toLong() + 1, 50))
        }
        val actual = (SystemClock.elapsedRealtime() - start) / 1000.0
        return Result(endless, reader.seconds, actual, reader.frameCount, late, reader.size, null)
    }
}

@Composable
private fun Summary(result: Result, onClose: () -> Unit, onAgain: () -> Unit) {
    Column(Modifier.width(420.dp)) {
        Text(stringResource(R.string.preview_result), Modifier.padding(bottom = 10.dp), color = Colours.onBackground, fontSize = 20.sp)
        Line(
            R.string.expected,
            if (result.endless) stringResource(R.string.until_ready) else stringResource(R.string.seconds, result.expected),
        )
        Line(R.string.actual, stringResource(R.string.seconds, result.actual))
        Line(R.string.frames, result.frames.toString())
        Line(R.string.late_frames, result.late.toString())
        Line(R.string.file_size, stringResource(R.string.megabytes, result.bytes / 1_000_000.0))
        Line(R.string.check, result.problem ?: stringResource(R.string.check_ok))
        Body(stringResource(R.string.preview_note), Modifier.padding(vertical = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onClose) { Text(stringResource(R.string.done)) }
            OutlinedButton(onClick = onAgain) { Text(stringResource(R.string.play_again)) }
        }
    }
}

@Composable
private fun Line(label: Int, value: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(stringResource(label), Modifier.weight(1f), color = Grey, fontSize = 15.sp)
        Text(value, Modifier.weight(1f), color = Colours.onBackground, fontSize = 15.sp)
    }
}
