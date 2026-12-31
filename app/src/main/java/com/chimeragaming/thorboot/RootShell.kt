package com.chimeragaming.thorboot

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

data class ShellResult(val code: Int, val output: String) {
    val ok get() = code == 0
}

object RootShell {
    fun run(script: String, timeoutSeconds: Long = 30): ShellResult {
        val process = try {
            ProcessBuilder("su").redirectErrorStream(true).start()
        } catch (e: IOException) {
            return ShellResult(-1, e.message.orEmpty())
        }
        val output = StringBuilder()
        val reader = thread {
            runCatching { process.inputStream.bufferedReader().forEachLine { output.appendLine(it) } }
        }
        // su closes its input when the request is denied, so a failed write is expected there.
        runCatching { process.outputStream.bufferedWriter().use { it.write(script + "\n") } }
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroy()
            return ShellResult(-1, "timed out")
        }
        reader.join(2000)
        return ShellResult(process.exitValue(), output.toString().trim())
    }
}
