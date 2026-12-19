package com.kavachcircle.app

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * BLACKBOX curvy Material 3 design system powered by bundled Poppins fonts,
 * layered diagonal gradients, generous rounded geometry, and spring physics.
 */
object Ui {

    // ------------------------------------------------------------------ bundled curvy Poppins fonts

    private var fRegular: Typeface? = null
    private var fMedium: Typeface? = null
    private var fSemiBold: Typeface? = null
    private var fBold: Typeface? = null
    private var fExtraBold: Typeface? = null

    fun font(c: Context, weight: Int = 400): Typeface {
        fun load(resId: Int): Typeface = try {
            ResourcesCompat.getFont(c, resId) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
        return when {
            weight >= 800 -> fExtraBold ?: load(R.font.poppins_extrabold).also { fExtraBold = it }
            weight >= 700 -> fBold ?: load(R.font.poppins_bold).also { fBold = it }
            weight >= 600 -> fSemiBold ?: load(R.font.poppins_semibold).also { fSemiBold = it }
            weight >= 500 -> fMedium ?: load(R.font.poppins_medium).also { fMedium = it }
            else -> fRegular ?: load(R.font.poppins_regular).also { fRegular = it }
        }
    }

    // ------------------------------------------------------------------ colors (DayNight aware)

    fun bg(c: Context) = ContextCompat.getColor(c, R.color.bb_bg)
    fun surface(c: Context) = ContextCompat.getColor(c, R.color.bb_surface)
    fun surfaceAlt(c: Context) = ContextCompat.getColor(c, R.color.bb_surface_alt)
    fun outline(c: Context) = ContextCompat.getColor(c, R.color.bb_outline)
    fun ink(c: Context) = ContextCompat.getColor(c, R.color.bb_ink)
    fun muted(c: Context) = ContextCompat.getColor(c, R.color.bb_muted)

    fun primary(c: Context) = ContextCompat.getColor(c, R.color.bb_primary)
    fun primaryDeep(c: Context) = ContextCompat.getColor(c, R.color.bb_primary_deep)
    fun primaryEnd(c: Context) = ContextCompat.getColor(c, R.color.bb_primary_end)
    fun onPrimary(c: Context) = ContextCompat.getColor(c, R.color.bb_on_primary)
    fun primarySoft(c: Context) = ContextCompat.getColor(c, R.color.bb_primary_soft)

    fun iot(c: Context) = ContextCompat.getColor(c, R.color.bb_iot)
    fun iotStart(c: Context) = ContextCompat.getColor(c, R.color.bb_iot_start)
    fun iotEnd(c: Context) = ContextCompat.getColor(c, R.color.bb_iot_end)
    fun iotSoft(c: Context) = ContextCompat.getColor(c, R.color.bb_iot_soft)

    fun doc(c: Context) = ContextCompat.getColor(c, R.color.bb_doc)
    fun docSoft(c: Context) = ContextCompat.getColor(c, R.color.bb_doc_soft)

    fun amber(c: Context) = ContextCompat.getColor(c, R.color.bb_amber)
    fun amberStart(c: Context) = ContextCompat.getColor(c, R.color.bb_amber_start)
    fun amberEnd(c: Context) = ContextCompat.getColor(c, R.color.bb_amber_end)
    fun amberSoft(c: Context) = ContextCompat.getColor(c, R.color.bb_amber_soft)

    fun red(c: Context) = ContextCompat.getColor(c, R.color.bb_red)
    fun redStart(c: Context) = ContextCompat.getColor(c, R.color.bb_red_start)
    fun redEnd(c: Context) = ContextCompat.getColor(c, R.color.bb_red_end)
    fun redSoft(c: Context) = ContextCompat.getColor(c, R.color.bb_red_soft)

    fun darkStart(c: Context) = ContextCompat.getColor(c, R.color.bb_dark_start)
    fun darkEnd(c: Context) = ContextCompat.getColor(c, R.color.bb_dark_end)

    fun sourceColor(c: Context, src: EvidenceSource): Int = when (src) {
        EvidenceSource.PHONE -> primary(c)
        EvidenceSource.DOC_SMS -> doc(c)
        EvidenceSource.IOT -> iot(c)
    }

    fun sourceSoft(c: Context, src: EvidenceSource): Int = when (src) {
        EvidenceSource.PHONE -> primarySoft(c)
        EvidenceSource.DOC_SMS -> docSoft(c)
        EvidenceSource.IOT -> iotSoft(c)
    }

    fun isDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun applySystemBars(activity: Activity) {
        activity.window.statusBarColor = bg(activity)
        activity.window.navigationBarColor = surface(activity)
        val lightIcons = !isDark(activity)
        val ctl = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        ctl.isAppearanceLightStatusBars = lightIcons
        ctl.isAppearanceLightNavigationBars = lightIcons
    }

    // ------------------------------------------------------------------ sizing & layout

    fun dp(c: Context, v: Int): Int = (v * c.resources.displayMetrics.density).toInt()
    fun dpf(c: Context, v: Float): Float = v * c.resources.displayMetrics.density

    fun lp(c: Context, top: Int = 8, bottom: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        topMargin = dp(c, top)
        bottomMargin = dp(c, bottom)
    }

    fun wrapLp(c: Context, start: Int = 0, end: Int = 0) = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
    ).apply {
        marginStart = dp(c, start)
        marginEnd = dp(c, end)
    }

