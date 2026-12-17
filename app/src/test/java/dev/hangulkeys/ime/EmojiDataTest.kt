package dev.hangulkeys.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmojiDataTest {

    private val sample = EmojiData.parse(
        """
        # 표정
        😀 웃음 미소 smile
        😭 울음 엉엉 cry
        # 음식
        🍚 밥 쌀밥 rice
        🍙 주먹밥 삼각김밥 onigiri
        """.trimIndent(),
    )

    @Test fun parsesCategories() {
        assertEquals(listOf("표정", "음식"), sample.categories.map { it.name })
        assertEquals(listOf("😀", "😭"), sample.categories[0].items.map { it.emoji })
    }

    @Test fun searchMatchesKoreanAndEnglish() {
        assertEquals(listOf("😀"), sample.search("웃"))
        assertEquals(listOf("😀"), sample.search("SMILE"))
        assertEquals(listOf("😭"), sample.search("엉엉"))
        assertEquals(emptyList<String>(), sample.search("없는말"))
        assertEquals(emptyList<String>(), sample.search("  "))
    }

    @Test fun prefixMatchesComeFirst() {
        assertEquals(listOf("🍚", "🍙"), sample.search("밥"))
    }

    @Test fun allWordsMustMatch() {
        assertEquals(listOf("🍙"), sample.search("밥 삼각"))
    }

    @Test fun bundledDataIsWellFormed() {
        val file = listOf("src/main/res/raw/emoji.txt", "app/src/main/res/raw/emoji.txt").map(::File).first { it.exists() }
        val data = EmojiData.parse(file.readText(Charsets.UTF_8))
        val all = data.categories.flatMap { it.items }
        assertTrue(data.categories.size >= 5)
        assertTrue(all.size >= 400)
        assertEquals(all.size, all.map { it.emoji }.toSet().size)
        assertTrue(all.all { it.keywords.isNotEmpty() })
        assertEquals("😀", data.search("웃음").first())
        assertTrue("🍻" in data.search("건배"))
    }
}
