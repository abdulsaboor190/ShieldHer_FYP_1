package com.shieldher.dashboard.debug

import android.content.Context
import com.shieldher.dashboard.data.EvidenceItem
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Debug-only tamper demonstration utility.
 * Operates strictly on items whose sourceLabel is [DemoSeeder.DEMO_SOURCE_LABEL].
 * Never logs or displays file paths, file names, or byte offsets.
 */
object TamperTool {

    fun canTamper(item: EvidenceItem): Boolean =
        item.sourceLabel == DemoSeeder.DEMO_SOURCE_LABEL

    fun resolveStoredFile(
        context: Context,
        item: EvidenceItem,
        evidenceDirName: String = "evidence"
    ): File? {
        if (!canTamper(item)) return null
        val candidate = if (item.filePath.isNotBlank()) {
            val f = File(item.filePath)
            if (f.isAbsolute) f else File(File(context.filesDir, evidenceDirName), item.id)
        } else {
            File(File(context.filesDir, evidenceDirName), item.id)
        }
        return candidate.takeIf { it.exists() && it.isFile }
    }

    /**
     * Flips one byte (XOR 0x01) in [file] at offset length / 2 (or last byte for <= 128 bytes).
     * Calling twice on the same unmodified file restores the original byte.
     */
    fun flipByte(file: File): Int {
        if (!file.exists() || !file.isFile) {
            throw IllegalArgumentException("Refused: file does not exist")
        }
        val length = file.length()
        if (length <= 0L) {
            throw IllegalArgumentException("Refused: file is empty")
        }
        val offset = if (length <= 128L) (length - 1L).toInt() else (length / 2L).toInt()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(offset.toLong())
            val b = raf.read()
            if (b == -1) throw IOException("Unexpected end of file")
            raf.seek(offset.toLong())
            raf.write(b xor 0x01)
        }
        return offset
    }
}
