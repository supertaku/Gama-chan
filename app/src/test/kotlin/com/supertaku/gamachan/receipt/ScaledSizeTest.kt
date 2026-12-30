package com.supertaku.gamachan.receipt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScaledSizeTest {

    @Test
    fun aSmallPictureKeepsItsSize() {
        assertEquals(1080 to 2400, scaledSize(1080, 2400))
    }

    @Test
    fun aHugePhotoIsBroughtDownInTheSameShape() {
        val (width, height) = scaledSize(12_000, 9_000)
        assertTrue(width.toLong() * height <= 5_000_000)
        assertTrue(width > 2_500)
        assertEquals(4f / 3f, width.toFloat() / height, 0.01f)
    }

    @Test
    fun aVeryLongPictureIsHeldToItsLongestSide() {
        val (width, height) = scaledSize(1_000, 20_000)
        assertEquals(4_096, height)
        assertEquals(204, width)
    }

    @Test
    fun nothingIsEverScaledAwayToNothing() {
        assertEquals(1 to 4_096, scaledSize(1, 100_000))
    }
}
