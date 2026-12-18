package dev.hangulkeys.ime

import android.content.SharedPreferences
import android.os.Build
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import dev.hangulkeys.ime.hangul.DanmoeumInput
import dev.hangulkeys.ime.hangul.HangulAutomaton
import dev.hangulkeys.ime.hangul.Layouts

/** 물리 키보드용 한글 입력기. 글자는 물리 키로 넣고, 화면에는 한 줄짜리 키 줄만 띄운다. */
class HangulKeysService : InputMethodService(), KeyBar.Host {

    private val automaton = HangulAutomaton()
    private val danmoeum = DanmoeumInput(automaton)
    private val touch = TouchCursor()
    private lateinit var prefs: Prefs
    private var bar: KeyBar? = null

    private var korean = true
    /** 0 꺼짐, 1 다음 한 글자만, 2 고정 */
    private var shift = 0
    private var numberMode = false
    private var phoneField = false
    private var passwordMode = false
    private var spaceDown = false
    private var spaceLongHandled = false
    private var barSignature: String? = null
    // 이모지 검색어. 물리 키 입력을 앱 대신 여기로 받는다.
    private val searchAutomaton = HangulAutomaton()
    private val searchInput = DanmoeumInput(searchAutomaton)
    private val searchText = StringBuilder()
    private val swallowedArrows = HashSet<Int>()
    private val handler = Handler(Looper.getMainLooper())
    private val expireTouch = Runnable { if (touch.expire(SystemClock.uptimeMillis())) refreshBar() }

