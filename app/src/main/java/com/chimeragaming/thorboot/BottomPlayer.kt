package com.chimeragaming.thorboot

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.Surface
import android.view.SurfaceControl
import java.io.File
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Plays an archive on the bottom screen while the Thor starts. Runs as its own root process.
 *
 * Android's player sends one picture to both screens. This puts the bottom screen on a layer
 * stack of its own and draws there. Android points the screen back at the top one partway
 * through the start, so that has to be repeated until the top animation has finished.
 */
object BottomPlayer {
    private const val TAG = "ThorBootBottom"
    private const val GRAPHICS = 1003
    private const val STACK = 4
    private const val ABOVE_BOOT_ANIMATION = 0x40000001
    private const val TIMEOUT = 60_000L
    private const val LANDSCAPE = 1
    private const val SETTLE = 10_000L

    private val properties = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
    private val setStack = SurfaceControl.Transaction::class.java
        .getMethod("setDisplayLayerStack", IBinder::class.java, Int::class.javaPrimitiveType)
    private val setProjection = SurfaceControl.Transaction::class.java
        .getMethod("setDisplayProjection", IBinder::class.java, Int::class.javaPrimitiveType, Rect::class.java, Rect::class.java)
    private val transaction = SurfaceControl.Transaction()
    private val area = Rect(0, 0, ThorScreen.BOTTOM.width, ThorScreen.BOTTOM.height)
    private val started = SystemClock.uptimeMillis()

    @JvmStatic
    fun main(args: Array<String>) {
        stopAfter(TIMEOUT + 30_000)
        try {
            AnimationReader(File(args[0])).use(::play)
        } catch (e: Throwable) {
            Log.e(TAG, "stopped", e)
        }
        // Binder threads would otherwise keep the process, and its picture, alive.
        exitProcess(0)
    }

    private fun play(reader: AnimationReader) {
        // Before the permission service is up, SurfaceFlinger only accepts its own users.
        Os.setegid(GRAPHICS)
        Os.seteuid(GRAPHICS)
        val id = waitForBottomScreen() ?: return
        val display = SurfaceControl::class.java.getMethod("getPhysicalDisplayToken", Long::class.javaPrimitiveType).invoke(null, id) as IBinder
        val layer = SurfaceControl.Builder().setName(TAG).setBufferSize(area.width(), area.height()).setOpaque(true).build()
        SurfaceControl.Transaction::class.java
            .getMethod("setLayerStack", SurfaceControl::class.java, Int::class.javaPrimitiveType)
            .invoke(transaction, layer, STACK)
        transaction.setLayer(layer, ABOVE_BOOT_ANIMATION).setVisibility(layer, true)
        claim(display)
        val surface = Surface(layer)
        val frameTime = 1000.0 / reader.description.fps
        var due = SystemClock.uptimeMillis().toDouble()
        var shown = 0

        reader.description.parts.forEachIndexed { index, part ->
            var round = 0
            while (part.count == 0 || round < part.count) {
                for (entry in reader.frames[index]) {
                    val picture = reader.decode(entry) ?: continue
                    if (!hold(display, due)) return handOver(display, id, layer, shown)
                    draw(surface, picture)
                    picture.recycle()
                    if (shown++ == 0) Log.i(TAG, "first frame at ${SystemClock.uptimeMillis()}, started at $started")
                    // Falling behind should slow the animation down, not make it skip ahead later.
                    due = maxOf(due + frameTime, SystemClock.uptimeMillis().toDouble())
                }
                due += part.pause * frameTime
                round++
                // A single repeating picture is already on screen.
                if (part.count == 0 && reader.frames[index].size == 1) due = Double.MAX_VALUE
                if (due == Double.MAX_VALUE) break
            }
        }
        hold(display, Double.MAX_VALUE)
        handOver(display, id, layer, shown)
    }

    // The picture covers the screen until this process ends, so it must always end.
    private fun stopAfter(millis: Long) = thread(isDaemon = true) {
        Thread.sleep(millis)
        Runtime.getRuntime().halt(1)
    }

