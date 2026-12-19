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
 * Rich, natural Material 3 UI toolkit with smooth gradients, soft shadows,
 * squircle icon badges, Bento grid tiles, tabular numerals, and spring physics.
 * Automatically adapts to light and dark mode via colors.xml / values-night/colors.xml.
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
    fun primaryDeep(c: Context) = ContextCompat.getColor(c, R.color.spd_primary_deep)
    fun onPrimary(c: Context) = ContextCompat.getColor(c, R.color.spd_on_primary)
    fun primarySoft(c: Context) = ContextCompat.getColor(c, R.color.spd_primary_container)

    fun safe(c: Context) = ContextCompat.getColor(c, R.color.spd_safe)
    fun safeStart(c: Context) = ContextCompat.getColor(c, R.color.spd_safe_start)
    fun safeEnd(c: Context) = ContextCompat.getColor(c, R.color.spd_safe_end)
    fun onSafe(c: Context) = ContextCompat.getColor(c, R.color.spd_on_safe)
    fun safeSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_safe_container)

    fun slateStart(c: Context) = ContextCompat.getColor(c, R.color.spd_slate_start)
    fun slateEnd(c: Context) = ContextCompat.getColor(c, R.color.spd_slate_end)

    fun amber(c: Context) = ContextCompat.getColor(c, R.color.spd_amber)
    fun amberStart(c: Context) = ContextCompat.getColor(c, R.color.spd_amber_start)
    fun amberEnd(c: Context) = ContextCompat.getColor(c, R.color.spd_amber_end)
    fun onAmber(c: Context) = ContextCompat.getColor(c, R.color.spd_on_amber)
    fun amberSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_amber_container)

    fun red(c: Context) = ContextCompat.getColor(c, R.color.spd_red)
    fun redStart(c: Context) = ContextCompat.getColor(c, R.color.spd_red_start)
    fun redEnd(c: Context) = ContextCompat.getColor(c, R.color.spd_red_end)
    fun onRed(c: Context) = ContextCompat.getColor(c, R.color.spd_on_red)
    fun redSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_red_container)

    fun indigo(c: Context) = ContextCompat.getColor(c, R.color.spd_indigo)
    fun indigoSoft(c: Context) = ContextCompat.getColor(c, R.color.spd_indigo_container)

    fun isDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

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

    // ------------------------------------------------------------------ shapes & gradients

    fun round(c: Context, fill: Int, stroke: Int = Color.TRANSPARENT, radiusDp: Int = 16, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(c, radiusDp).toFloat()
            if (stroke != Color.TRANSPARENT && strokeDp > 0) setStroke(dp(c, strokeDp), stroke)
        }

    fun gradient(
        c: Context,
        startColor: Int,
        endColor: Int,
        radiusDp: Int = 24,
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

    private fun makeRippleColor(c: Context, base: Int): ColorStateList {
        val alpha = if (isDark(c)) 0x33 else 0x1E
        val col = (alpha shl 24) or (base and 0x00FFFFFF)
        return ColorStateList.valueOf(col)
    }

    private fun whiteRipple(): ColorStateList = ColorStateList.valueOf(0x38FFFFFF)

    // ------------------------------------------------------------------ typography

    private fun font(bold: Boolean, medium: Boolean = false, black: Boolean = false): Typeface = when {
        black -> Typeface.create("sans-serif-black", Typeface.NORMAL)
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
            typeface = font(bold = true, black = false)
            letterSpacing = -0.025f
            setLineSpacing(0f, 1.12f)
        }

    fun display(c: Context, s: String, color: Int = Color.WHITE, top: Int = 0): TextView =
        text(c, s, 28f, color, bold = true, top = top).apply {
            letterSpacing = -0.03f
            setLineSpacing(0f, 1.08f)
        }

    fun numeric(c: Context, s: String, size: Float = 15f, color: Int = ink(c), bold: Boolean = true, top: Int = 0): TextView =
        text(c, s, size, color, bold = bold, top = top).apply {
            fontFeatureSettings = "tnum"
        }

    fun sectionTitle(c: Context, s: String, top: Int = 22): TextView =
        text(c, s, 13f, muted(c), bold = true, top = top).apply {
            setPadding(dp(c, 4), 0, 0, dp(c, 8))
            letterSpacing = 0.04f
            text = s.uppercase()
        }

    fun statusPill(c: Context, label: String, fg: Int, bgFill: Int): TextView = TextView(c).apply {
        text = label
        textSize = 11.5f
        setTextColor(fg)
        typeface = font(bold = true)
        background = pill(c, bgFill)
        setPadding(dp(c, 10), dp(c, 4), dp(c, 10), dp(c, 4))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    /** Translucent frosted badge placed inside gradient hero cards. */
    fun glassBadge(c: Context, label: String, dotColor: Int? = null): Pair<LinearLayout, View?> {
        val wrap = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pill(c, 0x2BFFFFFF, 0x4DFFFFFF, 1)
            setPadding(dp(c, 11), dp(c, 5), dp(c, 12), dp(c, 5))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        var dotView: View? = null
        if (dotColor != null) {
            val d = View(c).apply {
                background = oval(c, dotColor)
                layoutParams = LinearLayout.LayoutParams(dp(c, 8), dp(c, 8)).apply {
                    marginEnd = dp(c, 7)
                }
            }
            dotView = d
            wrap.addView(d)
        }
        wrap.addView(TextView(c).apply {
            text = label
            textSize = 11.5f
            setTextColor(Color.WHITE)
            typeface = font(bold = true)
            letterSpacing = 0.05f
        })
        return wrap to dotView
    }

    /** Frosted signal chip inside the gradient hero card. */
    fun glassChip(c: Context, label: String): TextView = TextView(c).apply {
        text = label
        textSize = 12.5f
        typeface = font(bold = false, medium = true)
        gravity = Gravity.CENTER
        setPadding(dp(c, 10), dp(c, 9), dp(c, 10), dp(c, 9))
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(c, 8)
        }
        setGlassChip(this, active = false, urgent = false)
    }

    fun setGlassChip(t: TextView, active: Boolean, urgent: Boolean = false) {
        val c = t.context
        if (active) {
            val fg = if (urgent) Color.parseColor("#B91C1C") else Color.parseColor("#0F766E")
            t.setTextColor(fg)
            t.background = pill(c, Color.WHITE, Color.WHITE, 1)
            t.typeface = font(bold = true)
        } else {
            t.setTextColor(0xE6FFFFFF.toInt())
            t.background = pill(c, 0x24FFFFFF, 0x3DFFFFFF, 1)
            t.typeface = font(bold = false, medium = true)
        }
    }

    // ------------------------------------------------------------------ cards & Bento tiles

    fun card(
        c: Context,
        fill: Int = surface(c),
        stroke: Int = if (isDark(c)) outline(c) else Color.TRANSPARENT,
        padH: Int = 18,
        padV: Int = 16,
        top: Int = 12,
        radiusDp: Int = 22,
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
                setRippleColor(makeRippleColor(c, primary(c)))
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

    /** Expressive diagonal gradient hero card with soft drop shadow. */
    fun heroCard(
        c: Context,
        startColor: Int,
        endColor: Int,
        padH: Int = 20,
        padV: Int = 20,
        top: Int = 8,
        radiusDp: Int = 26,
        elevationDp: Int = 6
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

    /** Modern elevated Bento grid tile with squircle icon badge and top-right status pill. */
    fun bentoTile(
        c: Context,
        iconRes: Int,
        fg: Int,
        bgFill: Int,
        title: String,
        subtitle: String,
        badgeText: String? = null,
        badgeFg: Int = safe(c),
        badgeBg: Int = safeSoft(c),
        onClick: () -> Unit
    ): MaterialCardView {
        val (cv, inner) = card(c, padH = 15, padV = 15, top = 0, radiusDp = 22, onClick = onClick)
        cv.minimumHeight = dp(c, 126)

        val topRow = row(c, 0)
        topRow.addView(squircleBadge(c, iconRes, fg, bgFill, 42))
        topRow.addView(View(c).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        if (!badgeText.isNullOrBlank()) {
            topRow.addView(statusPill(c, badgeText, badgeFg, badgeBg))
        }
        inner.addView(topRow)

        inner.addView(text(c, title, 15.5f, ink(c), bold = true, top = 12))
        inner.addView(text(c, subtitle, 12.5f, muted(c), top = 2))
        return cv
    }

    /** Lays Bento tiles out in crisp 2-column rows with even spacing. */
    fun bentoRow(c: Context, left: View, right: View? = null, top: Int = 10): LinearLayout =
        LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(c, top)
            left.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(c, 6)
            }
            addView(left)
            if (right != null) {
                right.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = dp(c, 6)
                }
                addView(right)
            } else {
                addView(View(c).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(c, 6) }
                })
            }
        }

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
            minimumHeight = dp(c, 66)
            setPadding(dp(c, 16), dp(c, 13), dp(c, 14), dp(c, 13))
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
                setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick()
                }
            }
        }

        val badge = squircleBadge(c, iconRes, iconTint, iconBg, 42)
        (badge.layoutParams as LinearLayout.LayoutParams).marginEnd = dp(c, 14)
        r.addView(badge)

        val textCol = col(c)
        textCol.addView(text(c, title, 15.5f, ink(c), bold = true))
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
        typeface = font(bold = true)
        setTextColor(fg)
        backgroundTintList = ColorStateList.valueOf(fill)
        cornerRadius = dp(c, 16)
        insetTop = 0
        insetBottom = 0
        minimumHeight = dp(c, 54)
        minHeight = dp(c, 54)
        setPadding(dp(c, 18), dp(c, 12), dp(c, 18), dp(c, 12))
        elevation = dpf(c, 1f)
        stateListAnimator = null
        if (iconRes != null) {
            setIconResource(iconRes)
            iconTint = ColorStateList.valueOf(fg)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconPadding = dp(c, 10)
            iconSize = dp(c, 20)
        }
        layoutParams = lp(c, top)
        springPress(this, 0.965f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    /** Sleek gradient pill CTA button with soft shadow and spring bounce. */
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
        minimumHeight = dp(c, 56)
        elevation = dpf(c, 4f)
        setPadding(dp(c, 20), dp(c, 14), dp(c, 20), dp(c, 14))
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
                layoutParams = LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)).apply {
                    marginEnd = dp(c, 10)
                }
            })
        }
        addView(TextView(c).apply {
            text = label
            textSize = 15.5f
            setTextColor(fg)
            typeface = font(bold = true)
        })
        springPress(this, 0.965f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

    /** Frosted glass button for inside gradient hero cards. */
    fun glassButton(
        c: Context,
        label: String,
        solidWhite: Boolean = false,
        textColor: Int = Color.WHITE,
        iconRes: Int? = null,
        top: Int = 14,
        onClick: () -> Unit
    ): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        minimumHeight = dp(c, 48)
        setPadding(dp(c, 18), dp(c, 11), dp(c, 18), dp(c, 11))
        background = RippleDrawable(
            if (solidWhite) makeRippleColor(c, textColor) else whiteRipple(),
            round(
                c,
                if (solidWhite) Color.WHITE else 0x26FFFFFF,
                if (solidWhite) Color.WHITE else 0x4DFFFFFF,
                radiusDp = 14
            ),
            round(c, Color.WHITE, radiusDp = 14)
        )
        layoutParams = lp(c, top)
        isClickable = true
        isFocusable = true
        if (iconRes != null) {
            addView(ImageView(c).apply {
                setImageResource(iconRes)
                setColorFilter(textColor)
                layoutParams = LinearLayout.LayoutParams(dp(c, 19), dp(c, 19)).apply {
                    marginEnd = dp(c, 8)
                }
            })
        }
        addView(TextView(c).apply {
            text = label
            textSize = 14.5f
            setTextColor(textColor)
            typeface = font(bold = true)
        })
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
        textSize = 15f
        typeface = font(bold = true)
        setTextColor(fg)
        strokeColor = ColorStateList.valueOf(stroke)
        strokeWidth = dp(c, 1).coerceAtLeast(1)
        backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        cornerRadius = dp(c, 16)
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
        springPress(this, 0.97f)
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
        typeface = font(bold = true)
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
        textSize = 12.5f
        typeface = font(bold = true)
        setTextColor(fg)
        background = RippleDrawable(makeRippleColor(c, fg), pill(c, fill), pill(c, Color.WHITE))
        setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        isClickable = true
        isFocusable = true
        springPress(this, 0.94f)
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
            springPress(this, 0.9f)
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
            textSize = 16f
            typeface = font(bold = false, medium = true)
            setPadding(dp(c, 16), dp(c, 15), dp(c, 16), dp(c, 15))
            if (maxLength != null) filters = arrayOf(InputFilter.LengthFilter(maxLength))
            if (initial.isNotEmpty()) setText(initial)
        }
        til.addView(et)
        return til to et
    }

    fun progress(
        c: Context,
        fraction: Float,
        color: Int = primary(c),
        trackClr: Int = surfaceVar(c),
        top: Int = 10
    ): LinearProgressIndicator = LinearProgressIndicator(c).apply {
        max = 100
        trackThickness = dp(c, 7)
        trackCornerRadius = dp(c, 999)
        trackColor = trackClr
        setIndicatorColor(color)
        setProgressCompat((fraction.coerceIn(0f, 1f) * 100).toInt(), true)
        layoutParams = lp(c, top)
    }

    // ------------------------------------------------------------------ avatars & badges

    fun avatar(c: Context, letter: String, fg: Int, bgFill: Int, sizeDp: Int = 42): TextView = TextView(c).apply {
        text = letter
        textSize = sizeDp * 0.4f
        setTextColor(fg)
        typeface = font(bold = true)
        gravity = Gravity.CENTER
        background = oval(c, bgFill)
        layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
    }

    /** Modern rounded-square (squircle) icon badge. */
    fun squircleBadge(c: Context, res: Int, fg: Int, bgFill: Int, sizeDp: Int = 42): FrameLayout =
        FrameLayout(c).apply {
            background = round(c, bgFill, radiusDp = (sizeDp * 0.32f).toInt())
            layoutParams = LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp))
            addView(ImageView(c).apply {
                setImageResource(res)
                setColorFilter(fg)
                val iconSize = (sizeDp * 0.52f).toInt()
                layoutParams = FrameLayout.LayoutParams(dp(c, iconSize), dp(c, iconSize), Gravity.CENTER)
            })
        }

    fun statusOrb(
        c: Context,
        iconRes: Int,
        fg: Int,
        haloColor: Int,
        sizeDp: Int = 68,
        coreFill: Int = haloColor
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
        val coreSize = (sizeDp * 0.74f).toInt()
        val core = FrameLayout(c).apply {
            background = oval(c, coreFill)
            layoutParams = FrameLayout.LayoutParams(dp(c, coreSize), dp(c, coreSize), Gravity.CENTER)
            addView(ImageView(c).apply {
                setImageResource(iconRes)
                setColorFilter(fg)
                val iconSz = (sizeDp * 0.35f).toInt()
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

    fun keypadKey(c: Context, digit: String, onClick: () -> Unit): TextView = TextView(c).apply {
        text = digit
        textSize = 26f
        typeface = font(bold = true)
        fontFeatureSettings = "tnum"
        setTextColor(ink(c))
        gravity = Gravity.CENTER
        elevation = dpf(c, 2f)
        background = RippleDrawable(
            makeRippleColor(c, primary(c)),
            oval(c, surface(c), if (isDark(c)) outline(c) else Color.TRANSPARENT, 1),
            oval(c, Color.WHITE)
        )
        layoutParams = LinearLayout.LayoutParams(dp(c, 72), dp(c, 72)).apply {
            marginStart = dp(c, 12)
            marginEnd = dp(c, 12)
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
        background = RippleDrawable(makeRippleColor(c, ink(c)), oval(c, Color.TRANSPARENT), oval(c, Color.WHITE))
        layoutParams = LinearLayout.LayoutParams(dp(c, 72), dp(c, 72)).apply {
            marginStart = dp(c, 12)
            marginEnd = dp(c, 12)
        }
        isClickable = true
        isFocusable = true
        springPress(this, 0.90f)
        setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            onClick()
        }
    }

    // ------------------------------------------------------------------ natural smooth animations

    private val fastOutSlowIn = FastOutSlowInInterpolator()

    fun slideFadeIn(v: View, index: Int) {
        val offset = dp(v.context, 18).toFloat()
        v.alpha = 0f
        v.translationY = offset
        v.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(32L * index.coerceAtMost(5))
            .setDuration(270)
            .setInterpolator(fastOutSlowIn)
            .start()
    }

    fun slidePage(container: View, fromRight: Boolean) {
        val dist = dp(container.context, 28).toFloat()
        container.alpha = 0.25f
        container.translationX = if (fromRight) dist else -dist
        container.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(240)
            .setInterpolator(fastOutSlowIn)
            .start()
    }

    fun crossFade(container: View) {
        container.alpha = 0.45f
        container.translationY = dp(container.context, 8).toFloat()
        container.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(200)
            .setInterpolator(fastOutSlowIn)
            .start()
    }

    @SuppressLint("ClickableViewAccessibility")
    fun springPress(v: View, downScale: Float = 0.965f) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().scaleX(downScale).scaleY(downScale).setDuration(70).start()
                }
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

    fun gentleHalo(halo: View): Animator {
        halo.alpha = 0.45f
        return ObjectAnimator.ofPropertyValuesHolder(
            halo,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.24f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.24f),
            PropertyValuesHolder.ofFloat("alpha", 0.45f, 0.08f)
        ).apply {
            duration = 1800
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = FastOutSlowInInterpolator()
            start()
        }
    }

    fun pulseDot(dot: View): Animator =
        ObjectAnimator.ofPropertyValuesHolder(
            dot,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.35f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.35f),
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
    val PHONE_INPUT = InputType.TYPE_CLASS_PHONE
}
