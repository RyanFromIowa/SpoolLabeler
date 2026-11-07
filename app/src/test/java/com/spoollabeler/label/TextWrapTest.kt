package com.spoollabeler.label

import org.junit.Assert.assertEquals
import org.junit.Test

class TextWrapTest {
    @Test fun wrapsAtWordBoundaries() {
        val lines = TextWrap.lines("LIGHT GREEN", 6f, 2) { it.length.toFloat() }
        assertEquals(listOf("LIGHT", "GREEN"), lines)
    }

    @Test fun normalizesWhitespace() {
        assertEquals(listOf("Tree bark"), TextWrap.lines("  Tree   bark ", 20f, 1) { it.length.toFloat() })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOverflowInsteadOfShrinking() {
        TextWrap.lines("LIGHT GREEN", 6f, 1) { it.length.toFloat() }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizeWord() {
        TextWrap.lines("UNREADABLE", 4f, 2) { it.length.toFloat() }
    }
}
