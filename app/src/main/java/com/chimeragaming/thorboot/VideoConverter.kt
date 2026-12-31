package com.chimeragaming.thorboot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.Future

data class VideoJob(
    val screen: ThorScreen,
    val info: VideoInfo,
    val edit: ImageEdit,
    val plan: VideoPlan,
    val start: Double,
    val end: Double,
    val speed: Double,
    val fadeIn: Boolean,
    val fadeOut: Boolean,
) {
    fun sourceTime(frame: Int) = minOf(start + frame * speed / plan.fps, end)
}

/** Turns a video into a boot animation, a few frames at a time so length does not affect memory use. */
class VideoConverter(private val context: Context, private val job: VideoJob, private val progress: (Int) -> Unit) {
    private val width = job.screen.width
    private val height = job.screen.height
    private val workers = Executors.newFixedThreadPool(WORKERS)
    private val bitmaps = ArrayBlockingQueue<Bitmap>(QUEUE)
    private val waiting = ArrayDeque<Pair<Int, Future<ByteArray>>>()
    private var last: ByteArray? = null

    // Waiting on a decoder does not notice cancellation, so the loops ask between frames.
    @Volatile
    var cancelled = false

    fun convert(file: File) {
        repeat(QUEUE) { bitmaps.add(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)) }
        try {
            BootAnimationArchive(file.outputStream().buffered(1 shl 20)).use { zip ->
                zip.add("desc.txt", job.plan.description(width, height).encode().toByteArray())
                if (job.info.gif) gif(zip) else video(zip)
                while (waiting.isNotEmpty()) save(zip)
                if (job.plan.ending == VideoEnding.HOLD_LAST) zip.add("part1/00000.jpg", last!!)
            }
        } finally {
            workers.shutdownNow()
        }
    }

    private fun emit(zip: BootAnimationArchive, frame: Int, draw: (Bitmap, Float) -> Unit) {
        if (cancelled) throw InterruptedException()
        while (waiting.size >= QUEUE) save(zip)
        val bitmap = bitmaps.take()
        draw(bitmap, job.plan.brightness(frame, job.fadeIn, job.fadeOut))
        waiting += frame to workers.submit<ByteArray> {
            val out = ByteArrayOutputStream(1 shl 19)
            bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
            bitmaps.add(bitmap)
            out.toByteArray()
        }
    }

    private fun save(zip: BootAnimationArchive) {
        val (frame, data) = waiting.removeFirst()
        val bytes = data.get()
        zip.add("${job.plan.folder(frame)}/%05d.jpg".format(frame), bytes)
        last = bytes
        progress(frame + 1)
    }

    private fun gif(zip: BootAnimationArchive) {
        val movie = VideoSource.gif(context, job.info.uri)
        for (frame in 0 until job.plan.frames) {
            val picture = VideoSource.draw(movie, job.sourceTime(frame), job.info.width, job.info.height)
            emit(zip, frame) { bitmap, brightness ->
                val canvas = Canvas(bitmap)
                job.edit.draw(canvas, picture, width, height)
                canvas.drawColor(Color.argb(((1 - brightness) * 255).toInt(), 0, 0, 0))
            }
            picture.recycle()
        }
    }

    private fun video(zip: BootAnimationArchive) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        val renderer = FrameRenderer(width, height)
        try {
            VideoSource.open(extractor, context, job.info.uri)
            val format = VideoSource.videoTrack(extractor) ?: throw VideoProblem(R.string.video_no_picture)
            val name = VideoSource.decoderFor(format) ?: throw VideoProblem(R.string.video_codec, job.info.format)
            if (format.getInteger(MediaFormat.KEY_COLOR_TRANSFER, 0) in listOf(MediaFormat.COLOR_TRANSFER_ST2084, MediaFormat.COLOR_TRANSFER_HLG)) {
                format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            }
            decoder = MediaCodec.createByCodecName(name)
            decoder.configure(format, renderer.surface, null, 0)
            decoder.start()
            extractor.seekTo((job.start * 1_000_000).toLong(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            decode(extractor, decoder, renderer, zip)
        } catch (e: MediaCodec.CodecException) {
            throw IOException(e.diagnosticInfo, e)
        } finally {
            decoder?.release()
            extractor.release()
            renderer.close()
        }
    }

    private fun decode(extractor: MediaExtractor, decoder: MediaCodec, renderer: FrameRenderer, zip: BootAnimationArchive) {
        val placement = job.edit.matrix(job.info.width, job.info.height, width, height)
        val output = MediaCodec.BufferInfo()
        var sent = false
        var frame = 0
        var shown = false
        var idle = 0
        fun put() {
            emit(zip, frame) { bitmap, brightness ->
                renderer.draw(placement, job.info.width, job.info.height, job.edit.background, brightness, bitmap)
            }
            frame++
        }
        while (frame < job.plan.frames) {
            if (cancelled) throw InterruptedException()
            if (!sent) {
                val index = decoder.dequeueInputBuffer(0)
                if (index >= 0) {
                    val size = extractor.readSampleData(decoder.getInputBuffer(index)!!, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        sent = true
                    } else {
                        decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val index = decoder.dequeueOutputBuffer(output, 10_000)
            if (index < 0) {
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER && ++idle > 500) throw IOException("the video decoder stopped responding")
                continue
            }
            idle = 0
            val done = output.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            val time = output.presentationTimeUs / 1_000_000.0
            val wanted = output.size > 0 && time >= job.sourceTime(frame) - 0.001
            decoder.releaseOutputBuffer(index, wanted)
            if (wanted) {
                renderer.next()
                shown = true
                while (frame < job.plan.frames && time >= job.sourceTime(frame) - 0.001) put()
            }
            if (done) break
        }
        // The last picture can end before the chosen end time, so it fills what is left.
        if (!shown) throw VideoProblem(R.string.video_unreadable)
        while (frame < job.plan.frames) put()
    }

    companion object {
        const val QUALITY = 90
        private const val WORKERS = 4
        private const val QUEUE = 6
    }
}
