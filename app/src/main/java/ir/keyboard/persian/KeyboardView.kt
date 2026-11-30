package ir.keyboard.persian

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets

enum class ShiftState { OFF, ONCE, LOCK }

/** Draws the keyboard on a Canvas in the style of the design (rounded keys, small corner hints). */
@SuppressLint("ViewConstructor")
class KeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onKey(key: Key, useAlt: Boolean)
        fun onDeleteChars(count: Int) {}
        fun onGlide(chars: List<String>) {}
        fun onCursorMove(steps: Int, rtl: Boolean) {}
    }

    var listener: Listener? = null

    private val prefs by lazy { Prefs(context) }

    private var rows: List<Row> = emptyList()
    private var theme: KbTheme = KbTheme.LIGHT
    private var lang: Lang = Lang.FA
    private var symbols = false
    private var shiftState = ShiftState.OFF
    private var labelTypeface: Typeface = Typeface.DEFAULT

    private class KeyBox(val key: Key, val rect: RectF)

    private val boxes = mutableListOf<KeyBox>()

    // ---- sizes (scaled from the 1080 px design) ----
    // side/bottom padding follow FrostKeys' padding-scale settings
    private val padH get() = dp(11f) * prefs.sidePadding / 100f
    private val padTop = dp(11f)
    private val padBottom get() = dp(13f) * prefs.bottomPadding / 100f
    private val gapScale get() = theme.gapScale * if (prefs.narrowGaps) 0.5f else 1f
    private val gap get() = dp(3f) * gapScale
    private val rowGap get() = dp(5f) * gapScale
    private val keyH = dp(50f)
    private val shortKeyH = dp(40f)
    private val radius: Float
        get() = when (prefs.keyShape) {
            "square" -> dp(2f)
            "round" -> dp(18f)
            "circle" -> keyH / 2f
            else -> dp(theme.keyRadius)
        }
    private val shadowDy get() = dp(theme.shadowDp)
    private val bgPaint = Paint()

    // ---- press animation + user photos (شخصی‌سازی) ----
    private var pressStartMs = 0L
    private val clipPath = Path()
    private var bgBmp: Bitmap? = null
    private var gradShader: LinearGradient? = null
    private var gradShaderSig: String? = null
    private var keyBmp: Bitmap? = null
    private var loadedImgSig: String? = null

    private val animTick = object : Runnable {
        override fun run() {
            if (activeBox != null && SystemClock.uptimeMillis() - pressStartMs < 95) {
                invalidate()
                handler.postDelayed(this, 16)
            }
        }
    }

    private fun pressAnimF(): Float =
        ((SystemClock.uptimeMillis() - pressStartMs) / 70f).coerceIn(0f, 1f)

    private fun ensureImages() {
        val sig = prefs.customBgImage + "|" + prefs.customKeyImage
        if (sig == loadedImgSig) return
        loadedImgSig = sig
        val oldBg = bgBmp
        val oldKey = keyBmp
        bgBmp = decodeImage(prefs.customBgImage)
        keyBmp = decodeImage(prefs.customKeyImage)
        if (oldBg !== bgBmp) oldBg?.recycle()
        if (oldKey !== keyBmp) oldKey?.recycle()
    }

    private fun decodeImage(path: String): Bitmap? = try {
        if (path.isEmpty()) {
            null
        } else {
            // bounded decode: a full-resolution camera photo is ~190 MB as
            // ARGB, and its OutOfMemoryError (an Error, not an Exception)
            // escaped the old catch and crash-looped the keyboard on every
            // open, because the path persists in prefs (audit finding)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sample > 1024) sample *= 2
            BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        }
    } catch (e: Throwable) {
        null
    }

    private fun flashColor(base: Int, alphaF: Float): Int {
        val lum = (0.299 * Color.red(base) + 0.587 * Color.green(base) +
            0.114 * Color.blue(base)) / 255.0
        val c = if (lum > 0.6) 0x000000 else 0xFFFFFF
        return c or ((alphaF * 255).toInt() shl 24)
    }
    private var bottomInset = 0

    // ---- paints ----
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.LEFT }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f // in 24-unit icon space
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tmpRect = RectF()

    // ---- icons, drawn in a 24x24 box ----
    private val shiftPath = Path().apply {
        moveTo(12f, 4f); lineTo(4f, 13f); lineTo(8.5f, 13f); lineTo(8.5f, 20f)
        lineTo(15.5f, 20f); lineTo(15.5f, 13f); lineTo(20f, 13f); close()
    }
    private val backPath = Path().apply {
        moveTo(9f, 5f); lineTo(20f, 5f); lineTo(20f, 19f); lineTo(9f, 19f); lineTo(3f, 12f); close()
        moveTo(12f, 9f); lineTo(17f, 15f)
        moveTo(17f, 9f); lineTo(12f, 15f)
    }
    private val enterPath = Path().apply {
        moveTo(20f, 5f); lineTo(20f, 12f); quadTo(20f, 15f, 17f, 15f); lineTo(5f, 15f)
        moveTo(9f, 11f); lineTo(5f, 15f); lineTo(9f, 19f)
    }
    private val returnPath = Path().apply {
        moveTo(11f, 6.5f); lineTo(5f, 12f); lineTo(11f, 17.5f)
        moveTo(5f, 12f); lineTo(14.5f, 12f); quadTo(19f, 12f, 19f, 7f)
    }

    private val langPath = Path().apply {
        moveTo(12f, 4f); lineTo(12f, 20f)
        moveTo(4f, 8f); lineTo(8f, 12f); lineTo(4f, 16f)
        moveTo(20f, 8f); lineTo(16f, 12f); lineTo(20f, 16f)
    }

    // ---- feedback: vibration + click sound ----
    private val vibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (e: Exception) {
            null
        }
    }
    private val audioManager: AudioManager? by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private fun buzz(ms: Long) {
        try {
            if (!prefs.keyVibration) return
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) {
                val amplitude = (255 * prefs.vibrationStrength / 100).coerceIn(20, 255)
                v.vibrate(VibrationEffect.createOneShot(ms, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(ms)
            }
        } catch (e: Exception) {
            // no vibration permission / hardware: stay silent
        }
    }

    private fun click(kind: KeySounds.Kind) {
        try {
            if (!prefs.keySound) return
            KeySounds.playKey(context, kind)
        } catch (e: Exception) {
            // ignore
        }
    }

    // ---- touch state ----
    private val handler = Handler(Looper.getMainLooper())
    private var activeBox: KeyBox? = null
    private var activePointerId = -1
    private var consumed = false
    private var downX = 0f
    private var trackpadSteps = 0
    private var downY = 0f

    /** Latest y of the active press; picks the half of a stacked strip key. */
    private var pressY = 0f
    private val glideSeq = mutableListOf<KeyBox>()
    private var backDragDeleted = 0

    // ---- key preview bubble ----
    private var previewBox: KeyBox? = null
    private var previewAlt = false
    private var longPressed = false
    private var spaceLongFired = false

    // ---- chooser popup (e.g. the diacritics on the comma key) ----
    private var popupItems: List<String>? = null
    private val popupCells = mutableListOf<Pair<RectF, String>>()

    private fun altPreviewActive(): Boolean {
        val box = activeBox ?: return false
        // in shifted Persian the alt is already what a tap types, so no separate preview
        return box.key.alt != null && !(shifted() && lang == Lang.FA)
    }

    private val longPress = Runnable {
        val box = activeBox ?: return@Runnable
        when (box.key.type) {
            KeyType.SHIFT -> {
                // hold shift = shift lock (service interprets useAlt as "lock")
                consumed = true
                buzz(25)
                haptic()
                listener?.onKey(box.key, true)
                return@Runnable
            }
            KeyType.SPACE -> {
                // hold space = switch language (the separate language key was removed)
                consumed = true
                spaceLongFired = true
                buzz(25)
                haptic()
                listener?.onKey(box.key, true)
                return@Runnable
            }
            else -> Unit
        }
        val popup = box.key.popup
        if (popup != null) {
            // a chooser popup (diacritics): opens now, the user taps a cell
            consumed = true
            popupItems = popup
            previewBox = null
            buzz(35)
            haptic()
            invalidate()
            return@Runnable
        }
        if (altPreviewActive()) {
            // show the alt character in the preview bubble; it is typed on release
            longPressed = true
            previewAlt = true
            previewBox = activeBox
            buzz(35)
            haptic()
            invalidate()
        }
    }

    private val repeatDelete = object : Runnable {
        override fun run() {
            val box = activeBox ?: return
            if (box.key.type != KeyType.BACK) return
            listener?.onKey(box.key, false)
            handler.postDelayed(this, 50)
        }
    }

    fun setState(
        rows: List<Row>,
        theme: KbTheme,
        lang: Lang,
        symbols: Boolean,
        shiftState: ShiftState,
        typeface: Typeface,
    ) {
        val layoutChanged = this.rows !== rows
        this.rows = rows
        this.theme = theme
        this.lang = lang
        this.symbols = symbols
        this.shiftState = shiftState
        this.labelTypeface = typeface
        if (layoutChanged) {
            requestLayout()
            layoutKeys()
        }
        invalidate()
    }

    // ---------------------------------------------------------------- layout

    private fun rowHeight(row: Row) = when {
        row.short -> shortKeyH
        row.huge -> keyH * 1.5f
        row.tall -> keyH * 1.28f
        else -> keyH
    }

    /** The vertical gap above [row]; tight rows (the dialer pad) sit closer together. */
    private fun rowGapFor(row: Row) = if (row.tight) rowGap * 0.45f else rowGap

    /**
     * Vertical scale: the user's height setting, shortened in landscape —
     * a portrait-height keyboard would swallow most of a landscape game
     * screen. onMeasure and layoutKeys must use this same value.
     */
    private fun heightScale(): Float {
        val base = prefs.heightPercent / 100f
        val landscape = resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        return if (landscape) base * 0.8f else base
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var width = MeasureSpec.getSize(widthMeasureSpec)
        // some game overlays measure the input view with an empty (0 or
        // UNSPECIFIED) width spec; a 0-width keyboard renders as nothing —
        // or as a tiny strip once the window forces its own size on it
        if (width <= 0) width = resources.displayMetrics.widthPixels
        // only part of the nav-bar inset is kept as bottom clearance, so the
        // keyboard sits tighter to the bottom edge (Ali asked to compact it upward)
        var height = padTop + padBottom + (bottomInset * 0.35f).toInt()
        rows.forEachIndexed { i, row ->
            height += rowHeight(row)
            if (i > 0) height += rowGapFor(row)
        }
        setMeasuredDimension(width, (height * heightScale()).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        layoutKeys()
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bottom = if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else 0
        if (bottom != bottomInset) {
            bottomInset = bottom
            requestLayout()
        }
        return insets
    }

    private fun layoutKeys() {
        boxes.clear()
        if (width == 0) return
        // the same scale onMeasure applies to the view height must apply to the
        // layout too, or the bottom rows sink below the visible area
        val scale = heightScale()
        var y = padTop * scale
        rows.forEachIndexed { i, row ->
            if (i > 0) y += rowGapFor(row) * scale
            val h = rowHeight(row) * scale
            val inset = width * row.inset
            val g = if (row.tight) gap * 0.4f else gap
            val available = width - 2 * padH - 2 * inset - g * (row.keys.size - 1)
            val unit = available / row.keys.sumOf { it.weight.toDouble() }.toFloat()
            var x = padH + inset
            for (key in row.keys) {
                val w = unit * key.weight
                boxes.add(KeyBox(key, RectF(x, y, x + w, y + h)))
                x += w + g
            }
            y += h
        }
    }

    // ---------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        // safety net: if a size change was ever missed (window handed to a
        // game, split-screen transitions), never draw an empty keyboard
        if (boxes.isEmpty() && width > 0) layoutKeys()
        ensureImages()
        val bg = bgBmp
        if (bg != null) {
            val scale = maxOf(width.toFloat() / bg.width, height.toFloat() / bg.height)
            val dw = bg.width * scale
            val dh = bg.height * scale
            val dx = (width - dw) / 2f
            val dy = (height - dh) / 2f
            tmpRect.set(dx, dy, dx + dw, dy + dh)
            canvas.drawBitmap(bg, null, tmpRect, null)
        } else if (theme.bgEnd != 0) {
            // cached: a fresh LinearGradient was allocated on every frame
            // (every keypress animation) for gradient themes
            val sig = "${theme.background}|${theme.bgEnd}|$height"
            if (sig != gradShaderSig) {
                gradShaderSig = sig
                gradShader = LinearGradient(
                    0f, 0f, 0f, height.toFloat(),
                    theme.background, theme.bgEnd, Shader.TileMode.CLAMP
                )
            }
            bgPaint.shader = gradShader
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        } else {
            canvas.drawColor(theme.background)
        }
        for (box in boxes) drawKey(canvas, box)
        drawPreview(canvas)
        drawPopup(canvas)
    }

    /** Floating chooser card (diacritics): a centered grid above the keys; tap a cell to insert it. */
    private fun drawPopup(canvas: Canvas) {
        val items = popupItems ?: return
        popupCells.clear()
        val cols = 4
        val cell = dp(58f)
        val padP = dp(10f)
        val rowsN = (items.size + cols - 1) / cols
        val wP = cols * cell + padP * 2
        val hP = rowsN * cell + padP * 2
        val left = (width - wP) / 2f
        val top = dp(8f)
        tmpRect.set(left, top + shadowDy, left + wP, top + hP + shadowDy)
        keyPaint.color = theme.shadow
        canvas.drawRoundRect(tmpRect, dp(18f), dp(18f), keyPaint)
        tmpRect.set(left, top, left + wP, top + hP)
        keyPaint.color = theme.fnKey
        canvas.drawRoundRect(tmpRect, dp(18f), dp(18f), keyPaint)
        textPaint.typeface = labelTypeface
        textPaint.color = theme.text
        textPaint.textSize = sp(23f)
        val fm = textPaint.fontMetrics
        items.forEachIndexed { i, s ->
            val cx = left + padP + (i % cols) * cell + cell / 2f
            val cy = top + padP + (i / cols) * cell + cell / 2f
            popupCells += RectF(cx - cell / 2f, cy - cell / 2f, cx + cell / 2f, cy + cell / 2f) to s
            val baseline = cy - (fm.ascent + fm.descent) / 2
            canvas.drawText(s, cx, baseline, textPaint)
        }
    }

    /** Magnified bubble above the pressed key: the char a tap types, or the alt char while long-pressing. */
    private fun drawPreview(canvas: Canvas) {
        val box = previewBox ?: return
        val key = box.key
        if (key.type != KeyType.CHAR) return
        val text = if (key.label.contains('\n')) resolveStack(box, pressY).label
            else if (previewAlt) key.alt ?: displayLabel(key)
            else displayLabel(key)
        val r = box.rect

        val bw = maxOf(r.width() * 1.3f, dp(62f))
        val bh = dp(68f)
        var cx = r.centerX()
        cx = cx.coerceIn(padH + bw / 2, width - padH - bw / 2)
        // float well above the key so the finger never covers it; for the first
        // letter row it overlaps the number row instead of the key itself
        var top = r.top - dp(10f) - bh
        if (top < 0f) top = 0f
        val bottom = top + bh
        tmpRect.set(cx - bw / 2, top + shadowDy, cx + bw / 2, bottom + shadowDy)
        keyPaint.color = theme.shadow
        canvas.drawRoundRect(tmpRect, radius, radius, keyPaint)
        tmpRect.set(cx - bw / 2, top, cx + bw / 2, bottom)
        keyPaint.color = if (previewAlt) theme.fnKey else theme.key
        canvas.drawRoundRect(tmpRect, radius, radius, keyPaint)

        textPaint.typeface = labelTypeface
        textPaint.color = theme.text
        textPaint.textSize = sp(36f)
        val fm = textPaint.fontMetrics
        val baseline = (top + bottom) / 2 - (fm.ascent + fm.descent) / 2
        canvas.drawText(text, cx, baseline, textPaint)
    }

    private fun drawKey(canvas: Canvas, box: KeyBox) {
        val r = box.rect
        val key = box.key
        val pressed = box === activeBox
        val f = if (pressed) pressAnimF() else 0f

        // the raised edge melts away as the key sinks (press animation)
        if (!pressed || f < 1f) {
            val a = (Color.alpha(theme.shadow) * (1f - f)).toInt()
            keyPaint.color = (theme.shadow and 0x00FFFFFF) or (a shl 24)
            val dy = shadowDy * (1f - f)
            tmpRect.set(r.left, r.top + dy, r.right, r.bottom + dy)
            canvas.drawRoundRect(tmpRect, radius, radius, keyPaint)
        }

        val bmp = keyBmp
        if (bmp != null && key.type == KeyType.CHAR && width > 0 && height > 0) {
            // the user's photo as a continuous texture across the letter keys
            canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(r, radius, radius, Path.Direction.CW)
            canvas.clipPath(clipPath)
            val src = Rect(
                (r.left / width * bmp.width).toInt(),
                (r.top / height * bmp.height).toInt(),
                (r.right / width * bmp.width).toInt(),
                (r.bottom / height * bmp.height).toInt()
            )
            canvas.drawBitmap(bmp, src, r, null)
            canvas.restore()
            if (pressed) {
                keyPaint.color = (theme.pressed and 0x00FFFFFF) or (0x8A shl 24)
                canvas.drawRoundRect(r, radius, radius, keyPaint)
            }
        } else {
            keyPaint.color = when {
                pressed -> theme.pressed
                key.fn -> theme.fnKey
                else -> theme.key
            }
            if (pressed) {
                val ix = dp(1f) * f
                tmpRect.set(
                    r.left + ix, r.top + dp(1.5f) * f,
                    r.right - ix, r.bottom - dp(0.5f) * f
                )
                canvas.drawRoundRect(tmpRect, radius, radius, keyPaint)
            } else {
                canvas.drawRoundRect(r, radius, radius, keyPaint)
            }
        }

        // impact flash that fades over the press animation
        if (pressed && f < 1f) {
            keyPaint.color = flashColor(theme.key, (1f - f) * 0.16f)
            canvas.drawRoundRect(r, radius, radius, keyPaint)
        }

        if (theme.border != 0 && !pressed) {
            keyPaint.style = Paint.Style.STROKE
            keyPaint.strokeWidth = dp(1.1f)
            keyPaint.color = theme.border
            canvas.drawRoundRect(r, radius, radius, keyPaint)
            keyPaint.style = Paint.Style.FILL
        }

        when (key.type) {
            KeyType.CHAR, KeyType.NUMBERS, KeyType.SYMBOLS2, KeyType.DIGITS -> drawLabel(canvas, box)
            KeyType.SYMBOLS -> if (box.key.label == "↩") drawIcon(canvas, r, returnPath) else drawLabel(canvas, box)
            KeyType.SPACE -> drawSpace(canvas, box)
            KeyType.SHIFT -> drawIcon(canvas, r, shiftPath, filled = shiftState != ShiftState.OFF)
            KeyType.BACK -> drawIcon(canvas, r, backPath)
            KeyType.ENTER -> drawIcon(canvas, r, enterPath)
            KeyType.LANG -> drawIcon(canvas, r, langPath)
        }
    }

    private fun shifted() = shiftState != ShiftState.OFF && !symbols

    private fun displayLabel(key: Key): String {
        if (key.type != KeyType.CHAR || !shifted()) return key.label
        return if (lang == Lang.EN) key.label.uppercase() else key.alt ?: key.label
    }

    /** A stacked strip key ("top\nbottom"): the half a tap at [y] types. */
    private fun resolveStack(box: KeyBox, y: Float): Key {
        val label = box.key.label
        if (!label.contains('\n')) return box.key
        val parts = label.split('\n')
        return box.key.copy(label = if (y < box.rect.centerY()) parts[0] else parts[1])
    }

    private fun drawLabel(canvas: Canvas, box: KeyBox) {
        val key = box.key
        val r = box.rect
        textPaint.typeface = labelTypeface
        textPaint.color = theme.text
        if (key.label.contains('\n')) {
            // stacked pair (the dialer pad's symbols strip): two glyphs in
            // one tall key split by a hairline, like the reference column;
            // a tap types the half it lands on (see resolveStack)
            val parts = key.label.split('\n')
            textPaint.textSize = sp(15f) * (prefs.keyTextScale / 100f)
            val fm2 = textPaint.fontMetrics
            val mid = r.centerY()
            canvas.drawText(parts[0], r.centerX(), mid - r.height() / 4f - (fm2.ascent + fm2.descent) / 2, textPaint)
            canvas.drawText(parts[1], r.centerX(), mid + r.height() / 4f - (fm2.ascent + fm2.descent) / 2, textPaint)
            keyPaint.style = Paint.Style.STROKE
            keyPaint.strokeWidth = dp(1f)
            keyPaint.color = theme.border
            canvas.drawLine(r.left + dp(5f), mid, r.right - dp(5f), mid, keyPaint)
            keyPaint.style = Paint.Style.FILL
            return
        }
        val baseSize = sp(
            when (key.size) {
                KeySize.NUMBER -> 17f
                KeySize.DIALER -> 30f
                KeySize.SMALL -> 14f
                KeySize.NORMAL -> if (lang == Lang.FA) 24f else 22f
            }
        ) * (prefs.keyTextScale / 100f)
        textPaint.textSize = if (box === activeBox) baseSize * 1.15f else baseSize
        val fm = textPaint.fontMetrics
        val baseline = r.centerY() - (fm.ascent + fm.descent) / 2
        canvas.drawText(displayLabel(key), r.centerX(), baseline, textPaint)

        // small corner hint (long-press character)
        val alt = key.alt
        if (alt != null && key.type == KeyType.CHAR && prefs.showHints) {
            val hint = if (shifted() && lang == Lang.FA) key.label else alt
            hintPaint.typeface = labelTypeface
            hintPaint.color = theme.hint
            hintPaint.textSize = sp(10f) * (prefs.keyTextScale / 100f)
            canvas.drawText(hint, r.left + dp(5f), r.top + dp(13f), hintPaint)
        }
    }

    private fun drawSpace(canvas: Canvas, box: KeyBox) {
        val r = box.rect
        textPaint.typeface = labelTypeface
        textPaint.color = theme.hint
        textPaint.textSize = sp(13f)
        val fm = textPaint.fontMetrics
        val baseline = r.centerY() - (fm.ascent + fm.descent) / 2
        val label = box.key.label
        if (label.isEmpty()) {
            // the dialer pad's compact space: the reference's bracket glyph
            // (a bar with short downward ticks at both ends), not text
            val oldStroke = iconPaint.strokeWidth
            iconPaint.color = theme.hint
            iconPaint.style = Paint.Style.STROKE
            iconPaint.strokeWidth = dp(1.8f)
            val cx = r.centerX()
            val w2 = minOf(r.width() * 0.26f, dp(17f))
            val tick = dp(5f)
            val yy = r.centerY() - tick * 0.4f
            canvas.drawLine(cx - w2, yy, cx - w2, yy + tick, iconPaint)
            canvas.drawLine(cx - w2, yy, cx + w2, yy, iconPaint)
            canvas.drawLine(cx + w2, yy, cx + w2, yy + tick, iconPaint)
            iconPaint.strokeWidth = oldStroke
            return
        }
        val half = textPaint.measureText(label) / 2 + dp(14f)
        // drawn separately so RTL text does not mirror the arrows
        canvas.drawText(label, r.centerX(), baseline, textPaint)
        canvas.drawText("‹", r.centerX() - half, baseline, textPaint)
        canvas.drawText("›", r.centerX() + half, baseline, textPaint)
    }

    private fun drawIcon(canvas: Canvas, r: RectF, path: Path, filled: Boolean = false) {
        val size = dp(22f)
        iconPaint.color = theme.text
        iconPaint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        canvas.save()
        canvas.translate(r.centerX() - size / 2, r.centerY() - size / 2)
        canvas.scale(size / 24f, size / 24f)
        canvas.drawPath(path, iconPaint)
        if (path === shiftPath && shiftState == ShiftState.LOCK) {
            iconPaint.style = Paint.Style.STROKE
            canvas.drawLine(7f, 23f, 17f, 23f, iconPaint)
        }
        canvas.restore()
    }

    // ---------------------------------------------------------------- touch

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_MOVE && activePointerId != -1) {
            val pi = e.findPointerIndex(activePointerId)
            if (pi >= 0) pressY = e.getY(pi)
        }
        // chooser popup open: a tap picks a cell (or dismisses); the UP of the
        // long-press that opened it still falls through to release() below,
        // which is harmless because that press was consumed
        if (popupItems != null &&
            (e.actionMasked == MotionEvent.ACTION_DOWN || e.actionMasked == MotionEvent.ACTION_POINTER_DOWN)
        ) {
            val cell = popupCells.firstOrNull { it.first.contains(e.x, e.y) }
            popupItems = null
            popupCells.clear()
            if (cell != null) {
                buzz(14)
                haptic()
                listener?.onKey(Key(cell.second), false)
            }
            invalidate()
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> press(e.getPointerId(0), e.x, e.y)

            MotionEvent.ACTION_POINTER_DOWN -> {
                // fast typing: a second finger lands before the first lifts
                release(commit = true)
                val i = e.actionIndex
                press(e.getPointerId(i), e.getX(i), e.getY(i))
            }

            MotionEvent.ACTION_MOVE -> {
                val i = e.findPointerIndex(activePointerId)
                val current = activeBox
                // a quick flick on the space bar always switches language,
                // even with the trackpad on (the trackpad owns slow drags);
                // without this, turning the trackpad on silently killed
                // his swipe-to-switch gesture
                if (i >= 0 && current != null && !consumed && !spaceLongFired &&
                    current.key.type == KeyType.SPACE
                ) {
                    val dx = e.getX(i) - downX
                    val fast = SystemClock.uptimeMillis() - pressStartMs < 320
                    if (kotlin.math.abs(dx) > dp(52f) && fast) {
                        consumed = true
                        handler.removeCallbacks(longPress)
                        previewBox = null
                        buzz(25)
                        haptic()
                        listener?.onKey(current.key, true)
                        invalidate()
                        return true
                    }
                }
                // space trackpad: dragging on space moves the text cursor
                if (i >= 0 && current != null && current.key.type == KeyType.SPACE &&
                    prefs.spaceTrackpad && !spaceLongFired
                ) {
                    val steps = ((e.getX(i) - downX) / (dp(16f) * 100f / prefs.trackpadSensitivity)).toInt()
                    if (steps != trackpadSteps) {
                        val d = steps - trackpadSteps
                        trackpadSteps = steps
                        consumed = true
                        handler.removeCallbacks(longPress)
                        previewBox = null
                        listener?.onCursorMove(d, lang == Lang.FA)
                    }
                    return true
                }
                // swipe on the space bar switches language (the ‹ › hints on it)
                if (i >= 0 && current != null && !consumed && current.key.type == KeyType.SPACE) {
                    val dx = e.getX(i) - downX
                    if (kotlin.math.abs(dx) > dp(48f)) {
                        consumed = true
                        handler.removeCallbacks(longPress)
                        previewBox = null
                        buzz(25)
                        haptic()
                        listener?.onKey(current.key, true)
                        invalidate()
                    }
                    return true
                }
                // drag left from the delete key deletes progressively more text
                if (i >= 0 && current != null && current.key.type == KeyType.BACK && prefs.dragDelete) {
                    val dx = downX - e.getX(i)
                    if (dx > dp(24f)) {
                        val desired = ((dx - dp(24f)) / dp(13f)).toInt() + 1
                        if (desired > backDragDeleted) {
                            handler.removeCallbacks(repeatDelete)
                            listener?.onDeleteChars(desired - backDragDeleted)
                            backDragDeleted = desired
                            buzz(12)
                        }
                    }
                    return true
                }
                if (i >= 0 && current != null && !consumed && current.key.type != KeyType.BACK) {
                    val box = findBox(e.getX(i), e.getY(i))
                    if (box != null && box !== current && box.key.type != KeyType.BACK &&
                        majorMoveToNewKey(current, box, e.getX(i), e.getY(i))
                    ) {
                        activeBox = box
                        longPressed = false
                        previewAlt = false
                        previewBox = if (box.key.type == KeyType.CHAR) box else null
                        if (box.key.type == KeyType.CHAR && !box.key.label.contains('\n') && glideSeq.lastOrNull() !== box) {
                            glideSeq += box
                        }
                        handler.removeCallbacks(longPress)
                        handler.postDelayed(longPress, prefs.longPressMs.toLong())
                        invalidate()
                    }
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (e.getPointerId(e.actionIndex) == activePointerId) release(commit = true)
            }

            MotionEvent.ACTION_UP -> release(commit = true)
            MotionEvent.ACTION_CANCEL -> release(commit = false)
        }
        return true
    }

    private fun press(pointerId: Int, x: Float, y: Float) {
        val box = findBox(x, y) ?: return
        activeBox = box
        activePointerId = pointerId
        downX = x
        downY = y
        pressY = y
        trackpadSteps = 0
        consumed = false
        longPressed = false
        spaceLongFired = false
        previewAlt = false
        backDragDeleted = 0
        glideSeq.clear()
        if (box.key.type == KeyType.CHAR && !box.key.label.contains('\n')) glideSeq += box
        previewBox = if (box.key.type == KeyType.CHAR) box else null
        pressStartMs = SystemClock.uptimeMillis()
        handler.removeCallbacks(animTick)
        handler.post(animTick)
        haptic()
        buzz(14)
        click(
            when (box.key.type) {
                KeyType.SPACE -> KeySounds.Kind.SPACE
                KeyType.BACK -> KeySounds.Kind.BACK
                KeyType.ENTER -> KeySounds.Kind.ENTER
                else -> KeySounds.Kind.GENERIC
            }
        )
        if (box.key.type == KeyType.BACK) {
            listener?.onKey(box.key, false)
            consumed = true
            previewBox = null
            handler.postDelayed(repeatDelete, prefs.longPressMs.toLong())
        } else {
            handler.postDelayed(longPress, prefs.longPressMs.toLong())
        }
        invalidate()
    }

    private fun release(commit: Boolean) {
        handler.removeCallbacks(longPress)
        handler.removeCallbacks(repeatDelete)
        val box = activeBox
        val wasLong = longPressed
        activeBox = null
        activePointerId = -1
        previewBox = null
        previewAlt = false
        longPressed = false
        if (commit && prefs.glideTyping && glideSeq.size >= 2 && !wasLong) {
            listener?.onGlide(glideSeq.map { it.key.label })
        } else if (commit && box != null && !consumed) {
            val outKey = resolveStack(box, pressY)
            if (wasLong && outKey.alt != null) listener?.onKey(outKey, true)
            else listener?.onKey(outKey, false)
        }
        if (commit && box != null && box.key.type == KeyType.CHAR && prefs.keySound) {
            try {
                KeySounds.playRelease(context)
            } catch (e: Exception) {
            }
        }
        glideSeq.clear()
        backDragDeleted = 0
        consumed = false
        spaceLongFired = false
        invalidate()
    }

    /** Squared distance from a point to a rect; 0 while the point is inside. */
    private fun distSqToRect(r: RectF, x: Float, y: Float): Float {
        val dx = when {
            x < r.left -> r.left - x
            x > r.right -> x - r.right
            else -> 0f
        }
        val dy = when {
            y < r.top -> r.top - y
            y > r.bottom -> y - r.bottom
            else -> 0f
        }
        return dx * dx + dy * dy
    }

    /**
     * FrostKeys/HeliBoard key detection (their KeyDetector): among the keys
     * whose enlarged hitbox holds the point, the key whose drawn rect is
     * NEAREST to the point wins. The old first-in-list match systematically
     * stole border taps for the upper-left neighbour — the main reason a tap
     * could type a different letter than the one under his finger. Points
     * outside every hitbox (the empty margins) fall back to the nearest key,
     * so edge keys own the space around them, like HeliBoard's edge hitboxes.
     */
    private fun findBox(x: Float, y: Float): KeyBox? {
        val hx = gap / 2
        val hy = rowGap / 2
        var best: KeyBox? = null
        var bestD = Float.MAX_VALUE
        var near: KeyBox? = null
        var nearD = Float.MAX_VALUE
        for (b in boxes) {
            val r = b.rect
            val d = distSqToRect(r, x, y)
            if (d < nearD) {
                nearD = d
                near = b
            }
            if (x >= r.left - hx && x <= r.right + hx &&
                y >= r.top - hy && y <= r.bottom + hy && d < bestD
            ) {
                bestD = d
                best = b
            }
        }
        return best ?: near
    }

    /**
     * HeliBoard's isMajorEnoughMoveToBeOnNewKey, simplified: while a finger
     * slides, the active key changes only when the finger is clearly inside
     * the new key, or has travelled a hysteresis distance past the current
     * key's edge. Border jitter no longer flips the key mid-press — the
     * bubble he sees is the letter that gets typed.
     */
    private fun majorMoveToNewKey(cur: KeyBox, new: KeyBox, x: Float, y: Float): Boolean {
        if (new.rect.contains(x, y)) return true
        val hyst = dp(3f)
        return distSqToRect(cur.rect, x, y) > hyst * hyst
    }

    private fun haptic() {
        if (!prefs.keyVibration) return
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    companion object {
    }
}
