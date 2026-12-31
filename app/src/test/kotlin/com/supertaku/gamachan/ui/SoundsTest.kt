package com.supertaku.gamachan.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundsTest {
    @Test
    fun aSoundLeansToWhereTheButtonIs() {
        assertEquals(listOf(-1f, 0f, 1f), listOf(0f, 540f, 1080f).map { sideOf(it, 1080) })
        // Nothing to go by before the window is laid out.
        assertEquals(0f, sideOf(200f, 0))
    }

    @Test
    fun iconsAndButtonsAreTurnedOffApart() {
        listOf(Sound.HOME, Sound.PLUS, Sound.EYE, Sound.ACCOUNT, Sound.THEME).forEach { assertTrue("$it", it.icon) }
        listOf(Sound.CHOOSE, Sound.ON, Sound.OPEN, Sound.SAVED, Sound.BILL).forEach { assertFalse("$it", it.icon) }
    }

    @Test
    fun whatIsHeardMostIsQuietest() {
        assertEquals(Sound.CHOOSE, Sound.entries.minBy { it.level })
    }

    /** A button straight from Material would be silent. */
    @Test
    fun everyButtonIsOneThatCanBeHeard() {
        val sources = File("src/main/kotlin").walk().filter { it.extension == "kt" && it.name != "Buttons.kt" }
        val silent = Regex("""import androidx\.compose\.material3\.(Button|TextButton|FilledTonalButton|DropdownMenuItem)$""")
        assertEquals(emptyList<String>(), sources.filter { file -> file.readLines().any { silent in it } }.map { it.name }.toList())
    }
}
