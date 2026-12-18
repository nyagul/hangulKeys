package dev.hangulkeys.ime

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildContent())
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    /** 위에는 입력을 바로 시험해 보는 칸, 아래에는 설정 목록. */
    private fun buildContent(): View {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val text = EditText(this).apply {
            hint = "여기에 입력해 보세요"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            maxLines = 3
        }
        val number = EditText(this).apply {
            hint = "숫자"
            inputType = InputType.TYPE_CLASS_NUMBER
            maxLines = 1
        }
        val tryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad / 2, pad, 0)
            addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f))
            addView(number, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = pad / 2 })
        }
        val container = FrameLayout(this).apply { id = R.id.settings_container }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(tryRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(container, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        /** 테마 이름 앞에 바탕·키·강조 색 점을 붙인다. */
        private fun swatch(theme: Theme): CharSequence {
            val text = SpannableString("●●●  ${theme.name}")
            listOf(theme.bg, theme.key, theme.accent).forEachIndexed { i, color ->
                text.setSpan(ForegroundColorSpan(color), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return text
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.prefs, rootKey)
            findPreference<ListPreference>("theme")?.apply {
                entries = Theme.ALL.map { swatch(it) }.toTypedArray()
                entryValues = Theme.ALL.map { it.id }.toTypedArray()
                if (value == null || Theme.ALL.none { it.id == value }) value = Theme.DEFAULT_ID
                summaryProvider = Preference.SummaryProvider<ListPreference> { p -> Theme.byId(p.value).name }
            }
            findPreference<Preference>("enable_ime")?.setOnPreferenceClickListener {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                true
            }
            findPreference<Preference>("pick_ime")?.setOnPreferenceClickListener {
                val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
                true
            }
        }
    }
}
