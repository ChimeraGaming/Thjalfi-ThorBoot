package com.chimeragaming.thorboot

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min

enum class Sizing { FIT, FILL, STRETCH, ORIGINAL }

/** Offsets are in output pixels, so the editor and the finished frame match. */
data class ImageEdit(
    val sizing: Sizing = Sizing.FIT,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val quarterTurns: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val background: Int = android.graphics.Color.BLACK,
) {
    fun matrix(imageWidth: Int, imageHeight: Int, width: Int, height: Int): Matrix {
        val sideways = quarterTurns % 2 != 0
        val w = (if (sideways) imageHeight else imageWidth).toFloat()
        val h = (if (sideways) imageWidth else imageHeight).toFloat()
        val fit = min(width / w, height / h)
        val fill = max(width / w, height / h)
        val (sx, sy) = when (sizing) {
            Sizing.FIT -> fit to fit
            Sizing.FILL -> fill to fill
            Sizing.STRETCH -> width / w to height / h
            Sizing.ORIGINAL -> 1f to 1f
        }
        return Matrix().apply {
            postTranslate(-imageWidth / 2f, -imageHeight / 2f)
            postRotate(quarterTurns * 90f)
            postScale(sx * zoom * (if (flipHorizontal) -1 else 1), sy * zoom * (if (flipVertical) -1 else 1))
            postTranslate(width / 2f + offsetX, height / 2f + offsetY)
        }
    }

    fun draw(canvas: Canvas, image: Bitmap, width: Int, height: Int) {
        canvas.drawColor(background)
        canvas.drawBitmap(image, matrix(image.width, image.height, width, height), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }
}

object ImageBoot {
    private const val MAX_SIDE = 4096

    fun load(resolver: ContentResolver, uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val largest = max(info.size.width, info.size.height)
            if (largest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / largest
                decoder.setTargetSize(max(1, (info.size.width * scale).toInt()), max(1, (info.size.height * scale).toInt()))
            }
        }

    fun write(image: Bitmap, edit: ImageEdit, plan: ImagePlan, file: File) {
        val width = plan.description.width
        val height = plan.description.height
        val full = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        edit.draw(Canvas(full), image, width, height)
        val still = encode(full)
        val faded = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(faded)
        fun fade(level: Float): ByteArray {
            canvas.drawBitmap(full, 0f, 0f, null)
            canvas.drawColor(android.graphics.Color.argb(((1 - level) * 255).toInt(), 0, 0, 0))
            return encode(faded)
        }
        BootAnimationArchive(file.outputStream().buffered()).use { zip ->
            zip.add("desc.txt", plan.description.encode().toByteArray())
            plan.description.parts.forEachIndexed { index, part ->
                val closing = plan.fadeOutFrames > 0 && index == plan.description.parts.lastIndex
                val frames = when {
                    closing -> (1..plan.fadeOutFrames).asSequence().map { fade(1f - it.toFloat() / plan.fadeOutFrames) }
                    index == 0 -> (0 until plan.fadeInFrames).asSequence().map { fade(it.toFloat() / plan.fadeInFrames) } + still
                    else -> sequenceOf(still)
                }
                frames.forEachIndexed { n, data -> zip.add("${part.folder}/%03d.jpg".format(n), data) }
            }
        }
        full.recycle()
        faded.recycle()
    }

    // JPEG frames decode fast enough for smooth fades. The Thor's player was checked with them.
    private fun encode(bitmap: Bitmap) =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 93, it) }.toByteArray()
}
