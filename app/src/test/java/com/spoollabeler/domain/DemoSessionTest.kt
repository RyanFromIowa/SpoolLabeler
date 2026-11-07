package com.spoollabeler.domain

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class DemoSessionTest {
    private val timestamp = Instant.parse("2026-11-01T18:00:00Z")

    @Test fun selectedMaterialSurvivesNextSpool() {
        val session = DemoSession().selectMaterial(Material.PETG)
            .selectSample(DemoSample.GREEN, timestamp).simulatePrint().nextSpool()
        assertEquals(Material.PETG, session.material)
        assertNull(session.preview)
        assertFalse(session.printSimulated)
    }

    @Test fun cannotSimulateWithoutPreview() {
        assertFalse(DemoSession().simulatePrint().printSimulated)
    }

    @Test fun duplicateSimulationIsIdempotent() {
        val session = DemoSession().selectSample(DemoSample.PINK, timestamp).simulatePrint()
        assertEquals(session, session.simulatePrint())
    }

    @Test fun newSampleClearsPreviousPrintStatus() {
        val session = DemoSession().selectSample(DemoSample.GREEN, timestamp).simulatePrint()
            .selectSample(DemoSample.BROWN, timestamp)
        assertFalse(session.printSimulated)
        assertEquals("brown", session.preview?.name)
    }

    @Test fun changingMaterialInvalidatesPreview() {
        val session = DemoSession().selectSample(DemoSample.GREEN, timestamp).selectMaterial(Material.PETG)
        assertNull(session.preview)
        assertEquals(Material.PETG, session.material)
    }

    @Test fun vocabularyKeepsFamiliarNamesButRejectsCreativeNames() {
        assertTrue("light green" in NamingVocabulary.allowedNames)
        assertTrue("olive green" in NamingVocabulary.allowedNames)
        assertTrue("sky blue" in NamingVocabulary.allowedNames)
        assertFalse("mint" in NamingVocabulary.allowedNames)
        assertFalse("witch green" in NamingVocabulary.allowedNames)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonFiniteMeasurement() {
        LabColor(50.0, Double.NaN, 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidLightness() {
        LabColor(101.0, 0.0, 0.0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateUses() {
        DemoLabel("green", listOf("Leaves", "Leaves"), Material.PLA, DemoSample.GREEN.color, timestamp)
    }
}
