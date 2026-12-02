package com.shieldher.dashboard.common

import com.shieldher.dashboard.data.fake.FakeCaseRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoHooksTest {

    @After
    fun tearDown() {
        DemoState.active = false
    }

    @Test
    fun debugRegistry_isEmptyByDefault() {
        assertNull(DebugRegistry.sectionTitle)
        assertNull(DebugRegistry.demoBannerText)
        assertTrue(DebugRegistry.settingsEntries.isEmpty())
    }

    @Test
    fun demoState_flowEmitsWhenActiveChanges_andSuppressesScreenProtection() {
        DemoState.active = false
        assertFalse(DemoState.flow.value)
        assertTrue(shouldSecure(settingEnabled = true, demoModeActive = DemoState.active))

        DemoState.active = true
        assertTrue(DemoState.flow.value)
        assertFalse(shouldSecure(settingEnabled = true, demoModeActive = DemoState.active))
    }

    @Test
    fun fakeCaseRepository_demoFlagAndDeleteDemoData_leavesNormalCasesIntact() = runBlocking {
        val repo = FakeCaseRepository()
        val normalCase = repo.createCase("Normal case", "Keep me", isDemo = false)
        val normalNote = repo.addNoteItem(normalCase.id, "Normal note", null, isDemo = false)

        val demoCase = repo.createCase("Demo case", "Remove me", isDemo = true)
        val demoEv = repo.addEvidenceItem(demoCase.id, "ev-demo-1", "Demo ev", 1000L, isDemo = true)
        val demoNote = repo.addNoteItem(demoCase.id, "Demo note", null, isDemo = true)

        assertFalse(normalCase.isDemo)
        assertFalse(normalNote.isDemo)
        assertTrue(demoCase.isDemo)
        assertTrue(demoEv.isDemo)
        assertTrue(demoNote.isDemo)

        val removed = repo.deleteDemoData()
        assertEquals(1, removed)

        val remainingCases = repo.observeCases().first()
        assertTrue(remainingCases.any { it.id == normalCase.id })
        assertFalse(remainingCases.any { it.id == demoCase.id })

        val remainingNormalItems = repo.observeItems(normalCase.id).first()
        assertEquals(1, remainingNormalItems.size)
        val remainingDemoItems = repo.observeItems(demoCase.id).first()
        assertTrue(remainingDemoItems.isEmpty())
    }
}
