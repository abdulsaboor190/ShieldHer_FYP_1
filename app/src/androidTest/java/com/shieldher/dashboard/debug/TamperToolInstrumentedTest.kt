package com.shieldher.dashboard.debug

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.shieldher.dashboard.data.VaultMappers
import com.shieldher.vault.data.EvidenceDatabase
import com.shieldher.vault.data.EvidenceRepository
import com.shieldher.vault.data.IntegrityResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TamperToolInstrumentedTest {

    private lateinit var context: Context
    private lateinit var db: EvidenceDatabase
    private lateinit var vaultRepo: EvidenceRepository
    private lateinit var evDirName: String
    private lateinit var testEvidenceDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, EvidenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        EvidenceDatabase.setInstanceForTesting(db)

        evDirName = "evidence_test_tamper_${UUID.randomUUID()}"
        testEvidenceDir = File(context.filesDir, evDirName).also { it.mkdirs() }
        check(testEvidenceDir.canonicalPath != File(context.filesDir, "evidence").canonicalPath) {
            "Test isolation broken: resolved to real evidence directory"
        }

        vaultRepo = EvidenceRepository(context, evidenceDirName = evDirName)
    }

    @After
    fun tearDown() {
        testEvidenceDir.deleteRecursively()
        db.close()
        EvidenceDatabase.clearInstanceForTesting()
    }

    @Test
    fun flipDemoItem_changesIntegrityToChanged_andFlipAgainRestoresUnchanged() = runBlocking {
        val demoEntity = vaultRepo.intake(
            ByteArrayInputStream("Demo payload for tamper test".toByteArray(Charsets.UTF_8)),
            "text/plain",
            DemoSeeder.DEMO_SOURCE_LABEL
        )
        val demoItem = VaultMappers.mapEntityToItem(demoEntity)

        assertEquals(IntegrityResult.UNCHANGED, vaultRepo.verifyIntegrityDetailed(demoItem.id))

        val file = TamperTool.resolveStoredFile(context, demoItem, evDirName)
        assertNotNull(file)

        TamperTool.flipByte(file!!)
        assertEquals(IntegrityResult.CHANGED, vaultRepo.verifyIntegrityDetailed(demoItem.id))

        TamperTool.flipByte(file)
        assertEquals(IntegrityResult.UNCHANGED, vaultRepo.verifyIntegrityDetailed(demoItem.id))
    }

    @Test
    fun nonDemoItem_isRefusedAndStaysUnchanged() = runBlocking {
        val realEntity = vaultRepo.intake(
            ByteArrayInputStream("Normal real payload".toByteArray(Charsets.UTF_8)),
            "text/plain",
            "In-app import"
        )
        val realItem = VaultMappers.mapEntityToItem(realEntity)

        assertFalse(TamperTool.canTamper(realItem))
        assertNull(TamperTool.resolveStoredFile(context, realItem, evDirName))
        assertEquals(IntegrityResult.UNCHANGED, vaultRepo.verifyIntegrityDetailed(realItem.id))
    }
}
