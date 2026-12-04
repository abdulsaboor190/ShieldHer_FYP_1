package com.shieldher.dashboard.debug

import com.shieldher.dashboard.data.CaseRepository
import com.shieldher.dashboard.data.EvidenceGateway
import com.shieldher.dashboard.data.VerificationSession
import kotlinx.coroutines.flow.first
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream

/**
 * Seeds and removes synthetic demo evidence and demo cases for jury presentations.
 * All evidence passes through real intake with source label [DEMO_SOURCE_LABEL].
 */
class DemoSeeder(
    private val intake: suspend (InputStream, String, String) -> String,
    private val caseRepository: CaseRepository,
    private val evidenceGateway: EvidenceGateway,
    private val verificationSession: VerificationSession,
    private val nowMillis: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val DEMO_SOURCE_LABEL = "Demo data"
        const val MISSING_DEMO_EVIDENCE_ID = "demo-missing-evidence-id"
    }

    suspend fun seed() {
        removeDemoData()

        val textSamples = listOf(
            "Example message 1: this is placeholder text for the demo.",
            "Example message 2: synthetic note entry for walkthrough.",
            "Example message 3: sample text record for demonstration.",
            "Example message 4: non-sensitive placeholder text item."
        )

        val textIds = textSamples.map { sample ->
            intake(
                ByteArrayInputStream(sample.toByteArray(Charsets.UTF_8)),
                "text/plain",
                DEMO_SOURCE_LABEL
            )
        }

        val pngColors = listOf(
            Triple(0x2E, 0x6F, 0x73), // teal
            Triple(0x4B, 0x5D, 0x8C), // slate blue
            Triple(0x7A, 0x5C, 0x43)  // warm brown
        )

        val imageIds = pngColors.map { (r, g, b) ->
            val bytes = generateExamplePng(r, g, b)
            intake(
                ByteArrayInputStream(bytes),
                "image/png",
                DEMO_SOURCE_LABEL
            )
        }

        val now = nowMillis()
        val dayMs = TimeUnit.DAYS.toMillis(1)

        val caseA = caseRepository.createCase(
            title = "Demo case A",
            description = "Synthetic example case for walkthrough",
            isDemo = true
        )
        caseRepository.addEvidenceItem(
            caseId = caseA.id,
            evidenceId = textIds[0],
            note = "Placeholder text record A1",
            incidentDateMillis = now - 21 * dayMs,
            isDemo = true
        )
        caseRepository.addEvidenceItem(
            caseId = caseA.id,
            evidenceId = imageIds[0],
            note = "Placeholder image record A2",
            incidentDateMillis = now - 14 * dayMs,
            isDemo = true
        )
        caseRepository.addEvidenceItem(
            caseId = caseA.id,
            evidenceId = textIds[1],
            note = "Placeholder text record A3",
            incidentDateMillis = now - 10 * dayMs,
            isDemo = true
        )
        caseRepository.addNoteItem(
            caseId = caseA.id,
            note = "Placeholder note-only entry for Demo case A",
            incidentDateMillis = now - 7 * dayMs,
            isDemo = true
        )

        val caseB = caseRepository.createCase(
            title = "Demo case B",
            description = "Synthetic example case including a removed item card",
            isDemo = true
        )
        caseRepository.addEvidenceItem(
            caseId = caseB.id,
            evidenceId = imageIds[1],
            note = "Placeholder image record B1",
            incidentDateMillis = now - 12 * dayMs,
            isDemo = true
        )
        caseRepository.addEvidenceItem(
            caseId = caseB.id,
            evidenceId = textIds[2],
            note = "Placeholder text record B2",
            incidentDateMillis = now - 5 * dayMs,
            isDemo = true
        )
        caseRepository.addNoteItem(
            caseId = caseB.id,
            note = "Placeholder note-only entry for Demo case B",
            incidentDateMillis = now - 3 * dayMs,
            isDemo = true
        )
        caseRepository.addEvidenceItem(
            caseId = caseB.id,
            evidenceId = MISSING_DEMO_EVIDENCE_ID,
            note = "Example entry whose underlying file was removed",
            incidentDateMillis = now - 1 * dayMs,
            isDemo = true
        )
    }

    suspend fun removeDemoData() {
        val allEvidence = evidenceGateway.observeEvidence().first()
        for (item in allEvidence) {
            if (item.sourceLabel == DEMO_SOURCE_LABEL) {
                evidenceGateway.delete(item.id)
            }
        }
        caseRepository.deleteDemoData()
        verificationSession.clear()
    }

    suspend fun resetAndSeed() {
        seed()
    }

    /**
     * Pure-JVM minimal RGB PNG generator drawing a solid rectangle with the word "EXAMPLE"
     * in a 5x7 bitmap font so unit tests and Android devices render identically.
     */
    private fun generateExamplePng(bgR: Int, bgG: Int, bgB: Int): ByteArray {
        val width = 96
        val height = 40
        val pixels = ByteArray(width * height * 3)
        for (i in 0 until width * height) {
            pixels[i * 3] = bgR.toByte()
            pixels[i * 3 + 1] = bgG.toByte()
            pixels[i * 3 + 2] = bgB.toByte()
        }

        // Minimal 5x7 glyphs for E, X, A, M, P, L
        val glyphs = mapOf(
            'E' to listOf("11111", "10000", "10000", "11110", "10000", "10000", "11111"),
            'X' to listOf("10001", "10001", "01010", "00100", "01010", "10001", "10001"),
            'A' to listOf("01110", "10001", "10001", "11111", "10001", "10001", "10001"),
            'M' to listOf("10001", "11011", "10101", "10101", "10001", "10001", "10001"),
            'P' to listOf("11110", "10001", "10001", "11110", "10000", "10000", "10000"),
            'L' to listOf("10000", "10000", "10000", "10000", "10000", "10000", "11111")
        )
        val word = "EXAMPLE"
        val startX = 12
        val startY = 13
        val scale = 2
        for ((charIndex, ch) in word.withIndex()) {
            val rows = glyphs[ch] ?: continue
            val baseX = startX + charIndex * (5 * scale + 2)
            for ((ry, row) in rows.withIndex()) {
                for ((rx, bit) in row.withIndex()) {
                    if (bit == '1') {
                        for (sy in 0 until scale) {
                            for (sx in 0 until scale) {
                                val px = baseX + rx * scale + sx
                                val py = startY + ry * scale + sy
                                if (px in 0 until width && py in 0 until height) {
                                    val idx = (py * width + px) * 3
                                    pixels[idx] = 0xFF.toByte()
                                    pixels[idx + 1] = 0xFF.toByte()
                                    pixels[idx + 2] = 0xFF.toByte()
                                }
                            }
                        }
                    }
                }
            }
        }

        val rawScanlines = ByteArrayOutputStream()
        for (y in 0 until height) {
            rawScanlines.write(0) // filter type 0
            rawScanlines.write(pixels, y * width * 3, width * 3)
        }
        val compressed = ByteArrayOutputStream()
        DeflaterOutputStream(compressed).use { it.write(rawScanlines.toByteArray()) }

        val ihdr = ByteBuffer.allocate(13)
            .putInt(width)
            .putInt(height)
            .put(8.toByte()) // bit depth
            .put(2.toByte()) // color type RGB
            .put(0.toByte())
            .put(0.toByte())
            .put(0.toByte())
            .array()

        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writePngChunk(out, "IHDR", ihdr)
        writePngChunk(out, "IDAT", compressed.toByteArray())
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        out.write(ByteBuffer.allocate(4).putInt(data.size).array())
        out.write(typeBytes)
        out.write(data)
        out.write(ByteBuffer.allocate(4).putInt(crc).array())
    }
}
