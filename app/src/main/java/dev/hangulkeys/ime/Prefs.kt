package dev.hangulkeys.ime

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

/** 설정 값 읽기. 키 이름은 res/xml/prefs.xml 과 같아야 한다. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    /** 설정이 바뀔 때 알림을 받는다. 리스너는 약한 참조로 잡히므로 부르는 쪽에서 들고 있어야 한다. */
    fun register(listener: SharedPreferences.OnSharedPreferenceChangeListener) = sp.registerOnSharedPreferenceChangeListener(listener)
    fun unregister(listener: SharedPreferences.OnSharedPreferenceChangeListener) = sp.unregisterOnSharedPreferenceChangeListener(listener)

    val danmoeum: Boolean get() = sp.getString("layout", "dubeolsik") == "danmoeum"
    val doubleTapMs: Long get() = sp.getString("double_tap_ms", "400")?.toLongOrNull() ?: 400L
    val longPressDouble: Boolean get() = sp.getBoolean("longpress_double", false)
    val shiftLock: Boolean get() = sp.getBoolean("shift_lock", true)
    val spaceLongLang: Boolean get() = sp.getBoolean("space_long_lang", true)
    val doubleSpacePeriod: Boolean get() = sp.getBoolean("double_space_period", true)
    val autoCap: Boolean get() = sp.getBoolean("auto_cap", true)

    val showBar: Boolean get() = sp.getBoolean("show_bar", true)
    /** 화면 키 줄의 색 조합. 모르는 값이면 기본 테마. */
    val theme: Theme get() = Theme.byId(sp.getString("theme", Theme.DEFAULT_ID))
    /** 화면 키 줄 높이(%). 범위를 벗어난 값은 잘라낸다. */
    val barHeightPercent: Int
        get() = sp.getInt("bar_height", 100).coerceIn(KeyBar.MIN_HEIGHT_PERCENT, KeyBar.MAX_HEIGHT_PERCENT)
    val emojiRows: Int
        get() = sp.getInt("emoji_rows", KeyBar.DEFAULT_EMOJI_ROWS).coerceIn(KeyBar.MIN_EMOJI_ROWS, KeyBar.MAX_EMOJI_ROWS)
    val numPad: Boolean get() = sp.getBoolean("num_pad", true)
    /** 화면 키 줄에 둘 키. 고른 것만 정해진 순서대로 돌려준다. */
    val barKeys: List<String>
        get() {
            val chosen = sp.getStringSet("bar_keys", null) ?: return KeyBar.DEFAULT_EXTRA_KEYS
            return KeyBar.ALL_EXTRA_KEYS.filter { it in chosen }
        }

    /** 최근에 쓴 이모지. 가장 최근 것이 앞에 온다. */
    var recentEmojis: List<String>
        get() = (sp.getString("recent_emojis", "") ?: "").split(' ').filter { it.isNotEmpty() }
        set(value) = sp.edit().putString("recent_emojis", value.joinToString(" ")).apply()

    val touchCursor: Boolean get() = sp.getBoolean("touch_cursor", true)
    val touchLock: Boolean get() = sp.getBoolean("touch_lock", true)
    val lockMs: Long get() = sp.getString("lock_ms", "400")?.toLongOrNull() ?: 400L
    val lockMsVertical: Long get() = sp.getString("lock_ms_vertical", "1000")?.toLongOrNull() ?: 1000L
    val unlockByTime: Boolean get() = sp.getString("unlock_mode", "retouch") == "time"
    /** 키보드 폭 전체를 쓸었을 때 커서가 움직이는 칸 수. */
    val stepsPerWidth: Int
        get() = when (sp.getString("cursor_speed", "mid")) {
            "low" -> 10
            "high" -> 24
            else -> 16
        }
    val touchDebug: Boolean get() = sp.getBoolean("touch_debug", false)

    val sound: Boolean get() = sp.getBoolean("sound", false)
    val vibrate: Boolean get() = sp.getBoolean("vibrate", true)
}
