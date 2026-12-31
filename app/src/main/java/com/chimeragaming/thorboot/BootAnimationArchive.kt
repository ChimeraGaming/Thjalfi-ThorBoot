package com.chimeragaming.thorboot

import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes bootanimation.zip files. Android refuses to play them if any entry is compressed. */
class BootAnimationArchive(output: OutputStream) : AutoCloseable {
    private val zip = ZipOutputStream(output).apply { setMethod(ZipOutputStream.STORED) }

    fun add(name: String, data: ByteArray) {
        zip.putNextEntry(
            ZipEntry(name).apply {
                size = data.size.toLong()
                compressedSize = size
                crc = CRC32().apply { update(data) }.value
            },
        )
        zip.write(data)
        zip.closeEntry()
    }

    override fun close() = zip.close()
}
