package dev.hangulkeys.ime

import kotlin.math.abs

/**
 * 터치를 지원하는 물리 키보드의 커서 이동 상태 기계. Android에 의존하지 않는다.
 *
 * - 키를 누르면 LOCKED: 손가락이 키보드에 닿아 있어도 쓸기를 무시한다.
 * - 손을 떼면 IDLE, 다시 대면 CURSOR: 좌우로 쓸어 커서를 옮긴다.
 * - 키를 누르면 다시 LOCKED.
 */
class TouchCursor {
    enum class State { IDLE, LOCKED, CURSOR }
    enum class Unlock { RETOUCH, TIME }

    var state = State.IDLE
        private set

    /** 커서 한 칸에 해당하는 이동 거리(터치 좌표 단위). */
    var stepSize = 40f
    var lockEnabled = true
    var unlock = Unlock.RETOUCH
    var lockMs = 300L
    /** 위아래 쓸기(줄 이동, 한 줄 입력란에서는 맨 앞·맨 뒤 이동)의 잠금 시간. 음수면 항상 막는다. */
    var lockMsVertical = 1000L

    private var down = false
    private var liftNeeded = false
    private var keyTime = 0L
    private var lastX = 0f
    private var acc = 0f
    private var armed = false
    private var scrollAcc = 0f
    private var lastActivity = 0L
    private var typed = false

    fun onKey(now: Long) {
        if (!lockEnabled) return
        state = State.LOCKED
        keyTime = now
        lastActivity = now
        typed = true
        liftNeeded = down
        acc = 0f
        scrollAcc = 0f
    }

    fun onDown(x: Float, now: Long) {
        down = true
        if (state == State.LOCKED) {
            val elapsed = now - keyTime
            val open = when (unlock) {
                Unlock.TIME -> elapsed >= lockMs
                // 키를 누를 때 터치가 잡히지 않는 기기: 새 터치로 보되, 같은 손가락의 떨림은 거른다.
                Unlock.RETOUCH -> !liftNeeded && elapsed >= SETTLE_MS
            }
            if (!open) return
        }
        begin(x)
    }

    /** 커서를 옮길 칸 수를 돌려준다. 음수는 왼쪽. */
    fun onMove(x: Float, now: Long): Int {
        if (state == State.LOCKED) {
            if (unlock == Unlock.TIME && now - keyTime >= lockMs) begin(x)
            return 0
        }
        if (state == State.IDLE) {
            begin(x)
            return 0
        }
        acc += x - lastX
        lastX = x
        if (!armed) {
            // 키를 누르려고 손가락을 올릴 때의 작은 움직임으로는 커서가 움직이지 않게 한다.
            if (abs(acc) < stepSize * ARM_STEPS) return 0
            armed = true
            acc = 0f
            return 0
        }
        val steps = (acc / stepSize).toInt()
        acc -= steps * stepSize
        return steps
    }

    fun onUp() {
        down = false
        liftNeeded = false
        if (state == State.LOCKED) {
            if (unlock == Unlock.RETOUCH) state = State.IDLE
        } else {
            state = State.IDLE
        }
    }

    /** 터치 대신 가로 스크롤 이벤트를 보내는 기기용. 손을 뗐는지 알 수 없어 시간으로만 잠근다. */
    fun onScroll(amount: Float, now: Long): Int {
        if (state == State.LOCKED) {
            if (now - keyTime < lockMs) return 0
            state = State.IDLE
        }
        scrollAcc += amount
        val steps = scrollAcc.toInt()
        scrollAcc -= steps
        return steps
    }

    /**
     * 쓸기를 방향키로 바꿔 보내는 기기용(터치 좌표를 볼 수 없다). 방향키를 통과시켜도 되면 true.
     * 키 입력 뒤 [lockMs] 동안은 막는다. RETOUCH에서는 막힌 방향키가 잠금을 연장하므로,
     * 이어지는 쓸기는 한 번 멈췄다 다시 시작해야 통과한다.
     */
    fun onArrowKey(now: Long, vertical: Boolean = false): Boolean {
        if (lockEnabled) {
            if (vertical && lockMsVertical < 0) return false
            // 위아래는 상태와 상관없이 마지막 키 입력(또는 막힌 쓸기)부터 따로 잰다.
            val limit = if (vertical) lockMsVertical else lockMs
            if (typed && (vertical || state == State.LOCKED)) {
                val since = now - (if (unlock == Unlock.RETOUCH) lastActivity else keyTime)
                if (since < limit) {
                    lastActivity = now
                    return false
                }
            }
        }
        state = State.CURSOR
        return true
    }

    /** 잠금 시간이 지났으면 대기 상태로 돌린다. 상태가 바뀌면 true. */
    fun expire(now: Long): Boolean {
        if (state == State.IDLE) return false
        if (state == State.LOCKED && (down || now - lastActivity < lockMs)) return false
        if (state == State.CURSOR && down) return false
        state = State.IDLE
        return true
    }

    private fun begin(x: Float) {
        state = State.CURSOR
        lastX = x
        acc = 0f
        armed = false
    }

    private companion object {
        const val SETTLE_MS = 150L
        const val ARM_STEPS = 1.5f
    }
}
