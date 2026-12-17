package dev.hangulkeys.ime.hangul

/**
 * 자모 입력에 단모음 자판 규칙을 얹는다.
 * - 같은 모음을 연달아 누르면 ㅑㅕㅛㅠㅒㅖ가 된다(같은 모음이 이어지는 한국어 음절은 없으므로 시간 제한 없음).
 * - 같은 자음을 [doubleTapMs] 안에 연달아 누르면 쌍자음이 된다. 그보다 늦으면 따로 입력된다("국가").
 */
class DanmoeumInput(private val automaton: HangulAutomaton) {
    var enabled = false
    var doubleTapMs = 400L

    private var lastJamo = HangulAutomaton.NONE
    private var lastTime = 0L

    /** 다른 키 입력, 삭제, 커서 이동 등으로 연타가 끊겼을 때 부른다. */
    fun breakSequence() {
        lastJamo = HangulAutomaton.NONE
    }

    /** 자모를 입력하고, 확정되어 밀려난 글자를 돌려준다. */
    fun input(j: Char, timeMs: Long): String {
        if (enabled) {
            val repeat = j == lastJamo && (HangulAutomaton.isVowel(j) || timeMs - lastTime <= doubleTapMs)
            if (repeat) {
                val out = automaton.doubleLast(j)
                if (out != null) {
                    lastJamo = HangulAutomaton.NONE
                    return out
                }
            }
        }
        lastJamo = j
        lastTime = timeMs
        return automaton.input(j)
    }
}
