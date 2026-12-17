package dev.hangulkeys.ime

import android.content.Context

/** 이모지 목록과 검색어. res/raw/emoji.txt 에서 읽는다. */
class EmojiData(val categories: List<Category>) {
    class Item(val emoji: String, val keywords: List<String>)
    class Category(val name: String, val items: List<Item>)

    /**
     * 검색어의 모든 낱말이 이모지의 검색어 중 하나에 들어 있으면 찾는다.
     * 검색어로 시작하는 것을 먼저 놓는다.
     */
    fun search(query: String, limit: Int = 80): List<String> {
        val tokens = query.lowercase().split(' ', '\t').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return emptyList()
        val starts = ArrayList<String>()
        val contains = ArrayList<String>()
        for (category in categories) {
            for (item in category.items) {
                if (!tokens.all { t -> item.keywords.any { it.contains(t) } }) continue
                if (item.keywords.any { it.startsWith(tokens[0]) }) starts.add(item.emoji) else contains.add(item.emoji)
            }
        }
        return (starts + contains).take(limit)
    }

    companion object {
        /** 형식: "# 분류 이름" 줄 뒤에 "이모지 검색어 검색어 ..." 줄들. */
        fun parse(text: String): EmojiData {
            val categories = ArrayList<Category>()
            var name = ""
            var items = ArrayList<Item>()
            fun close() {
                if (items.isNotEmpty()) categories.add(Category(name, items))
                items = ArrayList()
            }
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                if (line.startsWith("#")) {
                    close()
                    name = line.removePrefix("#").trim()
                    continue
                }
                val parts = line.split(' ').filter { it.isNotEmpty() }
                items.add(Item(parts[0], parts.drop(1)))
            }
            close()
            return EmojiData(categories)
        }

        fun load(context: Context): EmojiData =
            parse(context.resources.openRawResource(R.raw.emoji).bufferedReader(Charsets.UTF_8).use { it.readText() })
    }
}
