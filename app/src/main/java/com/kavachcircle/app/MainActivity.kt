package com.kavachcircle.app

import android.animation.Animator
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.navigation.NavigationBarView
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * BLACKBOX (blackbox.apk) — Simple, clean 3-tab digital evidence assistant for investigators.
 * Tabs:
 *   1. Cases        — Pick a case, add/paste/import evidence (zero jargon on surface)
 *   2. Investigate  — Switch cleanly between Alerts, Story (timeline), and Ask AI (chat)
 *   3. More         — IoT Blackbox seal, Reports, Accuracy Score, AI Setup & Security Log
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val LOCK_AFTER_MS = 5 * 60 * 1000L
        private var unlocked = false
        private var duressMode = false
        private var lastActive = 0L
        private var fails = 0
        private var lockedUntil = 0L

        private const val TAB_CASES = 1
        private const val TAB_INVESTIGATE = 2
        private const val TAB_MORE = 3

        private val MAIN_TABS = setOf("cases", "investigate", "more")
    }

    private data class ChatMsg(val isUser: Boolean, val text: String, val meta: String = "", val cites: List<String> = emptyList())

    private lateinit var shell: LinearLayout
    private lateinit var headerBar: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var root: LinearLayout
    private lateinit var navDivider: View
    private lateinit var bottomNav: BottomNavigationView

    private val handler = Handler(Looper.getMainLooper())
    private val anims = ArrayList<Animator>()
    private var page = "cases"
    private var invMode = "alerts" // alerts | story | ai
    private var suppressNav = false
    private var animIndex = 0
    private var animateItems = false

    // Simple session state
    private val chatHistory = ArrayList<ChatMsg>()
    private var aiBusy = false
    private var pin = ""
    private var pinDots: List<View> = emptyList()
    private var loginHint: TextView? = null

    private val iotPoller = object : Runnable {
        override fun run() {
            if (unlocked && !duressMode && page == "more") {
                IotClient.poll(this@MainActivity) {
                    if (page == "more") build(false, Transition.NONE)
                }
            }
            handler.postDelayed(this, 5000L)
        }
    }

    private val importPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) handleImportedUri(uri)
    }

    private enum class Transition { NONE, FADE, FORWARD, BACK }

    // ------------------------------------------------------------------ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        Ui.applySystemBars(this)

        shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.bg(this@MainActivity))
        }
        headerBar = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setBackgroundColor(Ui.bg(this@MainActivity))
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 4), Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 28))
        }
        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
            isSmoothScrollingEnabled = true
            overScrollMode = View.OVER_SCROLL_ALWAYS
            clipToPadding = false
            addView(root)
        }
        navDivider = View(this).apply {
            setBackgroundColor(Ui.outline(this@MainActivity))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity, 1).coerceAtLeast(1))
        }
        bottomNav = buildBottomNav()

        shell.addView(headerBar)
        shell.addView(scroll)
        shell.addView(navDivider)
        shell.addView(bottomNav)
        setContentView(shell)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    page == "setup" || page == "lock" || page == "cases" -> moveTaskToBack(true)
                    page in MAIN_TABS -> nav("cases", Transition.FADE)
                    else -> nav("more", Transition.BACK)
                }
            }
        })
    }

    private fun buildBottomNav(): BottomNavigationView = BottomNavigationView(this).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setBackgroundColor(Ui.surface(this@MainActivity))
        elevation = Ui.dpf(this@MainActivity, 6f)
        labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_LABELED
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val tint = ColorStateList(states, intArrayOf(Ui.primary(this@MainActivity), Ui.muted(this@MainActivity)))
        itemIconTintList = tint
        itemTextColor = tint
        itemActiveIndicatorColor = ColorStateList.valueOf(Ui.primarySoft(this@MainActivity))
        menu.add(0, TAB_CASES, 0, "Cases").setIcon(R.drawable.ic_folder)
        menu.add(0, TAB_INVESTIGATE, 1, "Investigate").setIcon(R.drawable.ic_sparkle)
        menu.add(0, TAB_MORE, 2, "More").setIcon(R.drawable.ic_chip)
        setOnItemSelectedListener { item ->
            if (suppressNav) return@setOnItemSelectedListener true
            val next = when (item.itemId) {
                TAB_INVESTIGATE -> "investigate"
                TAB_MORE -> "more"
                else -> "cases"
            }
            if (next != page) nav(next, Transition.FADE)
            true
        }
    }

    override fun onResume() {
        super.onResume()
        Ui.applySystemBars(this)
        val now = System.currentTimeMillis()
        when {
            !BlackboxStore.isSetupComplete(this) -> page = "setup"
            !unlocked || now - lastActive > LOCK_AFTER_MS -> {
                unlocked = false; duressMode = false; pin = ""; page = "lock"
            }
            page == "setup" || page == "lock" -> page = "cases"
        }
        build(withAnim = true, transition = Transition.NONE)
        handler.removeCallbacks(iotPoller)
        handler.postDelayed(iotPoller, 3000L)
    }

    override fun onPause() {
        super.onPause()
        lastActive = System.currentTimeMillis()
        handler.removeCallbacks(iotPoller)
    }

    override fun onDestroy() {
        stopAnims()
        super.onDestroy()
    }

    private fun stopAnims() {
        anims.forEach { it.cancel() }
        anims.clear()
    }

    private fun nav(target: String, transition: Transition = Transition.FORWARD) {
        page = target
        build(withAnim = transition != Transition.NONE, transition = transition)
        scroll.post { scroll.smoothScrollTo(0, 0) }
    }

    private fun add(v: View) {
        root.addView(v)
        if (animateItems) Ui.slideFadeIn(v, animIndex++)
    }

    private fun build(withAnim: Boolean, transition: Transition = Transition.FADE) {
        stopAnims()
        headerBar.removeAllViews()
        root.removeAllViews()
        animateItems = withAnim && transition != Transition.NONE
        animIndex = 0
        pinDots = emptyList()
        loginHint = null

        val showTabs = unlocked && !duressMode && BlackboxStore.isSetupComplete(this) && page in MAIN_TABS
        bottomNav.visibility = if (showTabs) View.VISIBLE else View.GONE
        navDivider.visibility = if (showTabs) View.VISIBLE else View.GONE
        if (showTabs) {
            suppressNav = true
            bottomNav.selectedItemId = when (page) {
                "investigate" -> TAB_INVESTIGATE
                "more" -> TAB_MORE
                else -> TAB_CASES
            }
            suppressNav = false
        }

        when {
            page == "setup" -> setupPage()
            page == "lock" -> lockPage()
            duressMode -> decoyPage()
            page == "cases" -> casesTab()
            page == "investigate" -> investigateTab()
            page == "more" -> moreTab()
            page == "ai_settings" -> aiSettingsPage()
            page == "audit" -> auditPage()
            else -> casesTab()
        }

        when (transition) {
            Transition.FORWARD -> Ui.slidePage(root, true)
            Transition.BACK -> Ui.slidePage(root, false)
            Transition.FADE -> Ui.crossFade(root)
            Transition.NONE -> { root.alpha = 1f; root.translationX = 0f; root.translationY = 0f }
        }
    }

    private fun setHeader(title: String, backTo: String? = null, showLogo: Boolean = false, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(this@MainActivity, 62)
            setPadding(Ui.dp(this@MainActivity, if (backTo != null) 8 else 18), Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 6))
        }
        if (backTo != null) bar.addView(Ui.iconButton(this, R.drawable.ic_back) { nav(backTo, Transition.BACK) })
        else if (showLogo) bar.addView(Ui.logo(this, 32).apply { (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@MainActivity, 10) })

        bar.addView(Ui.text(this, title, if (backTo != null) 19f else 22f, Ui.ink(this), weight = 800).apply {
            letterSpacing = -0.02f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (backTo != null) marginStart = Ui.dp(this@MainActivity, 4)
            }
        })
        if (actionLabel != null && onAction != null) {
            bar.addView(Ui.pillTag(this, actionLabel, Ui.primary(this), Ui.primarySoft(this), onAction))
        }
        headerBar.addView(bar)
    }

    // ------------------------------------------------------------------ SETUP & LOCK

    private fun setupPage() {
        val (hero, hi) = Ui.heroCard(this, Ui.primaryDeep(this), Ui.primaryEnd(this), padH = 22, padV = 26, top = 16)
        val (badge, dot) = Ui.glassBadge(this, "BLACKBOX", Color.parseColor("#6EE7B7"))
        dot?.let { anims.add(Ui.pulseDot(it)) }
        hi.addView(badge)
        hi.addView(Ui.display(this, "Simple evidence\nreview for investigators", top = 14))
        hi.addView(Ui.text(this, "Drop in phone logs, SMS text, or IoT box data. BLACKBOX builds one clear timeline and spots what looks wrong.", 13.5f, 0xE6FFFFFF.toInt(), top = 8))
        add(hero)

        val (fc, fi) = Ui.card(this, top = 14)
        fi.addView(Ui.text(this, "Quick Setup", 16f, Ui.ink(this), weight = 700))
        val (nTil, nEt) = Ui.input(this, "Your Name", initial = "Officer Team", top = 10)
        val (bTil, bEt) = Ui.input(this, "Badge / ID", initial = "IO-104", top = 10)
        val (pTil, pEt) = Ui.input(this, "4-digit PIN", Ui.PIN_INPUT, maxLength = 4, top = 10)
        val (dTil, dEt) = Ui.input(this, "Backup Hidden PIN (optional)", Ui.PIN_INPUT, maxLength = 4, top = 10)
        fi.addView(nTil); fi.addView(bTil); fi.addView(pTil); fi.addView(dTil)

        fi.addView(Ui.gradientButton(this, "Start BLACKBOX", Ui.primary(this), Ui.primaryEnd(this), top = 16) {
            val nm = nEt.text?.toString().orEmpty()
            val bg = bEt.text?.toString().orEmpty().ifBlank { "IO-104" }
            val mp = pEt.text?.toString().orEmpty()
            val dp = dEt.text?.toString().orEmpty()
            when {
                nm.isBlank() -> nTil.error = "Enter your name"
                mp.length != 4 -> { nTil.error = null; pTil.error = "Enter 4 digits" }
                dp.isNotEmpty() && (dp.length != 4 || dp == mp) -> { pTil.error = null; dTil.error = "Use a different 4-digit PIN or leave blank" }
                else -> {
                    BlackboxStore.setOfficer(this, nm, bg)
                    BlackboxStore.setPins(this, mp, dp)
                    BlackboxStore.cases(this)
                    BlackboxStore.addAudit(this, "SETUP", "Created vault for $bg.")
                    unlocked = true; duressMode = false; lastActive = System.currentTimeMillis()
                    nav("cases", Transition.FORWARD)
                }
            }
        })
        add(fc)
    }

    private fun lockPage() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 32), 0, Ui.dp(this@MainActivity, 10))
        }
        val box = FrameLayout(this).apply {
            background = Ui.round(this@MainActivity, Ui.surface(this@MainActivity), radiusDp = 24)
            elevation = Ui.dpf(this@MainActivity, 4f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 74), Ui.dp(this@MainActivity, 74))
            addView(Ui.logo(this@MainActivity, 50).apply { layoutParams = FrameLayout.LayoutParams(Ui.dp(this@MainActivity, 50), Ui.dp(this@MainActivity, 50), Gravity.CENTER) })
        }
        wrap.addView(box)
        wrap.addView(Ui.headline(this, "BLACKBOX", top = 16).apply { gravity = Gravity.CENTER_HORIZONTAL })
        val hint = Ui.text(this, "Enter your 4-digit PIN", 13.5f, Ui.muted(this), top = 4).apply { gravity = Gravity.CENTER_HORIZONTAL }
        loginHint = hint
        wrap.addView(hint)
        add(wrap)

        val dotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = Ui.lp(this@MainActivity, 18, 22)
        }
        val ds = ArrayList<View>()
        repeat(4) {
            val d = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 15), Ui.dp(this@MainActivity, 15)).apply {
                    marginStart = Ui.dp(this@MainActivity, 11); marginEnd = Ui.dp(this@MainActivity, 11)
                }
            }
            ds.add(d); dotRow.addView(d)
        }
        pinDots = ds
        add(dotRow)
        refreshDots(-1)

        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { keys ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; layoutParams = Ui.lp(this@MainActivity, 11) }
            keys.forEach { k ->
                when (k) {
                    "" -> r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 70), Ui.dp(this@MainActivity, 70)).apply { marginStart = Ui.dp(this@MainActivity, 11); marginEnd = Ui.dp(this@MainActivity, 11) } })
                    "⌫" -> r.addView(Ui.keypadBackspace(this) { onPinKey("⌫", dotRow) })
                    else -> r.addView(Ui.keypadKey(this, k) { onPinKey(k, dotRow) })
                }
            }
            add(r)
        }
        add(Ui.textButton(this, "Forgot PIN? Reset", fg = Ui.muted(this), top = 16) { confirmResetAll() })
    }

    private fun refreshDots(popIdx: Int) {
        pinDots.forEachIndexed { i, d ->
            val on = i < pin.length
            d.background = Ui.oval(this, if (on) Ui.primary(this) else Ui.surfaceAlt(this), if (on) Ui.primary(this) else Ui.outline(this), 1)
            if (on && i == popIdx) Ui.popDot(d)
        }
    }

    private fun onPinKey(k: String, dotRow: View) {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) {
            loginHint?.text = "Wait ${(lockedUntil - now) / 1000 + 1}s"; loginHint?.setTextColor(Ui.red(this)); Ui.shake(dotRow); return
        }
        if (k == "⌫") { pin = pin.dropLast(1); refreshDots(-1); return }
        if (pin.length >= 4) return
        pin += k; refreshDots(pin.length - 1)
        if (pin.length < 4) return
        val entered = pin
        handler.postDelayed({
            when (BlackboxStore.checkPin(this, entered)) {
                1 -> { fails = 0; pin = ""; unlocked = true; duressMode = false; lastActive = System.currentTimeMillis(); BlackboxStore.addAudit(this, "UNLOCK", "Opened vault."); nav("cases", Transition.FADE) }
                2 -> { fails = 0; pin = ""; unlocked = true; duressMode = true; lastActive = System.currentTimeMillis(); BlackboxStore.addAudit(this, "HIDDEN_PIN", "Backup hidden PIN entered."); nav("cases", Transition.FADE) }
                else -> { fails++; if (fails >= 5) { lockedUntil = System.currentTimeMillis() + 30_000; fails = 0 }; pin = ""; refreshDots(-1); loginHint?.text = "Wrong PIN. Try again."; loginHint?.setTextColor(Ui.red(this)); Ui.shake(dotRow) }
            }
        }, 120)
    }

    private fun decoyPage() {
        setHeader("Notes")
        val (c, ci) = Ui.card(this, top = 20)
        ci.addView(Ui.text(this, "No drafts yet", 16f, Ui.ink(this), weight = 700))
        ci.addView(Ui.outlinedButton(this, "Lock", top = 16) { unlocked = false; duressMode = false; pin = ""; nav("lock", Transition.FADE) })
        add(c)
    }

    // ------------------------------------------------------------------ TAB 1: CASES

    private fun casesTab() {
        val active = BlackboxStore.activeCase(this)
        val hasTamper = CryptoUtils.findTamperedRecords(active.records).isNotEmpty()
        val pending = active.findings.count { it.reviewState == ReviewState.PENDING }

        setHeader("BLACKBOX", showLogo = true, actionLabel = AiEngine.providerBadge(this)) {
            nav("ai_settings", Transition.FORWARD)
        }

        // One crystal-clear hero card
        val (hero, hi) = Ui.heroCard(
            this,
            if (hasTamper) Ui.redStart(this) else Ui.primaryDeep(this),
            if (hasTamper) Ui.redEnd(this) else Ui.primaryEnd(this),
            padH = 22, padV = 22, top = 6
        )
        val (b, dot) = Ui.glassBadge(
            this,
            if (hasTamper) "TAMPERING FOUND" else if (pending > 0) "$pending TO REVIEW" else "ALL CHECKED",
            if (hasTamper) Color.parseColor("#FECDD3") else if (pending > 0) Color.parseColor("#FEF08A") else Color.parseColor("#A7F3D0")
        )
        dot?.let { anims.add(Ui.pulseDot(it)) }
        hi.addView(b)
        hi.addView(Ui.display(this, active.title, top = 14))
        hi.addView(Ui.text(this, "${active.records.size} pieces of evidence saved securely.", 13.5f, 0xE6FFFFFF.toInt(), top = 4))
        hi.addView(Ui.glassButton(this, "Open Case →", solidWhite = true, textColor = if (hasTamper) Color.parseColor("#991B1B") else Ui.primaryDeep(this), top = 16) {
            invMode = "alerts"
            nav("investigate", Transition.FADE)
        })
        add(hero)

        // One single clean Add Evidence button
        add(Ui.gradientButton(this, "+ Add Evidence to This Case", Ui.iotStart(this), Ui.iotEnd(this), top = 12) {
            showAddEvidenceSheet(active)
        })

        // Clean Case Picker (zero clutter!)
        add(Ui.sectionTitle(this, "Your Cases", top = 22))
        BlackboxStore.cases(this).forEach { fc ->
            val sel = fc.id == active.id
            val bad = CryptoUtils.findTamperedRecords(fc.records).isNotEmpty()
            val (cv, ci) = Ui.card(
                this,
                fill = if (sel) Ui.primarySoft(this) else Ui.surface(this),
                stroke = if (sel) Ui.primary(this) else Color.TRANSPARENT,
                padH = 16, padV = 14, top = 8
            ) {
                if (active.id != fc.id) chatHistory.clear()
                BlackboxStore.setActiveCaseId(this, fc.id)
                invMode = "alerts"
                nav("investigate", Transition.FADE)
            }
            val r = Ui.row(this, 0)
            val col = Ui.col(this)
            col.addView(Ui.text(this, fc.title, 15f, Ui.ink(this), weight = 700))
            col.addView(Ui.text(this, "${fc.records.size} items · ${fc.findings.size} alerts", 12f, Ui.muted(this), top = 2))
            r.addView(col)
            r.addView(
                Ui.pillTag(
                    this,
                    if (bad) "Tampered" else if (sel) "Open" else "View",
                    if (bad) Ui.red(this) else if (sel) Color.WHITE else Ui.primary(this),
                    if (bad) Ui.redSoft(this) else if (sel) Ui.primary(this) else Ui.primarySoft(this)
                )
            )
            ci.addView(r)
            add(cv)
        }
    }

    // ------------------------------------------------------------------ TAB 2: INVESTIGATE (Alerts | Story | Ask AI)

    private fun investigateTab() {
        val fc = BlackboxStore.activeCase(this)
        setHeader(fc.title.take(18) + if (fc.title.length > 18) "…" else "", actionLabel = "Report") {
            BlackboxStore.addAudit(this, "EXPORT", "Exported report for ${fc.code}.")
            ReportExporter.shareHtmlReport(this, fc, BlackboxStore.auditLog(this))
        }

        // Clean 3-pill switcher inside a soft rounded container
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Ui.round(this@MainActivity, Ui.surfaceAlt(this@MainActivity), radiusDp = 18)
            setPadding(Ui.dp(this@MainActivity, 4))
            layoutParams = Ui.lp(this@MainActivity, 4, 8)
        }
        listOf("alerts" to "Alerts", "story" to "Timeline", "ai" to "Ask AI").forEach { (id, label) ->
            val sel = invMode == id
            val tv = TextView(this).apply {
                text = label
                textSize = 13f
                typeface = Ui.font(this@MainActivity, 700)
                gravity = Gravity.CENTER
                setTextColor(if (sel) Ui.ink(this@MainActivity) else Ui.muted(this@MainActivity))
                background = if (sel) Ui.round(this@MainActivity, Ui.surface(this@MainActivity), radiusDp = 14) else null
                elevation = if (sel) Ui.dpf(this@MainActivity, 2f) else 0f
                setPadding(0, Ui.dp(this@MainActivity, 10), 0, Ui.dp(this@MainActivity, 10))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    invMode = id
                    build(withAnim = false, transition = Transition.NONE)
                }
            }
            bar.addView(tv)
        }
        add(bar)

        when (invMode) {
            "story" -> storySection(fc)
            "ai" -> aiChatSection(fc)
            else -> alertsSection(fc)
        }
    }

    private fun alertsSection(fc: ForensicCase) {
        val pending = fc.findings.count { it.reviewState == ReviewState.PENDING }
        val confirmed = fc.findings.count { it.reviewState == ReviewState.CONFIRMED }
        val rejected = fc.findings.count { it.reviewState == ReviewState.REJECTED }

        // Simple 1-line summary
        val (sc, si) = Ui.card(this, fill = Ui.primarySoft(this), elevationDp = 0, padH = 16, padV = 12, top = 4)
        si.addView(Ui.text(this, if (fc.findings.isEmpty()) "Everything looks clean — no problems found." else "$pending to check · $confirmed real · $rejected ignored", 13.5f, Ui.primary(this), weight = 700))
        add(sc)

        fc.findings.forEach { f ->
            val (tagText, tagFg, tagBg) = when (f.level) {
                ConfidenceLevel.HIGH -> Triple("Serious", Ui.red(this), Ui.redSoft(this))
                ConfidenceLevel.MEDIUM -> Triple("Check", Ui.amber(this), Ui.amberSoft(this))
                ConfidenceLevel.UNCERTAIN -> Triple("Not sure", Ui.doc(this), Ui.docSoft(this))
            }
            val (cv, ci) = Ui.card(
                this,
                stroke = when (f.reviewState) {
                    ReviewState.CONFIRMED -> Ui.iot(this)
                    ReviewState.REJECTED -> Ui.outline(this)
                    ReviewState.PENDING -> Color.TRANSPARENT
                },
                padH = 16, padV = 15, top = 10
            )
            if (f.reviewState == ReviewState.REJECTED) cv.alpha = 0.65f

            val top = Ui.row(this, 0)
            top.addView(Ui.pillTag(this, tagText, tagFg, tagBg))
            top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            if (f.reviewState != ReviewState.PENDING) {
                top.addView(
                    Ui.pillTag(
                        this,
                        if (f.reviewState == ReviewState.CONFIRMED) "Real ✓" else "Ignored",
                        if (f.reviewState == ReviewState.CONFIRMED) Ui.iot(this) else Ui.muted(this),
                        if (f.reviewState == ReviewState.CONFIRMED) Ui.iotSoft(this) else Ui.surfaceAlt(this)
                    )
                )
            }
            ci.addView(top)

            ci.addView(Ui.text(this, friendlyTitle(f), 15.5f, Ui.ink(this), weight = 700, top = 10))
            ci.addView(Ui.text(this, f.explanation, 13f, Ui.muted(this), top = 3))
            if (f.level == ConfidenceLevel.UNCERTAIN) {
                ci.addView(Ui.text(this, "Could be a false alarm — check proof first.", 12f, Ui.doc(this), weight = 600, top = 5))
            }
            if (f.reviewerNote.isNotBlank()) {
                ci.addView(Ui.text(this, "Your note: ${f.reviewerNote}", 12f, Ui.primary(this), weight = 600, top = 5))
            }

            val actions = Ui.row(this, 12)
            val realBtn = Ui.pillTag(this, "✓ Real", if (f.reviewState == ReviewState.CONFIRMED) Color.WHITE else Ui.iot(this), if (f.reviewState == ReviewState.CONFIRMED) Ui.iot(this) else Ui.iotSoft(this)) {
                f.reviewState = ReviewState.CONFIRMED; f.reviewedAtMs = System.currentTimeMillis()
                BlackboxStore.addAudit(this, "CONFIRMED", "Marked '${f.title}' as Real.")
                build(false, Transition.NONE)
            }
            val ignoreBtn = Ui.pillTag(this, "Ignore", if (f.reviewState == ReviewState.REJECTED) Color.WHITE else Ui.red(this), if (f.reviewState == ReviewState.REJECTED) Ui.red(this) else Ui.redSoft(this)) {
                f.reviewState = ReviewState.REJECTED; f.reviewedAtMs = System.currentTimeMillis()
                BlackboxStore.addAudit(this, "IGNORED", "Marked '${f.title}' as False Alarm.")
                build(false, Transition.NONE)
            }
            val proofBtn = Ui.pillTag(this, "View Proof", Ui.primary(this), Ui.primarySoft(this)) {
                val rec = fc.records.firstOrNull { it.id in f.citedIds }
                if (rec != null) showProofSheet(fc, rec)
            }
            (realBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
            (ignoreBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
            actions.addView(realBtn); actions.addView(ignoreBtn); actions.addView(proofBtn)
            ci.addView(actions)
            add(cv)
        }
    }

    private fun friendlyTitle(f: Finding): String = when (f.type) {
        "HASH_TAMPER" -> "File was edited after saving"
        "CLOCK_DRIFT" -> f.title.replace("Phone clock shifted", "Phone clock off by")
        "COERCION_CHAIN" -> "Possible scam call sequence"
        "GPS_DRIFT" -> if (f.level == ConfidenceLevel.UNCERTAIN) "GPS jumped indoors (maybe fine)" else "Sudden location jump"
        "TIME_GAP" -> f.title.replace("gap in timeline", "missing time gap")
        "NO_TIMESTAMP" -> "Time missing on a message"
        "DUPLICATE" -> "Duplicate entry found"
        "IOT_TAMPER" -> f.title.removePrefix("Physical event: ")
        else -> f.title
    }

    private fun storySection(fc: ForensicCase) {
        val useUtc = BlackboxStore.showUtc(this)
        val topRow = Ui.row(this, 2)
        topRow.addView(Ui.text(this, "What happened, in order", 13.5f, Ui.muted(this), weight = 600).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
        topRow.addView(Ui.pillTag(this, if (useUtc) "UTC ⇄ IST" else "IST ⇄ UTC", Ui.primary(this), Ui.primarySoft(this)) {
            BlackboxStore.setShowUtc(this, !useUtc); build(false, Transition.NONE)
        })
        add(topRow)

        val badIds = CryptoUtils.findTamperedRecords(fc.records).toSet()
        val ordered = fc.records.sortedBy { if (it.timestampUtcMs == 0L) Long.MAX_VALUE else it.timestampUtcMs }
        ordered.forEachIndexed { idx, r ->
            if (idx > 0) {
                val prev = ordered[idx - 1]
                if (prev.timestampUtcMs > 0L && r.timestampUtcMs > 0L) {
                    val gapMin = (r.timestampUtcMs - prev.timestampUtcMs) / 60_000L
                    val callSpan = prev.metadata["tag"] == "CALL_START" && r.metadata["tag"] == "REMOTE_APP"
                    if (gapMin >= 10 && !callSpan && r.metadata["drift_ref"] == null) {
                        val (gc, gi) = Ui.card(this, fill = Ui.amberSoft(this), elevationDp = 0, padH = 14, padV = 8, top = 6, radiusDp = 14)
                        gi.addView(Ui.text(this, "⚠ $gapMin minutes missing here", 12f, Ui.amber(this), weight = 700))
                        add(gc)
                    }
                }
            }
            val bad = r.id in badIds
            val srcCol = Ui.sourceColor(this, r.source)
            val (cv, ci) = Ui.card(this, stroke = if (bad) Ui.red(this) else Color.TRANSPARENT, padH = 15, padV = 12, top = 8, radiusDp = 20) {
                showProofSheet(fc, r)
            }
            val row = Ui.row(this, 0)
            row.addView(View(this).apply {
                background = Ui.oval(this@MainActivity, if (bad) Ui.red(this@MainActivity) else srcCol)
                layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 10), Ui.dp(this@MainActivity, 10)).apply { marginEnd = Ui.dp(this@MainActivity, 10) }
            })
            row.addView(Ui.text(this, if (r.timestampUtcMs == 0L) "No time" else ForensicsEngine.formatShort(r.timestampUtcMs, useUtc), 11.5f, Ui.muted(this), weight = 600).apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) })
            row.addView(Ui.pillTag(this, r.source.label, srcCol, Ui.sourceSoft(this, r.source)))
            ci.addView(row)
            ci.addView(Ui.text(this, r.title, 14.5f, Ui.ink(this), weight = 700, top = 6))
            ci.addView(Ui.text(this, if (bad) "⚠ File was edited — tap to inspect" else r.detail, 12.5f, if (bad) Ui.red(this) else Ui.muted(this), top = 2))
            add(cv)
        }
    }

    private fun aiChatSection(fc: ForensicCase) {
        if (chatHistory.isEmpty()) {
            val (wc, wi) = Ui.card(this, fill = Ui.primarySoft(this), elevationDp = 0, padH = 16, padV = 14, top = 4)
            wi.addView(Ui.text(this, "Ask anything about this case", 15f, Ui.ink(this), weight = 700))
            wi.addView(Ui.text(this, "Answers use only saved evidence and link straight to proof. Works offline too.", 12.5f, Ui.muted(this), top = 2))
            add(wc)
        }

        // Quick 1-tap question chips
        val qRow = Ui.row(this, 10)
        listOf("What happened?" to "Summarize what happened in simple English with record IDs.", "Any faking?" to "Was anything tampered with or edited?", "False alarms?" to "Which alerts might be false alarms?").forEach { (lbl, q) ->
            val p = Ui.pillTag(this, lbl, Ui.primary(this), Ui.surface(this)) { sendChat(fc, q) }
            (p.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
            qRow.addView(p)
        }
        add(qRow)

        // Chat bubbles
        chatHistory.forEach { m ->
            val wrap = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = if (m.isUser) Gravity.END else Gravity.START
                layoutParams = Ui.lp(this@MainActivity, 10)
            }
            val bubble = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Ui.round(
                    this@MainActivity,
                    if (m.isUser) Ui.primary(this@MainActivity) else Ui.surface(this@MainActivity),
                    radiusDp = 20
                )
                elevation = if (m.isUser) 0f else Ui.dpf(this@MainActivity, 2f)
                setPadding(Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 11), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 11))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (m.isUser) marginStart = Ui.dp(this@MainActivity, 44) else marginEnd = Ui.dp(this@MainActivity, 24)
                }
            }
            bubble.addView(Ui.text(this, m.text, 13.5f, if (m.isUser) Color.WHITE else Ui.ink(this)).apply { layoutParams = Ui.wrapLp(this@MainActivity) })
            if (!m.isUser && m.meta.isNotBlank()) {
                bubble.addView(Ui.text(this, m.meta, 10.5f, Ui.muted(this), top = 6).apply { layoutParams = Ui.wrapLp(this@MainActivity) })
            }
            if (m.cites.isNotEmpty()) {
                val cRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; layoutParams = Ui.lp(this@MainActivity, 8) }
                m.cites.take(4).forEach { cid ->
                    val rec = fc.records.firstOrNull { it.id == cid } ?: return@forEach
                    val cp = Ui.pillTag(this, "Proof $cid", Ui.sourceColor(this, rec.source), Ui.sourceSoft(this, rec.source)) {
                        showProofSheet(fc, rec)
                    }
                    (cp.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 6)
                    cRow.addView(cp)
                }
                bubble.addView(cRow)
            }
            wrap.addView(bubble)
            add(wrap)
        }

        // Clean message input
        val (inCard, ic) = Ui.card(this, padH = 12, padV = 10, top = 14)
        val (qTil, qEt) = Ui.input(this, "Type a question…", top = 0)
        ic.addView(qTil)
        ic.addView(Ui.gradientButton(this, if (aiBusy) "Thinking…" else "Send Question", Ui.primary(this), Ui.primaryEnd(this), iconRes = R.drawable.ic_send, top = 10) {
            val q = qEt.text?.toString().orEmpty().trim()
            if (q.isNotEmpty()) sendChat(fc, q)
        })
        add(inCard)
    }

    private fun sendChat(fc: ForensicCase, question: String) {
        if (aiBusy) return
        aiBusy = true
        chatHistory.add(ChatMsg(isUser = true, text = question))
        build(false, Transition.NONE)
        AiEngine.askCase(this, fc, question) { resp ->
            aiBusy = false
            chatHistory.add(
                ChatMsg(
                    isUser = false,
                    text = resp.answer,
                    meta = "AI suggestion — verify proof · ${resp.providerLabel}",
                    cites = resp.citations
                )
            )
            fc.aiBrief = resp.answer
            fc.aiBriefMeta = resp.providerLabel
            BlackboxStore.addAudit(this, "AI_CHAT", "Asked: \"${question.take(40)}\"")
            build(false, Transition.NONE)
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    // ------------------------------------------------------------------ TAB 3: MORE (IoT Box + Tools)

    private fun moreTab() {
        val st = IotClient.state
        val fc = BlackboxStore.activeCase(this)
        setHeader("Box & More")

        // Simple IoT Blackbox Seal card
        val alert = st.sealBreached || st.shockDetected || st.panicPressed
        val (hero, hi) = Ui.heroCard(
            this,
            if (alert) Ui.redStart(this) else Ui.iotStart(this),
            if (alert) Ui.redEnd(this) else Ui.iotEnd(this),
            padH = 20, padV = 18, top = 6
        )
        val (b, dot) = Ui.glassBadge(this, if (alert) "BOX OPENED!" else if (st.simulated) "DEMO BOX" else "BOX ONLINE", if (alert) Color.parseColor("#FEF08A") else Color.parseColor("#A7F3D0"))
        dot?.let { anims.add(Ui.pulseDot(it)) }
        hi.addView(b)
        hi.addView(Ui.display(this, if (alert) "Tamper Detected" else if (st.armed) "Evidence Box Sealed" else "Box Unlocked", top = 12))
        val driftTxt = if (kotlin.math.abs(st.phoneDriftSec) >= 120) "Clock off by ${st.phoneDriftSec / 60}m!" else "Clock in sync"
        hi.addView(Ui.text(this, "GPS ${st.satellites} satellites · $driftTxt · ${st.batteryPct}% battery", 13f, 0xE6FFFFFF.toInt(), top = 4))

        val btnRow = Ui.row(this, 12)
        val b1 = Ui.glassButton(this, if (st.armed) "Unlock" else "Seal Box", solidWhite = true, textColor = if (alert) Color.parseColor("#991B1B") else Color.parseColor("#065F46"), top = 0) {
            askPin("Confirm PIN") { ok ->
                if (ok) IotClient.sendCommand(this, if (st.armed) "/disarm" else "/arm") { _, m -> toast(m); build(false, Transition.NONE) }
            }
        }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(this@MainActivity, 6) } }
        val b2 = Ui.glassButton(this, "Test Tamper", top = 0) {
            IotClient.state = IotClient.state.copy(sealBreached = true, shockDetected = true)
            IotClient.logEventToCase(this, fc, "IoT box seal opened", "Physical tamper switch triggered.", seal = "BREACHED", shock = "1")
            toast("Tamper added to ${fc.code}!"); build(false, Transition.NONE)
        }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(this@MainActivity, 6) } }
        btnRow.addView(b1); btnRow.addView(b2)
        hi.addView(btnRow)
        add(hero)

        // Clean 5-row menu
        val (mc, mi) = Ui.card(this, padH = 0, padV = 4, top = 14)
        mi.addView(Ui.listRow(this, R.drawable.ic_export, Ui.primary(this), Ui.primarySoft(this), "Export Case Report", "Share printable HTML / PDF report") {
            ReportExporter.shareHtmlReport(this, fc, BlackboxStore.auditLog(this))
        })
        mi.addView(Ui.divider(this, 72))
        mi.addView(Ui.listRow(this, R.drawable.ic_lab, Ui.iot(this), Ui.iotSoft(this), "Accuracy Score (Judges)", "Test results across demo cases") {
            showScoreSheet()
        })
        mi.addView(Ui.divider(this, 72))
        mi.addView(Ui.listRow(this, R.drawable.ic_sparkle, Ui.doc(this), Ui.docSoft(this), "AI Setup (Groq Key)", AiEngine.providerBadge(this)) {
            nav("ai_settings", Transition.FORWARD)
        })
        mi.addView(Ui.divider(this, 72))
        mi.addView(Ui.listRow(this, R.drawable.ic_chip, Ui.amber(this), Ui.amberSoft(this), "Pull SD Logs from Box", "Adds hardware backup to active case") {
            IotClient.pullSdBatch(this) { ok, fileName, content ->
                if (!ok) { toast("Hardware not reachable"); return@pullSdBatch }
                BlackboxStore.preserveCopy(this, fc.id, fileName, content)
                val added = ForensicsEngine.parseImportedFile(fc.records, fileName, content, EvidenceSource.IOT)
                fc.records.addAll(added); ForensicsEngine.analyze(fc)
                toast("Added ${added.size} box records!"); build(false, Transition.NONE)
            }
        })
        mi.addView(Ui.divider(this, 72))
        mi.addView(Ui.listRow(this, R.drawable.ic_shield_nav, Ui.ink(this), Ui.surfaceAlt(this), "Activity Log & Lock", "View trail, reset demos, or lock app") {
            nav("audit", Transition.FORWARD)
        })
        add(mc)

        // Subtle simulator switch
        val (sc, si) = Ui.card(this, padH = 16, padV = 12, top = 12)
        val sr = Ui.row(this, 0)
        val stCol = Ui.col(this)
        stCol.addView(Ui.text(this, "Demo Hardware Mode", 14f, Ui.ink(this), weight = 700))
        stCol.addView(Ui.text(this, "Turn OFF when your real ESP32 box is on.", 11.5f, Ui.muted(this)))
        sr.addView(stCol)
        sr.addView(MaterialSwitch(this).apply {
            isChecked = BlackboxStore.iotSimulator(this@MainActivity)
            setOnCheckedChangeListener { _, on -> BlackboxStore.setIotSimulator(this@MainActivity, on); IotClient.poll(this@MainActivity) { build(false, Transition.NONE) } }
        })
        si.addView(sr)
        add(sc)
    }

    // ------------------------------------------------------------------ AI SETUP & AUDIT

    private fun aiSettingsPage() {
        setHeader("AI Setup", backTo = "more")
        var selected = BlackboxStore.aiProvider(this)
        val (pc, pi) = Ui.card(this, top = 8)
        pi.addView(Ui.text(this, "Connect Groq AI", 16f, Ui.ink(this), weight = 700))
        pi.addView(Ui.text(this, "Paste your free key once. It stays encrypted on this phone.", 12.5f, Ui.muted(this), top = 2))

        val pRow = Ui.row(this, 12)
        listOf(BlackboxStore.AI_GROQ to "Groq", BlackboxStore.AI_CUSTOM to "Custom Model", BlackboxStore.AI_OFFLINE to "Offline").forEach { (id, lbl) ->
            val sel = selected == id
            val chip = Ui.pillTag(this, lbl, if (sel) Color.WHITE else Ui.ink(this), if (sel) Ui.primary(this) else Ui.surfaceAlt(this)) {
                selected = id; BlackboxStore.setAiProvider(this, id); build(false, Transition.NONE)
            }
            (chip.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
            pRow.addView(chip)
        }
        pi.addView(pRow)

        val (keyTil, keyEt) = Ui.input(this, "Groq API Key (gsk_...)", Ui.SECRET_INPUT, BlackboxStore.groqKey(this), top = 12)
        val (urlTil, urlEt) = Ui.input(this, "Custom Model URL (for future model)", initial = BlackboxStore.customEndpoint(this), top = 12)
        val (cmTil, cmEt) = Ui.input(this, "Model Name", initial = BlackboxStore.customModel(this), top = 10)
        when (selected) {
            BlackboxStore.AI_GROQ -> pi.addView(keyTil)
            BlackboxStore.AI_CUSTOM -> { pi.addView(urlTil); pi.addView(cmTil) }
            else -> pi.addView(Ui.text(this, "Offline mode active — works with zero internet.", 12.5f, Ui.iot(this), weight = 600, top = 10))
        }

        pi.addView(Ui.gradientButton(this, "Save & Test", Ui.primary(this), Ui.primaryEnd(this), top = 16) {
            if (selected == BlackboxStore.AI_GROQ) BlackboxStore.setGroqKey(this, keyEt.text?.toString().orEmpty())
            if (selected == BlackboxStore.AI_CUSTOM) {
                BlackboxStore.setCustomEndpoint(this, urlEt.text?.toString().orEmpty())
                BlackboxStore.setCustomModel(this, cmEt.text?.toString().orEmpty().ifBlank { "blackbox-local-v1" })
            }
            AiEngine.testConnection(this) { ok, msg ->
                MaterialAlertDialogBuilder(this).setTitle(if (ok) "Ready!" else "Could not connect").setMessage(msg).setPositiveButton("OK", null).show()
            }
        })
        add(pc)
    }

    private fun auditPage() {
        setHeader("Security & Log", backTo = "more")
        val row = Ui.row(this, 6)
        val lockBtn = Ui.outlinedButton(this, "Lock App", top = 0) { unlocked = false; duressMode = false; pin = ""; nav("lock", Transition.FADE) }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(this@MainActivity, 6) } }
        val resetBtn = Ui.outlinedButton(this, "Reset Demos", fg = Ui.amber(this), stroke = Ui.amber(this), top = 0) { BlackboxStore.resetSyntheticCases(this); chatHistory.clear(); toast("Demo cases reset"); build(false, Transition.NONE) }.apply { layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(this@MainActivity, 6) } }
        row.addView(lockBtn); row.addView(resetBtn)
        add(row)

        add(Ui.sectionTitle(this, "Recent Activity", top = 18))
        val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
        BlackboxStore.auditLog(this).take(20).forEach { a ->
            val (c, ci) = Ui.card(this, padH = 14, padV = 11, top = 8, radiusDp = 16)
            ci.addView(Ui.text(this, "${a.action} · ${fmt.format(Date(a.timestampMs))}", 11.5f, Ui.primary(this), weight = 700))
            ci.addView(Ui.text(this, a.detail, 12.5f, Ui.ink(this), top = 2))
            add(c)
        }
    }

    // ------------------------------------------------------------------ CLEAN BOTTOM SHEETS

    private fun showAddEvidenceSheet(fc: ForensicCase) {
        val dlg = BottomSheetDialog(this)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.surface(this@MainActivity)); setPadding(Ui.dp(this@MainActivity, 18)) }
        box.addView(Ui.headline(this, "Add Evidence", top = 2))
        box.addView(Ui.text(this, "Saved into ${fc.title} and locked automatically.", 12.5f, Ui.muted(this), top = 2))
        box.addView(Ui.listRow(this, R.drawable.ic_msg, Ui.primary(this), Ui.primarySoft(this), "Paste SMS or WhatsApp text", "Auto-finds ₹ amounts, links, OTPs & phone numbers") { dlg.dismiss(); showPasteSmsDialog(fc) })
        box.addView(Ui.listRow(this, R.drawable.ic_file, Ui.doc(this), Ui.docSoft(this), "Import CSV / TXT / JSON file", "Reads a safe copy without changing original") { dlg.dismiss(); importPicker.launch(arrayOf("text/*", "application/json", "*/*")) })
        box.addView(Ui.listRow(this, R.drawable.ic_add, Ui.iot(this), Ui.iotSoft(this), "New Blank Case", "Start fresh for a new investigation") { dlg.dismiss(); showCreateCaseDialog() })
        dlg.setContentView(box)
        dlg.show()
    }

    private fun showPasteSmsDialog(fc: ForensicCase) {
        val (til, et) = Ui.input(this, "Paste any SMS, bank alert, or chat line…", Ui.MULTI_INPUT, top = 4)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0); addView(til) }
        MaterialAlertDialogBuilder(this)
            .setTitle("Analyze Pasted Message")
            .setView(box)
            .setPositiveButton("Analyze & Save") { _, _ ->
                val raw = et.text?.toString().orEmpty().trim()
                if (raw.isNotEmpty()) {
                    val rec = ForensicsEngine.parsePastedText(fc.records, raw)
                    fc.records.add(rec)
                    ForensicsEngine.analyze(fc)
                    BlackboxStore.addAudit(this, "PASTE_SMS", "Added ${rec.id}: ${rec.title}")
                    toast("Analyzed! Added to timeline.")
                    invMode = "alerts"
                    nav("investigate", Transition.FADE)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showProofSheet(fc: ForensicCase, r: EvidenceRecord) {
        val dlg = BottomSheetDialog(this)
        val bad = r.id in CryptoUtils.findTamperedRecords(fc.records)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.surface(this@MainActivity)); setPadding(Ui.dp(this@MainActivity, 20)) }
        val top = Ui.row(this, 0)
        top.addView(Ui.pillTag(this, "${r.source.label} · ${r.id}", Ui.sourceColor(this, r.source), Ui.sourceSoft(this, r.source)))
        top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        top.addView(Ui.pillTag(this, if (bad) "EDITED!" else "Unchanged", if (bad) Ui.red(this) else Ui.iot(this), if (bad) Ui.redSoft(this) else Ui.iotSoft(this)))
        box.addView(top)
        box.addView(Ui.headline(this, r.title, top = 12))
        box.addView(Ui.text(this, "From ${r.sourceFile} (line ${r.sourceLine}) · ${r.rawTimeText}", 12.5f, Ui.muted(this), top = 4))
        box.addView(Ui.sectionTitle(this, "Original Text", top = 14))
        box.addView(LinearLayout(this).apply { background = Ui.round(this@MainActivity, Ui.surfaceAlt(this@MainActivity), radiusDp = 14); setPadding(Ui.dp(this@MainActivity, 12)); layoutParams = Ui.lp(this@MainActivity, 0); addView(Ui.mono(this@MainActivity, r.rawPayload, 11f, Ui.ink(this@MainActivity))) })
        box.addView(Ui.sectionTitle(this, "Security Fingerprint (SHA-256)", top = 12))
        box.addView(Ui.mono(this, r.sha256, 10f, if (bad) Ui.red(this) else Ui.muted(this)))
        box.addView(Ui.primaryButton(this, "Done", top = 16) { dlg.dismiss() })
        dlg.setContentView(ScrollView(this).apply { addView(box) })
        dlg.show()
    }

    private fun showScoreSheet() {
        val dlg = BottomSheetDialog(this)
        val bench = ForensicsEngine.runBenchmark(BlackboxStore.cases(this))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.surface(this@MainActivity)); setPadding(Ui.dp(this@MainActivity, 20)) }
        box.addView(Ui.headline(this, "Accuracy Score", top = 2))
        box.addView(Ui.text(this, "Measured honestly on ${bench.perCase.size} demo cases (including an intentional false alarm).", 12.5f, Ui.muted(this), top = 2))
        val mr = Ui.row(this, 14)
        mr.addView(Ui.metricBox(this, "${bench.precisionPct}%", "Accuracy", Ui.iot(this), Ui.iotSoft(this)))
        val last = Ui.metricBox(this, "${bench.falsePositives}", "False Alarms", Ui.amber(this), Ui.amberSoft(this))
        (last.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        mr.addView(last)
        box.addView(mr)
        bench.perCase.forEach { cb ->
            box.addView(Ui.text(this, "• ${cb.caseTitle}: ${cb.note}", 12.5f, Ui.ink(this), top = 8))
        }
        box.addView(Ui.primaryButton(this, "Close", top = 16) { dlg.dismiss() })
        dlg.setContentView(box)
        dlg.show()
    }

    private fun handleImportedUri(uri: Uri) {
        try {
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.txt"
            val content = contentResolver.openInputStream(uri)?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
            if (content.isBlank()) { toast("File is empty"); return }
            val fc = BlackboxStore.activeCase(this)
            BlackboxStore.preserveCopy(this, fc.id, fileName, content)
            val parsed = ForensicsEngine.parseImportedFile(fc.records, fileName, content, EvidenceSource.DOC_SMS)
            fc.records.addAll(parsed); ForensicsEngine.analyze(fc)
            BlackboxStore.addAudit(this, "IMPORT", "Added ${parsed.size} lines from $fileName.")
            toast("Imported ${parsed.size} items!")
            invMode = "story"; nav("investigate", Transition.FADE)
        } catch (e: Exception) { toast("Could not open file") }
    }

    private fun showCreateCaseDialog() {
        val (til, et) = Ui.input(this, "Case name (e.g. Fake Bank Call)", top = 4)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0); addView(til) }
        MaterialAlertDialogBuilder(this).setTitle("New Case").setView(box).setPositiveButton("Create") { _, _ ->
            val ttl = et.text?.toString().orEmpty().trim()
            if (ttl.isNotEmpty()) {
                val n = BlackboxStore.cases(this).size + 1
                val fc = ForensicCase("case_${System.currentTimeMillis()}", "CASE-$n", ttl, "Started by ${BlackboxStore.officerBadge(this)}.", false, System.currentTimeMillis(), BlackboxStore.officerBadge(this))
                BlackboxStore.cases(this).add(0, fc); BlackboxStore.setActiveCaseId(this, fc.id); chatHistory.clear()
                build(false, Transition.NONE)
            }
        }.setNegativeButton("Cancel", null).show()
    }

    private fun askPin(title: String, onOk: (Boolean) -> Unit) {
        val (til, et) = Ui.input(this, "4-digit PIN", Ui.PIN_INPUT, maxLength = 4, top = 4)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0); addView(til) }
        MaterialAlertDialogBuilder(this).setTitle(title).setView(box).setPositiveButton("OK") { _, _ ->
            val ok = BlackboxStore.checkPin(this, et.text?.toString().orEmpty()) == 1
            if (!ok) toast("Wrong PIN"); onOk(ok)
        }.setNegativeButton("Cancel", null).show()
    }

    private fun confirmResetAll() {
        MaterialAlertDialogBuilder(this).setTitle("Reset BLACKBOX?").setMessage("Clears local PIN, saved key, and cases.").setPositiveButton("Reset") { _, _ ->
            BlackboxStore.wipeAll(this); unlocked = false; duressMode = false; pin = ""; chatHistory.clear(); nav("setup", Transition.FADE)
        }.setNegativeButton("Cancel", null).show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
