package dev.hangulkeys.ime

import dev.hangulkeys.ime.hangul.DanmoeumInput
import dev.hangulkeys.ime.hangul.HangulAutomaton
import dev.hangulkeys.ime.hangul.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HangulInputTest {

    /**
     * QWERTY 키 순서를 입력해 결과 문자열을 만든다.
     * 대문자는 쉬프트, '<'는 지우기, ' '는 스페이스, '_'는 연타가 끊길 만큼의 쉼.
     */
    private fun type(keys: String, danmoeum: Boolean = false): String {
        val automaton = HangulAutomaton()
        val input = DanmoeumInput(automaton).apply { enabled = danmoeum; doubleTapMs = 400 }
        val text = StringBuilder()
        var time = 0L
        for (k in keys) {
            time += 100
            when (k) {
                '_' -> time += 1000
                ' ' -> { text.append(automaton.flush()).append(' '); input.breakSequence() }
                '<' -> { input.breakSequence(); if (!automaton.backspace() && text.isNotEmpty()) text.setLength(text.length - 1) }
                else -> text.append(input.input(Layouts.jamo(k.lowercaseChar(), k.isUpperCase()), time))
            }
        }
        return text.toString() + automaton.composing()
    }

    @Test fun basicSyllables() {
        assertEquals("안녕 하세요", type("dkssud gktpdy"))
        assertEquals("한글", type("gksrmf"))
    }

    @Test fun jongMovesToNextSyllable() {
        assertEquals("닭고기", type("ekfrrhrl"))
        assertEquals("값이", type("rkqtdl"))
        assertEquals("앉아", type("dkswdk"))
    }

    @Test fun compoundVowels() {
        assertEquals("와 웰 의 괴", type("dhk dnpf dml rhl"))
    }

    @Test fun shiftedJamo() {
        assertEquals("까싸", type("RkTk"))
        assertEquals("얘 예", type("dO dP"))
        assertEquals("있다", type("dlTek"))
    }

    @Test fun backspaceRemovesOneJamo() {
        assertEquals("갑", type("rkqt<"))
        assertEquals("가", type("rkqt<<"))
        assertEquals("ㄱ", type("rkqt<<<"))
        assertEquals("", type("rkqt<<<<"))
        assertEquals("오", type("dhk<"))
    }

    @Test fun backspaceWhenNotComposing() {
        assertFalse(HangulAutomaton().backspace())
        assertEquals("가", type("rk sk<<<"))
    }

    @Test fun loneJamo() {
        assertEquals("ㅋㅋㅋ", type("zzz"))
        assertEquals("ㅏㅏ", type("kk"))
        assertEquals("ㅠㅠ", type("bb"))
    }

    @Test fun danmoeumDoubleConsonants() {
        assertEquals("까", type("rrk", danmoeum = true))
        assertEquals("있다", type("dlttek", danmoeum = true))
        assertEquals("이따", type("dleek", danmoeum = true))
        assertEquals("가까", type("rkrrk", danmoeum = true))
        assertEquals("갈까", type("rkfrrk", danmoeum = true))
        assertEquals("아빠", type("dkqqk", danmoeum = true))
        assertEquals("짜", type("wwk", danmoeum = true))
    }

    @Test fun danmoeumPauseKeepsConsonantsSeparate() {
        assertEquals("국가", type("rnr_rk", danmoeum = true))
        assertEquals("각각", type("rkr_rkr", danmoeum = true))
        assertEquals("구까", type("rnrrk", danmoeum = true))
    }

    @Test fun danmoeumDoubleVowels() {
        assertEquals("야", type("dkk", danmoeum = true))
        assertEquals("여", type("djj", danmoeum = true))
        assertEquals("요", type("dhh", danmoeum = true))
        assertEquals("유", type("dnn", danmoeum = true))
        assertEquals("얘 예", type("doo dpp", danmoeum = true))
        assertEquals("야", type("dk_k", danmoeum = true))
    }

    @Test fun danmoeumKeepsDirectKeysAndShift() {
        assertEquals("야구", type("dirn", danmoeum = true))
        assertEquals("까", type("Rk", danmoeum = true))
        assertEquals("안녕하세요", type("dkssjjdgktpdhh", danmoeum = true))
    }

    @Test fun danmoeumThirdPressStartsOver() {
        assertEquals("ㄲㄱ", type("rrr", danmoeum = true))
        assertEquals("야ㅏ", type("dkkk", danmoeum = true))
    }

    @Test fun danmoeumOffLeavesRepeatsAlone() {
        assertEquals("ㄱ가", type("rrk"))
        assertEquals("아ㅏ", type("dkk"))
    }
}
