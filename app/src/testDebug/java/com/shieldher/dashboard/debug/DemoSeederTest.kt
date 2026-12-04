package com.shieldher.dashboard.debug

import android.net.Uri
import com.shieldher.dashboard.data.DisplayContent
import com.shieldher.dashboard.data.EvidenceGateway
import com.shieldher.dashboard.data.EvidenceIntegrity
import com.shieldher.dashboard.data.EvidenceItem
import com.shieldher.dashboard.data.ImportOutcome
import com.shieldher.dashboard.data.VerificationSession
import com.shieldher.dashboard.data.fake.FakeCaseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class DemoSeederTest {

    private class TestEvidenceGateway(initial: List<EvidenceItem> = emptyList()) : EvidenceGateway {
        private val items = MutableStateFlow(initial)

        fun addItem(mimeType: String, sourceLabel: String): String {
            val id = "ev-" + UUID.randomUUID().toString()
            items.value = items.value + EvidenceItem(
                id = id,
                hash = "hash-$id",
                receiptTimeEpochMillis = 1794500000000L,
                timeZoneId = "UTC",
                sourceLabel = sourceLabel,
                mimeType = mimeType,
                fileSizeBytes = 128L,
                filePath = id
            )
            return id
        }

        override fun observeEvidence(): Flow<List<EvidenceItem>> = items.asStateFlow()
        override suspend fun getEvidence(id: String): EvidenceItem? = items.value.find { it.id == id }
        override suspend fun verify(id: String): EvidenceIntegrity = EvidenceIntegrity.UNCHANGED
        override suspend fun readForDisplay(id: String, maxBytes: Int): DisplayContent =
            DisplayContent.Text("placeholder")
        override suspend fun importFromUri(uri: Uri, mimeType: String?): ImportOutcome =
            ImportOutcome.Failed
        override suspend fun delete(id: String): Boolean {
            val before = items.value.size
            items.value = items.value.filterNot { it.id == id }
            return items.value.size < before
        }
        override suspend fun deleteAll(): Int {
            val count = items.value.size
            items.value = emptyList()
            return count
        }
    }

    @Test
    fun seed_creates7DemoItems_and2DemoCases_includingMissingEvidenceItem() = runBlocking {
        val gateway = TestEvidenceGateway()
        val caseRepo = FakeCaseRepository()
        caseRepo.deleteEverything()
        val session = VerificationSession()

        val seeder = DemoSeeder(
            intake = { _, mime, label -> gateway.addItem(mime, label) },
            caseRepository = caseRepo,
            evidenceGateway = gateway,
            verificationSession = session
        )

        seeder.seed()

        val evidence = gateway.observeEvidence().first()
        assertEquals(7, evidence.size)
        assertTrue(evidence.all { it.sourceLabel == DemoSeeder.DEMO_SOURCE_LABEL })
        assertEquals(4, evidence.count { it.mimeType == "text/plain" })
        assertEquals(3, evidence.count { it.mimeType == "image/png" })

        val cases = caseRepo.observeCases().first()
        assertEquals(2, cases.size)
        assertTrue(cases.all { it.isDemo })

        val allItems = cases.flatMap { caseRepo.observeItems(it.id).first() }
        assertTrue(allItems.all { it.isDemo })
        assertTrue(allItems.any { it.evidenceId == DemoSeeder.MISSING_DEMO_EVIDENCE_ID })
    }

    @Test
    fun seedTwice_doesNotDuplicate() = runBlocking {
        val gateway = TestEvidenceGateway()
        val caseRepo = FakeCaseRepository()
        caseRepo.deleteEverything()
        val seeder = DemoSeeder(
            intake = { _, mime, label -> gateway.addItem(mime, label) },
            caseRepository = caseRepo,
            evidenceGateway = gateway,
            verificationSession = VerificationSession()
        )

        seeder.seed()
        seeder.seed()

        assertEquals(7, gateway.observeEvidence().first().size)
        assertEquals(2, caseRepo.observeCases().first().size)
    }

    @Test
    fun removeDemoData_removesOnlyDemoItemsAndDemoCases_preservingNormalOnes() = runBlocking {
        val gateway = TestEvidenceGateway()
        val normalEvId = gateway.addItem("text/plain", "In-app import")
        val caseRepo = FakeCaseRepository()
        caseRepo.deleteEverything()
        val normalCase = caseRepo.createCase("Real case", "Keep", isDemo = false)
        caseRepo.addEvidenceItem(normalCase.id, normalEvId, "Real note", null, isDemo = false)

        val seeder = DemoSeeder(
            intake = { _, mime, label -> gateway.addItem(mime, label) },
            caseRepository = caseRepo,
            evidenceGateway = gateway,
            verificationSession = VerificationSession()
        )

        seeder.seed()
        assertEquals(8, gateway.observeEvidence().first().size)
        assertEquals(3, caseRepo.observeCases().first().size)

        seeder.removeDemoData()

        val remainingEv = gateway.observeEvidence().first()
        assertEquals(1, remainingEv.size)
        assertEquals(normalEvId, remainingEv[0].id)

        val remainingCases = caseRepo.observeCases().first()
        assertEquals(1, remainingCases.size)
        assertEquals(normalCase.id, remainingCases[0].id)
        assertFalse(remainingCases[0].isDemo)
        assertEquals(1, caseRepo.observeItems(normalCase.id).first().size)
    }
}
