package dev.hangulkeys.ime

import dev.hangulkeys.ime.TouchCursor.State
import org.junit.Assert.assertEquals
import org.junit.Test

class TouchCursorTest {

    private fun cursor() = TouchCursor().apply { stepSize = 10f }

    @Test fun swipeMovesCursorAfterArming() {
        val t = cursor()
        t.onDown(100f, 0)
        assertEquals(State.CURSOR, t.state)
        assertEquals(0, t.onMove(105f, 10))   // 작은 움직임은 무시
        assertEquals(0, t.onMove(116f, 20))   // 문턱을 넘는 순간에는 아직 움직이지 않음
        assertEquals(2, t.onMove(136f, 30))
        assertEquals(-3, t.onMove(106f, 40))
    }

    @Test fun keyPressLocksUntilFingerLiftsAndTouchesAgain() {
        val t = cursor()
        t.onDown(100f, 0)
        t.onKey(50)
        assertEquals(State.LOCKED, t.state)
        assertEquals(0, t.onMove(200f, 60))
        assertEquals(0, t.onMove(300f, 2000))  // 시간이 지나도 손을 떼지 않으면 잠금 유지
        t.onUp()
        assertEquals(State.IDLE, t.state)
        t.onDown(100f, 2100)
        assertEquals(State.CURSOR, t.state)
        t.onMove(116f, 2110)
        assertEquals(1, t.onMove(126f, 2120))
        t.onKey(2200)
        assertEquals(State.LOCKED, t.state)
        assertEquals(0, t.onMove(300f, 2210))
    }

    @Test fun timeUnlockOpensAfterDelay() {
        val t = cursor().apply { unlock = TouchCursor.Unlock.TIME; lockMs = 300 }
        t.onDown(100f, 0)
        t.onKey(50)
        assertEquals(0, t.onMove(150f, 100))
        assertEquals(State.LOCKED, t.state)
        assertEquals(0, t.onMove(150f, 400))   // 잠금이 풀리며 기준점을 새로 잡음
        assertEquals(State.CURSOR, t.state)
        t.onMove(166f, 410)
        assertEquals(2, t.onMove(186f, 420))
    }

    @Test fun lockCanBeDisabled() {
        val t = cursor().apply { lockEnabled = false }
        t.onDown(100f, 0)
        t.onKey(10)
        assertEquals(State.CURSOR, t.state)
    }

    @Test fun keyWithoutTrackedTouchIgnoresImmediateTouch() {
        val t = cursor()
        t.onKey(0)
        t.onDown(100f, 50)                      // 같은 손가락의 떨림으로 본다
        assertEquals(State.LOCKED, t.state)
        t.onUp()
        t.onDown(100f, 400)
        assertEquals(State.CURSOR, t.state)
    }

    @Test fun scrollEventsLockByTime() {
        val t = cursor()
        t.onKey(0)
        assertEquals(0, t.onScroll(2f, 100))
        assertEquals(2, t.onScroll(2f, 400))
        assertEquals(-1, t.onScroll(-1.5f, 410))
    }

    @Test fun arrowKeysAreBlockedWhileTyping() {
        val t = cursor().apply { lockMs = 400 }
        assertEquals(true, t.onArrowKey(0))        // 입력 전에는 통과
        t.onKey(1000)
        assertEquals(false, t.onArrowKey(1050))    // 키 입력 직후의 잘못된 쓸기
        assertEquals(false, t.onArrowKey(1300))
        assertEquals(false, t.onArrowKey(1600))    // 이어지는 쓸기는 잠금을 연장
        assertEquals(State.LOCKED, t.state)
        assertEquals(true, t.onArrowKey(2100))     // 멈췄다 다시 시작하면 통과
        assertEquals(State.CURSOR, t.state)
        assertEquals(true, t.onArrowKey(2150))
    }

    @Test fun arrowKeysWithTimeUnlockDoNotExtendLock() {
        val t = cursor().apply { lockMs = 400; unlock = TouchCursor.Unlock.TIME }
        t.onKey(1000)
        assertEquals(false, t.onArrowKey(1300))
        assertEquals(true, t.onArrowKey(1450))
    }

    @Test fun lockExpiresToIdle() {
        val t = cursor().apply { lockMs = 400 }
        t.onKey(1000)
        assertEquals(false, t.expire(1200))
        assertEquals(true, t.expire(1450))
        assertEquals(State.IDLE, t.state)
    }

    @Test fun verticalArrowsAreBlockedLonger() {
        val t = cursor().apply { lockMs = 400; lockMsVertical = 1000 }
        assertEquals(true, t.onArrowKey(0, vertical = true))      // 입력 전에는 통과
        t.onKey(1000)
        assertEquals(true, t.onArrowKey(1500))                    // 좌우는 0.4초 뒤 통과
        assertEquals(false, t.onArrowKey(1600, vertical = true))  // 위아래는 아직 막힘
        assertEquals(false, t.onArrowKey(2300, vertical = true))  // 막힌 쓸기가 잠금을 연장
        assertEquals(true, t.onArrowKey(3400, vertical = true))
    }

    @Test fun verticalArrowsCanBeAlwaysBlocked() {
        val t = cursor().apply { lockMsVertical = -1 }
        assertEquals(false, t.onArrowKey(0, vertical = true))
        assertEquals(true, t.onArrowKey(0))
        t.lockEnabled = false
        assertEquals(true, t.onArrowKey(10, vertical = true))
    }
}
