package com.chimeragaming.thorboot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max

/** Something wrong with the chosen file, worded for the person using the app. */
class VideoProblem(val text: Int, val detail: String = "") : IOException()

data class VideoInfo(
    val uri: Uri,
    val width: Int,
    val height: Int,
    val seconds: Double,
    val fps: Double,
    val format: String,
    val gif: Boolean,
)

object VideoSource {
    fun inspect(context: Context, uri: Uri): VideoInfo = gifInfo(context, uri) ?: videoInfo(context, uri)

    private fun gifInfo(context: Context, uri: Uri): VideoInfo? {
        val header = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(4) } ?: throw VideoProblem(R.string.video_unreadable)
        if (!header.decodeToString().startsWith("GIF8")) return null
        val movie = gif(context, uri)
        return VideoInfo(uri, movie.width(), movie.height(), movie.duration() / 1000.0, 30.0, "GIF", gif = true)
    }

    // The newer image classes play a GIF but cannot show a chosen moment, which trimming needs.
    @Suppress("DEPRECATION")
    fun gif(context: Context, uri: Uri): Movie {
        val movie = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { Movie.decodeByteArray(it, 0, it.size) }
        if (movie == null || movie.width() <= 0 || movie.duration() <= 0) throw VideoProblem(R.string.gif_still)
        return movie
    }

    private fun videoInfo(context: Context, uri: Uri): VideoInfo {
        val extractor = MediaExtractor()
        try {
            open(extractor, context, uri)
            val format = videoTrack(extractor) ?: throw VideoProblem(R.string.video_no_picture)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            val name = mime.substringAfterLast('/').substringAfterLast('.').uppercase()
            if (decoderFor(format) == null) throw VideoProblem(R.string.video_codec, name)
            val sideways = format.getInteger(MediaFormat.KEY_ROTATION, 0) % 180 != 0
            val width = format.getInteger(MediaFormat.KEY_WIDTH)
            val height = format.getInteger(MediaFormat.KEY_HEIGHT)
            return retriever(context, uri) { retriever ->
                var seconds = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) / 1000.0
                var count = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toDoubleOrNull()
                // Android reports only the first frame's length for an MP4 recorded in pieces, so read on to the end.
                if (seconds < 1) measure(extractor)?.takeIf { it.first > seconds }?.let { (length, frames) ->
                    seconds = length
                    count = frames.toDouble()
                }
                if (seconds <= 0) throw VideoProblem(R.string.video_unreadable)
                val fps = count?.div(seconds)?.takeIf { it in 1.0..240.0 }
                    ?: format.getInteger(MediaFormat.KEY_FRAME_RATE, 30).toDouble()
                VideoInfo(uri, if (sideways) height else width, if (sideways) width else height, seconds, fps, name, gif = false)
            }
        } finally {
            extractor.release()
        }
    }

    /** Seconds and frames, counted from the frames themselves. */
    private fun measure(extractor: MediaExtractor): Pair<Double, Int>? {
        var last = 0L
        var frames = 0
        while (extractor.sampleTime >= 0) {
            last = maxOf(last, extractor.sampleTime)
            frames++
            extractor.advance()
        }
        return if (frames < 2) null else last / 1e6 * frames / (frames - 1) to frames
    }

    fun open(extractor: MediaExtractor, context: Context, uri: Uri) = try {
        extractor.setDataSource(context, uri, null)
    } catch (e: IOException) {
        throw VideoProblem(R.string.video_unreadable)
    }

    fun videoTrack(extractor: MediaExtractor): MediaFormat? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            if (format.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                extractor.selectTrack(i)
                return format
            }
        }
        return null
    }

    fun decoderFor(format: MediaFormat): String? = MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format)

    private fun <T> retriever(context: Context, uri: Uri, use: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return use(retriever)
        } catch (e: IllegalArgumentException) {
            throw VideoProblem(R.string.video_unreadable)
        } finally {
            retriever.release()
        }
    }

    /** Bytes one finished frame takes, judged from the middle of the video. */
    fun frameSize(context: Context, info: VideoInfo, screen: ThorScreen): Long {
        val middle = info.seconds / 2
        val picture = if (info.gif) {
            draw(gif(context, info.uri), middle, info.width, info.height)
        } else {
            retriever(context, info.uri) { it.getFrameAtTime((middle * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST) }
        } ?: throw VideoProblem(R.string.video_unreadable)
        val frame = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
        ImageEdit().draw(Canvas(frame), picture, frame.width, frame.height)
        val out = ByteArrayOutputStream()
        frame.compress(Bitmap.CompressFormat.JPEG, VideoConverter.QUALITY, out)
        return out.size().toLong()
    }

    /** Small pictures spread over the whole video, for the timeline. */
    fun thumbnails(context: Context, info: VideoInfo, count: Int, height: Int): List<Bitmap> {
        val width = max(1, info.width * height / info.height)
        fun at(i: Int) = info.seconds * (i + 0.5) / count
        if (info.gif) {
            val movie = gif(context, info.uri)
            return List(count) { i -> draw(movie, at(i), width, height) }
        }
        return retriever(context, info.uri) { r ->
            (0 until count).mapNotNull {
                r.getScaledFrameAtTime((at(it) * 1_000_000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST, width, height)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun draw(movie: Movie, seconds: Double, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        movie.setTime((seconds * 1000).toInt().coerceIn(0, movie.duration() - 1))
        Canvas(bitmap).apply { scale(width.toFloat() / movie.width(), height.toFloat() / movie.height()) }.let { movie.draw(it, 0f, 0f) }
        return bitmap
    }
}
