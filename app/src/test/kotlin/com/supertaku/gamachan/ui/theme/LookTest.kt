package com.supertaku.gamachan.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class LookTest {

    @Test
    fun aStartingCategoryIsFoundByItsName() {
        assertEquals(CategoryLook.FOOD, CategoryLook.of("Food"))
        assertEquals(CategoryLook.TRANSPORT, CategoryLook.of(" transport "))
        assertEquals(Color(0xFF7C62C9), CategoryLook.of("BILLS").color)
        // Each has an icon and a colour of its own.
        assertEquals(CategoryLook.entries.size, CategoryLook.entries.map { it.color }.distinct().size)
        assertEquals(CategoryLook.entries.size, CategoryLook.entries.map { it.icon }.distinct().size)
    }

    @Test
    fun anyOtherCategoryIsNeutral() {
        assertEquals(CategoryLook.OTHER, CategoryLook.of("Milk tea"))
        assertEquals(CategoryLook.OTHER, CategoryLook.of(""))
        assertEquals(CategoryLook.OTHER, CategoryLook.of(null))
    }

    @Test
    fun anAccountKeepsItsPurseColour() {
        val first = (1L..8L).map(::purseColor)

        assertEquals(first, (1L..8L).map(::purseColor))
        // Four in a row differ, then they come round again.
        assertEquals(4, first.take(4).distinct().size)
        assertEquals(first.take(4), first.drop(4))
    }
}
