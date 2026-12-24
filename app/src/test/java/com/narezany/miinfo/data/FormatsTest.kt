package com.narezany.miinfo.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatsTest {
    @Test
    fun bytesUsesBinaryUnits() {
        assertEquals("0 Б", Formats.bytes(0))
        assertEquals("512 Б", Formats.bytes(512))
        assertEquals("1 КБ", Formats.bytes(1024))
        assertEquals("1,5 КБ", Formats.bytes(1536))
        assertEquals("1 ГБ", Formats.bytes(1024L * 1024L * 1024L))
        assertEquals("2,5 ГБ", Formats.bytes((2.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun frequencySwitchesUnits() {
        assertEquals("—", Formats.freq(null))
        assertEquals("—", Formats.freq(0))
        assertEquals("800 МГц", Formats.freq(800_000))
        assertEquals("1,8 ГГц", Formats.freq(1_804_800))
        assertEquals("3,2 ГГц", Formats.freq(3_200_000))
    }

    @Test
    fun durationUsesTwoLargestUnits() {
        assertEquals("0 с", Formats.duration(0))
        assertEquals("45 с", Formats.duration(45_000))
        assertEquals("2 мин", Formats.duration(125_000))
        assertEquals("3 ч 12 мин", Formats.duration((3 * 3600 + 12 * 60 + 5) * 1000L))
        assertEquals("2 д 4 ч", Formats.duration((2 * 86400 + 4 * 3600 + 10 * 60) * 1000L))
    }

    @Test
    fun russianPlurals() {
        assertEquals("ядро", Formats.plural(1, "ядро", "ядра", "ядер"))
        assertEquals("ядра", Formats.plural(3, "ядро", "ядра", "ядер"))
        assertEquals("ядер", Formats.plural(5, "ядро", "ядра", "ядер"))
        assertEquals("ядер", Formats.plural(11, "ядро", "ядра", "ядер"))
        assertEquals("ядра", Formats.plural(22, "ядро", "ядра", "ядер"))
    }

    @Test
    fun parsesCpuLists() {
        assertEquals(listOf(0, 1, 2, 3, 6, 7), Formats.parseCpuList("0-3,6-7"))
        assertEquals(listOf(0, 1, 2, 3), Formats.parseCpuList("0-3\n"))
        assertEquals(listOf(4), Formats.parseCpuList("4"))
        assertEquals(emptyList<Int>(), Formats.parseCpuList(null))
        assertEquals(emptyList<Int>(), Formats.parseCpuList("7-2"))
    }

    @Test
    fun decodesGlesAndVulkanVersions() {
        assertEquals("3.2", Formats.decodeGlEsVersion(0x00030002))
        assertEquals("—", Formats.decodeGlEsVersion(0))
        assertEquals("1.3.0", Formats.decodeVulkanVersion((1 shl 22) or (3 shl 12)))
        assertEquals(null, Formats.decodeVulkanVersion(0))
    }

    @Test
    fun percentClampsToRange() {
        assertEquals(0.5f, Formats.percent(5, 10), 0.0001f)
        assertEquals(0f, Formats.percent(5, 0), 0.0001f)
        assertEquals(1f, Formats.percent(20, 10), 0.0001f)
        assertEquals(43, Formats.roundPercent(3, 7))
    }
}
