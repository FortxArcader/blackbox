package com.kavachcircle.app

import android.Manifest
import android.animation.Animator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * Rich gradient pause warning shown when a payment app or screen-share/remote-control tool is
 * active during a call. Keeps FLAG_SECURE so callers cannot see it during screen sharing.
 */
class InterventionActivity : AppCompatActivity() {

    companion object {
        @Volatile var visible = false

        fun launch(c: Context, app: String, kind: Int = 0) {
            val i = Intent(c, InterventionActivity::class.java)
                .putExtra("app", app)
                .putExtra("kind", kind)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (Settings.canDrawOverlays(c)) {
                val urgent = kind != 0
                val title = when (kind) {
                    2 -> "Screen sharing is on"
                    1 -> "$app opened during call"
                    else -> "Pause before you pay"
                }
                val sub = when (kind) {
                    2 -> "Caller can see OTPs in $app. Tap to stop."
                    1 -> "Remote-control app active. Tap to protect phone."
                    else -> "Long call + $app. Verify before paying."
                }
                OverlayBanner.show(c, title, sub, urgent, i)
                try {
                    c.startActivity(i)
                    return
                } catch (_: Exception) {
                    return
                }
            }
            Notify.fullScreen(
                c, i,
                if (kind != 0) "Stop. Do not share your screen" else "Pause before you pay",
                "You are on a call and opened $app. Tap to read this first."
            )
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var openedAt = 0L
    private lateinit var statusCard: MaterialCardView
    private lateinit var statusText: TextView
    private lateinit var demoReplyRow: LinearLayout
    private lateinit var continueBtn: MaterialButton
    private lateinit var askBtn: MaterialButton
    private var app = "a payment app"
    private var remote = false
    private var kind = 0
    private var dotAnim: Animator? = null

    private val refresh = object : Runnable {
        override fun run() {
            update()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        Ui.applySystemBars(this)
        app = intent.getStringExtra("app") ?: app
        kind = intent.getIntExtra("kind", 0)
        remote = kind != 0
        openedAt = System.currentTimeMillis()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(this@InterventionActivity, 18),
                Ui.dp(this@InterventionActivity, 28),
                Ui.dp(this@InterventionActivity, 18),
                Ui.dp(this@InterventionActivity, 28)
            )
        }

        val (hero, hi) = Ui.heroCard(
            this,
            if (remote) Ui.redStart(this) else Ui.amberStart(this),
            if (remote) Ui.redEnd(this) else Ui.amberEnd(this),
            padH = 22, padV = 24, top = 0
        )

        val (badge, dot) = Ui.glassBadge(
            this,
            when (kind) {
                2 -> "SCREEN SHARE DETECTED"
                1 -> "REMOTE APP DETECTED"
                else -> "PAUSE & VERIFY FIRST"
            },
            if (remote) Color.parseColor("#FECDD3") else Color.parseColor("#FEF08A")
        )
        dot?.let { dotAnim = Ui.pulseDot(it) }
        hi.addView(badge)

        when (kind) {
            2 -> {
                hi.addView(Ui.display(this, "Stop sharing your screen", top = 16))
                hi.addView(
                    Ui.text(
                        this,
                        "Your screen is being shared in $app while you are on a call.\n\n" +
                            "The caller can see your bank apps, passwords and OTPs. No bank or police officer needs to see your screen. Stop sharing now — your family has been told.",
                        15f, 0xF2FFFFFF.toInt(), top = 10
                    )
                )
            }
            1 -> {
                hi.addView(Ui.display(this, "Do not share your screen", top = 16))
                hi.addView(
                    Ui.text(
                        this,
                        "You opened $app during a call.\n\n" +
                            "This app lets another person control your phone. No bank, police officer or company will ever ask for this on a call. Your family has been told.",
                        15f, 0xF2FFFFFF.toInt(), top = 10
                    )
                )
            }
            else -> {
                hi.addView(Ui.display(this, "Pause before you pay", top = 16))
                hi.addView(
                    Ui.text(
                        this,
                        "You have been on a call for ${Engine.minutes().toInt()} minutes and just opened $app.\n\n" +
                            "Real CBI, police, customs or RBI officers never ask you to transfer money or \"verify\" savings on a call.",
                        15f, 0xF2FFFFFF.toInt(), top = 10
                    )
                )
            }
        }
        root.addView(hero)

        val (sc, si) = Ui.card(this, fill = Ui.primarySoft(this), stroke = Ui.primary(this), elevationDp = 0, top = 14)
        statusCard = sc
        statusText = Ui.text(this, "", 14.5f, Ui.ink(this), bold = true)
        si.addView(statusText)
        sc.visibility = View.GONE
        root.addView(sc)

        // Convenient inline buttons during live demo mode (works with zero SIM card)
        demoReplyRow = Ui.row(this, 10).apply { visibility = View.GONE }
        val demoYes = Ui.primaryButton(this, "Demo: Family YES", fill = Ui.safe(this), fg = Ui.onSafe(this), top = 0) {
            Prefs.setApprovalResult(this, true, "Rahul (Demo)")
            Messenger.recordDemo("REPLY_YES", "Demo guardian replied YES to payment request.")
            update()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(this@InterventionActivity, 6)
            }
        }
        val demoNo = Ui.primaryButton(this, "Demo: Family NO", fill = Ui.red(this), fg = Ui.onRed(this), top = 0) {
            Prefs.setApprovalResult(this, false, "Rahul (Demo)")
            Messenger.recordDemo("REPLY_NO", "Demo guardian replied NO. Payment blocked.")
            update()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(this@InterventionActivity, 6)
            }
        }
        demoReplyRow.addView(demoYes); demoReplyRow.addView(demoNo)
        root.addView(demoReplyRow)

