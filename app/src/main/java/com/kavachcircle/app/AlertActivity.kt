package com.kavachcircle.app

import android.Manifest
import android.animation.Animator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.progressindicator.LinearProgressIndicator

/** Rich gradient full-screen alert for a guardian's phone. */
class AlertActivity : AppCompatActivity() {

    companion object {
        private const val AUTO_CALL_SEC = 15
        private val AUTO_CALL = setOf("ALERT", "HELP", "DURESS", "TAMPER")

        fun launch(c: Context, type: String, body: String, code: String) {
            val i = Intent(c, AlertActivity::class.java)
                .putExtra("type", type)
                .putExtra("body", body)
                .putExtra("code", code)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val title = titleFor(type)
            if (Settings.canDrawOverlays(c)) {
                try {
                    c.startActivity(i)
                    Notify.info(c, title, body)
                    return
                } catch (_: Exception) { }
            }
            Notify.fullScreen(c, i, title, body)
        }

        fun titleFor(type: String): String = when (type) {
            "ALERT" -> "Coercion alert"
            "HELP" -> "They need you now"
            "APPROVE_REQ" -> "Payment approval needed"
            "DURESS" -> "Duress PIN used"
            "TAMPER" -> "S.P.D is being removed"
            else -> "S.P.D Alert"
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var countdown = -1
    private var countdownView: TextView? = null
    private var countdownBar: LinearProgressIndicator? = null
    private var dotAnim: Animator? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (countdown < 0) return
            if (countdown == 0) {
                countdown = -1
                callVictim()
                return
            }
            val who = Prefs.victimName(this@AlertActivity).ifBlank { "them" }
            countdownView?.text = "Calling $who automatically in ${countdown}s"
            countdownBar?.setProgressCompat((countdown * 100 / AUTO_CALL_SEC).coerceIn(0, 100), true)
            countdown--
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        Ui.applySystemBars(this)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    override fun onDestroy() {
        dotAnim?.cancel()
        handler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }

    private fun render() {
        dotAnim?.cancel()
        handler.removeCallbacks(tickRunnable)

        val type = intent.getStringExtra("type") ?: ""
        val body = intent.getStringExtra("body") ?: ""
        val code = intent.getStringExtra("code") ?: ""
        val title = titleFor(type)
        val serious = type in AUTO_CALL
        val isRed = type == "DURESS" || type == "TAMPER" || type == "ALERT"
        val start = when {
            isRed -> Ui.redStart(this)
            type == "HELP" || type == "APPROVE_REQ" -> Ui.amberStart(this)
            else -> Ui.primaryDeep(this)
        }
        val end = when {
            isRed -> Ui.redEnd(this)
            type == "HELP" || type == "APPROVE_REQ" -> Ui.amberEnd(this)
            else -> Ui.indigo(this)
        }
        vibrate(serious)

        val who = Prefs.victimName(this).ifBlank { "them" }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(this@AlertActivity, 18),
                Ui.dp(this@AlertActivity, 28),
                Ui.dp(this@AlertActivity, 18),
                Ui.dp(this@AlertActivity, 28)
            )
        }

        val (hero, hi) = Ui.heroCard(this, start, end, padH = 22, padV = 24, top = 0)
        val (badge, dot) = Ui.glassBadge(this, "GUARDIAN ALERT", Color.parseColor("#FEF08A"))
        dot?.let { dotAnim = Ui.pulseDot(it) }
        hi.addView(badge)
        hi.addView(Ui.display(this, title, top = 16))
        hi.addView(Ui.text(this, body, 15f, 0xF2FFFFFF.toInt(), top = 10))

        if (serious) {
            val cd = Ui.numeric(this, "", 13.5f, Color.WHITE, bold = true, top = 16)
            countdownView = cd
            hi.addView(cd)
            val bar = Ui.progress(this, 1f, Color.WHITE, 0x45FFFFFF, top = 8)
            countdownBar = bar
            hi.addView(bar)
            countdown = AUTO_CALL_SEC
            handler.post(tickRunnable)
        }
        root.addView(hero)

        root.addView(
            Ui.gradientButton(
                this, "Call $who now",
                Ui.primary(this), Ui.indigo(this),
                iconRes = R.drawable.ic_phone, top = 18
            ) { callVictim() }
        )

        if (type == "APPROVE_REQ" && code.isNotEmpty()) {
            root.addView(
                Ui.gradientButton(
                    this, "Block this payment",
                    Ui.redStart(this), Ui.redEnd(this),
                    iconRes = R.drawable.ic_close, top = 10
                ) {
                    val ph = Prefs.victimPhone(this)
                    if (ph.isNotEmpty()) Messenger.sms(this, ph, "NO $code")
                    if (Prefs.demo(this)) {
                        Prefs.setApprovalResult(this, false, "Guardian (Demo)")
                        Messenger.recordDemo("REPLY_NO", "Guardian replied NO to payment approval ($code).")
                    }
                    showDone("Payment blocked", "You told $who not to pay. Call them to check they are safe.", Ui.redStart(this), Ui.redEnd(this))
                }
            )
            root.addView(
                Ui.gradientButton(
                    this, "Approve this payment",
                    Ui.safeStart(this), Ui.safeEnd(this),
                    iconRes = R.drawable.ic_check, top = 10
                ) {
                    val ph = Prefs.victimPhone(this)
                    if (ph.isNotEmpty()) Messenger.sms(this, ph, "YES $code")
                    if (Prefs.demo(this)) {
                        Prefs.setApprovalResult(this, true, "Guardian (Demo)")
                        Messenger.recordDemo("REPLY_YES", "Guardian replied YES to payment approval ($code).")
                    }
                    showDone("Payment approved", "$who can now continue the payment.", Ui.safeStart(this), Ui.safeEnd(this))
                }
            )
        }

        if (serious) {
            root.addView(
                Ui.outlinedButton(this, "Stop automatic call", top = 10) {
                    countdown = -1
                    handler.removeCallbacks(tickRunnable)
                    countdownView?.text = "Automatic call stopped."
                    countdownBar?.setProgressCompat(0, true)
                }
            )
        }
        root.addView(Ui.textButton(this, "Close", fg = Ui.muted(this), top = 6) { finish() })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.bg(this@AlertActivity))
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(root)
        })
        Ui.slideFadeIn(hero, 0)
    }

    private fun showDone(heading: String, msg: String, start: Int, end: Int) {
        dotAnim?.cancel()
        countdown = -1
        handler.removeCallbacks(tickRunnable)
        val who = Prefs.victimName(this).ifBlank { "them" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(this@AlertActivity, 18),
                Ui.dp(this@AlertActivity, 40),
                Ui.dp(this@AlertActivity, 18),
                Ui.dp(this@AlertActivity, 28)
            )
        }
        val (hero, hi) = Ui.heroCard(this, start, end, padH = 22, padV = 26, top = 0)
        val (b, _) = Ui.glassBadge(this, "SENT")
        hi.addView(b)
        hi.addView(Ui.display(this, heading, top = 14))
        hi.addView(Ui.text(this, msg, 15f, 0xF2FFFFFF.toInt(), top = 8))
        root.addView(hero)

        root.addView(
            Ui.gradientButton(this, "Call $who now", Ui.primary(this), Ui.indigo(this), iconRes = R.drawable.ic_phone, top = 18) {
                callVictim()
            }
        )
        root.addView(Ui.textButton(this, "Close", fg = Ui.muted(this), top = 6) { finish() })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.bg(this@AlertActivity))
            addView(root)
        })
        Ui.slideFadeIn(hero, 0)
    }

    private fun callVictim() {
        countdown = -1
        handler.removeCallbacks(tickRunnable)
        val ph = Prefs.victimPhone(this)
        if (ph.isEmpty()) return
        val canCall = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        try {
            startActivity(Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$ph")))
        } catch (_: Exception) { }
    }

    @Suppress("DEPRECATION")
    private fun vibrate(strong: Boolean) {
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val pattern = if (strong) longArrayOf(0, 500, 250, 500, 250, 500) else longArrayOf(0, 250)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pattern, -1))
            else v.vibrate(pattern, -1)
        } catch (_: Exception) { }
    }
}
