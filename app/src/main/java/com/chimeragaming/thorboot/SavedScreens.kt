package com.chimeragaming.thorboot

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** A pair of animations. Either one can be missing, which leaves that screen as stock. */
data class SavedScreen(val folder: File, val name: String) {
    fun file(screen: ThorScreen) = File(folder, "${screen.name.lowercase()}.zip")
    fun has(screen: ThorScreen) = file(screen).exists()
}

class SavedScreens(private val context: Context) {
    private val root = File(context.filesDir, "saved")

    fun list(): List<SavedScreen> = root.listFiles().orEmpty()
        .filter { File(it, NAME).exists() }
        .sortedByDescending { it.name }
        .map { SavedScreen(it, File(it, NAME).readText()) }

    /** The name is written last, so an unfinished save is never listed. */
    fun add(name: String, fill: (SavedScreen) -> Unit): SavedScreen {
        // Whatever has no name was cut short earlier.
        root.listFiles().orEmpty().filter { !File(it, NAME).exists() }.forEach { it.deleteRecursively() }
        val saved = SavedScreen(File(root, System.currentTimeMillis().toString()), cleanName(name))
        saved.folder.mkdirs()
        try {
            fill(saved)
            if (ThorScreen.entries.none(saved::has)) throw IOException("there is no animation in it")
            rename(saved, saved.name)
        } catch (e: Exception) {
            saved.folder.deleteRecursively()
            throw e
        }
        return saved
    }

    fun rename(saved: SavedScreen, name: String) = File(saved.folder, NAME).writeText(cleanName(name))

    fun delete(saved: SavedScreen) = saved.folder.deleteRecursively()

    fun export(saved: SavedScreen, output: OutputStream) {
        ZipOutputStream(output.buffered()).use { zip ->
            // The frames are already compressed.
            zip.setLevel(Deflater.NO_COMPRESSION)
            zip.putNextEntry(ZipEntry(INFO))
            zip.write("version=$VERSION\nname=${saved.name}\n".toByteArray())
            zip.closeEntry()
            for (screen in ThorScreen.entries.filter(saved::has)) {
                val file = saved.file(screen)
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Makes a copy other apps can read, for sharing. */
    fun shareable(saved: SavedScreen): File {
        val folder = File(context.cacheDir, "shared")
        folder.deleteRecursively()
        folder.mkdirs()
        return File(folder, fileName(saved)).also { file -> export(saved, file.outputStream()) }
    }

    /**
     * Takes a ThorBoot file or a plain boot animation. These come from other people, so only
     * files with known names are unpacked, and each must pass the checks before it is kept.
     */
    fun import(uri: Uri, fallbackName: String) =
        import(context.contentResolver.openInputStream(uri) ?: throw IOException("the file cannot be opened"), fallbackName)

    /** Adds each screen that comes with the app once, so deleting it lasts. */
    fun addStock() {
        val done = File(context.filesDir, "stock-added")
        val added = if (done.exists()) done.readLines() else emptyList()
        for (name in context.assets.list(STOCK).orEmpty().filter { it !in added }) {
            import(context.assets.open("$STOCK/$name"), name.substringBeforeLast('.'))
            done.appendText("$name\n")
        }
    }

    private fun import(input: InputStream, fallbackName: String): SavedScreen {
        val file = File(context.cacheDir, "import.zip")
        try {
            input.use { copy(it, file) }
            val zip = try {
                ZipFile(file)
            } catch (e: ZipException) {
                throw IOException("this is not a ThorBoot file or a boot animation")
            }
            return zip.use {
                if (it.getEntry("desc.txt") != null) importPlain(file, fallbackName) else importPair(it, fallbackName)
            }
        } finally {
            file.delete()
        }
    }

    private fun importPlain(file: File, name: String): SavedScreen {
        val size = AnimationReader(file).use { it.description }
        val screen = ThorScreen.entries.firstOrNull { it.width == size.width && it.height == size.height }
            ?: throw IOException("it is ${size.width} x ${size.height}, which fits neither screen")
        return add(name) {
            file.copyTo(it.file(screen))
            check(it.file(screen), screen)
        }
    }

    private fun importPair(zip: ZipFile, fallbackName: String): SavedScreen {
        val entry = zip.getEntry(INFO) ?: throw IOException("this is not a ThorBoot file or a boot animation")
        val info = PairInfo.parse(zip.getInputStream(entry).use { it.readNBytes(1000) }.decodeToString())
        if (info.version != VERSION) throw IOException("it was made with a different version of ThorBoot")
        return add(info.name.ifBlank { fallbackName }) { saved ->
            for (screen in ThorScreen.entries) {
                val file = saved.file(screen)
                val animation = zip.getEntry(file.name) ?: continue
                zip.getInputStream(animation).use { copy(it, file) }
                check(file, screen)
            }
        }
    }

    private fun check(file: File, screen: ThorScreen) {
        val problem = AnimationReader(file).use { reader ->
            reader.problem() ?: reader.description.problemOn(screen, reader.frames.map { it.size })
        }
        if (problem != null) throw IOException(problem)
    }

    private fun copy(input: InputStream, file: File) {
        file.outputStream().use { output ->
            val buffer = ByteArray(1 shl 16)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return
                total += count
                if (total > MAX_BYTES) throw IOException("it is larger than 2 GB")
                output.write(buffer, 0, count)
            }
        }
    }

    companion object {
        const val VERSION = 1
        private const val STOCK = "stock"
        private const val NAME = "name.txt"
        private const val INFO = "thorboot.txt"
        private const val MAX_BYTES = 2_000_000_000L

        fun cleanName(name: String) = name.filter { !it.isISOControl() }.trim().take(40).ifEmpty { "Untitled" }

        fun fileName(saved: SavedScreen) =
            saved.name.map { if (it.isLetterOrDigit() || it in " -_") it else '_' }.joinToString("").trim().ifEmpty { "screens" } + ".thorboot"

        /** A picture from the middle of the longest part, which skips fades. */
        fun thumbnail(file: File, height: Int): Bitmap? = runCatching {
            AnimationReader(file).use { reader ->
                val frames = reader.frames.withIndex().maxBy { (i, f) -> f.size + reader.description.parts[i].pause }.value
                reader.decode(frames[frames.size / 2])?.let { Bitmap.createScaledBitmap(it, it.width * height / it.height, height, true) }
            }
        }.getOrNull()
    }
}

data class PairInfo(val version: Int, val name: String) {
    companion object {
        fun parse(text: String): PairInfo {
            val values = text.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            return PairInfo(values["version"]?.toIntOrNull() ?: 0, values["name"].orEmpty())
        }
    }
}
