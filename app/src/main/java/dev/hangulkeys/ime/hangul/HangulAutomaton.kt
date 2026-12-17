package dev.hangulkeys.ime.hangul

/**
 * 한글 조합기. 호환 자모(ㄱ, ㅏ 등)를 하나씩 받아 음절을 조합한다.
 * Android에 의존하지 않으므로 JVM 단위 테스트로 검증할 수 있다.
 */
class HangulAutomaton {
    private var cho = NONE
    private var jung = NONE
    private var jong = NONE

    val isComposing: Boolean get() = cho != NONE || jung != NONE

    /** 지금 조합 중인 글자. 없으면 빈 문자열. */
    fun composing(): String = when {
        cho != NONE && jung != NONE -> {
            val t = if (jong != NONE) JONG.indexOf(jong) else 0
            (0xAC00 + (CHO.indexOf(cho) * 21 + JUNG.indexOf(jung)) * 28 + t).toChar().toString()
        }
        cho != NONE -> cho.toString()
        jung != NONE -> jung.toString()
        else -> ""
    }

    fun reset() {
        cho = NONE
        jung = NONE
        jong = NONE
    }

    /** 조합을 끝내고 그 글자를 돌려준다. */
    fun flush(): String {
        val s = composing()
        reset()
        return s
    }

    /** 자모 하나를 입력한다. 확정되어 밀려난 글자를 돌려준다(없으면 빈 문자열). */
    fun input(j: Char): String {
        val out = StringBuilder()
        if (isVowel(j)) {
            if (jong != NONE) {
                // 받침이 다음 글자의 초성으로 넘어간다. 겹받침이면 뒤쪽 자음만 넘어간다.
                val sp = split(JONG_COMBO, jong)
                val next = sp?.second ?: jong
                jong = sp?.first ?: NONE
                out.append(flush())
                cho = next
                jung = j
            } else if (jung != NONE) {
                val combined = VOWEL_COMBO["$jung$j"]
                if (combined != null) {
                    jung = combined
                } else {
                    out.append(flush())
                    jung = j
                }
            } else {
                jung = j
            }
            return out.toString()
        }
        if (cho != NONE && jung != NONE && jong == NONE && isJong(j)) {
            jong = j
        } else if (cho != NONE && jung != NONE && jong != NONE && JONG_COMBO["$jong$j"] != null) {
            jong = JONG_COMBO.getValue("$jong$j")
        } else {
            out.append(flush())
            cho = j
        }
        return out.toString()
    }

    /** 조합 중이면 자모 하나를 지우고 true. 조합 중이 아니면 false. */
    fun backspace(): Boolean {
        if (!isComposing) return false
        if (jong != NONE) {
            jong = split(JONG_COMBO, jong)?.first ?: NONE
        } else if (jung != NONE) {
            jung = split(VOWEL_COMBO, jung)?.first ?: NONE
        } else {
            cho = NONE
        }
        return true
    }

    /**
     * 단모음 자판·길게 누르기용. 방금 입력한 자모 [j]를 쌍자음이나 ㅑㅕㅛㅠㅒㅖ로 바꾼다.
     * 바꿀 수 있으면 확정되어 밀려난 글자(없으면 빈 문자열)를, 바꿀 수 없으면 null을 돌려준다.
     */
    fun doubleLast(j: Char): String? {
        val to = DOUBLE[j] ?: return null
        if (isVowel(j)) {
            if (jong == NONE && jung == j) {
                jung = to
                return ""
            }
            return null
        }
        if (jong != NONE) {
            if (jong == j) {
                if (isJong(to)) {
                    jong = to
                    return ""
                }
                jong = NONE
                val out = flush()
                cho = to
                return out
            }
            val sp = split(JONG_COMBO, jong)
            if (sp != null && sp.second == j) {
                jong = sp.first
                val out = flush()
                cho = to
                return out
            }
            return null
        }
        if (jung == NONE && cho == j) {
            cho = to
            return ""
        }
        return null
    }

    private fun split(map: Map<String, Char>, value: Char): Pair<Char, Char>? {
        for ((k, v) in map) if (v == value) return Pair(k[0], k[1])
        return null
    }

    companion object {
        const val NONE = '\u0000'
        const val CHO = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
        const val JUNG = "ㅏㅐㅑㅒㅓㅔㅕㅖㅗㅘㅙㅚㅛㅜㅝㅞㅟㅠㅡㅢㅣ"
        const val JONG = " ㄱㄲㄳㄴㄵㄶㄷㄹㄺㄻㄼㄽㄾㄿㅀㅁㅂㅄㅅㅆㅇㅈㅊㅋㅌㅍㅎ"

        val VOWEL_COMBO: Map<String, Char> = mapOf(
            "ㅗㅏ" to 'ㅘ', "ㅗㅐ" to 'ㅙ', "ㅗㅣ" to 'ㅚ', "ㅜㅓ" to 'ㅝ',
            "ㅜㅔ" to 'ㅞ', "ㅜㅣ" to 'ㅟ', "ㅡㅣ" to 'ㅢ',
        )
        val JONG_COMBO: Map<String, Char> = mapOf(
            "ㄱㅅ" to 'ㄳ', "ㄴㅈ" to 'ㄵ', "ㄴㅎ" to 'ㄶ', "ㄹㄱ" to 'ㄺ', "ㄹㅁ" to 'ㄻ', "ㄹㅂ" to 'ㄼ',
            "ㄹㅅ" to 'ㄽ', "ㄹㅌ" to 'ㄾ', "ㄹㅍ" to 'ㄿ', "ㄹㅎ" to 'ㅀ', "ㅂㅅ" to 'ㅄ',
        )
        val DOUBLE: Map<Char, Char> = mapOf(
            'ㄱ' to 'ㄲ', 'ㄷ' to 'ㄸ', 'ㅂ' to 'ㅃ', 'ㅅ' to 'ㅆ', 'ㅈ' to 'ㅉ',
            'ㅏ' to 'ㅑ', 'ㅓ' to 'ㅕ', 'ㅗ' to 'ㅛ', 'ㅜ' to 'ㅠ', 'ㅐ' to 'ㅒ', 'ㅔ' to 'ㅖ',
        )

        fun isVowel(c: Char): Boolean = JUNG.indexOf(c) >= 0
        fun isJong(c: Char): Boolean = JONG.indexOf(c) > 0
    }
}