    fun row(c: Context, top: Int = 0): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = lp(c, top)
    }

    fun col(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    fun divider(c: Context, startDp: Int = 0): View = View(c).apply {
        setBackgroundColor(outline(c))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1).coerceAtLeast(1)).apply {
            marginStart = dp(c, startDp)
        }
    }

    // ------------------------------------------------------------------ shapes & ripples

    fun round(c: Context, fill: Int, stroke: Int = Color.TRANSPARENT, radiusDp: Int = 18, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(c, radiusDp).toFloat()
            if (stroke != Color.TRANSPARENT && strokeDp > 0) setStroke(dp(c, strokeDp), stroke)
        }

    fun gradient(
        c: Context,
        startColor: Int,
        endColor: Int,
        radiusDp: Int = 26,
        orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR
    ): GradientDrawable = GradientDrawable(orientation, intArrayOf(startColor, endColor)).apply {
        cornerRadius = dp(c, radiusDp).toFloat()
    }

    fun oval(c: Context, fill: Int, stroke: Int = Color.TRANSPARENT, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            if (stroke != Color.TRANSPARENT && strokeDp > 0) setStroke(dp(c, strokeDp), stroke)
        }

    fun pill(c: Context, fill: Int, stroke: Int = Color.TRANSPARENT, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(c, 999).toFloat()
            if (stroke != Color.TRANSPARENT && strokeDp > 0) setStroke(dp(c, strokeDp), stroke)
        }

    private fun makeRipple(c: Context, base: Int): ColorStateList {
        val alpha = if (isDark(c)) 0x33 else 0x1D
        return ColorStateList.valueOf((alpha shl 24) or (base and 0x00FFFFFF))
    }

    private fun whiteRipple() = ColorStateList.valueOf(0x3DFFFFFF)

    // ------------------------------------------------------------------ typography (Poppins!)

    fun text(
        c: Context,
        s: String,
        size: Float = 14f,
        color: Int = ink(c),
        weight: Int = 400,
        top: Int = 0
    ): TextView = TextView(c).apply {
        text = s
        textSize = size
        setTextColor(color)
        typeface = font(c, weight)
        includeFontPadding = false
        setLineSpacing(0f, 1.24f)
        layoutParams = lp(c, top)
    }

    fun display(c: Context, s: String, color: Int = Color.WHITE, top: Int = 0): TextView =
        text(c, s, 25f, color, weight = 800, top = top).apply {
            letterSpacing = -0.02f
            setLineSpacing(0f, 1.14f)
        }

    fun headline(c: Context, s: String, color: Int = ink(c), top: Int = 0): TextView =
        text(c, s, 23f, color, weight = 700, top = top).apply {
            letterSpacing = -0.02f
            setLineSpacing(0f, 1.15f)
        }

    fun mono(c: Context, s: String, size: Float = 11.5f, color: Int = muted(c), top: Int = 0): TextView =
        text(c, s, size, color, weight = 500, top = top).apply {
            typeface = Typeface.MONOSPACE
            fontFeatureSettings = "tnum"
        }

    fun sectionTitle(c: Context, s: String, top: Int = 20): TextView =
        text(c, s.uppercase(), 11.5f, muted(c), weight = 700, top = top).apply {
            letterSpacing = 0.08f
            setPadding(dp(c, 4), 0, 0, dp(c, 8))
        }

    fun pillTag(c: Context, label: String, fg: Int, bgFill: Int, onClick: (() -> Unit)? = null): TextView =
        TextView(c).apply {
            text = label
            textSize = 11f
            setTextColor(fg)
            typeface = font(c, 700)
            includeFontPadding = false
            background = if (onClick != null) {
                RippleDrawable(makeRipple(c, fg), pill(c, bgFill), pill(c, Color.WHITE))
            } else {
                pill(c, bgFill)
            }
            setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5))
            layoutParams = wrapLp(c)
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                springPress(this, 0.93f)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick()
                }
            }
        }

    fun glassBadge(c: Context, label: String, dotColor: Int? = null): Pair<LinearLayout, View?> {
        val wrap = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(c, 0x2BFFFFFF, 0x4DFFFFFF, 1)
            setPadding(dp(c, 11), dp(c, 5), dp(c, 12), dp(c, 5))
            layoutParams = wrapLp(c)
        }
        var dot: View? = null
        if (dotColor != null) {
            dot = View(c).apply {
                background = oval(c, dotColor)
                layoutParams = LinearLayout.LayoutParams(dp(c, 8), dp(c, 8)).apply { marginEnd = dp(c, 7) }
            }
            wrap.addView(dot)
        }
        wrap.addView(TextView(c).apply {
            text = label
            textSize = 10.5f
            setTextColor(Color.WHITE)
            typeface = font(c, 700)
            includeFontPadding = false
            letterSpacing = 0.06f
        })
        return wrap to dot
    }

    // ------------------------------------------------------------------ cards

    fun card(
        c: Context,
        fill: Int = surface(c),
        stroke: Int = if (isDark(c)) outline(c) else Color.TRANSPARENT,
        padH: Int = 18,
        padV: Int = 16,
        top: Int = 12,
        radiusDp: Int = 24,
        elevationDp: Int = if (isDark(c)) 0 else 2,
        onClick: (() -> Unit)? = null
    ): Pair<MaterialCardView, LinearLayout> {
        val cv = MaterialCardView(c).apply {
            radius = dpf(c, radiusDp.toFloat())
            cardElevation = dpf(c, elevationDp.toFloat())
            setCardBackgroundColor(fill)
            strokeColor = stroke
            strokeWidth = if (stroke == Color.TRANSPARENT) 0 else dp(c, 1).coerceAtLeast(1)
            layoutParams = lp(c, top)
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                setRippleColor(makeRipple(c, primary(c)))
                springPress(this, 0.975f)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick()
                }
            }
        }
        val inner = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(c, padH), dp(c, padV), dp(c, padH), dp(c, padV))
        }
        cv.addView(inner)
        return cv to inner
    }

    fun heroCard(
        c: Context,
        startColor: Int,
        endColor: Int,
        padH: Int = 20,
        padV: Int = 20,
        top: Int = 6,
        radiusDp: Int = 28,
        elevationDp: Int = 7
    ): Pair<MaterialCardView, LinearLayout> {
        val cv = MaterialCardView(c).apply {
            radius = dpf(c, radiusDp.toFloat())
            cardElevation = dpf(c, elevationDp.toFloat())
            setCardBackgroundColor(startColor)
            strokeWidth = 0
            layoutParams = lp(c, top)
        }
        val inner = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            background = gradient(c, startColor, endColor, radiusDp)
            setPadding(dp(c, padH), dp(c, padV), dp(c, padH), dp(c, padV))
        }
        cv.addView(inner)
        return cv to inner
    }

    fun metricBox(c: Context, value: String, label: String, color: Int, bgFill: Int): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = round(c, bgFill, radiusDp = 18)
            setPadding(dp(c, 8), dp(c, 12), dp(c, 8), dp(c, 12))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(c, 6)
            }
            addView(text(c, value, 20f, color, weight = 800).apply {
                gravity = Gravity.CENTER
                fontFeatureSettings = "tnum"
            })
            addView(text(c, label, 10.5f, muted(c), weight = 600, top = 2).apply {
                gravity = Gravity.CENTER
            })
        }

    fun listRow(
        c: Context,
        iconRes: Int,
        iconTint: Int,
        iconBg: Int,
        title: String,
        subtitle: String? = null,
        badgeText: String? = null,
        badgeFg: Int = primary(c),
        badgeBg: Int = primarySoft(c),
        showChevron: Boolean = true,
        onClick: (() -> Unit)? = null
    ): LinearLayout {
        val r = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(c, 66)
            setPadding(dp(c, 16), dp(c, 13), dp(c, 14), dp(c, 13))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                val out = TypedValue()
                c.theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                setBackgroundResource(out.resourceId)
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick()
                }
            }
        }
        val badge = squircle(c, iconRes, iconTint, iconBg, 42)
        (badge.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(c, 14)
        r.addView(badge)

        val tc = col(c)
        tc.addView(text(c, title, 14.5f, ink(c), weight = 600))
        if (!subtitle.isNullOrBlank()) tc.addView(text(c, subtitle, 12f, muted(c), weight = 400, top = 2))
        r.addView(tc)

        if (!badgeText.isNullOrBlank()) {
            val pt = pillTag(c, badgeText, badgeFg, badgeBg)
            (pt.layoutParams as LinearLayout.LayoutParams).marginStart = dp(c, 8)
            r.addView(pt)
        }
        if (showChevron && onClick != null) {
            r.addView(ImageView(c).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(muted(c))
                layoutParams = LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)).apply { marginStart = dp(c, 6) }
            })
        }
        return r
    }

    // ------------------------------------------------------------------ buttons

    fun gradientButton(
        c: Context,
        label: String,
        startColor: Int,
        endColor: Int,
        fg: Int = Color.WHITE,
        iconRes: Int? = null,
        top: Int = 12,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(c, 54)
        elevation = dpf(c, 4f)
        setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13))
        background = RippleDrawable(
            whiteRipple(),
            gradient(c, startColor, endColor, 18, GradientDrawable.Orientation.LEFT_RIGHT),
            round(c, Color.WHITE, radiusDp = 18)
        )
        layoutParams = lp(c, top)
        isClickable = true
        isFocusable = true
        if (iconRes != null) {
            addView(ImageView(c).apply {
                setImageResource(iconRes)
                setColorFilter(fg)
                layoutParams = LinearLayout.LayoutParams(dp(c, 19), dp(c, 19)).apply { marginEnd = dp(c, 9) }
            })
        }
        addView(TextView(c).apply {
            text = label
            textSize = 14.5f
            setTextColor(fg)
            typeface = font(c, 700)
            includeFontPadding = false
        })
        springPress(this, 0.96f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    fun glassButton(
        c: Context,
        label: String,
        solidWhite: Boolean = false,
        textColor: Int = Color.WHITE,
        iconRes: Int? = null,
        top: Int = 12,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(c, 46)
        setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10))
        background = RippleDrawable(
            if (solidWhite) makeRipple(c, textColor) else whiteRipple(),
            round(c, if (solidWhite) Color.WHITE else 0x26FFFFFF, if (solidWhite) Color.WHITE else 0x4DFFFFFF, radiusDp = 16),
            round(c, Color.WHITE, radiusDp = 16)
        )
        layoutParams = lp(c, top)
        isClickable = true
        isFocusable = true
        if (iconRes != null) {
            addView(ImageView(c).apply {
                setImageResource(iconRes)
                setColorFilter(textColor)
                layoutParams = LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)).apply { marginEnd = dp(c, 8) }
            })
        }
        addView(TextView(c).apply {
            text = label
            textSize = 13.5f
            setTextColor(textColor)
            typeface = font(c, 700)
            includeFontPadding = false
        })
        springPress(this, 0.96f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    fun primaryButton(
        c: Context,
        label: String,
        fill: Int = primary(c),
        fg: Int = onPrimary(c),
        iconRes: Int? = null,
        top: Int = 10,
        onClick: () -> Unit
    ): MaterialButton = MaterialButton(c).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        typeface = font(c, 700)
        setTextColor(fg)
        backgroundTintList = ColorStateList.valueOf(fill)
        cornerRadius = dp(c, 16)
        insetTop = 0
        insetBottom = 0
        minimumHeight = dp(c, 48)
        minHeight = dp(c, 48)
        elevation = 0f
        stateListAnimator = null
        if (iconRes != null) {
            setIconResource(iconRes)
            iconTint = ColorStateList.valueOf(fg)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(c, 8)
            iconSize = dp(c, 18)
        }
        layoutParams = lp(c, top)
        springPress(this, 0.965f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    fun outlinedButton(
        c: Context,
        label: String,
        fg: Int = ink(c),
        stroke: Int = outline(c),
        iconRes: Int? = null,
        top: Int = 10,
        onClick: () -> Unit
    ): MaterialButton = MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        text = label
        isAllCaps = false
        textSize = 13.5f
        typeface = font(c, 600)
        setTextColor(fg)
        strokeColor = ColorStateList.valueOf(stroke)
        strokeWidth = dp(c, 1).coerceAtLeast(1)
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        cornerRadius = dp(c, 16)
        insetTop = 0
        insetBottom = 0
        minimumHeight = dp(c, 46)
        minHeight = dp(c, 46)
        if (iconRes != null) {
            setIconResource(iconRes)
            iconTint = ColorStateList.valueOf(fg)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(c, 8)
            iconSize = dp(c, 17)
        }
        layoutParams = lp(c, top)
        springPress(this, 0.965f)
        setOnClickListener { onClick() }
    }

    fun textButton(c: Context, label: String, fg: Int = primary(c), top: Int = 6, onClick: () -> Unit): MaterialButton =
        MaterialButton(c).apply {
            text = label
            isAllCaps = false
            textSize = 13.5f
            typeface = font(c, 600)
            setTextColor(fg)
            backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            strokeWidth = 0
            elevation = 0f
            stateListAnimator = null
            setRippleColor(makeRipple(c, fg))
            cornerRadius = dp(c, 12)
            insetTop = 0
            insetBottom = 0
            minimumHeight = dp(c, 42)
            minHeight = dp(c, 42)
            layoutParams = lp(c, top)
            setOnClickListener { onClick() }
        }

    fun iconButton(c: Context, iconRes: Int, tint: Int = ink(c), onClick: (View) -> Unit): ImageView =
        ImageView(c).apply {
            setImageResource(iconRes)
            setColorFilter(tint)
            val pad = dp(c, 10)
            setPadding(pad, pad, pad, pad)
            background = RippleDrawable(makeRipple(c, ink(c)), oval(c, Color.TRANSPARENT), oval(c, Color.WHITE))
            layoutParams = LinearLayout.LayoutParams(dp(c, 42), dp(c, 42))
            isClickable = true
            isFocusable = true
            springPress(this, 0.9f)
            setOnClickListener { onClick(it) }
        }

    // ------------------------------------------------------------------ badges, inputs & keypad

    fun squircle(c: Context, res: Int, fg: Int, bgFill: Int, sizeDp: Int = 42): FrameLayout =
        FrameLayout(c).apply {
            background = round(c, bgFill, radiusDp = (sizeDp * 0.34f).toInt())
            layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
            addView(ImageView(c).apply {
                setImageResource(res)
                setColorFilter(fg)
                val sz = (sizeDp * 0.52f).toInt()
                layoutParams = FrameLayout.LayoutParams(dp(c, sz), dp(c, sz), Gravity.CENTER)
            })
        }

    fun avatar(c: Context, label: String, fg: Int, bgFill: Int, sizeDp: Int = 40): TextView = TextView(c).apply {
        text = label
        textSize = sizeDp * 0.36f
        setTextColor(fg)
        typeface = font(c, 700)
        gravity = Gravity.CENTER
        includeFontPadding = false
        background = oval(c, bgFill)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    fun logo(c: Context, sizeDp: Int): ImageView = ImageView(c).apply {
        setImageResource(R.drawable.logo)
        adjustViewBounds = true
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    fun input(
        c: Context,
        label: String,
        kind: Int = InputType.TYPE_CLASS_TEXT,
        initial: String = "",
        maxLength: Int? = null,
        top: Int = 10
    ): Pair<TextInputLayout, TextInputEditText> {
        val til = TextInputLayout(c, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            hint = label
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            val r = dpf(c, 16f)
            setBoxCornerRadii(r, r, r, r)
            val states = arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf())
            setBoxStrokeColorStateList(ColorStateList(states, intArrayOf(primary(c), outline(c))))
            boxBackgroundColor = surface(c)
            defaultHintTextColor = ColorStateList.valueOf(muted(c))
            hintTextColor = ColorStateList.valueOf(primary(c))
            layoutParams = lp(c, top)
        }
        val et = TextInputEditText(til.context).apply {
            inputType = kind
            setTextColor(ink(c))
            textSize = 14.5f
            typeface = font(c, 500)
            setPadding(dp(c, 15), dp(c, 14), dp(c, 15), dp(c, 14))
            if (maxLength != null) filters = arrayOf(InputFilter.LengthFilter(maxLength))
            if (initial.isNotEmpty()) setText(initial)
        }
        til.addView(et)
        return til to et
    }

    fun progress(c: Context, fraction: Float, color: Int = primary(c), trackClr: Int = surfaceAlt(c), top: Int = 8): LinearProgressIndicator =
        LinearProgressIndicator(c).apply {
            max = 100
            trackThickness = dp(c, 7)
            trackCornerRadius = dp(c, 999)
            trackColor = trackClr
            setIndicatorColor(color)
            setProgressCompat((fraction.coerceIn(0f, 1f) * 100).toInt(), true)
            layoutParams = lp(c, top)
        }

    fun keypadKey(c: Context, digit: String, onClick: () -> Unit): TextView = TextView(c).apply {
        text = digit
        textSize = 24f
        typeface = font(c, 700)
        fontFeatureSettings = "tnum"
        setTextColor(ink(c))
        gravity = Gravity.CENTER
        elevation = dpf(c, 2f)
        background = RippleDrawable(
            makeRipple(c, primary(c)),
            oval(c, surface(c), if (isDark(c)) outline(c) else Color.TRANSPARENT, 1),
            oval(c, Color.WHITE)
        )
        layoutParams = LinearLayout.LayoutParams(dp(c, 70), dp(c, 70)).apply {
            marginStart = dp(c, 11)
            marginEnd = dp(c, 11)
        }
        isClickable = true
        isFocusable = true
        springPress(this, 0.90f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }

    fun keypadBackspace(c: Context, onClick: () -> Unit): ImageView = ImageView(c).apply {
        setImageResource(R.drawable.ic_backspace)
        setColorFilter(muted(c))
        val pad = dp(c, 22)
        setPadding(pad, pad, pad, pad)
        background = RippleDrawable(makeRipple(c, ink(c)), oval(c, Color.TRANSPARENT), oval(c, Color.WHITE))
        layoutParams = LinearLayout.LayoutParams(dp(c, 70), dp(c, 70)).apply {
            marginStart = dp(c, 11)
            marginEnd = dp(c, 11)
        }
        isClickable = true
        isFocusable = true
        springPress(this, 0.90f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }

    // ------------------------------------------------------------------ smooth animations

    private val fastOutSlowIn = FastOutSlowInInterpolator()

    fun slideFadeIn(v: View, index: Int) {
        v.alpha = 0f
        v.translationY = dp(v.context, 16).toFloat()
        v.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(28L * index.coerceAtMost(5))
            .setDuration(260)
            .setInterpolator(fastOutSlowIn)
            .start()
    }

    fun slidePage(container: View, fromRight: Boolean) {
        val d = dp(container.context, 26).toFloat()
        container.alpha = 0.25f
        container.translationX = if (fromRight) d else -d
        container.animate().alpha(1f).translationX(0f).setDuration(230).setInterpolator(fastOutSlowIn).start()
    }

    fun crossFade(container: View) {
        container.alpha = 0.45f
        container.translationY = dp(container.context, 8).toFloat()
        container.animate().alpha(1f).translationY(0f).setDuration(190).setInterpolator(fastOutSlowIn).start()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun springPress(v: View, downScale: Float = 0.96f) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(downScale).scaleY(downScale).setDuration(65).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
                        spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                        spring.dampingRatio = SpringForce.DAMPING_RATIO_LOW_BOUNCY
                        start()
                    }
                    SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
                        spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                        spring.dampingRatio = SpringForce.DAMPING_RATIO_LOW_BOUNCY
                        start()
                    }
                }
            }
            false
        }
    }

    fun pulseDot(dot: View): Animator = ObjectAnimator.ofPropertyValuesHolder(
        dot,
        PropertyValuesHolder.ofFloat("scaleX", 1f, 1.38f),
        PropertyValuesHolder.ofFloat("scaleY", 1f, 1.38f),
        PropertyValuesHolder.ofFloat("alpha", 1f, 0.4f)
    ).apply {
        duration = 1100
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = FastOutSlowInInterpolator()
        start()
    }

    fun popDot(dot: View) {
        dot.scaleX = 0.55f
        dot.scaleY = 0.55f
        SpringAnimation(dot, DynamicAnimation.SCALE_X, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_HIGH
            spring.dampingRatio = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY
            start()
        }
        SpringAnimation(dot, DynamicAnimation.SCALE_Y, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_HIGH
            spring.dampingRatio = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY
            start()
        }
    }

    fun shake(v: View) {
        v.performHapticFeedback(HapticFeedbackConstants.REJECT)
        ObjectAnimator.ofFloat(v, "translationX", 0f, 18f, -18f, 12f, -12f, 5f, 0f).apply {
            duration = 320
            interpolator = DecelerateInterpolator()
            start()
        }
    }

    val PIN_INPUT = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
    val SECRET_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    val TEXT_INPUT = InputType.TYPE_CLASS_TEXT
    val MULTI_INPUT = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
}
