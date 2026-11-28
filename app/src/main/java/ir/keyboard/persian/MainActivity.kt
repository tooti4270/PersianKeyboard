package ir.keyboard.persian

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

/** Setup screen: enable the keyboard, pick it, choose a theme, try it out. */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        val pad = (24 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        fun label(text: String, size: Float) = TextView(this).apply {
            this.text = text
            textSize = size
            setPadding(0, pad / 2, 0, pad / 4)
        }

        root.addView(label(getString(R.string.app_name), 26f))

        root.addView(label("۱. کیبورد را در تنظیمات فعال کنید", 16f))
        root.addView(Button(this).apply {
            text = "فعال‌سازی کیبورد"
            setOnClickListener { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        })

        root.addView(label("۲. آن را به‌عنوان کیبورد فعلی انتخاب کنید", 16f))
        root.addView(Button(this).apply {
            text = "انتخاب کیبورد"
            setOnClickListener {
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            }
        })

        root.addView(label("تم کیبورد", 16f))
        val group = RadioGroup(this)
        listOf("system" to "مطابق سیستم", "light" to "روشن", "dark" to "تیره").forEach { (value, title) ->
            group.addView(RadioButton(this).apply {
                id = View.generateViewId()
                text = title
                tag = value
                isChecked = prefs.theme == value
            })
        }
        group.setOnCheckedChangeListener { g, checkedId ->
            val value = g.findViewById<View>(checkedId)?.tag as? String
            if (value != null) prefs.theme = value
        }
        root.addView(group)

        root.addView(label("۳. اینجا امتحان کنید", 16f))
        root.addView(EditText(this).apply { hint = "بنویسید…" })

        setContentView(ScrollView(this).apply { addView(root) })
    }
}
