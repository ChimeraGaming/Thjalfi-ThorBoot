package com.chimeragaming.thorboot

import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import kotlin.math.ceil
import kotlin.system.exitProcess

/**
 * Makes the top animation last at least as long as the bottom one. Android takes over both screens
 * when the top animation ends, which would cut a longer bottom video short.
 *
 * Runs as root with app_process, because only root can read the animations in use.
 */
object Lengths {
    const val HOLD = "hold"

    // The two players do not start at exactly the same moment.
    private const val MARGIN = 0.5

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            val bottom = args.getOrNull(1)?.let { path -> AnimationReader(File(path)).use { it.fixedSeconds } } ?: 0.0
            match(File(args[0]), bottom)
        } catch (e: Exception) {
            println(e.message ?: e.toString())
            exitProcess(1)
        }
        exitProcess(0)
    }

    /** Adds, changes or removes a last part that keeps the final frame up. */
    fun match(file: File, seconds: Double) {
        val changed = File("${file.path}.new")
        AnimationReader(file).use { reader ->
            val old = reader.description
            val own = old.parts.filter { it.folder != HOLD }
            val missing = seconds - old.copy(parts = own).fixedFrames(reader.frames.map { it.size }).toDouble() / old.fps
            val parts = if (missing > 0) own + Part('c', 1, ceil((missing + MARGIN) * old.fps).toInt() - 1, HOLD) else own
            if (parts == old.parts) return
            ZipFile(file).use { zip ->
                BootAnimationArchive(changed.outputStream().buffered(1 shl 20)).use { out ->
                    out.add("desc.txt", old.copy(parts = parts).encode().toByteArray())
                    for (entry in zip.entries()) {
                        if (entry.isDirectory || entry.name == "desc.txt" || entry.name.startsWith("$HOLD/")) continue
                        out.add(entry.name, zip.getInputStream(entry).use { it.readBytes() })
                    }
                    if (missing > 0) {
                        val last = reader.frames[own.lastIndex].last()
                        out.add("$HOLD/00000.${last.name.substringAfterLast('.')}", zip.getInputStream(last).use { it.readBytes() })
                    }
                }
            }
        }
        changed.setReadable(true, false)
        // The original must be closed by now.
        if (!changed.renameTo(file)) throw IOException("the top animation could not be replaced")
    }
}