        root.addView(
            Ui.gradientButton(
                this, "Call my family now",
                Ui.redStart(this), Ui.redEnd(this),
                iconRes = R.drawable.ic_phone, top = 18
            ) { callFamily() }
        )

        askBtn = Ui.primaryButton(
            this, "Ask family to approve (SMS)",
            fill = Ui.primary(this), fg = Ui.onPrimary(this),
            iconRes = R.drawable.ic_msg, top = 10
        ) { askApproval() }
        if (!remote) root.addView(askBtn)

        continueBtn = Ui.outlinedButton(this, "Continue without approval", top = 10) { continueAnyway() }
        root.addView(continueBtn)

        root.addView(Ui.textButton(this, "Go back to home screen", fg = Ui.muted(this), top = 6) { goHome() })
        root.addView(
            Ui.text(
                this,
                "Hidden from screen sharing so the caller cannot see this warning.",
                12.5f, Ui.muted(this), top = 10
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        )

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Ui.bg(this@InterventionActivity))
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_ALWAYS
            addView(root)
        })
        Ui.slideFadeIn(hero, 0)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { goHome() }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getIntExtra("kind", 0) != kind) {
            setIntent(intent)
            recreate()
        }
    }

    override fun onDestroy() {
        dotAnim?.cancel()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        visible = true
        OverlayBanner.hide()
        handler.post(refresh)
    }

    override fun onPause() {
        super.onPause()
        visible = false
        handler.removeCallbacks(refresh)
    }

    private fun update() {
        val wait = Prefs.continueWaitSec(this)
        val left = wait - ((System.currentTimeMillis() - openedAt) / 1000).toInt()
        val by = Prefs.approverName(this).ifBlank { "Your family" }
        val state = if (remote) Engine.APPROVAL_NONE else Prefs.approvalState(this)
        demoReplyRow.visibility = if (Prefs.demo(this) && state == Engine.APPROVAL_WAITING) View.VISIBLE else View.GONE

        when (state) {
            Engine.APPROVAL_WAITING -> {
                statusCard.visibility = View.VISIBLE
                statusCard.setCardBackgroundColor(Ui.primarySoft(this))
                statusCard.strokeColor = Ui.primary(this)
                statusText.text = "Waiting for your family to reply YES or NO by SMS…"
                statusText.setTextColor(Ui.primary(this))
                askBtn.isEnabled = false
                askBtn.alpha = 0.55f
            }
            Engine.APPROVAL_YES -> {
                statusCard.visibility = View.VISIBLE
                statusCard.setCardBackgroundColor(Ui.safeSoft(this))
                statusCard.strokeColor = Ui.safe(this)
                statusText.text = "$by replied YES. You can continue to the payment."
                statusText.setTextColor(Ui.safe(this))
                continueBtn.text = "Continue to payment"
                continueBtn.isEnabled = true
                continueBtn.alpha = 1f
                continueBtn.setTextColor(Ui.safe(this))
                continueBtn.strokeColor = ColorStateList.valueOf(Ui.safe(this))
                askBtn.isEnabled = false
                askBtn.alpha = 0.55f
                return
            }
            Engine.APPROVAL_NO -> {
                statusCard.visibility = View.VISIBLE
                statusCard.setCardBackgroundColor(Ui.redSoft(this))
                statusCard.strokeColor = Ui.red(this)
                statusText.text = "$by replied NO. Do not pay — hang up the call."
                statusText.setTextColor(Ui.red(this))
                continueBtn.isEnabled = false
                continueBtn.alpha = 0.55f
                continueBtn.text = "Payment blocked by family"
                askBtn.isEnabled = false
                askBtn.alpha = 0.55f
                return
            }
            else -> statusCard.visibility = View.GONE
        }
        if (left > 0) {
            continueBtn.isEnabled = false
            continueBtn.alpha = 0.6f
            continueBtn.text = "Continue without approval (${left}s)"
        } else {
            continueBtn.isEnabled = true
            continueBtn.alpha = 1f
            continueBtn.text = "Continue without approval"
        }
    }

    private fun callFamily() {
        Messenger.toGuardians(this, "HELP", Engine.minutes().toInt(), app)
        val g = Prefs.activeGuardians(this).firstOrNull() ?: return
        val canCall = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val i = Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:${g.phone}"))
        try { startActivity(i) } catch (_: Exception) { }
    }

    private fun askApproval() {
        if (Prefs.activeGuardians(this).isEmpty() && !Prefs.demo(this)) {
            statusCard.visibility = View.VISIBLE
            statusCard.setCardBackgroundColor(Ui.redSoft(this))
            statusCard.strokeColor = Ui.red(this)
            statusText.text = "Add a family guardian in S.P.D first."
            statusText.setTextColor(Ui.red(this))
            return
        }
        val code = Crypto.approvalCode()
        Prefs.startApproval(this, code)
        if (Prefs.activeGuardians(this).isNotEmpty()) {
            Messenger.toGuardians(this, "APPROVE_REQ", Engine.minutes().toInt(), app, code)
        } else {
            Messenger.recordDemo("APPROVE_REQ", Messenger.text(this, "APPROVE_REQ", Engine.minutes().toInt(), app, code))
        }
        update()
    }

    private fun continueAnyway() {
        if (remote || Prefs.approvalState(this) != Engine.APPROVAL_YES) {
            Messenger.toGuardians(this, "CONTINUED", app = app)
        }
        if (remote) Engine.remoteCleared = true else { Engine.pauseCleared = true; Prefs.clearApproval(this) }
        OverlayBanner.hide()
        finish()
    }

    private fun goHome() {
        OverlayBanner.hide()
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
