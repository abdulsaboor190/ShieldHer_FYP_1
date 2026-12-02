package com.shieldher.dashboard.debug

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shieldher.dashboard.cases.CaseStore
import com.shieldher.dashboard.cases.DefaultCaseRepository
import com.shieldher.dashboard.data.VaultEvidenceGateway
import com.shieldher.dashboard.data.VerificationSession
import com.shieldher.vault.data.EvidenceDatabase
import com.shieldher.vault.data.EvidenceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DemoModeInstrumentedTest {

    private lateinit var context: Context
    private lateinit var db: EvidenceDatabase
    private lateinit var vaultRepo: EvidenceRepository
    private lateinit var testEvidenceDir: File
    private lateinit var testCasesDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        EvidenceDatabase.setInstanceForTesting(db)

        val suffix = UUID.randomUUID().toString()
        val evDirName = "evidence_test_demo_$suffix"
        testEvidenceDir = File(context.filesDir, evDirName).also { it.mkdirs() }
        check(testEvidenceDir.canonicalPath != File(context.filesDir, "evidence").canonicalPath) {
            "Test isolation broken: resolved to real evidence directory"
        }

        testCasesDir = File(context.filesDir, "cases_test_demo_$suffix").also { it.mkdirs() }
        check(testCasesDir.canonicalPath != File(context.filesDir, "cases").canonicalPath) {
            "Test isolation broken: resolved to real cases directory"
        }

        vaultRepo = EvidenceRepository(context, evidenceDirName = evDirName)
    }

    @After
    fun tearDown() {
        testEvidenceDir.deleteRecursively()
        testCasesDir.deleteRecursively()
        db.close()
        EvidenceDatabase.clearInstanceForTesting()
    }

    @Test
    fun seedAndRemove_preservesNormalRealEvidenceItem() = runBlocking {
        val gateway = VaultEvidenceGateway(vaultRepo)
        val caseStore = CaseStore(context, testCasesDir)
        caseStore.load()
        val caseRepo = DefaultCaseRepository(caseStore)
        val session = VerificationSession()

        val normalEntity = vaultRepo.intake(
            ByteArrayInputStream("Normal real test item".toByteArray(Charsets.UTF_8)),
            "text/plain",
            "Test real item"
        )
        val normalCase = caseRepo.createCase("Real Case", "Keep", isDemo = false)

        val seeder = DemoSeeder(
            intake = { stream, mime, label -> vaultRepo.intake(stream, mime, label).id },
            caseRepository = caseRepo,
            evidenceGateway = gateway,
            verificationSession = session
        )

        seeder.seed()

        val afterSeed = gateway.observeEvidence().first()
        assertEquals(7, afterSeed.count { it.sourceLabel == DemoSeeder.DEMO_SOURCE_LABEL })
        assertEquals(1, afterSeed.count { it.id == normalEntity.id })

        seeder.removeDemoData()

        val afterRemove = gateway.observeEvidence().first()
        assertEquals(1, afterRemove.size)
        assertEquals(normalEntity.id, afterRemove[0].id)

        val remainingCases = caseRepo.observeCases().first()
        assertEquals(1, remainingCases.size)
        assertEquals(normalCase.id, remainingCases[0].id)
    }
}
