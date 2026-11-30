package ir.keyboard.persian

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.content.FileProvider
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.HorizontalScrollView
import android.widget.ScrollView
import java.io.File
import java.io.FileOutputStream
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Settings screen. Everything feature-like is OFF by default (Ali's rule);
 * he turns on only what he wants here.
 */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private var density = 1f

    private val dark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val colCard get() = if (dark) Color.rgb(30, 30, 34) else Color.WHITE
    private val colText get() = if (dark) Color.rgb(238, 238, 242) else Color.rgb(26, 26, 30)
    private val colSub get() = if (dark) Color.rgb(158, 158, 168) else Color.rgb(110, 110, 118)
    private val colAccent get() = Color.rgb(103, 80, 164)
    private val colBg get() = if (dark) Color.rgb(16, 16, 20) else Color.rgb(244, 244, 248)

    private fun dp(v: Int) = (v * density).toInt()

    private var currentPage = "home"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        KeySounds.ensure(this)
        prefs = Prefs(this)
        density = resources.displayMetrics.density
        val km = getSystemService(KEYGUARD_SERVICE) as? android.app.KeyguardManager
        if (prefs.appLock && km?.isKeyguardSecure == true &&
            System.currentTimeMillis() > prefs.unlockedUntil
        ) {
            setContentView(TextView(this).apply {
                text = "🔒 در حال باز کردن قفل…"
                textSize = 16f
                setTextColor(colText)
                setBackgroundColor(colBg)
                setPadding(dp(24), dp(48), dp(24), dp(24))
            })
            val intent = km.createConfirmDeviceCredentialIntent(
                "کیبورد فارسی", "برای ورود، قفل گوشی را باز کن",
            )
            if (intent != null) {
                lockPromptShowing = true
                @Suppress("DEPRECATION")
                startActivityForResult(intent, 61)
                return
            }
        }
        showHome()
        maybeShowWhatsNew()
        if (prefs.autoUpdateCheck) checkUpdate(manual = false)
    }

    override fun onBackPressed() {
        if (currentPage != "home") showHome() else super.onBackPressed()
    }

    // process-wide on purpose: as an instance field it reset whenever the
    // activity was recreated, which let the lock prompt double-fire
    private companion object {
        var lockPromptShowing = false
    }

    override fun onResume() {
        super.onResume()
        // the lock gate used to live only in onCreate: returning to the app
        // from recents after the unlock window never re-locked it
        if (isFinishing || lockPromptShowing || !::prefs.isInitialized) return
        val km = getSystemService(KEYGUARD_SERVICE) as? android.app.KeyguardManager
        if (prefs.appLock && km?.isKeyguardSecure == true &&
            System.currentTimeMillis() > prefs.unlockedUntil
        ) {
            val intent = km.createConfirmDeviceCredentialIntent(
                "کیبورد فارسی", "برای ورود، قفل گوشی را باز کن",
            )
            if (intent != null) {
                lockPromptShowing = true
                @Suppress("DEPRECATION")
                startActivityForResult(intent, 61)
            }
        }
    }

    private fun newRoot(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setBackgroundColor(colBg)
        setPadding(dp(16), dp(16), dp(16), dp(24))
    }

    private fun pageScroll(root: LinearLayout) = ScrollView(this).apply {
        setBackgroundColor(colBg)
        addView(root)
    }

    private fun backHeader(title: String): View {
        val r = row()
        r.addView(Button(this).apply {
            text = "‹ بازگشت"
            setOnClickListener { showHome() }
        })
        r.addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 20f
            setTextColor(colText)
            setPadding(dp(10), 0, dp(10), 0)
        })
        return r
    }

    private fun navCard(icon: String, title: String, desc: String, onClick: () -> Unit): View {
        val c = card()
        c.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(4), dp(4), dp(4), dp(4))
        }
        c.isClickable = true
        c.setOnClickListener { onClick() }
        c.addView(TextView(this).apply {
            text = icon
            textSize = 30f
        })
        c.addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 17f
            setTextColor(colText)
            setPadding(0, dp(6), 0, dp(2))
        })
        c.addView(TextView(this@MainActivity).apply {
            text = desc
            textSize = 12f
            setTextColor(colSub)
        })
        return c
    }

    // ------------------------------------------------------------ home page

    private fun showHome() {
        currentPage = "home"
        val root = newRoot()
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
            setTextColor(colText)
            setPadding(0, dp(4), 0, dp(2))
        })
        root.addView(TextView(this).apply {
            text = "صفحه اصلی — یکی از بخش‌ها را انتخاب کن."
            textSize = 13f
            setTextColor(colSub)
            setPadding(0, 0, 0, dp(12))
        })
        root.addView(section("راه‌اندازی"))
        root.addView(card().apply {
            addView(row().apply {
                addView(actionButton("فعال‌سازی کیبورد") {
                    startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                })
                addView(actionButton("انتخاب کیبورد") {
                    (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
                })
            })
        })
        root.addView(section("به‌روزرسانی"))
        root.addView(card().apply {
            addView(row().apply {
                slimVersionView = TextView(this@MainActivity).apply {
                    text = "نسخهٔ فعلی: ${currentVersionName()}"
                    textSize = 13f
                    setTextColor(colSub)
                    layoutParams = LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                    )
                }
                addView(slimVersionView)
                addView(Button(this@MainActivity).apply {
                    text = "بررسی"
                    setOnClickListener { checkUpdate(manual = true) }
                })
            })
        })
        root.addView(section("بخش‌ها"))
        root.addView(row().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(navCard("⚙️", "تنظیمات", "همه سوییچ‌ها و قابلیت‌ها") { showSettings() })
            addView(navCard("🎨", "تم‌ها", "۲۰ تم رنگی کیبورد") { showThemes() })
        })
        root.addView(row().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(navCard("🔊", "صدای کلید", "صدای واقعی سوییچ‌های مکانیکی") { showSounds() })
            addView(navCard("⌨️", "تست کیبورد", "اینجا تایپ و امتحان کن") { showTest() })
        })
        root.addView(row().apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            addView(navCard("🖌️", "شخصی‌سازی", "عکس پس‌زمینه، عکس کلیدها، رنگ دلخواه") { showCustomize() })
            addView(View(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
            })
        })
        root.addView(TextView(this).apply {
            text = "داخل خود کیبورد هم با دکمهٔ ⚙ داشبورد باز می‌شود: ابزارها، تم‌ها و تنظیمات سریع."
            textSize = 12f
            setTextColor(colSub)
            setPadding(dp(4), dp(14), dp(4), 0)
        })
        setContentView(pageScroll(root))
    }

    // ------------------------------------------------------------ settings page

    private fun showSettings() {
        currentPage = "settings"
        val root = newRoot()
        root.addView(backHeader("تنظیمات"))

        root.addView(section("ظاهر"))
        root.addView(card().apply {
            addView(seekRow("ارتفاع کیبورد", 80, 120, prefs.heightPercent, "%") { prefs.heightPercent = it })
            addView(divider())
            addView(seekRow("اندازهٔ حروف کلیدها", 70, 140, prefs.keyTextScale, "%") { prefs.keyTextScale = it })
            addView(divider())
            addView(seekRow("فاصلهٔ کناری کیبورد", 0, 200, prefs.sidePadding, "%") { prefs.sidePadding = it })
            addView(divider())
            addView(seekRow("فاصلهٔ پایینی کیبورد", 0, 200, prefs.bottomPadding, "%") { prefs.bottomPadding = it })
            addView(divider())
            addView(switchRow("ردیف اعداد", "ردیف 1234567890 بالای حروف نشان داده شود", prefs.showNumberRow) { prefs.showNumberRow = it })
            addView(switchRow("ردیف اعداد در علائم", "در صفحهٔ علائم هم ردیف اعداد باشد", prefs.showNumberRowSymbols) { prefs.showNumberRowSymbols = it })
            addView(switchRow("هینت روی کلیدها", "حرف کوچکِ نگه‌داشتن، گوشهٔ هر کلید نشان داده شود", prefs.showHints) { prefs.showHints = it })
            addView(switchRow("فاصلهٔ کمتر بین کلیدها", "شکاف بین کلیدها نصف می‌شود", prefs.narrowGaps) { prefs.narrowGaps = it })
        })

        root.addView(section("صدا و لرزش"))
        root.addView(card().apply {
            addView(switchRow("صدای کلیدها", "صدای کلیک هنگام تایپ", prefs.keySound) { prefs.keySound = it })
            addView(divider())
            addView(switchRow("لرزش کلیدها", "بازخورد لمسی هنگام تایپ", prefs.keyVibration) { prefs.keyVibration = it })
            addView(divider())
            addView(seekRow("شدت لرزش", 20, 100, prefs.vibrationStrength, "%") { prefs.vibrationStrength = it })
            addView(divider())
            addView(seekRow("حجم صدای کلیدها", 0, 100, prefs.soundVolume, "%") { prefs.soundVolume = it })
        })

        root.addView(section("تایپ هوشمند"))
        root.addView(card().apply {
            addView(switchRow("تایپ با کشیدن انگشت (گلاید)", "انگشت را روی حروف بکش تا کلمه ساخته شود", prefs.glideTyping) { prefs.glideTyping = it })
            addView(switchRow("دوضربه برای حرف دوم", "دوبار زدن روی یک حرف، جفتش را تایپ می‌کند (ص ص ← ض)", prefs.doubleTapAlt) { prefs.doubleTapAlt = it })
            addView(switchRow("تصحیح خودکار", "موقع فاصله‌زدن، کلمهٔ اشتباه با نزدیک‌ترین کلمهٔ درست جایگزین می‌شود", prefs.autoCorrect) { prefs.autoCorrect = it })
            addView(divider())
            addView(switchRow("غلط‌یاب مجاورتی", "اگر انگشتت به کلید کناری بخورد، از روی چیدمان کلیدها کلمهٔ درست را پیدا می‌کند؛ حتی دو اشتباه در یک کلمه یا اشتباه در حرف اول. وقتی بین دو کلمه مردد باشد دست نمی‌زند. کلمه‌هایی که یادش دادی (با برگرداندن یک تصحیح، یا با چند بار نوشتنشان) دیگر هیچ‌وقت تصحیح نمی‌شوند. با یک بار حذف، تصحیح برمی‌گردد (با تصحیح خودکار کار می‌کند)", prefs.smartCorrect) { prefs.smartCorrect = it })
            addView(divider())
            addView(switchRow("پاک‌کردن با کشیدن", "از دکمه حذف به چپ بکش تا متن بیشتری پاک شود", prefs.dragDelete) { prefs.dragDelete = it })
            addView(divider())
            addView(switchRow("اصلاح فاصله‌گذاری", "نقطه و ویرگول خودکار سر جایشان می‌نشینند", prefs.autoSpacing) { prefs.autoSpacing = it })
            addView(divider())
            addView(switchRow("دو فاصله = نقطه", "دو بار فاصله پشت سر هم، نقطه و فاصله می‌شود", prefs.doubleSpacePeriod) { prefs.doubleSpacePeriod = it })
            addView(divider())
            addView(switchRow("حرف بزرگ خودکار", "شروع جمله در انگلیسی با حرف بزرگ", prefs.autoCapitalize) { prefs.autoCapitalize = it })
            addView(divider())
            addView(switchRow("میانبرهای متنی", "کلمه کوتاه تایپ کن، متن کاملش بیاید (پایین صفحه تعریف می‌شود)", prefs.textShortcuts) { prefs.textShortcuts = it })
            addView(divider())
            addView(seekRow("زمان نگه‌داشتن کلید", 100, 500, prefs.longPressMs, " میلی‌ثانیه") { prefs.longPressMs = it })
            addView(divider())
            addView(seekRow("حساسیت ترک‌پد فاصله", 50, 200, prefs.trackpadSensitivity, "%") { prefs.trackpadSensitivity = it })
        })

        root.addView(section("قابلیت‌ها"))
        root.addView(card().apply {
            addView(switchRow("پیشنهاد کلیپ‌بورد", "متن کپی‌شده بالای کیبورد پیشنهاد شود", prefs.clipSuggestion) { prefs.clipSuggestion = it })
            addView(switchRow("تصویر در کلیپ‌بورد", "تصویر کپی‌شده هم در کلیپ‌بورد می‌آید و می‌شود چسباندش", prefs.clipImages) { prefs.clipImages = it })
            addView(switchRow("ذخیره نکردن کلیپ‌های حساس", "چیزهایی که برنامه‌ها حساس علامت می‌زنند (مثل رمزها) در تاریخچه نمی‌آیند", prefs.clipSkipSensitive) { prefs.clipSkipSensitive = it })
            addView(switchRow("ماندن در کلیپ‌بورد", "بعد از چسباندن یک مورد، پنل کلیپ‌بورد باز بماند", prefs.clipStay) { prefs.clipStay = it })
            addView(switchRow("برگشت به حروف بعد از ایموجی", "بعد از انتخاب ایموجی، پنل بسته شود و کیبورد حروف بیاید", prefs.abcAfterEmoji) { prefs.abcAfterEmoji = it })
            addView(divider())
            addView(seekRow("نگهداری تاریخچهٔ کلیپ‌بورد (۰ = همیشه)", 0, 168, prefs.clipRetentionHours, " ساعت") { prefs.clipRetentionHours = it })
            addView(divider())
            addView(switchRow("پنل ویرایش متن", "دکمه ویرایش در نوار ابزار: انتخاب، کپی، برش، چسباندن و مکان‌نما", prefs.editPanel) { prefs.editPanel = it })
            addView(divider())
            addView(switchRow("تایپ صوتی", "دکمه میکروفون در پنل ویرایش", prefs.voiceInput) { prefs.voiceInput = it })
            addView(divider())
            addView(switchRow("دکمه واگرد", "برگرداندن متنی که پاک شده (در پنل ویرایش)", prefs.undoButton) { prefs.undoButton = it })
            addView(divider())
            addView(switchRow("حالت ناشناس", "نه کلیپ‌بورد ذخیره شود نه ایموجی‌های اخیر", prefs.incognito) { prefs.incognito = it })
            addView(divider())
            addView(switchRow("حریم خصوصی فیلد رمز", "داخل کادرهای رمز: کلیپ‌بورد ذخیره نمی‌شود و تصحیح خودکار خاموش می‌شود", prefs.passwordPrivacy) { prefs.passwordPrivacy = it })
            addView(divider())
            addView(switchRow("ترک‌پد روی فاصله", "انگشت را روی دکمهٔ فاصله بکش تا مکان‌نما جابه‌جا شود (جای سوایپ تعویض زبان را می‌گیرد؛ نگه‌داشتن فاصله همچنان زبان را عوض می‌کند)", prefs.spaceTrackpad) { prefs.spaceTrackpad = it })
            addView(divider())
            addView(switchRow("تاریخ و ساعت شمسی", "دکمه‌های درج تاریخ امروز و ساعت در پنل ویرایش", prefs.dateTimeInsert) { prefs.dateTimeInsert = it })
            addView(divider())
            addView(switchRow("اصلاح‌گر متن", "دکمهٔ «اصلاح متن» در پنل ویرایش: ی و ک عربی، نیم‌فاصله و فاصله‌گذاری متن انتخاب‌شده را تمیز می‌کند", prefs.textFixer) { prefs.textFixer = it })
            addView(divider())
            addView(switchRow("حالت یک‌دستی", "کیبورد کوچک شود و به یک سمت بچسبد", prefs.oneHanded) { prefs.oneHanded = it })
            val sideGroup = RadioGroup(this@MainActivity).apply { orientation = RadioGroup.HORIZONTAL }
            listOf("right" to "سمت راست", "left" to "سمت چپ").forEach { (value, title) ->
                sideGroup.addView(RadioButton(this@MainActivity).apply {
                    id = View.generateViewId()
                    text = title
                    tag = value
                    setTextColor(colText)
                    isChecked = prefs.oneHandedSide == value
                })
            }
            sideGroup.setOnCheckedChangeListener { g, checkedId ->
                (g.findViewById<View>(checkedId)?.tag as? String)?.let { prefs.oneHandedSide = it }
            }
            addView(sideGroup)
            addView(divider())
            addView(switchRow("کیبورد شناور", "کیبورد کوچک و وسط صفحه با فاصله از لبه‌ها", prefs.floating) { prefs.floating = it })
        })

        root.addView(section("ایموجی و پنل‌ها"))
        root.addView(card().apply {
            addView(switchRow("جستجوی ایموجی", "با تایپ‌کردن کلمه، ایموجی پیدا کن", prefs.emojiSearch) { prefs.emojiSearch = it })
            addView(switchRow("ایموجی‌های موردعلاقه", "یک تب ستاره‌دار اضافه می‌شود؛ روی هر ایموجی نگه دار تا به موردعلاقه‌ها برود و ستاره‌دارها در همهٔ تب‌ها علامت می‌خورند", prefs.emojiFavoritesOn) { prefs.emojiFavoritesOn = it })
            addView(switchRow("شبکهٔ فشردهٔ ایموجی", "ایموجی‌ها کوچک‌تر می‌شوند و در هر ردیف ۱۰ تا می‌آید", prefs.emojiCompact) { prefs.emojiCompact = it })
            addView(divider())
            addView(switchRow("پیشنهاد ایموجی با کلمه", "کلمه‌ای مثل «گل» بنویسی، ایموجیش پیشنهاد شود", prefs.emojiWordSuggest) { prefs.emojiWordSuggest = it })
            addView(divider())
            addView(switchRow("رنگ پوست ایموجی", "روی ایموجی آدم‌ها نگه دار تا رنگ پوست انتخاب کنی", prefs.skinTones) { prefs.skinTones = it })
            addView(divider())
            addView(switchRow("شکلک‌های متنی", "تب کائوموجی کنار ایموجی‌ها", prefs.kaomoji) { prefs.kaomoji = it })
            addView(divider())
            addView(switchRow("ماشین‌حساب", "ماشین‌حساب در پنل ویرایش", prefs.calculator) { prefs.calculator = it })
            addView(divider())
            addView(switchRow("پنل GIF", "تب GIF کنار ایموجی‌ها (جستجو و ارسال GIF؛ کلید رایگان Tenor می‌خواهد — پایین صفحه)", prefs.gifPanel) { prefs.gifPanel = it })
        })

        root.addView(section("ابزار ترجمه"))
        root.addView(card().apply {
            addView(switchRow("دکمهٔ ترجمه", "در نوار ابزار: متن انتخاب‌شده یا جملهٔ آخر را ترجمه می‌کند و می‌توانی جایگزینش کنی (اینترنت لازم دارد)", prefs.translateTool) { prefs.translateTool = it })
        })

        root.addView(section("امنیت و پشتیبان‌گیری"))
        root.addView(card().apply {
            addView(switchRow("قفل برنامه و کلیپ‌بورد", "باز کردن برنامه و پنل کلیپ‌بورد با قفل گوشی (اثر انگشت/پین)", prefs.appLock) { prefs.appLock = it })
            addView(divider())
            addView(row().apply {
                addView(actionButton("ذخیرهٔ پشتیبان") { startBackupExport() })
                addView(actionButton("بازیابی پشتیبان") { startBackupImport() })
            })
            addView(TextView(this@MainActivity).apply {
                text = "پشتیبان شامل همهٔ تنظیمات، تم، میانبرها و تاریخچهٔ کلیپ‌بورد است؛ در یک فایل JSON ذخیره می‌شود."
                textSize = 12f
                setTextColor(colSub)
                setPadding(0, dp(8), 0, 0)
            })
        })

        root.addView(section("کلید GIF (Tenor)"))
        root.addView(card().apply {
            val keyInput = EditText(this@MainActivity).apply {
                setText(prefs.gifKey)
                hint = "API Key"
                textSize = 14f
                setTextColor(colText)
                isSingleLine = true
            }
            addView(keyInput)
            addView(row().apply {
                addView(actionButton("ذخیرهٔ کلید") {
                    prefs.gifKey = keyInput.text.toString().trim()
                    Toast.makeText(this@MainActivity, "کلید ذخیره شد ✓", Toast.LENGTH_SHORT).show()
                })
            })
            addView(TextView(this@MainActivity).apply {
                text = "رایگان است: در console.cloud.google.com یک پروژه بساز، Tenor API را فعال کن و از بخش Credentials یک API Key بگیر و اینجا بگذار."
                textSize = 12f
                setTextColor(colSub)
                setPadding(0, dp(8), 0, 0)
            })
        })

        root.addView(section("به‌روزرسانی"))
        root.addView(card().apply {
            addView(switchRow("بررسی خودکار", "هر بار که برنامه باز شود، اگر نسخهٔ جدیدی بود یک پنجره نشان داده شود", prefs.autoUpdateCheck) { prefs.autoUpdateCheck = it })
            addView(divider())
            addView(row().apply {
                addView(actionButton("بررسی به‌روزرسانی") { checkUpdate(manual = true) })
            })
        })

        root.addView(section("میانبرهای متنی"))
        val shortcutCard = card()
        root.addView(shortcutCard)
        buildShortcutList(shortcutCard)

        setContentView(pageScroll(root))
    }

    // ------------------------------------------------------------ customize page

    private val palette = listOf(
        0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF3A3A3C.toInt(), 0xFF8E8E93.toInt(),
        0xFF0A84FF.toInt(), 0xFF5E5CE6.toInt(), 0xFFBF5AF2.toInt(), 0xFFFF375F.toInt(),
        0xFFFF9F0A.toInt(), 0xFFFFD60A.toInt(), 0xFF30D158.toInt(), 0xFF64D2FF.toInt(),
        0xFFF7F1E3.toInt(), 0xFF0B1026.toInt(), 0xFF571F36.toInt(), 0xFF062A3A.toInt(),
    )

    private fun showCustomize() {
        currentPage = "customize"
        val root = newRoot()
        root.addView(backHeader("شخصی‌سازی کیبورد"))

        root.addView(section("عکس پس‌زمینه"))
        root.addView(card().apply {
            addView(label(if (prefs.customBgImage.isEmpty()) "الان: رنگ و تم کیبورد" else "الان: عکس انتخاب‌شده ✓"))
            addView(row().apply {
                addView(actionButton("انتخاب عکس") { pickImage(41) })
                if (prefs.customBgImage.isNotEmpty()) {
                    addView(actionButton("حذف عکس") {
                        prefs.customBgImage = ""
                        showCustomize()
                    })
                }
            })
        })

        root.addView(section("عکس روی کلیدها"))
        root.addView(card().apply {
            addView(label(if (prefs.customKeyImage.isEmpty()) "الان: رنگ کلیدهای تم" else "الان: عکس انتخاب‌شده ✓"))
            addView(row().apply {
                addView(actionButton("انتخاب عکس") { pickImage(42) })
                if (prefs.customKeyImage.isNotEmpty()) {
                    addView(actionButton("حذف عکس") {
                        prefs.customKeyImage = ""
                        showCustomize()
                    })
                }
            })
        })

        root.addView(section("رنگ‌های دلخواه"))
        root.addView(card().apply {
            addView(colorRow("پس‌زمینه", prefs.customBg) { prefs.customBg = it; showCustomize() })
            addView(divider())
            addView(colorRow("کلیدها", prefs.customKey) { prefs.customKey = it; showCustomize() })
            addView(divider())
            addView(colorRow("متن", prefs.customText) { prefs.customText = it; showCustomize() })
            addView(TextView(this@MainActivity).apply {
                text = "رنگ دلخواه روی تم فعلی سوار می‌شود؛ دایرهٔ خالی یعنی «رنگ خود تم»."
                textSize = 12f
                setTextColor(colSub)
                setPadding(0, dp(8), 0, 0)
            })
        })

        root.addView(section("تم گرادیانی من"))
        root.addView(card().apply {
            addView(colorRow("شروع گرادیان", prefs.gradA) { prefs.gradA = it; showCustomize() })
            addView(divider())
            addView(colorRow("پایان گرادیان", prefs.gradB) { prefs.gradB = it; showCustomize() })
            addView(divider())
            addView(colorRow("کلیدها", prefs.gradKey) { prefs.gradKey = it; showCustomize() })
            addView(row().apply {
                addView(actionButton("استفاده از تم گرادیانی") {
                    prefs.theme = "gradient"
                    Toast.makeText(this@MainActivity, "تم گرادیانی فعال شد ✓", Toast.LENGTH_SHORT).show()
                })
            })
            addView(TextView(this@MainActivity).apply {
                text = "دایرهٔ خالی یعنی مقدار پیش‌فرض. پیش‌نمایشش در صفحهٔ تم‌ها، کارت «گرادیان من» است."
                textSize = 12f
                setTextColor(colSub)
                setPadding(0, dp(8), 0, 0)
            })
        })

        root.addView(section("شکل کلیدها"))
        root.addView(card().apply {
            val shapes = listOf(
                "theme" to ("شکل خود تم" to 9),
                "square" to ("مربعی" to 2),
                "round" to ("گرد" to 18),
                "circle" to ("دایره‌ای" to 25),
            )
            shapes.forEachIndexed { i, (id, nameRadius) ->
                if (i > 0) addView(divider())
                addView(row().apply {
                    isClickable = true
                    setOnClickListener {
                        prefs.keyShape = id
                        showCustomize()
                    }
                    addView(View(this@MainActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                            setMargins(0, dp(2), dp(10), dp(2))
                        }
                        background = GradientDrawable().apply {
                            setColor(colAccent)
                            cornerRadius = dp(nameRadius.second).toFloat()
                        }
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = (if (prefs.keyShape == id) "✓ " else "") + nameRadius.first
                        textSize = 15f
                        setTextColor(if (prefs.keyShape == id) colAccent else colText)
                    })
                })
            }
        })

        root.addView(section("بازنشانی"))
        root.addView(card().apply {
            addView(row().apply {
                addView(actionButton("حذف همهٔ شخصی‌سازی‌ها") {
                    prefs.customBg = 0
                    prefs.customKey = 0
                    prefs.customText = 0
                    prefs.customBgImage = ""
                    prefs.customKeyImage = ""
                    prefs.gradA = 0
                    prefs.gradB = 0
                    prefs.gradKey = 0
                    prefs.keyShape = "theme"
                    Toast.makeText(
                        this@MainActivity, "همهٔ شخصی‌سازی‌ها پاک شد ✓", Toast.LENGTH_SHORT,
                    ).show()
                    showCustomize()
                })
            })
        })
        setContentView(pageScroll(root))
    }

    private fun colorRow(title: String, current: Int, onPick: (Int) -> Unit): View {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        container.addView(label(title))
        val scroll = HorizontalScrollView(this)
        val r = row()
        r.addView(chipView(0, current == 0) { onPick(0) })
        for (c in palette) {
            r.addView(chipView(c, current == c) { onPick(c) })
        }
        scroll.addView(r)
        container.addView(scroll)
        return container
    }

    private fun chipView(color: Int, selected: Boolean, onClick: () -> Unit): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                if (color == 0) {
                    setColor(Color.TRANSPARENT)
                    setStroke(dp(2), colSub)
                } else {
                    setColor(color)
                }
                if (selected) setStroke(dp(3), colAccent)
            }
            isClickable = true
            setOnClickListener { onClick() }
        }
    }

    private fun loadTf(path: String): android.graphics.Typeface? = try {
        android.graphics.Typeface.createFromAsset(assets, path)
    } catch (e: Exception) {
        null
    }

    private fun pickImage(requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, requestCode)
    }

    private fun startBackupExport() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "persiankb-backup.json")
        }
        startActivityForResult(intent, 51)
    }

    private fun startBackupImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
        }
        startActivityForResult(intent, 52)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 61) {
            lockPromptShowing = false
            if (resultCode == RESULT_OK) {
                prefs.unlockedUntil = System.currentTimeMillis() + 5 * 60_000L
                showHome()
                maybeShowWhatsNew()
                if (prefs.autoUpdateCheck) checkUpdate(manual = false)
            } else {
                finish()
            }
            return
        }
        if (requestCode == 51 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                try {
                    val json = org.json.JSONObject(prefs.exportAll()).toString()
                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    Toast.makeText(this, "پشتیبان ذخیره شد ✓", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "خطا در ذخیرهٔ پشتیبان", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        if (requestCode == 52 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                try {
                    // capped read: an arbitrary "JSON" file from the picker
                    // must not be slurped whole into memory on the UI thread
                    // (a huge one died with an OutOfMemoryError — an Error,
                    // which catch (Exception) cannot catch; hence Throwable)
                    val text = contentResolver.openInputStream(uri)?.bufferedReader()
                        ?.readTextCapped(4_000_000) ?: ""
                    val json = org.json.JSONObject(text)
                    val map = mutableMapOf<String, Any?>()
                    val keys = json.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        when (val v = json.get(k)) {
                            is Boolean, is Int, is Long, is String -> map[k] = v
                            is Double -> map[k] = if (v % 1.0 == 0.0) v.toLong() else v
                        }
                    }
                    if (prefs.importAll(map)) {
                        Toast.makeText(this, "پشتیبان بازیابی شد ✓", Toast.LENGTH_SHORT).show()
                        showSettings()
                    } else {
                        Toast.makeText(this, "فایل پشتیبان خوانا نیست", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Throwable) {
                    Toast.makeText(this, "فایل پشتیبان خوانا نیست", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        if ((requestCode == 41 || requestCode == 42) && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                // the copy runs off the UI thread and is size-capped: copying
                // a huge photo on the main thread visibly froze the page
                val isBg = requestCode == 41
                val file = File(filesDir, if (isBg) "custom_bg.jpg" else "custom_key.jpg")
                Thread {
                    var copied = false
                    try {
                        contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(file).use { out ->
                                val buf = ByteArray(64 * 1024)
                                var total = 0L
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    total += n
                                    if (total > 30_000_000L) throw java.io.IOException("photo too large")
                                    out.write(buf, 0, n)
                                }
                            }
                            copied = true
                        }
                    } catch (e: Exception) {
                        copied = false
                    }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (copied) {
                            if (isBg) prefs.customBgImage = file.absolutePath
                            else prefs.customKeyImage = file.absolutePath
                            Toast.makeText(this, "عکس ذخیره شد ✓", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "خطا در خواندن عکس", Toast.LENGTH_SHORT).show()
                        }
                        if (currentPage == "customize") showCustomize()
                    }
                }.start()
            } else {
                showCustomize()
            }
        }
    }

    // ------------------------------------------------------------ themes page

    private fun showThemes() {
        currentPage = "themes"
        val root = newRoot()
        root.addView(backHeader("تم‌ها"))
        root.addView(TextView(this).apply {
            text = "هر تم را با پیش‌نمایش زندهٔ کیبوردش ببین و انتخاب کن."
            textSize = 12f
            setTextColor(colSub)
            setPadding(dp(4), 0, dp(4), dp(8))
        })
        root.addView(section("فونت حروف کلیدها"))
        root.addView(card().apply {
            val fonts = listOf(
                "default" to "پیش‌فرض سیستم",
                "vazir" to "وزیرمتن",
                "shabnam" to "شبنم",
                "sahel" to "ساحل",
                "samim" to "صمیم",
            )
            fonts.forEachIndexed { i, (id, name) ->
                if (i > 0) addView(divider())
                addView(row().apply {
                    isClickable = true
                    setOnClickListener {
                        prefs.keyFont = id
                        showThemes()
                    }
                    addView(TextView(this@MainActivity).apply {
                        text = (if (prefs.keyFont == id) "✓ " else "") + name
                        textSize = 15f
                        setTextColor(if (prefs.keyFont == id) colAccent else colText)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    addView(TextView(this@MainActivity).apply {
                        text = "ابجد هوز ۱۲۳"
                        textSize = 15f
                        setTextColor(colSub)
                        typeface = when (id) {
                            "vazir" -> loadTf("fonts/vazirmatn.ttf")
                            "shabnam" -> loadTf("fonts/shabnam.ttf")
                            "sahel" -> loadTf("fonts/sahel.ttf")
                            "samim" -> loadTf("fonts/samim.ttf")
                            else -> null
                        }
                    })
                })
            }
        })
        root.addView(section("تم‌ها"))
        val options = listOf(
            "system" to "مطابق سیستم",
            "dynamic" to "هماهنگ با گوشی",
            "gradient" to "گرادیان من",
        ) + Themes.ALL.map { it.id to it.name } +
            ClinkThemes.ALL.map { it.id to it.name }
        // search over ~200 themes (Ali could not find "Black White"):
        // only the grid is rebuilt per keystroke, so the field keeps focus
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun fillThemes(query: String) {
            grid.removeAllViews()
            val q = query.trim().lowercase()
            val shown = if (q.isEmpty()) options else options.filter {
                it.second.lowercase().contains(q) || it.first.lowercase().contains(q)
            }
            if (shown.isEmpty()) {
                grid.addView(TextView(this).apply {
                    text = "تمی با این اسم پیدا نشد"
                    textSize = 13f
                    setTextColor(colSub)
                    setPadding(dp(4), dp(8), dp(4), dp(8))
                })
                return
            }
            for (pair in shown.chunked(2)) {
                val r = row()
                r.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
                for ((id, name) in pair) {
                    r.addView(themeCardCached(id, name))
                }
                if (pair.size == 1) {
                    r.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                    })
                }
                grid.addView(r)
            }
        }
        root.addView(card().apply {
            addView(EditText(this@MainActivity).apply {
                hint = "جستجوی تم… مثلاً black"
                textSize = 14f
                setTextColor(colText)
                setHintTextColor(colSub)
                isSingleLine = true
                addTextChangedListener(object : TextWatcher {
                    override fun afterTextChanged(s: Editable?) {
                        fillThemes(s?.toString() ?: "")
                    }

                    override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                })
            })
        })
        fillThemes("")
        root.addView(grid)
        setContentView(pageScroll(root))
    }

    /** A gallery card for one theme: a live mini-keyboard preview in its colors. */
    private fun themeCard(id: String, name: String): View {
        val t = when (id) {
            "dynamic" -> Themes.dynamicFrom(this)
            "gradient" -> Themes.gradient(prefs.gradA, prefs.gradB, prefs.gradKey)
            else -> Themes.byId(id) ?: KbTheme.LIGHT
        }
        val c = card()
        c.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(4), dp(4), dp(4), dp(4))
        }
        c.isClickable = true
        c.setOnClickListener {
            prefs.theme = id
            showThemes()
        }
        // the preview is ONE canvas-drawn view; the old card built ~17 nested
        // views and ~16 drawables per theme, and with ~200 themes on the page
        // that crawled and could OOM-crash it (Ali's report)
        c.addView(ThemePreviewView(this, t, if (id == "system") "سیستم" else name))
        val nameRow = row()
        nameRow.addView(TextView(this).apply {
            text = name
            textSize = 14f
            setTextColor(colText)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(0, dp(6), 0, 0)
        })
        val badge = TextView(this).apply {
            text = "✓ فعال"
            textSize = 12f
            setTextColor(colAccent)
            setPadding(0, dp(6), 0, 0)
            visibility = if (prefs.theme == id) View.VISIBLE else View.GONE
        }
        nameRow.addView(badge)
        c.addView(nameRow)
        themeBadges[id] = badge
        return c
    }

    // Built cards are reused across searches and page rebuilds instead of
    // being re-inflated every time; only the gradient/dynamic previews can
    // change, and those are keyed by this signature.
    private val themeCardCache = mutableMapOf<String, View>()
    private val themeBadges = mutableMapOf<String, TextView>()
    private var themeCardCacheSig: String? = null

    private fun themeCardCached(id: String, name: String): View {
        val sig = "${prefs.gradA}|${prefs.gradB}|${prefs.gradKey}|" +
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)
        if (sig != themeCardCacheSig) {
            themeCardCacheSig = sig
            themeCardCache.clear()
            themeBadges.clear()
        }
        val card = themeCardCache.getOrPut(id) { themeCard(id, name) }
        (card.parent as? android.view.ViewGroup)?.removeView(card)
        themeBadges[id]?.visibility =
            if (prefs.theme == id) View.VISIBLE else View.GONE
        return card
    }

    // ------------------------------------------------------------ sounds page

    private fun showSounds() {
        currentPage = "sounds"
        val root = newRoot()
        root.addView(backHeader("صدای فشردن کلید"))
        val soundCard = card()
        root.addView(soundCard)
        buildSoundPicker(soundCard)
        setContentView(pageScroll(root))
    }

    // ------------------------------------------------------------ test page

    private fun showTest() {
        currentPage = "test"
        val root = newRoot()
        root.addView(backHeader("تست کیبورد"))
        root.addView(card().apply {
            addView(EditText(this@MainActivity).apply {
                hint = "اینجا بنویسید…"
                setTextColor(colText)
                minLines = 4
                gravity = Gravity.TOP
            })
            addView(TextView(this@MainActivity).apply {
                text = "اگه کیبورد فارسی باز نشد، از صفحه اصلی «انتخاب کیبورد» را بزن."
                textSize = 12f
                setTextColor(colSub)
                setPadding(0, dp(8), 0, 0)
            })
        })
        setContentView(pageScroll(root))
    }

    // ------------------------------------------------------------ building blocks

    private fun section(title: String) = TextView(this).apply {
        text = title
        textSize = 14f
        setTextColor(colAccent)
        setPadding(dp(4), dp(18), dp(4), dp(6))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(dp(14), dp(10), dp(14), dp(10))
        background = GradientDrawable().apply {
            setColor(colCard)
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        )
    }

    private fun row() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        gravity = Gravity.CENTER_VERTICAL
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(colText)
        setPadding(0, dp(4), 0, dp(4))
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(if (dark) Color.rgb(52, 52, 58) else Color.rgb(228, 228, 232))
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
            setMargins(0, dp(6), 0, dp(6))
        }
    }

    private fun actionButton(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(4), dp(2), dp(4), dp(2))
        }
        setOnClickListener { onClick() }
    }

    private fun switchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val container = row()
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 15f
            setTextColor(colText)
        })
        texts.addView(TextView(this).apply {
            text = desc
            textSize = 12f
            setTextColor(colSub)
        })
        container.addView(texts)
        container.addView(Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        })
        container.setPadding(0, dp(4), 0, dp(4))
        return container
    }

    private fun seekRow(title: String, min: Int, max: Int, value: Int, suffix: String, onChange: (Int) -> Unit): View {
        val container = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val valueLabel = TextView(this).apply {
            textSize = 13f
            setTextColor(colSub)
        }
        fun show(v: Int) { valueLabel.text = "$title: $v$suffix" }
        show(value)
        container.addView(valueLabel)
        container.addView(SeekBar(this).apply {
            this.max = max - min
            progress = value - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    show(min + p)
                    if (fromUser) onChange(min + p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
        return container
    }

    private fun buildSoundPicker(card: LinearLayout) {
        card.removeAllViews()
        card.addView(TextView(this).apply {
            text = "پک‌های صدای واقعی سوییچ‌های مکانیکی — روی هرکدام بزن تا انتخاب شود و صدایش را بشنوی."
            textSize = 12f
            setTextColor(colSub)
            setPadding(0, 0, 0, dp(6))
        })
        for (pack in KeySounds.PACKS) {
            val selected = prefs.keySoundPack == pack.id
            val r = row()
            r.isClickable = true
            r.setPadding(dp(4), dp(9), dp(4), dp(9))
            r.addView(TextView(this@MainActivity).apply {
                text = pack.name
                textSize = 15f
                setTextColor(if (selected) colAccent else colText)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (selected) {
                r.addView(TextView(this@MainActivity).apply {
                    text = "✓ فعال"
                    textSize = 12f
                    setTextColor(colAccent)
                })
            }
            r.setOnClickListener {
                prefs.keySoundPack = pack.id
                KeySounds.preview(this@MainActivity, pack.id)
                buildSoundPicker(card)
            }
            card.addView(r)
            card.addView(divider())
        }
    }

    private fun buildShortcutList(card: LinearLayout) {
        card.removeAllViews()
        val items = prefs.shortcuts
        if (items.isEmpty()) {
            card.addView(TextView(this).apply {
                text = "هنوز میانبری تعریف نشده."
                textSize = 13f
                setTextColor(colSub)
            })
        } else {
            items.forEachIndexed { index, (short, full) ->
                val r = row()
                r.addView(TextView(this).apply {
                    text = "«$short» ← $full"
                    textSize = 14f
                    setTextColor(colText)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                r.addView(Button(this).apply {
                    text = "حذف"
                    setOnClickListener {
                        prefs.shortcuts = prefs.shortcuts.filterIndexed { i, _ -> i != index }
                        buildShortcutList(card)
                    }
                })
                card.addView(r)
            }
        }
        card.addView(divider())
        val shortInput = EditText(this).apply { hint = "کلمه کوتاه (مثلاً: آدرس)" }
        val fullInput = EditText(this).apply { hint = "متن کامل" }
        card.addView(shortInput)
        card.addView(fullInput)
        card.addView(Button(this).apply {
            text = "افزودن میانبر"
            setOnClickListener {
                val s = shortInput.text.toString().trim()
                val f = fullInput.text.toString().trim()
                if (s.isEmpty() || f.isEmpty()) {
                    Toast.makeText(this@MainActivity, "هر دو کادر را پر کنید", Toast.LENGTH_SHORT).show()
                } else {
                    prefs.shortcuts = prefs.shortcuts.filter { it.first != s } + (s to f)
                    buildShortcutList(card)
                    Toast.makeText(this@MainActivity, "ذخیره شد", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    // ------------------------------------------------------------ in-app update

    private var slimVersionView: TextView? = null
    private var latestRemoteCode = -1
    private var latestRemoteNotes = ""
    private var updatePromptShown = false

    /** After an update, show once what changed in the version just installed. */
    private fun maybeShowWhatsNew() {
        val cur = currentVersionCode()
        if (cur <= 0) return
        val seen = prefs.lastSeenVersion
        if (cur <= seen) return
        if (seen == 0 && !prefs.hasPriorState()) {
            // brand-new install: nothing to announce. (An upgrade from a
            // version older than this system has seen == 0 too, but its
            // store is full of settings — that case must still get the
            // dialog; the old silent seed swallowed it, e.g. 1.0.28 → 1.0.32.)
            prefs.lastSeenVersion = cur
            return
        }
        prefs.lastSeenVersion = cur
        var notes = ""
        if (prefs.pendingWhatsNewCode == cur) {
            notes = prefs.pendingWhatsNew
        }
        if (notes.isBlank()) {
            notes = try {
                assets.open("whatsnew.txt").bufferedReader().readText().trim()
            } catch (e: Exception) {
                ""
            }
        }
        prefs.pendingWhatsNew = ""
        prefs.pendingWhatsNewCode = 0
        if (notes.isBlank()) return
        android.app.AlertDialog.Builder(this)
            .setTitle("در نسخهٔ ${currentVersionName()} چه خبر است؟ 🎉")
            .setMessage(notes)
            .setPositiveButton("فهمیدم") { d, _ -> d.dismiss() }
            .show()
    }

    private fun currentVersionCode(): Int = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionCode
    } catch (e: Exception) {
        0
    }

    private fun currentVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    private fun checkUpdate(manual: Boolean) {
        Thread {
            try {
                val conn = URL(
                    "https://github.com/tooti4270/PersianKeyboard/releases/download/test-build/version.json"
                ).openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 10000
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val remote = json.getInt("versionCode")
                val remoteName = json.optString("versionName", "")
                val remoteNotes = json.optString("notes", "")
                runOnUiThread {
                    latestRemoteCode = remote
                    latestRemoteNotes = remoteNotes
                    if (remote > currentVersionCode()) {
                        if (manual || !updatePromptShown) {
                            updatePromptShown = true
                            showUpdateDialog(remoteName, remoteNotes)
                        }
                    } else if (manual) {
                        Toast.makeText(
                            this, "برنامه به‌روز است ✓ (نسخه ${currentVersionName()})",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            } catch (e: Exception) {
                if (manual) {
                    runOnUiThread {
                        Toast.makeText(
                            this, "بررسی ناموفق بود؛ اینترنت را بررسی کن.",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
        }.start()
    }

    /** The update window: appears only when a newer version actually exists. */
    private fun showUpdateDialog(remoteName: String, notes: String) {
        if (isFinishing || isDestroyed) return
        val message = buildString {
            append("نسخهٔ $remoteName آمادهٔ نصب است.")
            if (notes.isNotBlank()) {
                append("\n\nتغییرات این نسخه:\n")
                append(notes)
            }
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("نسخهٔ جدید آماده است 🎉")
            .setMessage(message)
            .setPositiveButton("دانلود و نصب") { d, _ ->
                d.dismiss()
                downloadAndInstall()
            }
            .setNegativeButton("بعداً") { d, _ -> d.dismiss() }
            .show()
    }

    private fun downloadAndInstall() {
        if (latestRemoteNotes.isNotBlank() && latestRemoteCode > 0) {
            prefs.pendingWhatsNew = latestRemoteNotes
            prefs.pendingWhatsNewCode = latestRemoteCode
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (e: Exception) {
            }
            Toast.makeText(this, "اول اجازهٔ نصب از این برنامه را روشن کن، بعد دوباره بزن", Toast.LENGTH_LONG).show()
            return
        }
        val progress = android.app.AlertDialog.Builder(this)
            .setMessage("در حال دانلود نسخهٔ جدید…")
            .setCancelable(false)
            .create()
        progress.show()
        Thread {
            try {
                val dir = File(cacheDir, "updates").apply { mkdirs() }
                val out = File(dir, "update.apk")
                val conn = URL(
                    "https://github.com/tooti4270/PersianKeyboard/releases/download/test-build/PersianKeyboard.apk"
                ).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 60000
                conn.inputStream.use { input ->
                    FileOutputStream(out).use { input.copyTo(it) }
                }
                runOnUiThread {
                    // the activity may be gone by now; dismiss() on a dead
                    // window throws and would crash the success path itself
                    try {
                        progress.dismiss()
                    } catch (e: Exception) {
                    }
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    try {
                        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", out)
                        startActivity(Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (e: Exception) {
                        Toast.makeText(this, "باز کردن نصب‌کننده ناموفق بود.", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    try {
                        progress.dismiss()
                    } catch (e2: Exception) {
                    }
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, "دانلود ناموفق بود؛ اینترنت را بررسی کن.", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }
}

/**
 * One theme's gallery preview drawn on a Canvas: background, two letter
 * rows and a bottom row in the theme's own colors. Replaces a ~17-view
 * nested layout per card (the themes page builds ~200 cards).
 */
private class ThemePreviewView(
    context: android.content.Context,
    private val t: KbTheme,
    private val label: String,
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun sp(v: Float) = v * resources.displayMetrics.scaledDensity

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(88f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val pad = dp(6f)
        val gap = dp(2f)
        val rowH = dp(24f)
        // background (a gradient when the theme defines one)
        if (t.bgEnd != 0) {
            paint.shader = LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                t.background, t.bgEnd, Shader.TileMode.CLAMP,
            )
        }
        paint.color = t.background
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
        paint.shader = null

        val keyRadius = minOf(dp(t.keyRadius * 0.55f), dp(6f))
        val rows = listOf(
            listOf("ص", "ث", "ق", "ف", "ع", "ه"),
            listOf("ش", "س", "ی", "ب", "ل", "ا"),
        )
        rows.forEachIndexed { r, keys ->
            val top = pad + r * (rowH + gap)
            val cellW = (width - 2 * pad - (keys.size - 1) * gap) / keys.size
            keys.forEachIndexed { i, k ->
                // RTL: the first letter sits at the right
                val left = width - pad - (i + 1) * cellW - i * gap
                paint.color = t.key
                rect.set(left, top, left + cellW, top + rowH)
                canvas.drawRoundRect(rect, keyRadius, keyRadius, paint)
                paint.color = t.text
                paint.textSize = sp(12f)
                val fm = paint.fontMetrics
                canvas.drawText(k, left + cellW / 2f, top + rowH / 2f - (fm.ascent + fm.descent) / 2f, paint)
            }
        }
        // bottom row: fn key / labelled space / enter, weights 1.1 : 2.6 : 1.1
        val top = pad + 2 * (rowH + gap)
        val totalW = width - 2 * pad - 2 * gap
        val wFn = totalW * (1.1f / 4.8f)
        val wSpace = totalW * (2.6f / 4.8f)
        var right = width - pad
        fun segment(w: Float, bg: Int, text: String, color: Int) {
            val left = right - w
            paint.color = bg
            rect.set(left, top, right, top + rowH)
            canvas.drawRoundRect(rect, keyRadius, keyRadius, paint)
            paint.color = color
            paint.textSize = sp(11f)
            val fm = paint.fontMetrics
            canvas.drawText(text, left + w / 2f, top + rowH / 2f - (fm.ascent + fm.descent) / 2f, paint)
            right = left - gap
        }
        segment(wFn, t.fnKey, "!#1", t.text)
        segment(wSpace, t.key, label, t.hint)
        segment(wFn, t.fnKey, "⏎", t.text)
    }
}

/** readText with a hard cap: throws once the input grows past [maxChars]. */
private fun java.io.BufferedReader.readTextCapped(maxChars: Int): String {
    val sb = StringBuilder()
    val buf = CharArray(8192)
    while (true) {
        val n = read(buf)
        if (n < 0) break
        sb.append(buf, 0, n)
        if (sb.length > maxChars) throw java.io.IOException("input too large")
    }
    return sb.toString()
}
