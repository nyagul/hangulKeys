package dev.hangulkeys.ime

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * 화면 아래 한 줄짜리 키 줄. 상태에 따라 세 가지 모습으로 바뀐다.
 * - 기본: 한영(터치 상태를 작은 점으로 표시), 쉬프트, 기호, 그리고 설정에서 고른 키들
 * - 기호: 숫자와 기호 10개씩 세 쪽
 * - 숫자 입력란: 3열 숫자 키패드
 */
class KeyBar(private val context: Context, private val host: Host) {

    interface Host {
        fun onBarToggleLang()
        fun onBarToggleShift()
        fun onBarText(text: String)
        fun onBarBackspace()
        fun onBarFeedback(view: View)
    }

    val root: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(COLOR_BG)
    }
    private val emojiPanel = GridLayout(context).apply { columnCount = 8 }
    private val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val numPad = GridLayout(context).apply { columnCount = 3 }

    private var korean = true
    private var shift = 0
    private var touchDot = DOT_NONE
    private var extraKeys: List<String> = DEFAULT_EXTRA_KEYS
    private var numberMode = false
    private var phoneField = false
    private var symPage = 0
    private var emojiOpen = false

    init {
        val pad = dp(6)
        emojiPanel.setPadding(pad, pad, pad, 0)
        row.setPadding(pad, pad, pad, pad)
        numPad.setPadding(dp(3), dp(3), dp(3), dp(3))
        root.addView(emojiPanel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(numPad, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        for (e in EMOJIS) emojiPanel.addView(key(e, COLOR_BG, COLOR_TEXT, 22f) { host.onBarText(e) }, gridParams(44, 0))
        rebuild()
    }

    /** 입력란이 바뀔 때 부른다. 기호 줄과 이모지 판은 닫는다. */
    fun setField(numberMode: Boolean, phoneField: Boolean) {
        this.numberMode = numberMode
        this.phoneField = phoneField
        symPage = 0
        emojiOpen = false
        rebuild()
    }

    /** [touchDot]은 DOT_NONE, DOT_LOCK, DOT_CURSOR 중 하나. [extraKeys]는 "emoji" 또는 입력할 문자. */
    fun update(korean: Boolean, shift: Int, touchDot: Int, extraKeys: List<String>) {
        this.korean = korean
        this.shift = shift
        this.touchDot = touchDot
        this.extraKeys = extraKeys
        if (KEY_EMOJI !in extraKeys) emojiOpen = false
        rebuild()
    }

    private fun rebuild() {
        emojiPanel.visibility = if (emojiOpen && !numberMode) View.VISIBLE else View.GONE
        row.visibility = if (numberMode) View.GONE else View.VISIBLE
        numPad.visibility = if (numberMode) View.VISIBLE else View.GONE
        if (numberMode) buildNumPad() else if (symPage > 0) buildSymbolRow() else buildMainRow()
    }

    private fun buildMainRow() {
        row.removeAllViews()
        val lang = key(if (korean) "한" else "A", COLOR_KEY, COLOR_ACCENT, 18f) { host.onBarToggleLang() }
        val dotColor = when (touchDot) {
            DOT_LOCK -> COLOR_LOCK_FG
            DOT_CURSOR -> COLOR_ACCENT
            else -> 0
        }
        if (dotColor != 0) lang.background = withDot(COLOR_KEY, dotColor)
        row.addView(lang, flexible())
        val shiftOn = shift > 0
        row.addView(
            key(if (shift == 2) "⇪" else "⇧", if (shiftOn) COLOR_ACCENT else COLOR_KEY, if (shiftOn) COLOR_ON_ACCENT else COLOR_TEXT, 20f) {
                host.onBarToggleShift()
            },
            flexible(),
        )
        row.addView(key("!#1", COLOR_KEY, COLOR_TEXT, 14f) { symPage = 1; emojiOpen = false; rebuild() }, flexible())
        for (k in extraKeys) {
            if (k == KEY_EMOJI) {
                row.addView(
                    key("☺", if (emojiOpen) COLOR_ACCENT else COLOR_KEY, if (emojiOpen) COLOR_ON_ACCENT else COLOR_TEXT, 22f) {
                        emojiOpen = !emojiOpen
                        rebuild()
                    },
                    flexible(),
                )
            } else {
                row.addView(key(k, COLOR_KEY, COLOR_TEXT, 20f) { host.onBarText(k) }, flexible())
            }
        }
    }

    /** 키 배경의 오른쪽 위에 작은 점을 얹는다. */
    private fun withDot(bg: Int, dot: Int): Drawable {
        val base = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(bg)
        }
        val mark = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(dot)
        }
        return LayerDrawable(arrayOf<Drawable>(base, mark)).apply {
            setLayerSize(1, dp(6), dp(6))
            setLayerGravity(1, Gravity.TOP or Gravity.END)
            setLayerInsetTop(1, dp(5))
            setLayerInsetEnd(1, dp(5))
        }
    }

    private fun buildSymbolRow() {
        row.removeAllViews()
        row.addView(key("$symPage/${SYMBOL_PAGES.size}", COLOR_ACCENT, COLOR_ON_ACCENT, 14f) {
            symPage = (symPage + 1) % (SYMBOL_PAGES.size + 1)
            rebuild()
        }, fixed())
        for (c in SYMBOL_PAGES[symPage - 1]) {
            val s = c.toString()
            val lp = LinearLayout.LayoutParams(0, dp(KEY_HEIGHT), 1f).apply { marginEnd = dp(3) }
            row.addView(key(s, COLOR_KEY, COLOR_TEXT, 19f) { host.onBarText(s) }, lp)
        }
    }

    private fun buildNumPad() {
        numPad.removeAllViews()
        val extra = if (phoneField) "-" else "."
        for (s in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", extra, "0")) {
            numPad.addView(key(s, COLOR_KEY, COLOR_TEXT, 22f) { host.onBarText(s) }, gridParams(KEY_HEIGHT, 3))
        }
        numPad.addView(key("⌫", COLOR_KEY_ALT, COLOR_TEXT, 22f) { host.onBarBackspace() }, gridParams(KEY_HEIGHT, 3))
    }

    private fun key(label: String, bg: Int, fg: Int, sizeSp: Float, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            background = GradientDrawable().apply {
                cornerRadius = dp(8).toFloat()
                setColor(bg)
            }
            isClickable = true
            setOnClickListener {
                host.onBarFeedback(it)
                onClick()
            }
        }

    private fun fixed(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(dp(44), dp(KEY_HEIGHT)).apply { marginEnd = dp(4) }

    private fun flexible(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(KEY_HEIGHT), 1f).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }

    private fun gridParams(heightDp: Int, marginDp: Int): GridLayout.LayoutParams =
        GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply {
            width = 0
            height = dp(heightDp)
            setMargins(dp(marginDp), dp(marginDp), dp(marginDp), dp(marginDp))
        }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        const val COLOR_BG = 0xFF14171A.toInt()
        const val COLOR_KEY = 0xFF2A3037.toInt()
        const val COLOR_KEY_ALT = 0xFF3B424A.toInt()
        const val COLOR_TEXT = 0xFFEEF1F3.toInt()
        const val COLOR_ACCENT = 0xFF5EEAD4.toInt()
        const val COLOR_ON_ACCENT = 0xFF0B1F1D.toInt()
        const val COLOR_LOCK_FG = 0xFFFCD34D.toInt()
        const val DOT_NONE = 0
        const val DOT_LOCK = 1
        const val DOT_CURSOR = 2
        const val KEY_EMOJI = "emoji"
        /** 키 줄에 둘 수 있는 키 전체. 이 순서대로 놓인다. */
        val ALL_EXTRA_KEYS = listOf(KEY_EMOJI, ",", ".", "?", "!", "@", "~", "-", "'", "\"", ":", "/")
        val DEFAULT_EXTRA_KEYS = listOf(KEY_EMOJI, ",", ".", "?", "!", "@")
        private const val KEY_HEIGHT = 46

        private val SYMBOL_PAGES = listOf("1234567890", "!?@#()-'\":", "~/&*+=%^_;")
        private val EMOJIS = listOf(
            "😀", "😂", "🤣", "😊", "🥰", "😎", "😉", "😅",
            "🤔", "😭", "😢", "😡", "😴", "🤗", "😱", "🙄",
            "👍", "👎", "🙏", "👏", "🙌", "👀", "💪", "👌",
            "🔥", "💙", "🎉", "✨", "💯", "☕", "🍚", "🍻",
        )
    }
}