    private fun waitForBottomScreen(): Long? {
        val ids = SurfaceControl::class.java.getMethod("getPhysicalDisplayIds")
        while (SystemClock.uptimeMillis() - started < TIMEOUT) {
            val found = ids.invoke(null) as LongArray?
            if (found != null && found.size > 1) return found[1]
            Thread.sleep(20)
        }
        return null
    }

    private fun draw(surface: Surface, picture: Bitmap) {
        val canvas = surface.lockCanvas(null)
        canvas.drawBitmap(picture, null, area, null)
        surface.unlockCanvasAndPost(canvas)
    }

    private fun claim(display: IBinder) {
        setStack.invoke(transaction, display, STACK)
        setProjection.invoke(transaction, display, LANDSCAPE, area, area)
        transaction.apply()
    }

    /** Keeps the screen ours until [until]. Returns false once the top animation has finished. */
    private fun hold(display: IBinder, until: Double): Boolean {
        while (true) {
            if (finished()) return false
            claim(display)
            val left = until - SystemClock.uptimeMillis()
            if (left <= 0) return true
            Thread.sleep(minOf(left, 16.0).toLong())
        }
    }

    private fun finished() = SystemClock.uptimeMillis() - started > TIMEOUT ||
        (property("service.bootanim.exit") == "1" && property("init.svc.bootanim") == "stopped")

    private fun property(name: String) = properties.invoke(null, name) as String

    /**
     * Android only updates a screen when its own idea of it changes, so leave it as Android expects.
     * Asking takes a lock the start depends on for up to two seconds, so wait until it is over.
     */
    private fun handOver(display: IBinder, id: Long, layer: SurfaceControl, frames: Int) {
        transaction.setVisibility(layer, false).apply()
        Log.i(TAG, "finished at ${SystemClock.uptimeMillis()} after $frames frames")
        while (property("sys.boot_completed") != "1") Thread.sleep(500)
        Thread.sleep(SETTLE)
        Os.seteuid(0)
        val dump = dumpDisplays()
        Os.seteuid(GRAPHICS)
        val expected = ScreenState.parse(dump, id)
        Log.i(TAG, "Android expects $expected (${dump.length})")
        if (expected == null) return
        setStack.invoke(transaction, display, expected.stack)
        setProjection.invoke(transaction, display, expected.orientation, expected.source.toRect(), expected.target.toRect())
        transaction.apply()
    }

    private fun List<Int>.toRect() = Rect(this[0], this[1], this[2], this[3])

    private fun dumpDisplays(): String {
        val service = Class.forName("android.os.ServiceManager").getMethod("checkService", String::class.java)
            .invoke(null, "display") as IBinder? ?: return ""
        val (read, write) = ParcelFileDescriptor.createPipe()
        service.dumpAsync(write.fileDescriptor, emptyArray())
        write.close()
        return ParcelFileDescriptor.AutoCloseInputStream(read).bufferedReader().use { it.readText() }
    }
}

/** What Android's display service last told a screen to show. */
data class ScreenState(val stack: Int, val orientation: Int, val source: List<Int>, val target: List<Int>) {
    companion object {
        fun parse(dump: String, id: Long): ScreenState? {
            val block = dump.substringAfter("mUniqueId=local:$id", "").substringBefore("mUniqueId=")
            fun number(name: String) = Regex("$name=(\\d+)").find(block)?.groupValues?.get(1)?.toInt()
            // The Thor shifts the picture by a pixel now and then, so these can be negative.
            fun rect(name: String) = Regex("$name=Rect\\((-?\\d+), (-?\\d+) - (-?\\d+), (-?\\d+)\\)").find(block)
                ?.groupValues?.drop(1)?.map { it.toInt() }
            return ScreenState(
                number("mCurrentLayerStack") ?: return null,
                number("mCurrentOrientation") ?: return null,
                rect("mCurrentLayerStackRect") ?: return null,
                rect("mCurrentDisplayRect") ?: return null,
            )
        }
    }
}
