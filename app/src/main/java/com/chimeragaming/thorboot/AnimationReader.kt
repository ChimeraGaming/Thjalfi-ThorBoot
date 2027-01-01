package com.chimeragaming.thorboot

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** Reads a finished archive the way the boot animation service does. */
class AnimationReader(file: File) : AutoCloseable {
    private val zip = ZipFile(file)
    val size = file.length()
    val description: Description = zip.getEntry("desc.txt")
        ?.let { entry -> Description.parse(zip.getInputStream(entry).use { it.readBytes() }.decodeToString()) }
        ?: throw IOException("desc.txt is missing or damaged")
    val frames: List<List<ZipEntry>> = description.parts.map { part ->
        zip.entries().asSequence().filter { !it.isDirectory && it.name.substringBeforeLast('/', "") == part.folder }.toList()
    }
    val frameCount get() = frames.sumOf { it.size }

    /** Seconds that always play, whether or not Android is ready. */
    val fixedSeconds get() = description.fixedFrames(frames.map { it.size }).toDouble() / description.fps

    /** Length in seconds, counting an endless part once. */
    val seconds: Double
        get() = description.parts.withIndex().sumOf { (i, part) ->
            maxOf(part.count, 1) * (frames[i].size + part.pause)
        } / description.fps.toDouble()

    fun decode(entry: ZipEntry): Bitmap? = zip.getInputStream(entry).use { BitmapFactory.decodeStream(it) }

    /** Returns the first problem found, or null when the archive is safe to use. */
    fun problem(): String? {
        val d = description
        if (d.width <= 0 || d.height <= 0) return "the size in desc.txt is not valid"
        if (d.fps !in 1..120) return "the frame rate must be between 1 and 120"
        if (d.parts.isEmpty()) return "there are no parts to play"
        zip.entries().asSequence().firstOrNull { it.method != ZipEntry.STORED }?.let { return "${it.name} is compressed" }
        d.parts.forEachIndexed { index, part ->
            if (part.type != 'c' && part.type != 'p') return "part ${index + 1} has an unknown type"
            if (part.count < 0 || part.pause < 0) return "part ${index + 1} has a negative number"
            if (part.count == 0 && index != 1) return "part ${index + 1} never ends, which would hold up the start"
            if (frames[index].isEmpty()) return "part ${index + 1} has no frames"
            if (frames[index].map { it.name } != frames[index].map { it.name }.sorted()) return "part ${index + 1} is out of order"
            for (entry in frames[index]) {
                // Reading to the end also checks the checksum.
                val data = try {
                    zip.getInputStream(entry).use { it.readBytes() }
                } catch (e: IOException) {
                    return "${entry.name} is damaged"
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                if (bounds.outWidth != d.width || bounds.outHeight != d.height) return "${entry.name} is the wrong size or cannot be read"
            }
        }
        return null
    }

    override fun close() = zip.close()
}