    /** 설정 화면에서 값을 바꾸면 입력란을 다시 누르지 않아도 바로 반영한다. 최근 이모지 저장은 설정 변경이 아니다. */
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != "recent_emojis") {
            applyPrefs()
            syncBarVisibility()
            refreshBar()
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        prefs.register(prefsListener)
    }

    override fun onDestroy() {
        prefs.unregister(prefsListener)
        super.onDestroy()
    }

    // ---- 화면 키 줄 ----

    override fun onCreateInputView(): View {
        val b = KeyBar(this, this)
        bar = b
        barSignature = null
        b.setField(numberMode && prefs.numPad, phoneField)
        refreshBar()
        return b.root
    }

    /** 물리 키보드가 있어도 키 줄은 보여야 한다. */
    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return prefs.showBar || (numberMode && prefs.numPad)
    }

    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean = onEvaluateInputViewShown()

    /**
     * 이미 떠 있는 키 줄은 시스템이 알아서 내리지 않는다. 보여야 하는지를 다시 따져 내리거나 올린다.
     * 숫자 입력란에서는 키 줄 표시를 꺼도 숫자 키패드를 보여 준다.
     */
    private fun syncBarVisibility() {
        val wanted = prefs.showBar || (numberMode && prefs.numPad)
        if (!wanted) {
            if (isInputViewShown) requestHideSelf(0)
        } else if (!isInputViewShown && currentInputStarted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            requestShowSelf(0)
        }
        bar?.setField(numberMode && prefs.numPad, phoneField)
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        automaton.reset()
        danmoeum.breakSequence()
        val type = attribute?.inputType ?: InputType.TYPE_NULL
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        phoneField = cls == InputType.TYPE_CLASS_PHONE
        numberMode = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME
        passwordMode = cls == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        if (shift == 1) shift = 0
        applyPrefs()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        bar?.setField(numberMode && prefs.numPad, phoneField)
        refreshBar()
        // 떠 있는 채로 다른 입력란으로 옮겨 왔는데 여기서는 보일 필요가 없으면 내린다.
        if (!onEvaluateInputViewShown()) requestHideSelf(0)
    }

    override fun onFinishInput() {
        super.onFinishInput()
        automaton.reset()
        danmoeum.breakSequence()
    }

    /** 사용자가 화면을 눌러 커서를 옮기면 조합을 끝낸다. */
    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (automaton.isComposing && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            automaton.reset()
            danmoeum.breakSequence()
            currentInputConnection?.finishComposingText()
        }
        // 커서가 문장 첫머리로 가거나 벗어나면 자동 대문자 표시가 바뀐다.
        if (!korean || passwordMode) refreshBar()
    }

    private fun applyPrefs() {
        danmoeum.enabled = prefs.danmoeum
        danmoeum.doubleTapMs = prefs.doubleTapMs
        searchInput.enabled = danmoeum.enabled
        searchInput.doubleTapMs = danmoeum.doubleTapMs
        touch.lockEnabled = prefs.touchLock
        touch.unlock = if (prefs.unlockByTime) TouchCursor.Unlock.TIME else TouchCursor.Unlock.RETOUCH
        touch.lockMs = prefs.lockMs
        touch.lockMsVertical = prefs.lockMsVertical
    }

    private fun refreshBar() {
        val b = bar ?: return
        val dot = when {
            !prefs.touchCursor || !prefs.touchLock -> KeyBar.DOT_NONE
            touch.state == TouchCursor.State.LOCKED -> KeyBar.DOT_LOCK
            touch.state == TouchCursor.State.CURSOR -> KeyBar.DOT_CURSOR
            else -> KeyBar.DOT_NONE
        }
        val useKorean = korean && !passwordMode
        val mark = when {
            shift == 2 -> KeyBar.SHIFT_LOCK
            shift == 1 || (!useKorean && autoCapPending()) -> KeyBar.SHIFT_ONCE
            else -> KeyBar.SHIFT_OFF
        }
        val keys = prefs.barKeys
        val height = prefs.barHeightPercent
        val rows = prefs.emojiRows
        val theme = prefs.theme
        val signature = "$useKorean/$mark/$dot/$keys/$height/$rows/${theme.id}"
        if (signature == barSignature) return
        barSignature = signature
        b.update(useKorean, mark, dot, keys, height, rows, theme)
    }

    /** 영문 모드에서 다음 글자가 자동으로 대문자가 될 자리인지. */
    private fun autoCapPending(): Boolean {
        if (!prefs.autoCap || passwordMode || numberMode) return false
        val info = currentInputEditorInfo ?: return false
        if (info.inputType == InputType.TYPE_NULL) return false
        val ic = currentInputConnection ?: return false
        return ic.getCursorCapsMode(info.inputType) != 0
    }

    // ---- 물리 키 ----

    private fun editing(): Boolean {
        val info = currentInputEditorInfo
        return currentInputConnection != null && info != null && info.inputType != InputType.TYPE_NULL
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!editing()) return super.onKeyDown(keyCode, event)
        if (bar?.searching == true) {
            val handled = onSearchKey(keyCode, event)
            if (handled != null) return handled
        }
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            finishComposing()
            return super.onKeyDown(keyCode, event)
        }
        if (isTouchArrow(keyCode, event)) return onTouchArrow(keyCode, event)
        if (!KeyEvent.isModifierKey(keyCode)) noteKeyForTouch(event.eventTime)

        return when {
            keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> onLetter(keyCode, event)
            keyCode == KeyEvent.KEYCODE_SPACE -> onSpaceDown(keyCode, event)
            keyCode == KeyEvent.KEYCODE_DEL -> {
                danmoeum.breakSequence()
                if (automaton.backspace()) {
                    updateComposing("")
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            keyCode == KeyEvent.KEYCODE_LANGUAGE_SWITCH || keyCode == KeyEvent.KEYCODE_KANA || keyCode == KeyEvent.KEYCODE_EISU -> {
                if (event.repeatCount == 0) toggleLang()
                true
            }
            KeyEvent.isModifierKey(keyCode) -> super.onKeyDown(keyCode, event)
            else -> {
                // 엔터, 방향키, 숫자·기호 키 등: 조합을 끝내고 앱에 그대로 넘긴다.
                finishComposing()
                super.onKeyDown(keyCode, event)
            }
        }
    }

    private fun onLetter(keyCode: Int, event: KeyEvent): Boolean {
        if (numberMode) return super.onKeyDown(keyCode, event)
        val ic = currentInputConnection ?: return false
        val key = 'a' + (keyCode - KeyEvent.KEYCODE_A)
        val useKorean = korean && !passwordMode
        if (event.repeatCount > 0) {
            // 글자 키는 자동 반복하지 않는다. 길게 누르기 설정이 켜져 있으면 한 번만 쌍자음·대문자로 바꾼다.
            if (event.repeatCount == 1 && prefs.longPressDouble) longPressUpgrade(key, useKorean)
            return true
        }
        val shiftKey = shift > 0 || event.isShiftPressed
        if (useKorean) {
            val commit = danmoeum.input(Layouts.jamo(key, shiftKey), event.eventTime)
            updateComposing(commit)
        } else {
            finishComposing()
            val info = currentInputEditorInfo
            val caps = shiftKey || event.isCapsLockOn ||
                (prefs.autoCap && !passwordMode && info != null && ic.getCursorCapsMode(info.inputType) != 0)
            ic.commitText((if (caps) key.uppercaseChar() else key).toString(), 1)
        }
        if (shift == 1) {
            shift = 0
            refreshBar()
        }
        return true
    }

    private fun longPressUpgrade(key: Char, useKorean: Boolean) {
        val ic = currentInputConnection ?: return
        if (useKorean) {
            val commit = automaton.doubleLast(Layouts.jamo(key, false)) ?: return
            danmoeum.breakSequence()
            updateComposing(commit)
        } else {
            val before = ic.getTextBeforeCursor(1, 0)
            if (before != null && before.length == 1 && before[0] == key) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1, 0)
                ic.commitText(key.uppercaseChar().toString(), 1)
                ic.endBatchEdit()
            }
        }
    }

    private fun onSpaceDown(keyCode: Int, event: KeyEvent): Boolean {
        if (numberMode) return super.onKeyDown(keyCode, event)
        if (event.isShiftPressed) {
            if (event.repeatCount == 0) toggleLang()
            return true
        }
        if (prefs.spaceLongLang) {
            // 길게 누르면 한영 전환이므로, 스페이스는 키를 뗄 때 입력한다.
            if (event.repeatCount == 0) {
                spaceDown = true
                spaceLongHandled = false
                event.startTracking()
            }
            return true
        }
        commitSpace()
        return true
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_SPACE && spaceDown) {
            spaceLongHandled = true
            toggleLang()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (swallowedArrows.remove(keyCode)) return true
        if (keyCode == KeyEvent.KEYCODE_SPACE && spaceDown) {
            spaceDown = false
            if (!spaceLongHandled && !event.isCanceled && editing()) commitSpace()
            spaceLongHandled = false
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun commitSpace() {
        val ic = currentInputConnection ?: return
        finishComposing()
        if (prefs.doubleSpacePeriod && !passwordMode) {
            val before = ic.getTextBeforeCursor(2, 0)
            if (before != null && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
                ic.endBatchEdit()
                return
            }
        }
        ic.commitText(" ", 1)
    }

    private fun toggleLang() {
        finishComposing()
        korean = !korean
        refreshBar()
    }

    /** 확정된 글자를 넣고, 조합 중인 글자를 밑줄 상태로 다시 그린다. */
    private fun updateComposing(commit: String) {
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        if (commit.isNotEmpty()) ic.commitText(commit, 1)
        ic.setComposingText(automaton.composing(), 1)
        ic.endBatchEdit()
    }

    private fun finishComposing() {
        danmoeum.breakSequence()
        if (automaton.isComposing) {
            automaton.reset()
            currentInputConnection?.finishComposingText()
        }
    }

    // ---- 화면 키 줄에서 온 입력 ----

    override fun onBarToggleLang() = toggleLang()

    override fun onBarToggleShift() {
        shift = if (prefs.shiftLock) (shift + 1) % 3 else if (shift == 0) 1 else 0
        refreshBar()
    }

    override fun onBarText(text: String) {
        val ic = currentInputConnection ?: return
        finishComposing()
        ic.commitText(text, 1)
    }

    override fun onBarBackspace() {
        danmoeum.breakSequence()
        if (automaton.backspace()) updateComposing("") else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
    }

    override fun onBarEmoji(emoji: String) {
        onBarText(emoji)
        prefs.recentEmojis = (listOf(emoji) + prefs.recentEmojis.filter { it != emoji }).take(MAX_RECENT_EMOJIS)
    }

    override fun recentEmojis(): List<String> = prefs.recentEmojis

    override fun onBarSearchChanged(active: Boolean) {
        searchText.setLength(0)
        searchAutomaton.reset()
        searchInput.breakSequence()
        if (active) finishComposing()
    }

    /** 이모지 검색 중의 물리 키 처리. 검색과 무관한 키면 null을 돌려 평소대로 처리하게 한다. */
    private fun onSearchKey(keyCode: Int, event: KeyEvent): Boolean? {
        val b = bar ?: return null
        when {
            keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                if (event.repeatCount > 0) return true
                val key = 'a' + (keyCode - KeyEvent.KEYCODE_A)
                val shiftKey = shift > 0 || event.isShiftPressed
                if (korean) {
                    searchText.append(searchInput.input(Layouts.jamo(key, shiftKey), event.eventTime))
                } else {
                    searchText.append(searchAutomaton.flush()).append(key)
                    searchInput.breakSequence()
                }
                if (shift == 1) {
                    shift = 0
                    refreshBar()
                }
            }
            keyCode == KeyEvent.KEYCODE_SPACE -> {
                if (event.repeatCount > 0) return true
                searchInput.breakSequence()
                searchText.append(searchAutomaton.flush()).append(' ')
            }
            keyCode == KeyEvent.KEYCODE_DEL -> {
                searchInput.breakSequence()
                if (!searchAutomaton.backspace()) {
                    if (searchText.isEmpty()) {
                        b.stopSearch()
                        return true
                    }
                    searchText.setLength(searchText.offsetByCodePoints(searchText.length, -1))
                }
            }
            keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (event.repeatCount == 0) b.firstResult()?.let { onBarEmoji(it) }
                return true
            }
            keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_BACK -> {
                b.stopSearch()
                return true
            }
            isTouchArrow(keyCode, event) -> {
                swallowedArrows.add(keyCode)
                return true
            }
            KeyEvent.isModifierKey(keyCode) -> return null
            else -> {
                b.stopSearch()
                return null
            }
        }
        b.setQuery(searchText.toString() + searchAutomaton.composing())
        return true
    }

    override fun onBarFeedback(view: View) {
        if (prefs.vibrate) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (prefs.sound) (getSystemService(AUDIO_SERVICE) as AudioManager).playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD)
    }

    // ---- 터치 키보드: 쓸어서 커서 이동 ----

    private fun noteKeyForTouch(time: Long) {
        if (!prefs.touchCursor) return
        val before = touch.state
        touch.onKey(time)
        if (touch.state != before) refreshBar()
        scheduleExpire()
    }

    private fun scheduleExpire() {
        handler.removeCallbacks(expireTouch)
        handler.postDelayed(expireTouch, touch.lockMs + EXPIRE_MARGIN_MS)
    }

    /** 키보드 표면 쓸기를 방향키로 바꿔 보내는 기기(Q25의 touch_kbd 등)에서 온 방향키인지. */
    private fun isTouchArrow(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT && !isVerticalArrow(keyCode)) return false
        val device = event.device ?: return false
        return device.name == "touch_kbd" || device.supportsSource(InputDevice.SOURCE_TOUCHPAD)
    }

    /** 위아래 쓸기. 한 줄 입력란에서는 커서를 맨 앞·맨 뒤로 보내므로 좌우보다 오래 막는다. */
    private fun isVerticalArrow(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            keyCode == KeyEvent.KEYCODE_MOVE_HOME || keyCode == KeyEvent.KEYCODE_MOVE_END

    private fun onTouchArrow(keyCode: Int, event: KeyEvent): Boolean {
        if (prefs.touchDebug) Log.d(TAG, "touch arrow key=$keyCode state=${touch.state}")
        val before = touch.state
        val allowed = prefs.touchCursor && (!prefs.touchLock || touch.onArrowKey(event.eventTime, isVerticalArrow(keyCode)))
        if (touch.state != before) refreshBar()
        scheduleExpire()
        if (!allowed) {
            swallowedArrows.add(keyCode)
            return true
        }
        finishComposing()
        return super.onKeyDown(keyCode, event)
    }

    /**
     * 터치를 지원하는 물리 키보드가 터치패드로 보고하는 이벤트를 받는다.
     * 화면 터치(포인터 종류)는 입력기를 거치지 않으므로 여기 오지 않는다.
     */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!prefs.touchCursor || !editing()) return super.onGenericMotionEvent(event)
        if (prefs.touchDebug) {
            Log.d(TAG, "motion source=0x${Integer.toHexString(event.source)} action=${event.actionMasked} x=${event.x} y=${event.y}")
        }
        val before = touch.state
        val steps = when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val range = event.device?.getMotionRange(MotionEvent.AXIS_X, event.source)?.range ?: 0f
                touch.stepSize = (if (range > 0f) range else DEFAULT_TOUCH_WIDTH) / prefs.stepsPerWidth
                touch.onDown(event.x, event.eventTime)
                0
            }
            MotionEvent.ACTION_MOVE -> touch.onMove(event.x, event.eventTime)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touch.onUp()
                0
            }
            MotionEvent.ACTION_SCROLL -> touch.onScroll(event.getAxisValue(MotionEvent.AXIS_HSCROLL), event.eventTime)
            else -> 0
        }
        if (steps != 0) moveCursor(steps)
        if (touch.state != before) refreshBar()
        return if (steps != 0) true else super.onGenericMotionEvent(event)
    }

    private fun moveCursor(steps: Int) {
        finishComposing()
        val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(code) }
    }

    private companion object {
        const val TAG = "HangulKeys"
        const val DEFAULT_TOUCH_WIDTH = 1000f
        const val EXPIRE_MARGIN_MS = 50L
        const val MAX_RECENT_EMOJIS = 24
    }
}
