package com.shieldher.dashboard.debug

import com.shieldher.dashboard.data.EvidenceItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TamperToolTest {

    private fun itemWithLabel(label: String?) = EvidenceItem(
        id = "ev-1",
        hash = "abc",
        receiptTimeEpochMillis = 1000L,
        timeZoneId = "UTC",
        sourceLabel = label,
        mimeType = "text/plain",
        fileSizeBytes = 10L,
        filePath = "ev-1"
    )

    @Test
    fun canTamper_onlyTrueForDemoDataLabel() {
        assertTrue(TamperTool.canTamper(itemWithLabel("Demo data")))
        assertFalse(TamperTool.canTamper(itemWithLabel("In-app import")))
        assertFalse(TamperTool.canTamper(itemWithLabel("demo data")))
        assertFalse(TamperTool.canTamper(itemWithLabel(null)))
    }

    @Test
    fun flipByte_changesExactlyOneByte_andSecondFlipRestoresOriginal() {
        val tempFile = File.createTempFile("tamper_test_", ".bin")
        try {
            val original = ByteArray(256) { (it and 0xFF).toByte() }
            tempFile.writeBytes(original)

            val offset = TamperTool.flipByte(tempFile)
            val afterFirst = tempFile.readBytes()
            val diffIndices = original.indices.filter { original[it] != afterFirst[it] }
            assertEquals(1, diffIndices.size)
            assertEquals(offset, diffIndices[0])

            TamperTool.flipByte(tempFile)
            val afterSecond = tempFile.readBytes()
            assertArrayEquals(original, afterSecond)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun flipByte_singleByteFile_worksAndRestores() {
        val tempFile = File.createTempFile("tamper_single_", ".bin")
        try {
            val original = byteArrayOf(0x42)
            tempFile.writeBytes(original)

            val offset = TamperTool.flipByte(tempFile)
            assertEquals(0, offset)
            assertEquals(0x43.toByte(), tempFile.readBytes()[0])

            TamperTool.flipByte(tempFile)
            assertArrayEquals(original, tempFile.readBytes())
        } finally {
            tempFile.delete()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun flipByte_emptyFile_refused() {
        val tempFile = File.createTempFile("tamper_empty_", ".bin")
        try {
            tempFile.writeBytes(ByteArray(0))
            TamperTool.flipByte(tempFile)
        } finally {
            tempFile.delete()
        }
    }
}
