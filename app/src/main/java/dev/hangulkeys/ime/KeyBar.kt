package dev.hangulkeys.ime

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * 화면 아래 한 줄짜리 키 줄. 상태에 따라 세 가지 모습으로 바뀐다.
 * - 기본: 한영(터치 상태를 작은 점으로 표시), 쉬프트, 기호, 그리고 설정에서 고른 키들
 * - 기호: 숫자와 기호 10개씩 세 쪽
 * - 숫자 입력란: 3열 숫자 키패드
 *
 * 이모지 키를 누르면 키 줄 위에 이모지 판(분류 탭, 최근 사용, 검색)이 열린다.
 */
class KeyBar(private val context: Context, private val host: Host) {

    interface Host {
        fun onBarToggleLang()
        fun onBarToggleShift()
        fun onBarText(text: String)
        fun onBarBackspace()
        /** 이모지를 입력하고 최근 사용 목록에 넣는다. */
        fun onBarEmoji(emoji: String)
        fun recentEmojis(): List<String>
        /** 이모지 검색을 시작하거나 끝냈다. 검색 중에는 물리 키 입력이 검색어로 간다. */
        fun onBarSearchChanged(active: Boolean)
        fun onBarFeedback(view: View)
    }

    val root: LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(COLOR_BG)
    }
    private val emojiPanel = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val emojiHeader = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        isBaselineAligned = false
        gravity = Gravity.CENTER_VERTICAL
    }
    private val emojiTabs = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        isBaselineAligned = false
    }
    private val emojiTabScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
    private val emojiGrid = GridLayout(context).apply { columnCount = EMOJI_COLUMNS }
    private val emojiScroll = ScrollView(context)
    private val emojiData = EmojiData.load(context)
    /** 0은 최근 사용, 1부터는 분류. */
    private var emojiTab = 1
    private var query = ""

    /** 이모지 검색 중인지. */
    var searching = false
        private set
    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        // 글자 크기가 다른 키들이 글자 밑선에 맞춰 위아래로 어긋나지 않게 한다.
        isBaselineAligned = false
        gravity = Gravity.CENTER_VERTICAL
    }
    private val numPad = GridLayout(context).apply { columnCount = 3 }

    private var korean = true
    private var shift = 0
    private var touchDot = DOT_NONE
    private var extraKeys: List<String> = DEFAULT_EXTRA_KEYS
    private var heightPercent = 100
    private var emojiRows = DEFAULT_EMOJI_ROWS
    private var numberMode = false
    private var phoneField = false
    private var symPage = 0
    private var emojiOpen = false

    init {
        val pad = dp(6)
        emojiPanel.setPadding(pad, pad, pad, 0)
        emojiTabScroll.addView(emojiTabs)
        emojiScroll.addView(emojiGrid, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        emojiPanel.addView(emojiHeader, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        emojiPanel.addView(emojiScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        row.setPadding(pad, pad, pad, pad)
        numPad.setPadding(dp(3), dp(3), dp(3), dp(3))
        root.addView(emojiPanel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(numPad, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        buildEmojiPanel()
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

    /** [shift]는 SHIFT_OFF, SHIFT_ONCE(한 글자 또는 자동 대문자), SHIFT_LOCK. [touchDot]은 DOT_NONE, DOT_LOCK, DOT_CURSOR 중 하나. [extraKeys]는 "emoji" 또는 입력할 문자. */
    fun update(korean: Boolean, shift: Int, touchDot: Int, extraKeys: List<String>, heightPercent: Int, emojiRows: Int) {
        val pct = heightPercent.coerceIn(MIN_HEIGHT_PERCENT, MAX_HEIGHT_PERCENT)
        val rows = emojiRows.coerceIn(MIN_EMOJI_ROWS, MAX_EMOJI_ROWS)
        if (pct != this.heightPercent || rows != this.emojiRows) {
            this.heightPercent = pct
            this.emojiRows = rows
            buildEmojiPanel()
        }
        this.korean = korean
        this.shift = shift
        this.touchDot = touchDot
        this.extraKeys = extraKeys
        if (KEY_EMOJI !in extraKeys) emojiOpen = false
        rebuild()
    }

    /** 검색어가 바뀌었을 때 부른다. */
    fun setQuery(text: String) {
        if (!searching) return
        query = text
        buildEmojiPanel()
    }

    fun stopSearch() {
        if (searching) setSearching(false)
    }

    /** 지금 검색 결과의 첫 이모지. 엔터로 고를 때 쓴다. */
    fun firstResult(): String? = if (searching && query.isNotBlank()) emojiData.search(query, 1).firstOrNull() else null

    private fun setSearching(on: Boolean) {
        searching = on
        query = ""
        host.onBarSearchChanged(on)
        buildEmojiPanel()
    }

    private fun rebuild() {
        val emojiVisible = emojiOpen && !numberMode
        if (!emojiVisible && searching) setSearching(false)
        if (emojiVisible && emojiPanel.visibility != View.VISIBLE) {
            // 열 때마다 최근 사용 목록을 새로 읽는다. 최근 사용이 없으면 첫 분류를 보여 준다.
            if (emojiTab == 0 && host.recentEmojis().isEmpty()) emojiTab = 1
            buildEmojiPanel()
        }
        emojiPanel.visibility = if (emojiVisible) View.VISIBLE else View.GONE
        row.visibility = if (numberMode) View.GONE else View.VISIBLE
        numPad.visibility = if (numberMode) View.VISIBLE else View.GONE
        if (numberMode) buildNumPad() else if (symPage > 0) buildSymbolRow() else buildMainRow()
    }

    private fun buildEmojiPanel() {
        val headerHeight = dp(scaled(34))
        emojiHeader.removeAllViews()
        emojiTabs.removeAllViews()
        val searchKey = key("검색", if (searching) COLOR_ACCENT else COLOR_KEY, if (searching) COLOR_ON_ACCENT else COLOR_TEXT, 13f) {
            setSearching(!searching)
        }
        emojiHeader.addView(searchKey, LinearLayout.LayoutParams(dp(scaled(56)), headerHeight).apply { marginEnd = dp(6) })
        if (searching) {
            val empty = query.isEmpty()
            val box = key(if (empty) "글자 키로 검색어를 입력하세요" else query, COLOR_KEY, if (empty) COLOR_SHIFT_OFF else COLOR_TEXT, 14f) {}
            box.isClickable = false
            box.gravity = Gravity.CENTER_VERTICAL
            box.setPadding(dp(12), 0, dp(12), 0)
            emojiHeader.addView(box, LinearLayout.LayoutParams(0, headerHeight, 1f))
        } else {
            val names = listOf("최근") + emojiData.categories.map { it.name }
            names.forEachIndexed { i, name ->
                val on = i == emojiTab
                val chip = key(name, if (on) COLOR_ACCENT else COLOR_KEY, if (on) COLOR_ON_ACCENT else COLOR_TEXT, 13f) {
                    emojiTab = i
                    buildEmojiPanel()
                }
                chip.setPadding(dp(12), 0, dp(12), 0)
                emojiTabs.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, headerHeight).apply { marginEnd = dp(4) })
            }
            emojiHeader.addView(emojiTabScroll, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }

        val list: List<String> = when {
            searching && query.isNotBlank() -> emojiData.search(query)
            searching || emojiTab == 0 -> host.recentEmojis()
            else -> emojiData.categories[emojiTab - 1].items.map { it.emoji }
        }
        emojiGrid.removeAllViews()
        if (list.isEmpty()) {
            val message = when {
                searching && query.isNotBlank() -> "찾는 이모지가 없습니다"
                searching -> "예: 웃음, 하트, 밥, 축하"
                else -> "최근에 쓴 이모지가 없습니다"
            }
            val note = key(message, COLOR_BG, COLOR_SHIFT_OFF, 13f) {}
            note.isClickable = false
            val lp = GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(0, EMOJI_COLUMNS, 1f))
            lp.width = 0
            lp.height = dp(scaled(44))
            emojiGrid.addView(note, lp)
        } else {
            for (e in list) emojiGrid.addView(key(e, COLOR_BG, COLOR_TEXT, 22f) { host.onBarEmoji(e) }, gridParams(scaled(44), 0))
            // 마지막 줄이 덜 차도 칸 너비가 늘어나지 않게 빈 칸으로 채운다.
            val fill = (EMOJI_COLUMNS - list.size % EMOJI_COLUMNS) % EMOJI_COLUMNS
            repeat(fill) { emojiGrid.addView(View(context), gridParams(scaled(44), 0)) }
        }
        emojiScroll.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(scaled(44)) * emojiRows).apply { topMargin = dp(4) }
        emojiScroll.scrollTo(0, 0)
    }

    /** 높이 설정을 반영한 dp 값. */
    private fun scaled(dpValue: Int): Int = dpValue * heightPercent / 100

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
        // 쉬프트 키는 모양과 크기를 바꾸지 않고, 아래 막대 색으로만 상태를 알린다.
        val shiftKey = key("⇧", COLOR_KEY, COLOR_TEXT, 15f) { host.onBarToggleShift() }
        shiftKey.background = withBar(
            COLOR_KEY,
            when (shift) {
                SHIFT_LOCK -> COLOR_SHIFT_LOCK
                SHIFT_ONCE -> COLOR_ACCENT
                else -> COLOR_SHIFT_OFF
            },
        )
        shiftKey.setPadding(0, 0, 0, dp(scaled(8)))
        row.addView(shiftKey, flexible())
        row.addView(key("!#1", COLOR_KEY, COLOR_TEXT, 14f) { symPage = 1; emojiOpen = false; rebuild() }, flexible())
        for (k in extraKeys) {
            if (k == KEY_EMOJI) {
                row.addView(
                    key("☺\uFE0E", if (emojiOpen) COLOR_ACCENT else COLOR_KEY, if (emojiOpen) COLOR_ON_ACCENT else COLOR_TEXT, 22f) {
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

    /** 키 배경의 아래쪽 가운데에 짧은 막대를 얹는다. */
    private fun withBar(bg: Int, bar: Int): Drawable {
        val base = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(bg)
        }
        val mark = GradientDrawable().apply {
            cornerRadius = dp(2).toFloat()
            setColor(bar)
        }
        return LayerDrawable(arrayOf<Drawable>(base, mark)).apply {
            setLayerSize(1, dp(scaled(12)), dp(2))
            setLayerGravity(1, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            // 화살표 바로 아래 약 3dp에 붙여, 화살표와 막대가 한 덩어리로 키 가운데에 오게 한다.
            setLayerInsetBottom(1, dp(scaled(13)))
        }
    }

    private fun buildSymbolRow() {
        row.removeAllViews()
        row.addView(key("$symPage/${SYMBOL_PAGES.size}", COLOR_ACCENT, COLOR_ON_ACCENT, 14f) {
            symPage = (symPage + 1) % (SYMBOL_PAGES.size + 1)
            rebuild()
        }, flexible())
        for (c in SYMBOL_PAGES[symPage - 1]) {
            val s = c.toString()
            row.addView(key(s, COLOR_KEY, COLOR_TEXT, 19f) { host.onBarText(s) }, flexible())
        }
    }

    private fun buildNumPad() {
        numPad.removeAllViews()
        val extra = if (phoneField) "-" else "."
        for (s in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", extra, "0")) {
            numPad.addView(key(s, COLOR_KEY, COLOR_TEXT, 22f) { host.onBarText(s) }, gridParams(scaled(KEY_HEIGHT), 3))
        }
        numPad.addView(key("⌫", COLOR_KEY_ALT, COLOR_TEXT, 22f) { host.onBarBackspace() }, gridParams(scaled(KEY_HEIGHT), 3))
    }

    private fun key(label: String, bg: Int, fg: Int, sizeSp: Float, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp * heightPercent / 100f)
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

    private fun flexible(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(scaled(KEY_HEIGHT)), 1f).apply {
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
        const val COLOR_SHIFT_OFF = 0xFF7D848B.toInt()
        const val COLOR_SHIFT_LOCK = 0xFF4F9DFF.toInt()
        const val SHIFT_OFF = 0
        const val SHIFT_ONCE = 1
        const val SHIFT_LOCK = 2
        /** 키 높이 조절 범위. 80%면 키 높이가 약 37dp로, 누르기에 무리가 없는 하한이다. */
        const val MIN_HEIGHT_PERCENT = 80
        const val MAX_HEIGHT_PERCENT = 120
        const val DOT_NONE = 0
        const val DOT_LOCK = 1
        const val DOT_CURSOR = 2
        const val KEY_EMOJI = "emoji"
        /** 키 줄에 둘 수 있는 키 전체. 이 순서대로 놓인다. */
        val ALL_EXTRA_KEYS = listOf(KEY_EMOJI, ",", ".", "?", "!", "@", "~", "-", "'", "\"", ":", "/")
        val DEFAULT_EXTRA_KEYS = listOf(KEY_EMOJI, ",", ".", "?", "!", "@")
        private const val KEY_HEIGHT = 46

        private val SYMBOL_PAGES = listOf("1234567890", "!?@#()-'\":", "~/&*+=%^_;")
        private const val EMOJI_COLUMNS = 8
        /** 이모지 판에 한 번에 보이는 줄 수. 나머지는 스크롤한다. */
        const val MIN_EMOJI_ROWS = 1
        const val MAX_EMOJI_ROWS = 5
        const val DEFAULT_EMOJI_ROWS = 3
    }
}
