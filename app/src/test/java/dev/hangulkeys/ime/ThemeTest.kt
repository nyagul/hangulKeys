package dev.hangulkeys.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    @Test
    fun idsAreUniqueAndDefaultExists() {
        assertEquals(Theme.ALL.size, Theme.ALL.map { it.id }.toSet().size)
        assertEquals(Theme.DEFAULT_ID, Theme.byId(null).id)
        assertEquals(Theme.DEFAULT_ID, Theme.byId("없는 테마").id)
        assertEquals("light", Theme.byId("light").id)
    }

    @Test
    fun contrastFormula() {
        assertEquals(21.0, Theme.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(1.0, Theme.contrast(0xFF123456.toInt(), 0xFF123456.toInt()), 0.001)
    }

    @Test
    fun everyThemeIsReadable() {
        for (t in Theme.ALL) {
            fun check(what: String, a: Int, b: Int, min: Double) =
                assertTrue("${t.id}: $what 대비 ${"%.2f".format(Theme.contrast(a, b))} < $min", Theme.contrast(a, b) >= min)
            check("글자/키", t.text, t.key, 7.0)
            check("글자/바탕", t.text, t.bg, 7.0)
            check("글자/구분 키", t.text, t.keyAlt, 4.5)
            check("강조 위 글자", t.onAccent, t.accent, 4.5)
            check("한영 글자/키", t.accent, t.key, 3.0)
            check("흐린 표시/키", t.muted, t.key, 2.5)
            check("잠금 점/키", t.lock, t.key, 3.0)
            check("쉬프트 한 번/키", t.shiftOnce, t.key, 4.5)
            check("쉬프트 고정/키", t.shiftLock, t.key, 4.5)
            check("쉬프트 한 번/꺼짐", t.shiftOnce, t.muted, 1.5)
            check("쉬프트 고정/꺼짐", t.shiftLock, t.muted, 1.5)
            assertNotEquals("${t.id}: 쉬프트 한 번과 고정의 색이 같음", t.shiftOnce, t.shiftLock)
            assertNotEquals("${t.id}: 쉬프트 꺼짐과 한 번의 색이 같음", t.muted, t.shiftOnce)
            assertNotEquals("${t.id}: 잠금 점과 커서 점의 색이 같음", t.lock, t.accent)
        }
    }
}
