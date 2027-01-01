package com.supertaku.gamachan.mascot

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every picture the code can ask for is there, in the art folder and in the app. */
@RunWith(RobolectricTestRunner::class)
class ClipTest {

    private val sizeChanges = MascotSize.entries.zipWithNext()
        .flatMap { (small, large) -> listOf(sizeChangeFile(small, large), sizeChangeFile(large, small)) }

    private val files = Clip.entries.flatMap { clip -> clip.sizes.map { clip.file(it) } } + sizeChanges

    private val pictures = files.flatMap { listOf(clipAsset(it), stillAsset(it)) }

    @Test
    fun theArtFolderHasExactlyThePicturesTheCodeAsksFor() {
        // Tests run in the folder of the app module.
        val made = File("../art/mascot/export").list().orEmpty().filter { it.endsWith(".webp") }

        assertEquals(162, pictures.size)
        assertEquals(pictures.sorted(), made.sorted())
    }

    @Test
    fun theAppCarriesThemAsAssets() {
        val packed = ApplicationProvider.getApplicationContext<Context>().assets.list("").orEmpty().toSet()

        assertEquals(emptyList<String>(), pictures.filter { it !in packed })
    }

    @Test
    fun onlyTheClipsMadeAsLoopsLoop() {
        assertEquals(setOf(Clip.IDLE, Clip.QUIET, Clip.SLEEPING), Clip.entries.filter { it.loops }.toSet())
        files.forEach { name ->
            val bytes = File("../art/mascot/export/${clipAsset(name)}").readBytes()
            assertTrue(name, bytes.size > 1_000 && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP")
        }
    }

    @Test
    fun eachSizeHasItsOwnThingsToDoByHimself() {
        assertEquals(listOf(Clip.SIGH, Clip.MOTH, Clip.ONE_COIN), MascotSize.SLIM.fidgets(jokes = true))
        assertEquals(listOf(Clip.SIGH, Clip.ONE_COIN), MascotSize.SLIM.fidgets(jokes = false))
        assertEquals(listOf(Clip.HUM, Clip.STRETCH, Clip.LOOK_AROUND), MascotSize.NORMAL.fidgets(jokes = true))
        assertEquals(listOf(Clip.BOUNCE, Clip.JINGLE, Clip.STRUT), MascotSize.ROUND.fidgets(jokes = true))
    }

    @Test
    fun fivePokesInARowAreTooMany() {
        val pokes = Pokes()
        assertEquals(listOf(false, false, false, false, true, false), (1L..6).map { pokes.add(10_000 + it * 500) })
        val slow = Pokes()
        assertEquals(emptyList<Long>(), (1L..9).filter { slow.add(10_000 + it * 2_000) })
    }

    @Test
    fun sizesAreOneStepApart() {
        assertEquals(MascotSize.NORMAL, MascotSize.SLIM.towards(MascotSize.ROUND))
        assertEquals(MascotSize.NORMAL, MascotSize.ROUND.towards(MascotSize.SLIM))
        assertEquals(MascotSize.ROUND, MascotSize.ROUND.towards(MascotSize.ROUND))
    }
}
