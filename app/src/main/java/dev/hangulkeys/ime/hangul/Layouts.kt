package dev.hangulkeys.ime.hangul

/** QWERTY 글자 키와 두벌식 자모의 대응. 단모음 자판도 같은 배치를 쓰고 연타로 쌍자음을 만든다. */
object Layouts {
    private const val KEYS = "qwertyuiopasdfghjklzxcvbnm"
    private const val BASE = "ㅂㅈㄷㄱㅅㅛㅕㅑㅐㅔㅁㄴㅇㄹㅎㅗㅓㅏㅣㅋㅌㅊㅍㅠㅜㅡ"
    private val SHIFTED = mapOf('q' to 'ㅃ', 'w' to 'ㅉ', 'e' to 'ㄸ', 'r' to 'ㄲ', 't' to 'ㅆ', 'o' to 'ㅒ', 'p' to 'ㅖ')

    /** 소문자 [key]에 해당하는 자모. 글자 키가 아니면 [HangulAutomaton.NONE]. */
    fun jamo(key: Char, shift: Boolean): Char {
        val i = KEYS.indexOf(key)
        if (i < 0) return HangulAutomaton.NONE
        return if (shift) SHIFTED[key] ?: BASE[i] else BASE[i]
    }
}
