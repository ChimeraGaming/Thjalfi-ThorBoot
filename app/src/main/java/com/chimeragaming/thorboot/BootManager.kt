package com.chimeragaming.thorboot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

data class Snapshot(val state: DeviceState, val bootedWith: BootConfig, val records: List<BootRecord>) {
    val restartNeeded get() = state.config != bootedWith
}

class BootManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("boot", Context.MODE_PRIVATE)
    private val recordsFile = File(context.filesDir, "boot-times.txt")

    fun read(): Snapshot? = synchronized(lock) {
        val state = DeviceState.parse(RootShell.run(BottomScripts.read + "\n" + Scripts.readState).output) ?: return null
        // The setup seen first after a start is the one that start used.
        if (prefs.getString("boot_id", null) != state.bootId) {
            prefs.edit().putString("boot_id", state.bootId).putString("booted_with", state.config.key()).commit()
        }
        val bootedWith = prefs.getString("booted_with", null)?.let(BootConfig::fromKey) ?: state.config
        var records = readRecords()
        if (state.bootMillis != null && records.none { it.bootId == state.bootId }) {
            val record = BootRecord(state.bootId, bootedWith, state.bootMillis)
            recordsFile.appendText(record.encode() + "\n")
            records = records + record
        }
        return Snapshot(state, bootedWith, records)
    }

    fun setSkipAnimation(on: Boolean): ShellResult =
        if (on) use(writeBlankAnimation(), Scripts.BLANK) else RootShell.run(Scripts.stockAnimation)

    // A new name each time keeps startup times for different animations apart.
    fun useCustom(file: File, screen: ThorScreen): ShellResult {
        val name = "custom-${System.currentTimeMillis() / 1000}.zip"
        return when (screen) {
            ThorScreen.TOP -> use(file, name)
            ThorScreen.BOTTOM -> RootShell.run(BottomScripts.use(file.path, name, context.packageCodePath))
        }.thenMatch()
    }

    fun use(saved: SavedScreen): ShellResult {
        val steps = ThorScreen.entries.map { screen ->
            {
                when {
                    saved.has(screen) -> useCustom(saved.file(screen), screen)
                    screen == ThorScreen.TOP -> setSkipAnimation(false)
                    else -> clearBottom()
                }
            }
        }
        return steps.map { it() }.firstOrNull { !it.ok } ?: ShellResult(0, "")
    }

    /** The files in use belong to root, so root copies them into files the app already owns. */
    fun saveCurrent(store: SavedScreens, name: String) = store.add(name) { saved ->
        val config = read()?.state?.config ?: throw IOException("no root access")
        val top = config.animation?.takeIf { !config.skipAnimation }?.let { "${Scripts.DIR}/$it" }
        val bottom = config.bottom?.let { "${BottomScripts.DIR}/$it" }
        for ((screen, source) in listOf(ThorScreen.TOP to top, ThorScreen.BOTTOM to bottom)) {
            if (source == null) continue
            val file = saved.file(screen).apply { createNewFile() }
            val result = RootShell.run("cat '$source' > '${file.path}'")
            if (!result.ok) throw IOException(result.output)
        }
    }

    fun clearBottom(): ShellResult = RootShell.run(BottomScripts.remove).thenMatch()

    private fun ShellResult.thenMatch() = if (ok) RootShell.run(BottomScripts.matchLengths(context.packageCodePath)) else this

    private fun use(file: File, name: String) = RootShell.run(Scripts.useAnimation(file.path, name))

    fun setDisplayFix(on: Boolean): ShellResult = RootShell.run(if (on) Scripts.installFix else Scripts.removeFix)

    fun restart() {
        RootShell.run(Scripts.RESTART)
    }

    private fun readRecords() =
        if (recordsFile.exists()) recordsFile.readLines().mapNotNull(BootRecord::decode) else emptyList()

    private fun writeBlankAnimation(): File {
        val frame = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.RGB_565).apply { eraseColor(Color.BLACK) }
        val png = ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val file = File(context.cacheDir, "blank.zip")
        BootAnimationArchive(file.outputStream()).use {
            it.add("desc.txt", "$WIDTH $HEIGHT 30\np 1 0 part0\n".toByteArray())
            it.add("part0/000.png", png)
        }
        return file
    }

    private companion object {
        const val WIDTH = 1920
        const val HEIGHT = 1080
        val lock = Any()
    }
}
