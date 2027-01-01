package com.supertaku.gamachan.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The pictures of the bank cards. Whether text can be read on them is checked by art/cards/check.py. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardArtTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    private fun size(id: Int): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, id, options)
        return options.outWidth to options.outHeight
    }

    @Test
    fun fiveBanksHaveTheirOwnCard() {
        val made = Bank.entries.filter { it.art != null }
        assertEquals(setOf(Bank.GCASH, Bank.GOTYME, Bank.MARIBANK, Bank.MAYA, Bank.UNIONBANK), made.toSet())
        made.forEach { bank ->
            val art = bank.art!!
            assertEquals("$bank", 1320 to 832, size(art.card))
            assertEquals("$bank", 1320 to 1040, size(art.cardTall))
            assertEquals("$bank", 1320 to 555, size(art.page))
            assertEquals("$bank", 1320 to 888, size(art.pageTall))
            assertEquals("$bank", 1320 to 1040, size(art.purse))
            // No picture is used for two banks.
            val all = listOf(art.card, art.cardTall, art.page, art.pageTall, art.purse)
            assertTrue("$bank", made.filter { it != bank }.none { it.art!!.run { card in all || page in all || purse in all } })
        }
        assertEquals(1320 to 1700, size(R.drawable.id_gama))
    }

    /** Before its picture is read, a card has one plain colour. */
    @Test
    fun whiteIsReadableUntilThePictureIsThere() {
        Bank.entries.mapNotNull { it.art }.forEach { art ->
            val contrast = (Color.White.luminance() + 0.05f) / (art.base.luminance() + 0.05f)
            assertTrue("${art.base} $contrast", contrast >= 4.5f)
        }
    }
}
