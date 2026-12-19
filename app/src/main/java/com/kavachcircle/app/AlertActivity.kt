package com.kavachcircle.app

import android.Manifest
import android.animation.Animator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.progressindicator.LinearProgressIndicator

/** Full-screen urgent alert on a guardian's phone. Serious alerts auto-call after 15 seconds. */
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
    private var haloAnim: Animator? = null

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
        haloAnim?.cancel()
        handler.removeCallbacks(tickRunnable)
        super.onDestroy()
    }

    private fun render() {
        haloAnim?.cancel()
        handler.removeCallbacks(tickRunnable)

        val type = intent.getStringExtra("type") ?: ""
        val body = intent.getStringExtra("body") ?: ""
        val code = intent.getStringExtra("code") ?: ""
        val title = titleFor(type)
        val serious = type in AUTO_CALL
        val isRed = type == "DURESS" || type == "TAMPER"
        val accent = when {
            isRed -> Ui.red(this)
            serious || type == "APPROVE_REQ" -> Ui.amber(this)
            else -> Ui.primary(this)
        }
        val accentSoft = when {
            isRed -> Ui.redSoft(this)
            serious || type == "APPROVE_REQ" -> Ui.amberSoft(this)
            else -> Ui.primarySoft(this)
        }
        vibrate(serious)

        val who = Prefs.victimName(this).ifBlank { "them" }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(this@AlertActivity, 20),
                Ui.dp(this@AlertActivity, 32),
                Ui.dp(this@AlertActivity, 20),
                Ui.dp(this@AlertActivity, 28)
            )
        }

        val (hero, hi) = Ui.card(this, fill = accentSoft, stroke = accent, padH = 20, padV = 22, top = 0)
        val (orb, halo) = Ui.statusOrb(
            this,
            if (isRed) R.drawable.ic_warning else R.drawable.ic_bell,
            accent,
            Ui.surface(this),
            72
        )
        haloAnim = Ui.gentleHalo(halo)
        hi.addView(orb)
        hi.addView(Ui.space(this, 14))
        hi.addView(Ui.statusPill(this, "S.P.D Guardian Alert", accent, Ui.surface(this)))
        hi.addView(Ui.headline(this, title, accent, top = 10))
        hi.addView(Ui.text(this, body, 15.5f, Ui.ink(this), top = 8))

        if (serious) {
            val cd = Ui.text(this, "", 14f, accent, medium = true, top = 14)
            countdownView = cd
            hi.addView(cd)
            val bar = Ui.progress(this, 1f, accent, top = 6)
            countdownBar = bar
            hi.addView(bar)
            countdown = AUTO_CALL_SEC
            handler.post(tickRunnable)
        }
        root.addView(hero)

        root.addView(
            Ui.primaryButton(
                this, "Call $who now",
                fill = Ui.primary(this), fg = Ui.onPrimary(this),
                iconRes = R.drawable.ic_phone, top = 18
            ) { callVictim() }
        )

        if (type == "APPROVE_REQ" && code.isNotEmpty()) {
            root.addView(
                Ui.primaryButton(
                    this, "Block this payment",
                    fill = Ui.red(this), fg = Ui.onRed(this),
                    iconRes = R.drawable.ic_close, top = 10
                ) {
                    Messenger.sms(this, Prefs.victimPhone(this), "NO $code")
                    showDone("Payment blocked", "You told $who not to pay. Call them to make sure they are safe.", Ui.red(this), Ui.redSoft(this))
                }
            )
            root.addView(
                Ui.primaryButton(
                    this, "Approve this payment",
                    fill = Ui.safe(this), fg = Ui.onSafe(this),
                    iconRes = R.drawable.ic_check, top = 10
                ) {
                    Messenger.sms(this, Prefs.victimPhone(this), "YES $code")
                    showDone("Payment approved", "$who can now continue the payment.", Ui.safe(this), Ui.safeSoft(this))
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
            addView(root)
        })
        Ui.slideFadeIn(hero, 0)
    }

    private fun showDone(heading: String, msg: String, accent: Int, soft: Int) {
        haloAnim?.cancel()
        countdown = -1
        handler.removeCallbacks(tickRunnable)
        val who = Prefs.victimName(this).ifBlank { "them" }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(this@AlertActivity, 20),
                Ui.dp(this@AlertActivity, 44),
                Ui.dp(this@AlertActivity, 20),
                Ui.dp(this@AlertActivity, 28)
            )
        }
        val (card, ci) = Ui.card(this, fill = soft, stroke = accent, padH = 20, padV = 24, top = 0)
        val (orb, _) = Ui.statusOrb(this, R.drawable.ic_check, accent, Ui.surface(this), 68)
        ci.addView(orb)
        ci.addView(Ui.headline(this, heading, accent, top = 14))
        ci.addView(Ui.text(this, msg, 15.5f, Ui.ink(this), top = 8))
        root.addView(card)

        root.addView(
            Ui.primaryButton(this, "Call $who now", iconRes = R.drawable.ic_phone, top = 18) { callVictim() }
        )
        root.addView(Ui.textButton(this, "Close", fg = Ui.muted(this), top = 6) { finish() })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.bg(this@AlertActivity))
            addView(root)
        })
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
