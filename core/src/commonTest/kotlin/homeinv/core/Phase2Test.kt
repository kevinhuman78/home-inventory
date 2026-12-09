package homeinv.core

import homeinv.core.model.FieldValue
import homeinv.core.model.Item
import homeinv.core.model.ItemSearch
import homeinv.core.photos.PhotoQuality
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Phase2Test {

    private fun image(width: Int, height: Int, pixel: (Int, Int) -> Int) =
        IntArray(width * height) { i -> pixel(i % width, i / width) }

    @Test
    fun flatGreyImageIsBlurryButNotDark() {
        val q = PhotoQuality.measure(image(40, 30) { _, _ -> 128 }, 40, 30)
        assertFalse(q.tooDark)
        assertTrue(q.blurry)
        assertFalse(q.ok)
    }

    @Test
    fun blackImageIsTooDarkNotBlurry() {
        val q = PhotoQuality.measure(image(40, 30) { _, _ -> 5 }, 40, 30)
        assertTrue(q.tooDark)
        assertFalse(q.blurry)
    }

    @Test
    fun checkerboardIsSharpAndOk() {
        val q = PhotoQuality.measure(image(40, 30) { x, y -> if ((x / 2 + y / 2) % 2 == 0) 30 else 220 }, 40, 30)
        assertTrue(q.sharpness > PhotoQuality.BLURRY_BELOW * 10, "sharpness ${q.sharpness}")
        assertTrue(q.ok)
    }

    @Test
    fun lumaFromArgbWeighsGreenMost() {
        val luma = PhotoQuality.lumaFromArgb(intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFFFFFFFF.toInt()))
        assertTrue(luma[1] > luma[0])
        assertTrue(luma[2] == 255)
    }

    private val tv = Item(
        id = "1", roomId = "r", categoryKey = "tv", name = "Living room TV",
        values = mapOf("brand" to FieldValue.user("Samsung"), "serial_number" to FieldValue.user("AB-123-XY")),
    )

    @Test
    fun searchMatchesEveryWordAcrossFields() {
        assertTrue(ItemSearch.matches(tv, "samsung tv"))
        assertTrue(ItemSearch.matches(tv, "  "))
        assertFalse(ItemSearch.matches(tv, "samsung fridge"))
    }

    @Test
    fun searchUsesRoomAndCategoryNames() {
        assertTrue(ItemSearch.matches(tv, "bedroom television", alsoSearch = listOf("Bedroom 2", "Television")))
        assertFalse(ItemSearch.matches(tv, "kitchen", alsoSearch = listOf("Bedroom 2", "Television")))
    }

    @Test
    fun searchIgnoresDashesInSerials() {
        assertTrue(ItemSearch.matches(tv, "ab123"))
        assertTrue(ItemSearch.matches(tv, "AB 123 XY"))
    }
}
