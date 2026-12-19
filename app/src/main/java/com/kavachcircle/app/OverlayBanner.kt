package com.kavachcircle.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs

/**
 * Floating call-protection warning banner drawn on top of other apps when the user grants
 * "Display over other apps". Hidden from screen sharing (FLAG_SECURE) so scammers cannot see it.
 */
object OverlayBanner {
    private val main = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var currentWm: WindowManager? = null
    private var dismissRunnable: Runnable? = null

    fun show(
        context: Context,
        title: String,
        subtitle: String,
        urgent: Boolean,
        target: Intent,
        autoHideMs: Long = 18_000L
    ) {
        val appCtx = context.applicationContext
        if (!Settings.canDrawOverlays(appCtx)) return
        main.post { showOnMain(appCtx, title, subtitle, urgent, target, autoHideMs) }
    }

    fun hide() {
        main.post { removeNow(animate = true) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOnMain(
        c: Context,
        title: String,
        subtitle: String,
        urgent: Boolean,
        target: Intent,
        autoHideMs: Long
    ) {
        removeNow(animate = false)
        val wm = c.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val accent = ContextCompat.getColor(c, if (urgent) R.color.spd_red else R.color.spd_amber)
        val surface = ContextCompat.getColor(c, R.color.spd_surface)
        val ink = ContextCompat.getColor(c, R.color.spd_ink)
        val muted = ContextCompat.getColor(c, R.color.spd_muted)
        val d = c.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val outer = FrameLayout(c).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }

        val card = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            elevation = dp(10).toFloat()
            setPadding(dp(14), dp(12), dp(10), dp(12))
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), accent)
            }
        }

        val iconBox = FrameLayout(c).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    ContextCompat.getColor(c, if (urgent) R.color.spd_red_start else R.color.spd_amber_start),
                    ContextCompat.getColor(c, if (urgent) R.color.spd_red_end else R.color.spd_amber_end)
                )
            ).apply {
                cornerRadius = dp(13).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) }
            addView(ImageView(c).apply {
                setImageResource(if (urgent) R.drawable.ic_warning else R.drawable.ic_shield_nav)
                setColorFilter(0xFFFFFFFF.toInt())
                layoutParams = FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            })
        }
        card.addView(iconBox)

        val textCol = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(c).apply {
                text = title
                textSize = 14f
                setTextColor(ink)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                maxLines = 1
            })
            addView(TextView(c).apply {
                text = subtitle
                textSize = 12f
                setTextColor(muted)
                maxLines = 2
            })
        }
        card.addView(textCol)

        val openBtn = TextView(c).apply {
            text = "Open"
            textSize = 13f
            setTextColor(ContextCompat.getColor(c, if (urgent) R.color.spd_on_red else R.color.spd_on_amber))
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = GradientDrawable().apply {
                setColor(accent)
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
        }
        card.addView(openBtn)

        val closeBtn = ImageView(c).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(muted)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginStart = dp(4) }
        }
        card.addView(closeBtn)

        outer.addView(
            card,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val topBase = dp(40)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = topBase
        }

        val launchTarget = {
            removeNow(animate = false)
            try {
                c.startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            } catch (_: Exception) {
            }
        }
        openBtn.setOnClickListener { launchTarget() }
        closeBtn.setOnClickListener { removeNow(animate = true) }

        var downY = 0f
        var startY = 0
        var moved = false
        card.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = e.rawY
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = e.rawY - downY
                    if (abs(dy) > dp(6)) moved = true
                    if (moved) {
                        val next = (startY + dy.toInt()).coerceIn(dp(12), dp(220))
                        params.y = next
                        try {
                            wm.updateViewLayout(outer, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        launchTarget()
                    } else if (params.y < dp(24)) {
                        removeNow(animate = true)
                    } else {
                        // Gentle vertical settle animation on the card itself
                        v.translationY = -dp(4).toFloat()
                        SpringAnimation(v, DynamicAnimation.TRANSLATION_Y, 0f).apply {
                            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                            spring.dampingRatio = SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY
                            start()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }

        try {
            card.alpha = 0f
            card.translationY = -dp(48).toFloat()
            wm.addView(outer, params)
            currentView = outer
            currentWm = wm
            card.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260)
                .setInterpolator(DecelerateInterpolator())
                .start()

            val r = Runnable { removeNow(animate = true) }
            dismissRunnable = r
            main.postDelayed(r, autoHideMs)
        } catch (_: Exception) {
            currentView = null
            currentWm = null
        }
    }

    private fun removeNow(animate: Boolean) {
        dismissRunnable?.let { main.removeCallbacks(it) }
        dismissRunnable = null
        val v = currentView ?: return
        val wm = currentWm ?: return
        currentView = null
        currentWm = null
        if (animate) {
            v.animate()
                .alpha(0f)
                .translationY(-80f)
                .setDuration(180)
                .withEndAction {
                    try {
                        wm.removeViewImmediate(v)
                    } catch (_: Exception) {
                    }
                }
                .start()
        } else {
            try {
                wm.removeViewImmediate(v)
            } catch (_: Exception) {
            }
        }
    }
}
