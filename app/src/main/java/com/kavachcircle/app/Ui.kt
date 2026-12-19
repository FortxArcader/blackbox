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
 * Natural Material 3 UI builders and calm, native mobile animations.
 * Adapts automatically to light and dark system themes via colors.xml / values-night/colors.xml.
 */
object Ui {

    // ------------------------------------------------------------------ colors (DayNight aware)

    fun bg(c: Context) = ContextCompat.getColor(c, R.color.spd_bg)
    fun surface(c: Context) = ContextCompat.getColor(c, R.color.spd_surface)
    fun surfaceVar(c: Context) = ContextCompat.getColor(c, R.color.spd_surface_variant)
    fun outline(c: Context) = ContextCompat.getColor(c, R.color.spd_outline)
    fun ink(c: Context) = ContextCompat.getColor(c, R.color.spd_ink)
    fun muted(c: Context) = ContextCompat.getColor(c, R.color.spd_muted)

    fun primary(c: Context) = ContextCompat.getColor(c, R.color.spd_primary)
    fun onPrimary(c: Context) = ContextCompat.getColor(c, R.color.spd_on_primary)
    fun primarySoft(c: Context) = ContextCompat.getColor(c, R.color.spd_primary_container)

    fun safe(c: Context) = ContextCompat.getColor(c, R.color.spd_safe)
    fun onSafe(c: Context) = ContextCompat.getColor(c, R.color.spd_on_safe)
    fun safeSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_safe_container)

    fun amber(c: Context) = ContextCompat.getColor(c, R.color.spd_amber)
    fun onAmber(c: Context) = ContextCompat.getColor(c, R.color.spd_on_amber)
    fun amberSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_amber_container)

    fun red(c: Context) = ContextCompat.getColor(c, R.color.spd_red)
    fun onRed(c: Context) = ContextCompat.getColor(c, R.color.spd_on_red)
    fun redSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_red_container)

    fun isDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    /** Sets status bar and navigation bar icon contrast to match the active light/dark theme. */
    fun applySystemBars(activity: Activity, statusColor: Int = bg(activity), navColor: Int = surface(activity)) {
        activity.window.statusBarColor = statusColor
        activity.window.navigationBarColor = navColor
        val lightIcons = !isDark(activity)
        val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = lightIcons
        controller.isAppearanceLightNavigationBars = lightIcons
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

    fun space(c: Context, heightDp: Int): View = View(c).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, heightDp))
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

    // ------------------------------------------------------------------ shapes

    fun round(c: Context, fill: Int, stroke: Int = Color.TRANSPARENT, radiusDp: Int = 14, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(c, radiusDp).toFloat()
            if (stroke != Color.TRANSPARENT && strokeDp > 0) setStroke(dp(c, strokeDp), stroke)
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

    private fun makeRippleColor(c: Context, base: Int): ColorStateList {
        val alpha = if (isDark(c)) 0x33 else 0x1F
        val col = (alpha shl 24) or (base and 0x00FFFFFF)
        return ColorStateList.valueOf(col)
    }

    // ------------------------------------------------------------------ typography

    private fun font(bold: Boolean, medium: Boolean = false): Typeface = when {
        bold -> Typeface.create("sans-serif-medium", Typeface.BOLD)
        medium -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        else -> Typeface.create("sans-serif", Typeface.NORMAL)
    }

    fun text(
        c: Context,
        s: String,
        size: Float = 15f,
        color: Int = ink(c),
        bold: Boolean = false,
        medium: Boolean = false,
        top: Int = 0
    ): TextView = TextView(c).apply {
        text = s
        textSize = size
        setTextColor(color)
        typeface = font(bold, medium)
        setLineSpacing(0f, 1.25f)
        layoutParams = lp(c, top)
    }

    fun headline(c: Context, s: String, color: Int = ink(c), top: Int = 0): TextView =
        text(c, s, 26f, color, bold = true, top = top).apply {
            letterSpacing = -0.02f
            setLineSpacing(0f, 1.15f)
        }

    fun sectionTitle(c: Context, s: String, top: Int = 20): TextView =
        text(c, s, 14f, muted(c), medium = true, top = top).apply {
            setPadding(dp(c, 4), 0, 0, dp(c, 6))
            letterSpacing = 0.01f
        }

    fun statusPill(c: Context, label: String, fg: Int, bgFill: Int): TextView = TextView(c).apply {
        text = label
        textSize = 12f
        setTextColor(fg)
        typeface = font(bold = false, medium = true)
        background = pill(c, bgFill)
        setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    fun signalChip(c: Context, label: String): TextView = TextView(c).apply {
        text = label
        textSize = 12f
        typeface = font(bold = false, medium = true)
        gravity = Gravity.CENTER
        setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(c, 6)
        }
        setSignalChip(this, active = false, urgent = false)
    }

    fun setSignalChip(t: TextView, active: Boolean, urgent: Boolean = false) {
        val c = t.context
        if (active) {
            val fg = if (urgent) red(c) else safe(c)
            val fill = if (urgent) redSoft(c) else safeSoft(c)
            t.setTextColor(fg)
            t.background = pill(c, fill, fg, 1)
        } else {
            t.setTextColor(muted(c))
            t.background = pill(c, surfaceVar(c), Color.TRANSPARENT, 0)
        }
    }

    // ------------------------------------------------------------------ cards & rows

    fun card(
        c: Context,
        fill: Int = surface(c),
        stroke: Int = outline(c),
        padH: Int = 18,
        padV: Int = 16,
        top: Int = 12,
        radiusDp: Int = 20,
        elevationDp: Int = 0,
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
                setRippleColor(makeRippleColor(c, primary(c)))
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

    /** Clean native Settings-style row with icon badge, title, subtitle, optional right pill or chevron. */
    fun listRow(
        c: Context,
        iconRes: Int,
        iconTint: Int,
        iconBg: Int,
        title: String,
        subtitle: String? = null,
        badgeText: String? = null,
        badgeFg: Int = safe(c),
        badgeBg: Int = safeSoft(c),
        showChevron: Boolean = true,
        onClick: (() -> Unit)? = null
    ): LinearLayout {
        val r = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(c, 64)
            setPadding(dp(c, 16), dp(c, 12), dp(c, 14), dp(c, 12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            if (onClick != null) {
                isClickable = true
                isFocusable = true
                val out = TypedValue()
                c.theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                setBackgroundResource(out.resourceId)
                setOnClickListener { onClick() }
            }
        }

        val badge = iconBadge(c, iconRes, iconTint, iconBg, 40)
        (badge.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(c, 14)
        r.addView(badge)

        val textCol = col(c)
        textCol.addView(text(c, title, 15.5f, ink(c), medium = true))
        if (!subtitle.isNullOrBlank()) {
            textCol.addView(text(c, subtitle, 13f, muted(c), top = 2))
        }
        r.addView(textCol)

        if (!badgeText.isNullOrBlank()) {
            val pillView = statusPill(c, badgeText, badgeFg, badgeBg)
            (pillView.layoutParams as LinearLayout.LayoutParams).marginStart = dp(c, 8)
            r.addView(pillView)
        }

        if (showChevron && onClick != null) {
            r.addView(ImageView(c).apply {
                setImageResource(R.drawable.ic_chevron_right)
                setColorFilter(muted(c))
                layoutParams = LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)).apply {
                    marginStart = dp(c, 6)
                }
            })
        }
        return r
    }

    // ------------------------------------------------------------------ buttons

    fun primaryButton(
        c: Context,
        label: String,
        fill: Int = primary(c),
        fg: Int = onPrimary(c),
        iconRes: Int? = null,
        top: Int = 12,
        onClick: () -> Unit
    ): MaterialButton = MaterialButton(c).apply {
        text = label
        isAllCaps = false
        textSize = 15.5f
        typeface = font(bold = false, medium = true)
        setTextColor(fg)
        backgroundTintList = ColorStateList.valueOf(fill)
        cornerRadius = dp(c, 14)
        insetTop = 0
        insetBottom = 0
        minimumHeight = dp(c, 52)
        minHeight = dp(c, 52)
        setPadding(dp(c, 18), dp(c, 12), dp(c, 18), dp(c, 12))
        elevation = 0f
        stateListAnimator = null
        if (iconRes != null) {
            setIconResource(iconRes)
            iconTint = ColorStateList.valueOf(fg)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(c, 10)
            iconSize = dp(c, 20)
        }
        layoutParams = lp(c, top)
        springPress(this)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    fun tonalButton(
        c: Context,
        label: String,
        fill: Int = surfaceVar(c),
        fg: Int = ink(c),
        iconRes: Int? = null,
        top: Int = 10,
        onClick: () -> Unit
    ): MaterialButton = primaryButton(c, label, fill, fg, iconRes, top, onClick)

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
        textSize = 15f
        typeface = font(bold = false, medium = true)
        setTextColor(fg)
        strokeColor = ColorStateList.valueOf(stroke)
        strokeWidth = dp(c, 1).coerceAtLeast(1)
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        cornerRadius = dp(c, 14)
        insetTop = 0
        insetBottom = 0
        minimumHeight = dp(c, 50)
        minHeight = dp(c, 50)
        setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10))
        if (iconRes != null) {
            setIconResource(iconRes)
            iconTint = ColorStateList.valueOf(fg)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(c, 8)
            iconSize = dp(c, 18)
        }
        layoutParams = lp(c, top)
        springPress(this)
        setOnClickListener { onClick() }
    }

    fun textButton(
        c: Context,
        label: String,
        fg: Int = primary(c),
        top: Int = 6,
        onClick: () -> Unit
    ): MaterialButton = MaterialButton(c).apply {
        text = label
        isAllCaps = false
        textSize = 14.5f
        typeface = font(bold = false, medium = true)
        setTextColor(fg)
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        strokeWidth = 0
        elevation = 0f
        stateListAnimator = null
        setRippleColor(makeRippleColor(c, fg))
        cornerRadius = dp(c, 12)
        insetTop = 0
        insetBottom = 0
        minimumHeight = dp(c, 44)
        minHeight = dp(c, 44)
        layoutParams = lp(c, top)
        setOnClickListener { onClick() }
    }

    fun smallPillButton(
        c: Context,
        label: String,
        fg: Int = primary(c),
        fill: Int = primarySoft(c),
        onClick: () -> Unit
    ): TextView = TextView(c).apply {
        text = label
        textSize = 13f
        typeface = font(bold = false, medium = true)
        setTextColor(fg)
        background = RippleDrawable(makeRippleColor(c, fg), pill(c, fill), pill(c, Color.WHITE))
        setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun iconButton(c: Context, iconRes: Int, tint: Int = ink(c), onClick: (View) -> Unit): ImageView =
        ImageView(c).apply {
            setImageResource(iconRes)
            setColorFilter(tint)
            val pad = dp(c, 10)
            setPadding(pad, pad, pad, pad)
            background = RippleDrawable(makeRippleColor(c, ink(c)), oval(c, Color.TRANSPARENT), oval(c, Color.WHITE))
            layoutParams = LinearLayout.LayoutParams(dp(c, 44), dp(c, 44))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick(it) }
        }

    // ------------------------------------------------------------------ inputs & indicators

    fun input(
        c: Context,
        label: String,
        kind: Int = InputType.TYPE_CLASS_TEXT,
        initial: String = "",
        maxLength: Int? = null,
        top: Int = 12
    ): Pair<TextInputLayout, TextInputEditText> {
        val til = TextInputLayout(c, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            hint = label
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            val r = dpf(c, 14f)
            setBoxCornerRadii(r, r, r, r)
            val states = arrayOf(
                intArrayOf(android.R.attr.state_focused),
                intArrayOf()
            )
            setBoxStrokeColorStateList(ColorStateList(states, intArrayOf(primary(c), outline(c))))
            boxBackgroundColor = surface(c)
            defaultHintTextColor = ColorStateList.valueOf(muted(c))
            hintTextColor = ColorStateList.valueOf(primary(c))
            layoutParams = lp(c, top)
        }
        val et = TextInputEditText(til.context).apply {
            inputType = kind
            setTextColor(ink(c))
            textSize = 16f
            setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14))
            if (maxLength != null) filters = arrayOf(InputFilter.LengthFilter(maxLength))
            if (initial.isNotEmpty()) setText(initial)
        }
        til.addView(et)
        return til to et
    }

    fun progress(c: Context, fraction: Float, color: Int = primary(c), top: Int = 10): LinearProgressIndicator =
        LinearProgressIndicator(c).apply {
            max = 100
            trackThickness = dp(c, 6)
            trackCornerRadius = dp(c, 999)
            trackColor = surfaceVar(c)
            setIndicatorColor(color)
            setProgressCompat((fraction.coerceIn(0f, 1f) * 100).toInt(), true)
            layoutParams = lp(c, top)
        }

    // ------------------------------------------------------------------ avatars & badges

    fun avatar(c: Context, letter: String, fg: Int, bgFill: Int, sizeDp: Int = 42): TextView = TextView(c).apply {
        text = letter
        textSize = (sizeDp * 0.4f)
        setTextColor(fg)
        typeface = font(bold = true)
        gravity = Gravity.CENTER
        background = oval(c, bgFill)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    fun iconBadge(c: Context, res: Int, fg: Int, bgFill: Int, sizeDp: Int = 44): FrameLayout = FrameLayout(c).apply {
        background = oval(c, bgFill)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
        addView(ImageView(c).apply {
            setImageResource(res)
            setColorFilter(fg)
            val iconSize = (sizeDp * 0.52f).toInt()
            layoutParams = FrameLayout.LayoutParams(dp(c, iconSize), dp(c, iconSize), Gravity.CENTER)
        })
    }

    /** Calm shield emblem with an optional gentle breathing halo ring behind it. */
    fun statusOrb(
        c: Context,
        iconRes: Int,
        fg: Int,
        haloColor: Int,
        sizeDp: Int = 72
    ): Pair<FrameLayout, View> {
        val outer = FrameLayout(c).apply {
            layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
        }
        val halo = View(c).apply {
            background = oval(c, haloColor)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        }
        val coreSize = (sizeDp * 0.78f).toInt()
        val core = FrameLayout(c).apply {
            background = oval(c, haloColor, fg, 2)
            layoutParams = FrameLayout.LayoutParams(dp(c, coreSize), dp(c, coreSize), Gravity.CENTER)
            addView(ImageView(c).apply {
                setImageResource(iconRes)
                setColorFilter(fg)
                val iconSz = (sizeDp * 0.36f).toInt()
                layoutParams = FrameLayout.LayoutParams(dp(c, iconSz), dp(c, iconSz), Gravity.CENTER)
            })
        }
        outer.addView(halo)
        outer.addView(core)
        return outer to halo
    }

    fun logo(c: Context, sizeDp: Int): ImageView = ImageView(c).apply {
        setImageResource(R.drawable.logo)
        adjustViewBounds = true
        scaleType = ImageView.ScaleType.FIT_CENTER
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    /** Clean round numeric keypad button with native ripple & spring feedback. */
    fun keypadKey(c: Context, digit: String, onClick: () -> Unit): TextView = TextView(c).apply {
        text = digit
        textSize = 26f
        typeface = font(bold = false, medium = true)
        setTextColor(ink(c))
        gravity = Gravity.CENTER
        val fill = surface(c)
        val stroke = outline(c)
        background = RippleDrawable(makeRippleColor(c, primary(c)), oval(c, fill, stroke, 1), oval(c, Color.WHITE))
        layoutParams = LinearLayout.LayoutParams(dp(c, 70), dp(c, 70)).apply {
            marginStart = dp(c, 12)
            marginEnd = dp(c, 12)
        }
        isClickable = true
        isFocusable = true
        springPress(this, 0.92f)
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
        background = RippleDrawable(makeRippleColor(c, ink(c)), oval(c, Color.TRANSPARENT), oval(c, Color.WHITE))
        layoutParams = LinearLayout.LayoutParams(dp(c, 70), dp(c, 70)).apply {
            marginStart = dp(c, 12)
            marginEnd = dp(c, 12)
        }
        isClickable = true
        isFocusable = true
        springPress(this, 0.92f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }

    // ------------------------------------------------------------------ natural animations

    private val fastOutSlowIn = FastOutSlowInInterpolator()

    /** Subtle vertical slide + fade entrance for cards on screen load. */
    fun slideFadeIn(v: View, index: Int) {
        val offset = dp(v.context, 14).toFloat()
        v.alpha = 0f
        v.translationY = offset
        v.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(30L * index.coerceAtMost(5))
            .setDuration(240)
            .setInterpolator(fastOutSlowIn)
            .start()
    }

    /** Crisp horizontal slide transition between pushed/popped screens. */
    fun slidePage(container: View, fromRight: Boolean) {
        val dist = dp(container.context, 24).toFloat()
        container.alpha = 0.2f
        container.translationX = if (fromRight) dist else -dist
        container.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(220)
            .setInterpolator(fastOutSlowIn)
            .start()
    }

    /** Gentle cross-fade for bottom tab switches. */
    fun crossFade(container: View) {
        container.alpha = 0.35f
        container.animate()
            .alpha(1f)
            .setDuration(170)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    /** Tactile scale-down on press + spring rebound on release. */
    @SuppressLint("ClickableViewAccessibility")
    fun springPress(v: View, downScale: Float = 0.97f) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().scaleX(downScale).scaleY(downScale).setDuration(80).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
                        spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                        spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
                        start()
                    }
                    SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
                        spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                        spring.dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
                        start()
                    }
                }
            }
            false
        }
    }

    /** Gentle slow breathing halo behind an active protection shield. */
    fun gentleHalo(halo: View): Animator {
        halo.alpha = 0.55f
        return ObjectAnimator.ofPropertyValuesHolder(
            halo,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.18f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.18f),
            PropertyValuesHolder.ofFloat("alpha", 0.55f, 0.12f)
        ).apply {
            duration = 1900
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = FastOutSlowInInterpolator()
            start()
        }
    }

    /** Subtle pop when a PIN dot fills. */
    fun popDot(dot: View) {
        dot.scaleX = 0.6f
        dot.scaleY = 0.6f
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
    val PHONE_INPUT = InputType.TYPE_CLASS_PHONE
}
