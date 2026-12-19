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
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.navigation.NavigationBarView
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * BLACKBOX (blackbox.apk) — AI-Powered Digital Evidence & Field Forensics Platform.
 * Built for the Surakshit Bharat Innovation Challenge (BPR&D, Ministry of Home Affairs).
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
        private const val TAB_TIMELINE = 2
        private const val TAB_FINDINGS = 3
        private const val TAB_IOT = 4
        private const val TAB_LAB = 5

        private val TAB_PAGES = setOf("cases", "timeline", "findings", "iot", "lab")
    }

    private lateinit var shell: LinearLayout
    private lateinit var headerBar: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var root: LinearLayout
    private lateinit var navDivider: View
    private lateinit var bottomNav: BottomNavigationView

    private val handler = Handler(Looper.getMainLooper())
    private val anims = ArrayList<Animator>()
    private var page = "cases"
    private var suppressNav = false
    private var animIndex = 0
    private var animateItems = false

    // Filter / AI state
    private var sourceFilter: EvidenceSource? = null
    private var latestAiResponse: AiResponse? = null
    private var aiBusy = false
    private var pin = ""
    private var pinDots: List<View> = emptyList()
    private var loginHint: TextView? = null

    private val iotPoller = object : Runnable {
        override fun run() {
            if (unlocked && !duressMode && page == "iot") {
                IotClient.poll(this@MainActivity) {
                    if (page == "iot") build(withAnim = false, transition = Transition.NONE)
                }
            }
            handler.postDelayed(this, 4500L)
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
            setPadding(Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 6), Ui.dp(this@MainActivity, 18), Ui.dp(this@MainActivity, 28))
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
                    page == "setup" || page == "lock" -> moveTaskToBack(true)
                    page == "cases" -> moveTaskToBack(true)
                    page in TAB_PAGES -> nav("cases", Transition.FADE)
                    else -> nav("lab", Transition.BACK)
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
        menu.add(0, TAB_TIMELINE, 1, "Timeline").setIcon(R.drawable.ic_timeline)
        menu.add(0, TAB_FINDINGS, 2, "Findings").setIcon(R.drawable.ic_sparkle)
        menu.add(0, TAB_IOT, 3, "IoT Box").setIcon(R.drawable.ic_chip)
        menu.add(0, TAB_LAB, 4, "Lab").setIcon(R.drawable.ic_lab)
        setOnItemSelectedListener { item ->
            if (suppressNav) return@setOnItemSelectedListener true
            val next = when (item.itemId) {
                TAB_CASES -> "cases"
                TAB_TIMELINE -> "timeline"
                TAB_FINDINGS -> "findings"
                TAB_IOT -> "iot"
                TAB_LAB -> "lab"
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
                unlocked = false
                duressMode = false
                pin = ""
                page = "lock"
            }
            page == "setup" || page == "lock" -> page = "cases"
        }
        build(withAnim = true, transition = Transition.NONE)
        handler.removeCallbacks(iotPoller)
        handler.postDelayed(iotPoller, 2500L)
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

        val showTabs = unlocked && !duressMode && BlackboxStore.isSetupComplete(this) && page in TAB_PAGES
        bottomNav.visibility = if (showTabs) View.VISIBLE else View.GONE
        navDivider.visibility = if (showTabs) View.VISIBLE else View.GONE
        if (showTabs) {
            suppressNav = true
            bottomNav.selectedItemId = when (page) {
                "timeline" -> TAB_TIMELINE
                "findings" -> TAB_FINDINGS
                "iot" -> TAB_IOT
                "lab" -> TAB_LAB
                else -> TAB_CASES
            }
            suppressNav = false
        }

        when {
            page == "setup" -> setupPage()
            page == "lock" -> lockPage()
            duressMode -> decoyPage()
            page == "cases" -> casesTab()
            page == "timeline" -> timelineTab()
            page == "findings" -> findingsTab()
            page == "iot" -> iotTab()
            page == "lab" -> labTab()
            page == "ai_settings" -> aiSettingsPage()
            page == "audit" -> auditPage()
            else -> casesTab()
        }

        when (transition) {
            Transition.FORWARD -> Ui.slidePage(root, fromRight = true)
            Transition.BACK -> Ui.slidePage(root, fromRight = false)
            Transition.FADE -> Ui.crossFade(root)
            Transition.NONE -> { root.alpha = 1f; root.translationX = 0f; root.translationY = 0f }
        }
    }

    private fun setHeader(title: String, backTo: String? = null, showLogo: Boolean = false) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(this@MainActivity, 62)
            setPadding(
                Ui.dp(this@MainActivity, if (backTo != null) 8 else 18),
                Ui.dp(this@MainActivity, 10),
                Ui.dp(this@MainActivity, 16),
                Ui.dp(this@MainActivity, 6)
            )
        }
        if (backTo != null) {
            bar.addView(Ui.iconButton(this, R.drawable.ic_back) { nav(backTo, Transition.BACK) })
        } else if (showLogo) {
            bar.addView(Ui.logo(this, 32).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@MainActivity, 10)
            })
        }
        bar.addView(
            Ui.text(this, title, if (backTo != null) 19.5f else 22f, Ui.ink(this), weight = 800).apply {
                letterSpacing = -0.02f
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (backTo != null) marginStart = Ui.dp(this@MainActivity, 4)
                }
            }
        )
        if (backTo == null && unlocked && !duressMode) {
            val aiPill = Ui.pillTag(
                this,
                AiEngine.providerBadge(this),
                Ui.primary(this),
                Ui.primarySoft(this)
            ) { nav("ai_settings", Transition.FORWARD) }
            bar.addView(aiPill)
        }
        headerBar.addView(bar)
    }

    // ------------------------------------------------------------------ onboarding & lock

    private fun setupPage() {
        val (hero, hi) = Ui.heroCard(this, Ui.primaryDeep(this), Ui.primaryEnd(this), padH = 22, padV = 26, top = 16)
        val (badge, dot) = Ui.glassBadge(this, "BLACKBOX · FORENSICS", Color.parseColor("#6EE7B7"))
        dot?.let { anims.add(Ui.pulseDot(it)) }
        hi.addView(badge)
        hi.addView(Ui.display(this, "Welcome to\nBLACKBOX", top = 14))
        hi.addView(
            Ui.text(
                this,
                "AI-powered digital evidence analysis, tamper-proof timelines & IoT field telemetry for the Surakshit Bharat Innovation Challenge.",
                13.5f, 0xE6FFFFFF.toInt(), top = 8
            )
        )
        add(hero)

        val (fc, fi) = Ui.card(this, top = 14)
        fi.addView(Ui.text(this, "Officer / Team Setup", 16f, Ui.ink(this), weight = 700))
        fi.addView(Ui.text(this, "Creates a local SHA-256 vault. Zero extra permissions required.", 12.5f, Ui.muted(this), top = 2))
        val (nTil, nEt) = Ui.input(this, "Investigator / Team Name", initial = "Team Blackbox", top = 12)
        val (bTil, bEt) = Ui.input(this, "Badge / Reviewer ID", initial = "IO-104", top = 10)
        val (pTil, pEt) = Ui.input(this, "4-digit Officer PIN", Ui.PIN_INPUT, maxLength = 4, top = 10)
        val (dTil, dEt) = Ui.input(this, "Optional Duress PIN (4 digits)", Ui.PIN_INPUT, maxLength = 4, top = 10)
        fi.addView(nTil); fi.addView(bTil); fi.addView(pTil); fi.addView(dTil)

        fi.addView(Ui.gradientButton(this, "Open Evidence Vault", Ui.primary(this), Ui.primaryEnd(this), top = 16) {
            val nm = nEt.text?.toString().orEmpty()
            val bg = bEt.text?.toString().orEmpty().ifBlank { "IO-104" }
            val mp = pEt.text?.toString().orEmpty()
            val dp = dEt.text?.toString().orEmpty()
            when {
                nm.isBlank() -> nTil.error = "Enter a name"
                mp.length != 4 -> { nTil.error = null; pTil.error = "Enter 4 digits" }
                dp.isNotEmpty() && (dp.length != 4 || dp == mp) -> {
                    pTil.error = null
                    dTil.error = "Leave blank or use a different 4-digit PIN"
                }
                else -> {
                    BlackboxStore.setOfficer(this, nm, bg)
                    BlackboxStore.setPins(this, mp, dp)
                    BlackboxStore.cases(this) // seed 3 synthetic benchmark cases
                    BlackboxStore.addAudit(this, "OFFICER_SETUP", "Vault initialized by $bg ($nm).")
                    unlocked = true
                    duressMode = false
                    lastActive = System.currentTimeMillis()
                    nav("cases", Transition.FORWARD)
                }
            }
        })
        add(fc)

        add(Ui.text(this, "Uses 100% synthetic demo cases out of the box · Offline-first + Groq AI.", 11.5f, Ui.muted(this), top = 12).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    private fun lockPage() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 28), 0, Ui.dp(this@MainActivity, 8))
        }
        val box = FrameLayout(this).apply {
            background = Ui.round(this@MainActivity, Ui.surface(this@MainActivity), radiusDp = 24)
            elevation = Ui.dpf(this@MainActivity, 4f)
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 76), Ui.dp(this@MainActivity, 76))
            addView(Ui.logo(this@MainActivity, 52).apply {
                layoutParams = FrameLayout.LayoutParams(Ui.dp(this@MainActivity, 52), Ui.dp(this@MainActivity, 52), Gravity.CENTER)
            })
        }
        wrap.addView(box)
        wrap.addView(Ui.headline(this, "BLACKBOX", top = 16).apply { gravity = Gravity.CENTER_HORIZONTAL })
        val hint = Ui.text(this, "Enter Officer PIN · ${BlackboxStore.officerBadge(this)}", 13f, Ui.muted(this), top = 4).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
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
                    marginStart = Ui.dp(this@MainActivity, 11)
                    marginEnd = Ui.dp(this@MainActivity, 11)
                }
            }
            ds.add(d)
            dotRow.addView(d)
        }
        pinDots = ds
        add(dotRow)
        refreshDots(-1)

        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { keys ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = Ui.lp(this@MainActivity, 11)
            }
            keys.forEach { k ->
                when (k) {
                    "" -> r.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 70), Ui.dp(this@MainActivity, 70)).apply {
                            marginStart = Ui.dp(this@MainActivity, 11)
                            marginEnd = Ui.dp(this@MainActivity, 11)
                        }
                    })
                    "⌫" -> r.addView(Ui.keypadBackspace(this) { onPinKey("⌫", dotRow) })
                    else -> r.addView(Ui.keypadKey(this, k) { onPinKey(k, dotRow) })
                }
            }
            add(r)
        }

        add(Ui.textButton(this, "Forgot PIN / Reset vault", fg = Ui.muted(this), top = 14) { confirmResetAll() })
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
            loginHint?.text = "Wait ${(lockedUntil - now) / 1000 + 1}s before trying again"
            loginHint?.setTextColor(Ui.red(this))
            Ui.shake(dotRow)
            return
        }
        if (k == "⌫") {
            pin = pin.dropLast(1)
            refreshDots(-1)
            return
        }
        if (pin.length >= 4) return
        pin += k
        refreshDots(pin.length - 1)
        if (pin.length < 4) return
        val attempt = pin
        handler.postDelayed({
            when (BlackboxStore.checkPin(this, attempt)) {
                1 -> {
                    fails = 0; pin = ""; unlocked = true; duressMode = false; lastActive = System.currentTimeMillis()
                    BlackboxStore.addAudit(this, "VAULT_UNLOCK", "Officer unlocked workspace.")
                    nav("cases", Transition.FADE)
                }
                2 -> {
                    fails = 0; pin = ""; unlocked = true; duressMode = true; lastActive = System.currentTimeMillis()
                    BlackboxStore.addAudit(this, "DURESS_PIN", "Covert duress PIN entered — decoy empty view shown.")
                    nav("cases", Transition.FADE)
                }
                else -> {
                    fails++
                    if (fails >= 5) { lockedUntil = System.currentTimeMillis() + 30_000; fails = 0 }
                    pin = ""; refreshDots(-1)
                    loginHint?.text = "Incorrect PIN. Try again."
                    loginHint?.setTextColor(Ui.red(this))
                    Ui.shake(dotRow)
                }
            }
        }, 120)
    }

    /** Safe empty decoy shown only when covert Duress PIN is used. */
    private fun decoyPage() {
        setHeader("Notes", showLogo = false)
        val (c, ci) = Ui.card(this, top = 20)
        ci.addView(Ui.text(this, "No saved drafts", 16f, Ui.ink(this), weight = 700))
        ci.addView(Ui.text(this, "Tap lock to exit.", 13f, Ui.muted(this), top = 4))
        ci.addView(Ui.outlinedButton(this, "Lock", top = 16) {
            unlocked = false; duressMode = false; pin = ""; nav("lock", Transition.FADE)
        })
        add(c)
    }

    // ------------------------------------------------------------------ TAB 1: CASES

    private fun casesTab() {
        setHeader("BLACKBOX", showLogo = true)
        val active = BlackboxStore.activeCase(this)
        val tampered = CryptoUtils.findTamperedRecords(active.records)
        val pending = active.findings.count { it.reviewState == ReviewState.PENDING }

        val (hero, hi) = Ui.heroCard(
            this,
            if (tampered.isNotEmpty()) Ui.redStart(this) else Ui.primaryDeep(this),
            if (tampered.isNotEmpty()) Ui.redEnd(this) else Ui.primaryEnd(this),
            padH = 20, padV = 20, top = 6
        )
        val topRow = Ui.row(this, 0)
        val (badge, dot) = Ui.glassBadge(
            this,
            if (tampered.isNotEmpty()) "HASH BREACH FOUND" else "ACTIVE CASE · ${active.code}",
            if (tampered.isNotEmpty()) Color.parseColor("#FECDD3") else Color.parseColor("#6EE7B7")
        )
        dot?.let { anims.add(Ui.pulseDot(it)) }
        topRow.addView(badge)
        topRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        if (active.isSynthetic) {
            val (sBadge, _) = Ui.glassBadge(this, "SYNTHETIC")
            topRow.addView(sBadge)
        }
        hi.addView(topRow)
        hi.addView(Ui.display(this, active.title, top = 14))
        hi.addView(Ui.text(this, active.summary, 13f, 0xE6FFFFFF.toInt(), top = 4))

        val statRow = Ui.row(this, 14)
        statRow.addView(Ui.text(this, "${active.records.size} records", 12.5f, Color.WHITE, weight = 700).apply {
            layoutParams = Ui.wrapLp(this@MainActivity, end = 14)
        })
        statRow.addView(Ui.text(this, "${active.findings.size} flags ($pending pending)", 12.5f, Color.WHITE, weight = 700).apply {
            layoutParams = Ui.wrapLp(this@MainActivity, end = 14)
        })
        statRow.addView(Ui.text(this, if (tampered.isEmpty()) "Chain OK" else "${tampered.size} broken", 12.5f, if (tampered.isEmpty()) Color.parseColor("#A7F3D0") else Color.parseColor("#FEF08A"), weight = 700).apply {
            layoutParams = Ui.wrapLp(this@MainActivity)
        })
        hi.addView(statRow)

        hi.addView(
            Ui.glassButton(this, "Inspect AI Findings & Ask Groq", solidWhite = true, textColor = if (tampered.isNotEmpty()) Color.parseColor("#991B1B") else Ui.primaryDeep(this), iconRes = R.drawable.ic_sparkle, top = 14) {
                nav("findings", Transition.FADE)
            }
        )
        add(hero)

        // Intake Actions Row
        val actRow = Ui.row(this, 12)
        val importBtn = Ui.primaryButton(this, "Import File", iconRes = R.drawable.ic_file, top = 0) {
            importPicker.launch(arrayOf("text/*", "application/json", "text/csv", "*/*"))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(this@MainActivity, 6)
            }
        }
        val noteBtn = Ui.outlinedButton(this, "Add Field Note", fg = Ui.primary(this), stroke = Ui.primary(this), iconRes = R.drawable.ic_add, top = 0) {
            showAddFieldNoteDialog(active)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(this@MainActivity, 6)
            }
        }
        actRow.addView(importBtn); actRow.addView(noteBtn)
        add(actRow)

        // Cases list
        add(Ui.sectionTitle(this, "Evidence Cases (Synthetic + Imported)", top = 20))
        BlackboxStore.cases(this).forEach { fc ->
            val isAct = fc.id == active.id
            val bad = CryptoUtils.findTamperedRecords(fc.records).isNotEmpty()
            val (cv, ci) = Ui.card(
                this,
                fill = if (isAct) Ui.primarySoft(this) else Ui.surface(this),
                stroke = if (isAct) Ui.primary(this) else if (bad) Ui.red(this) else if (Ui.isDark(this)) Ui.outline(this) else Color.TRANSPARENT,
                padH = 16, padV = 14, top = 8
            ) {
                BlackboxStore.setActiveCaseId(this, fc.id)
                latestAiResponse = null
                sourceFilter = null
                toast("Loaded ${fc.code}")
                build(withAnim = false, transition = Transition.NONE)
            }
            val top = Ui.row(this, 0)
            top.addView(Ui.pillTag(this, fc.code, if (bad) Ui.red(this) else Ui.primary(this), if (bad) Ui.redSoft(this) else Ui.surface(this)))
            top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            if (isAct) top.addView(Ui.pillTag(this, "Active", Color.WHITE, Ui.primary(this)))
            else if (bad) top.addView(Ui.pillTag(this, "Tampered", Ui.red(this), Ui.redSoft(this)))
            ci.addView(top)
            ci.addView(Ui.text(this, fc.title, 15f, Ui.ink(this), weight = 700, top = 8))
            ci.addView(Ui.text(this, "${fc.records.size} records · ${fc.findings.size} findings · ${fc.groundTruthNote}", 11.5f, Ui.muted(this), top = 3))
            add(cv)
        }

        add(Ui.outlinedButton(this, "Create new blank case", iconRes = R.drawable.ic_add, top = 12) { showCreateCaseDialog() })
    }

    // ------------------------------------------------------------------ TAB 2: TIMELINE

    private fun timelineTab() {
        val fc = BlackboxStore.activeCase(this)
        val useUtc = BlackboxStore.showUtc(this)
        setHeader("Timeline", showLogo = false)

        // Controls bar: TZ toggle + Source filters
        val tzRow = Ui.row(this, 4)
        tzRow.addView(Ui.text(this, "${fc.code} · Chronology", 13f, Ui.muted(this), weight = 600).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        tzRow.addView(
            Ui.pillTag(this, if (useUtc) "Showing UTC ⇄" else "Showing IST ⇄", Ui.primary(this), Ui.primarySoft(this)) {
                BlackboxStore.setShowUtc(this, !useUtc)
                build(withAnim = false, transition = Transition.NONE)
            }
        )
        add(tzRow)

        val filterRow = Ui.row(this, 10)
        listOf(
            null to "All",
            EvidenceSource.PHONE to "Phone",
            EvidenceSource.DOC_SMS to "SMS/Docs",
            EvidenceSource.IOT to "IoT Box"
        ).forEach { (src, label) ->
            val sel = sourceFilter == src
            val fg = if (sel) Color.WHITE else if (src != null) Ui.sourceColor(this, src) else Ui.ink(this)
            val bgFill = if (sel) (if (src != null) Ui.sourceColor(this, src) else Ui.primary(this)) else Ui.surface(this)
            val p = Ui.pillTag(this, label, fg, bgFill) {
                sourceFilter = src
                build(withAnim = false, transition = Transition.NONE)
            }
            (p.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
            filterRow.addView(p)
        }
        add(filterRow)

        val tamperedIds = CryptoUtils.findTamperedRecords(fc.records).toSet()
        val ordered = fc.records
            .filter { sourceFilter == null || it.source == sourceFilter }
            .sortedBy { if (it.timestampUtcMs == 0L) Long.MAX_VALUE else it.timestampUtcMs }

        if (ordered.isEmpty()) {
            val (ec, ei) = Ui.card(this, top = 16)
            ei.addView(Ui.text(this, "No records match this filter.", 14.5f, Ui.muted(this)))
            add(ec)
            return
        }

        ordered.forEachIndexed { idx, r ->
            if (idx > 0) {
                val prev = ordered[idx - 1]
                if (prev.timestampUtcMs > 0L && r.timestampUtcMs > 0L) {
                    val gapMin = (r.timestampUtcMs - prev.timestampUtcMs) / 60_000L
                    val isCallSpan = prev.metadata["tag"] == "CALL_START" && r.metadata["tag"] == "REMOTE_APP"
                    if (gapMin >= 10 && !isCallSpan && r.metadata["drift_ref"] == null) {
                        val (gc, gi) = Ui.card(this, fill = Ui.amberSoft(this), stroke = Ui.amber(this), padH = 14, padV = 8, top = 6, radiusDp = 14, elevationDp = 0)
                        gi.addView(Ui.text(this, "⚠ ${gapMin}-minute gap in evidence timeline", 12f, Ui.amber(this), weight = 700))
                        add(gc)
                    }
                }
            }

            val isTampered = r.id in tamperedIds
            val srcCol = Ui.sourceColor(this, r.source)
            val srcSoft = Ui.sourceSoft(this, r.source)

            val rowWrap = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = Ui.lp(this@MainActivity, 10)
            }

            // Left timeline rail
            val rail = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 24), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                    marginEnd = Ui.dp(this@MainActivity, 8)
                }
                addView(View(this@MainActivity).apply {
                    background = Ui.oval(this@MainActivity, if (isTampered) Ui.red(this@MainActivity) else srcCol)
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 12), Ui.dp(this@MainActivity, 12)).apply {
                        topMargin = Ui.dp(this@MainActivity, 16)
                    }
                })
                if (idx < ordered.lastIndex) {
                    addView(View(this@MainActivity).apply {
                        setBackgroundColor(Ui.outline(this@MainActivity))
                        layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity, 2), 0, 1f).apply {
                            topMargin = Ui.dp(this@MainActivity, 4)
                        }
                    })
                }
            }
            rowWrap.addView(rail)

            val (cardView, ci) = Ui.card(
                this,
                stroke = if (isTampered) Ui.red(this) else if (Ui.isDark(this)) Ui.outline(this) else Color.TRANSPARENT,
                padH = 14, padV = 12, top = 0, radiusDp = 20
            ) { showSourceInspector(fc, r) }
            cardView.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

            val top = Ui.row(this, 0)
            top.addView(Ui.pillTag(this, r.id, srcCol, srcSoft))
            top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            top.addView(Ui.mono(this, ForensicsEngine.formatShort(r.timestampUtcMs, useUtc), 10.5f, if (r.timestampUtcMs == 0L) Ui.amber(this) else Ui.muted(this)).apply {
                layoutParams = Ui.wrapLp(this@MainActivity)
            })
            ci.addView(top)
            ci.addView(Ui.text(this, r.title, 14f, Ui.ink(this), weight = 600, top = 6))
            ci.addView(Ui.text(this, r.detail, 12f, Ui.muted(this), top = 2))
            if (isTampered) {
                ci.addView(Ui.text(this, "SHA-256 MISMATCH — tap to inspect raw copy", 11f, Ui.red(this), weight = 700, top = 4))
            } else {
                ci.addView(Ui.mono(this, "${r.sourceFile}:L${r.sourceLine} · #${r.sha256.take(8)}", 10.5f, Ui.muted(this), top = 4))
            }
            rowWrap.addView(cardView)
            add(rowWrap)
        }
    }

    // ------------------------------------------------------------------ TAB 3: FINDINGS & GROQ AI

    private fun findingsTab() {
        val fc = BlackboxStore.activeCase(this)
        setHeader("AI Findings", showLogo = false)

        // Live review accuracy strip
        val found = fc.findings.size
        val confirmed = fc.findings.count { it.reviewState == ReviewState.CONFIRMED }
        val rejected = fc.findings.count { it.reviewState == ReviewState.REJECTED }
        val pending = fc.findings.count { it.reviewState == ReviewState.PENDING }

        val mRow = Ui.row(this, 4)
        mRow.addView(Ui.metricBox(this, "$found", "Flagged", Ui.primary(this), Ui.primarySoft(this)))
        mRow.addView(Ui.metricBox(this, "$confirmed", "Confirmed", Ui.iot(this), Ui.iotSoft(this)))
        mRow.addView(Ui.metricBox(this, "$rejected", "False Alarm", Ui.red(this), Ui.redSoft(this)))
        val lastBox = Ui.metricBox(this, "$pending", "Pending", Ui.amber(this), Ui.amberSoft(this))
        (lastBox.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
        mRow.addView(lastBox)
        add(mRow)

        // Groq AI Assistant Card
        val (aiCard, ai) = Ui.card(this, fill = Ui.surface(this), stroke = Ui.primary(this), padH = 16, padV = 15, top = 12)
        val aiTop = Ui.row(this, 0)
        aiTop.addView(Ui.squircle(this, R.drawable.ic_sparkle, Color.WHITE, Ui.primary(this), 36).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@MainActivity, 10)
        })
        val atCol = Ui.col(this)
        atCol.addView(Ui.text(this, "Ask AI about ${fc.code}", 14.5f, Ui.ink(this), weight = 700))
        atCol.addView(Ui.text(this, AiEngine.providerBadge(this) + " · Offline fallback safe", 11f, Ui.muted(this)))
        aiTop.addView(atCol)
        aiTop.addView(Ui.pillTag(this, "API Key", Ui.primary(this), Ui.primarySoft(this)) { nav("ai_settings", Transition.FORWARD) })
        ai.addView(aiTop)

        val (qTil, qEt) = Ui.input(this, "e.g. Any clock tampering or false alarms?", top = 10)
        ai.addView(qTil)

        val chipsRow = Ui.row(this, 8)
        listOf("Brief summary" to "Summarize this case with cited record IDs.", "Tampering?" to "What tampering or clock drift was found?", "False alarms?" to "Which flags are uncertain or likely false alarms?").forEach { (lbl, prompt) ->
            val p = Ui.pillTag(this, lbl, Ui.primary(this), Ui.primarySoft(this)) {
                qEt.setText(prompt)
                runAiQuestion(fc, prompt)
            }
            (p.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 6)
            chipsRow.addView(p)
        }
        ai.addView(chipsRow)

        val btnRow = Ui.row(this, 10)
        val askBtn = Ui.gradientButton(
            this, if (aiBusy) "Thinking…" else "Ask AI",
            Ui.primary(this), Ui.primaryEnd(this), iconRes = R.drawable.ic_send, top = 0
        ) {
            val q = qEt.text?.toString().orEmpty().ifBlank { "Summarize the key findings with record IDs." }
            runAiQuestion(fc, q)
        }.apply {
            isEnabled = !aiBusy
            alpha = if (aiBusy) 0.65f else 1f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = Ui.dp(this@MainActivity, 6)
            }
        }
        val briefBtn = Ui.outlinedButton(this, "AI Case Brief", fg = Ui.ink(this), top = 0) {
            runAiQuestion(fc, "Write a concise 5-bullet forensic brief for an investigator citing [Record IDs] and explicitly noting any uncertainty or false alarm.", saveAsBrief = true)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(this@MainActivity, 6)
            }
        }
        btnRow.addView(askBtn); btnRow.addView(briefBtn)
        ai.addView(btnRow)

        latestAiResponse?.let { resp ->
            ai.addView(Ui.divider(this).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(this@MainActivity, 12) })
            val metaRow = Ui.row(this, 10)
            metaRow.addView(Ui.pillTag(this, "AI DRAFT · VERIFY", if (resp.isFallback) Ui.amber(this) else Ui.doc(this), if (resp.isFallback) Ui.amberSoft(this) else Ui.docSoft(this)))
            metaRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            metaRow.addView(Ui.mono(this, "${resp.latencyMs}ms", 10.5f, Ui.muted(this)).apply { layoutParams = Ui.wrapLp(this@MainActivity) })
            ai.addView(metaRow)
            ai.addView(Ui.text(this, resp.answer, 13f, Ui.ink(this), top = 8))
            ai.addView(Ui.text(this, "${resp.providerLabel} — ${resp.uncertaintyNote}", 11f, Ui.muted(this), top = 6))
            if (resp.citations.isNotEmpty()) {
                val cRow = Ui.row(this, 8)
                resp.citations.take(5).forEach { cid ->
                    val rec = fc.records.firstOrNull { it.id == cid } ?: return@forEach
                    val cp = Ui.pillTag(this, cid, Ui.sourceColor(this, rec.source), Ui.sourceSoft(this, rec.source)) {
                        showSourceInspector(fc, rec)
                    }
                    (cp.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 6)
                    cRow.addView(cp)
                }
                ai.addView(cRow)
            }
        }
        add(aiCard)

        // Finding cards with human review
        add(Ui.sectionTitle(this, "Deterministic Findings (${fc.findings.size})", top = 20))
        if (fc.findings.isEmpty()) {
            val (ec, ei) = Ui.card(this, top = 0)
            ei.addView(Ui.text(this, "No anomalies detected in ${fc.code}.", 14.5f, Ui.muted(this)))
            add(ec)
        } else {
            fc.findings.forEach { f -> add(buildFindingCard(fc, f)) }
        }
    }

    private fun buildFindingCard(fc: ForensicCase, f: Finding): View {
        val (lvlFg, lvlBg) = when (f.level) {
            ConfidenceLevel.HIGH -> Ui.red(this) to Ui.redSoft(this)
            ConfidenceLevel.MEDIUM -> Ui.amber(this) to Ui.amberSoft(this)
            ConfidenceLevel.UNCERTAIN -> Ui.doc(this) to Ui.docSoft(this)
        }
        val (cv, ci) = Ui.card(
            this,
            stroke = when (f.reviewState) {
                ReviewState.CONFIRMED -> Ui.iot(this)
                ReviewState.REJECTED -> Ui.red(this)
                ReviewState.PENDING -> if (f.level == ConfidenceLevel.UNCERTAIN) Ui.doc(this) else if (Ui.isDark(this)) Ui.outline(this) else Color.TRANSPARENT
            },
            padH = 16, padV = 14, top = 10
        )

        val top = Ui.row(this, 0)
        top.addView(Ui.pillTag(this, "${f.level.label} · ${f.confidencePct}%", lvlFg, lvlBg))
        top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        val stColor = when (f.reviewState) {
            ReviewState.CONFIRMED -> Ui.iot(this) to Ui.iotSoft(this)
            ReviewState.REJECTED -> Ui.red(this) to Ui.redSoft(this)
            ReviewState.PENDING -> Ui.muted(this) to Ui.surfaceAlt(this)
        }
        top.addView(Ui.pillTag(this, f.reviewState.label, stColor.first, stColor.second))
        ci.addView(top)

        ci.addView(Ui.text(this, f.title, 15f, Ui.ink(this), weight = 700, top = 10))
        ci.addView(Ui.text(this, f.explanation, 13f, Ui.muted(this), top = 3))
        if (f.uncertaintyNote.isNotBlank()) {
            ci.addView(Ui.text(this, "Limit: ${f.uncertaintyNote}", 11.5f, if (f.level == ConfidenceLevel.UNCERTAIN) Ui.doc(this) else Ui.muted(this), weight = 500, top = 5))
        }
        if (f.reviewerNote.isNotBlank()) {
            ci.addView(Ui.text(this, "Officer note: ${f.reviewerNote}", 12f, Ui.primary(this), weight = 600, top = 5))
        }

        // Clickable source citation chips
        val citeRow = Ui.row(this, 8)
        citeRow.addView(Ui.text(this, "Proof:", 11f, Ui.muted(this), weight = 600).apply { layoutParams = Ui.wrapLp(this@MainActivity, end = 6) })
        f.citedIds.forEach { cid ->
            val rec = fc.records.firstOrNull { it.id == cid }
            val p = Ui.pillTag(
                this, cid,
                if (rec != null) Ui.sourceColor(this, rec.source) else Ui.primary(this),
                if (rec != null) Ui.sourceSoft(this, rec.source) else Ui.primarySoft(this)
            ) {
                if (rec != null) showSourceInspector(fc, rec)
                else toast("Record $cid not found")
            }
            (p.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 6)
            citeRow.addView(p)
        }
        ci.addView(citeRow)

        // Human review buttons
        val revRow = Ui.row(this, 10)
        val confirmBtn = Ui.pillTag(this, "✓ Confirm", if (f.reviewState == ReviewState.CONFIRMED) Color.WHITE else Ui.iot(this), if (f.reviewState == ReviewState.CONFIRMED) Ui.iot(this) else Ui.iotSoft(this)) {
            f.reviewState = ReviewState.CONFIRMED
            f.reviewedAtMs = System.currentTimeMillis()
            BlackboxStore.addAudit(this, "FINDING_CONFIRM", "Confirmed ${f.id} (${f.title}) in ${fc.code}.")
            build(withAnim = false, transition = Transition.NONE)
        }
        val rejectBtn = Ui.pillTag(this, "✕ False Alarm", if (f.reviewState == ReviewState.REJECTED) Color.WHITE else Ui.red(this), if (f.reviewState == ReviewState.REJECTED) Ui.red(this) else Ui.redSoft(this)) {
            f.reviewState = ReviewState.REJECTED
            f.reviewedAtMs = System.currentTimeMillis()
            BlackboxStore.addAudit(this, "FINDING_REJECT", "Rejected ${f.id} (${f.title}) as False Alarm in ${fc.code}.")
            build(withAnim = false, transition = Transition.NONE)
        }
        val noteBtn = Ui.pillTag(this, "Add Note", Ui.primary(this), Ui.primarySoft(this)) {
            showFindingNoteDialog(fc, f)
        }
        (confirmBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
        (rejectBtn.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
        revRow.addView(confirmBtn); revRow.addView(rejectBtn); revRow.addView(noteBtn)
        ci.addView(revRow)
        return cv
    }

    private fun runAiQuestion(fc: ForensicCase, question: String, saveAsBrief: Boolean = false) {
        if (aiBusy) return
        aiBusy = true
        build(withAnim = false, transition = Transition.NONE)
        AiEngine.askCase(this, fc, question) { resp ->
            aiBusy = false
            latestAiResponse = resp
            if (saveAsBrief) {
                fc.aiBrief = resp.answer
                fc.aiBriefMeta = resp.providerLabel
            }
            BlackboxStore.addAudit(this, "AI_QUERY", "${resp.providerLabel}: \"${question.take(50)}\"")
            build(withAnim = false, transition = Transition.NONE)
        }
    }

    // ------------------------------------------------------------------ TAB 4: IoT BLACKBOX

    private fun iotTab() {
        val st = IotClient.state
        val fc = BlackboxStore.activeCase(this)
        setHeader("IoT Blackbox", showLogo = false)

        val alertState = st.sealBreached || st.shockDetected || st.panicPressed
        val (hero, hi) = Ui.heroCard(
            this,
            if (alertState) Ui.redStart(this) else if (st.connected) Ui.iotStart(this) else Ui.darkStart(this),
            if (alertState) Ui.redEnd(this) else if (st.connected) Ui.iotEnd(this) else Ui.darkEnd(this),
            padH = 20, padV = 20, top = 6
        )
        val top = Ui.row(this, 0)
        val (b, dot) = Ui.glassBadge(
            this,
            when {
                alertState -> "TAMPER ALERT"
                st.connected && st.simulated -> "SIMULATOR LIVE"
                st.connected -> "ESP32 CONNECTED"
                else -> "OFFLINE / UNREACHABLE"
            },
            if (alertState) Color.parseColor("#FEF08A") else if (st.connected) Color.parseColor("#A7F3D0") else Color.parseColor("#CBD5E1")
        )
        if (st.connected && dot != null) anims.add(Ui.pulseDot(dot))
        top.addView(b)
        top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        val (bat, _) = Ui.glassBadge(this, "${st.batteryPct}% BAT")
        top.addView(bat)
        hi.addView(top)

        hi.addView(Ui.display(this, if (st.sealBreached) "Seal Breached!" else if (st.armed) "Seal Armed" else "Seal Disarmed", top = 14))
        hi.addView(Ui.mono(this, "${st.deviceName} · ${st.endpoint}", 11.5f, 0xE6FFFFFF.toInt(), top = 4))

        val rStats = Ui.row(this, 12)
        rStats.addView(Ui.text(this, if (st.gpsFix) "GPS ${st.satellites} sats" else "No GPS Fix", 12.5f, Color.WHITE, weight = 700).apply { layoutParams = Ui.wrapLp(this@MainActivity, end = 12) })
        rStats.addView(Ui.text(this, "Drift: ${st.phoneDriftSec}s", 12.5f, if (kotlin.math.abs(st.phoneDriftSec) >= 120) Color.parseColor("#FEF08A") else Color.WHITE, weight = 700).apply { layoutParams = Ui.wrapLp(this@MainActivity, end = 12) })
        rStats.addView(Ui.text(this, "SD: ${st.sdLogCount} logs", 12.5f, Color.WHITE, weight = 700).apply { layoutParams = Ui.wrapLp(this@MainActivity) })
        hi.addView(rStats)
        hi.addView(Ui.mono(this, "LAT ${"%.5f".format(st.lat)}   LNG ${"%.5f".format(st.lng)}", 11.5f, Color.WHITE, top = 8))
        add(hero)

        // Simulator toggle card
        val (sc, si) = Ui.card(this, padH = 16, padV = 12, top = 12)
        val sr = Ui.row(this, 0)
        val sCol = Ui.col(this)
        sCol.addView(Ui.text(this, "Hardware Simulator Mode", 14.5f, Ui.ink(this), weight = 700))
        sCol.addView(Ui.text(this, "Turn OFF once your ESP32 + Arduino Mega AP is powered on.", 11.5f, Ui.muted(this), top = 2))
        sr.addView(sCol)
        sr.addView(MaterialSwitch(this).apply {
            isChecked = BlackboxStore.iotSimulator(this@MainActivity)
            setOnCheckedChangeListener { _, checked ->
                BlackboxStore.setIotSimulator(this@MainActivity, checked)
                IotClient.poll(this@MainActivity) { build(withAnim = false, transition = Transition.NONE) }
            }
        })
        si.addView(sr)
        add(sc)

        // PIN-protected hardware controls
        add(Ui.sectionTitle(this, "Hardware Controls (PIN Protected)", top = 18))
        val (cc, ci) = Ui.card(this, padH = 0, padV = 4, top = 0)
        ci.addView(Ui.listRow(this, R.drawable.ic_lock, Ui.iot(this), Ui.iotSoft(this), if (st.armed) "Disarm tamper seal" else "Arm tamper seal", "Requires Officer PIN") {
            askPin("Confirm Officer PIN") { ok ->
                if (ok) IotClient.sendCommand(this, if (st.armed) "/disarm" else "/arm") { s, m ->
                    toast(m); BlackboxStore.addAudit(this, "IOT_CONTROL", m); build(withAnim = false, transition = Transition.NONE)
                }
            }
        })
        ci.addView(Ui.divider(this, 72))
        ci.addView(Ui.listRow(this, R.drawable.ic_export, Ui.primary(this), Ui.primarySoft(this), "Pull SD evidence batch", "Imports & SHA-256 hashes into ${fc.code}") {
            IotClient.pullSdBatch(this) { ok, fileName, content ->
                if (!ok) { toast("SD pull failed: $content"); return@pullSdBatch }
                BlackboxStore.preserveCopy(this, fc.id, fileName, content)
                val added = ForensicsEngine.parseImportedFile(fc.records, fileName, content, EvidenceSource.IOT)
                fc.records.addAll(added)
                ForensicsEngine.analyze(fc)
                BlackboxStore.addAudit(this, "SD_PULL", "Pulled ${added.size} records from $fileName into ${fc.code}.")
                toast("Added ${added.size} hash-chained IoT records!")
                build(withAnim = false, transition = Transition.NONE)
            }
        })
        ci.addView(Ui.divider(this, 72))
        ci.addView(Ui.listRow(this, R.drawable.ic_clock, Ui.amber(this), Ui.amberSoft(this), "Sync clock with GPS UTC", "Checks & clears phone clock drift") {
            IotClient.sendCommand(this, "/sync?epoch=${System.currentTimeMillis() / 1000}") { _, m ->
                toast(m); build(withAnim = false, transition = Transition.NONE)
            }
        })
        ci.addView(Ui.divider(this, 72))
        ci.addView(Ui.listRow(this, R.drawable.ic_refresh, Ui.ink(this), Ui.surfaceAlt(this), "Test buzzer / Silence alarm", "Sends /buzzer/test or /buzzer/off to ESP32") {
            IotClient.sendCommand(this, if (alertState) "/buzzer/off" else "/buzzer/test") { _, m ->
                toast(m); build(withAnim = false, transition = Transition.NONE)
            }
        })
        add(cc)

        // Live event injection triggers (works great for stage demo with/without hardware)
        add(Ui.sectionTitle(this, "Live Field Triggers → Logs to ${fc.code}", top = 18))
        val (tc, ti) = Ui.card(this, padH = 0, padV = 4, top = 0)
        ti.addView(Ui.listRow(this, R.drawable.ic_warning, Ui.red(this), Ui.redSoft(this), "Trigger box opened (Tamper)", "Logs BREACHED seal event with GPS + UTC") {
            IotClient.state = IotClient.state.copy(sealBreached = true, shockDetected = true)
            IotClient.logEventToCase(this, fc, "IoT tamper seal opened", "Enclosure reed switch breached live.", seal = "BREACHED", shock = "1")
            toast("Tamper logged to ${fc.code}!"); build(withAnim = false, transition = Transition.NONE)
        })
        ti.addView(Ui.divider(this, 72))
        ti.addView(Ui.listRow(this, R.drawable.ic_gps, Ui.doc(this), Ui.docSoft(this), "Inject weak indoor GPS jump", "Tests UNCERTAIN false-alarm handling (3 sats)") {
            val baseLat = IotClient.state.lat
            val baseLng = IotClient.state.lng
            IotClient.logEventToCase(this, fc, "Indoor GPS ping (3 sats)", "Weak signal before jump.", sats = 3, lat = baseLat, lng = baseLng)
            IotClient.logEventToCase(this, fc, "Indoor GPS ping (drift +48m)", "Multipath jump with weak lock.", sats = 3, lat = baseLat + 0.00043, lng = baseLng + 0.00018)
            toast("Indoor GPS drift injected — check Findings!"); build(withAnim = false, transition = Transition.NONE)
        })
        ti.addView(Ui.divider(this, 72))
        ti.addView(Ui.listRow(this, R.drawable.ic_clock, Ui.amber(this), Ui.amberSoft(this), "Simulate +14m clock drift", "Demonstrates phone vs GPS UTC skew detection") {
            IotClient.state = IotClient.state.copy(phoneDriftSec = 860)
            toast("Phone clock drift set to +14m 20s"); build(withAnim = false, transition = Transition.NONE)
        })
        add(tc)
    }

    // ------------------------------------------------------------------ TAB 5: LAB (EXPORT, BENCHMARK, SETTINGS)

    private fun labTab() {
        val fc = BlackboxStore.activeCase(this)
        val bench = ForensicsEngine.runBenchmark(BlackboxStore.cases(this))
        setHeader("Lab & Reports", showLogo = false)

        // Benchmark hero card
        val (hero, hi) = Ui.heroCard(this, Ui.darkStart(this), Ui.primaryDeep(this), padH = 20, padV = 18, top = 6)
        val (b, _) = Ui.glassBadge(this, "EVALUATION BENCHMARK")
        hi.addView(b)
        hi.addView(Ui.display(this, "${bench.precisionPct}% Precision · ${bench.recallPct}% Recall", top = 12))
        hi.addView(Ui.text(this, "Measured across ${bench.perCase.size} synthetic cases: ${bench.truePositives} true hits, ${bench.falsePositives} unrejected false alarm(s), ${bench.falseNegatives} missed.", 12.5f, 0xE6FFFFFF.toInt(), top = 4))
        add(hero)

        // Per-case benchmark card
        val (bc, bi) = Ui.card(this, padH = 16, padV = 12, top = 10)
        bench.perCase.forEachIndexed { idx, cb ->
            if (idx > 0) bi.addView(Ui.divider(this).apply { (layoutParams as LinearLayout.LayoutParams).topMargin = Ui.dp(this@MainActivity, 8) })
            bi.addView(Ui.text(this, "${cb.caseCode} — ${cb.caseTitle}", 13.5f, Ui.ink(this), weight = 700, top = if (idx == 0) 0 else 8))
            bi.addView(Ui.text(this, "TP=${cb.truePositives} · FP=${cb.falsePositives} · FN=${cb.falseNegatives}  —  ${cb.note}", 11.5f, Ui.muted(this), top = 2))
        }
        add(bc)

        // Export Report
        add(Ui.sectionTitle(this, "Export Active Case (${fc.code})", top = 18))
        val exRow = Ui.row(this, 0)
        val htmlBtn = Ui.gradientButton(this, "HTML Report", Ui.primary(this), Ui.primaryEnd(this), iconRes = R.drawable.ic_export, top = 0) {
            BlackboxStore.addAudit(this, "EXPORT_HTML", "Exported HTML forensic brief for ${fc.code}.")
            ReportExporter.shareHtmlReport(this, fc, BlackboxStore.auditLog(this))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = Ui.dp(this@MainActivity, 6) }
        }
        val jsonBtn = Ui.outlinedButton(this, "JSON Bundle", fg = Ui.ink(this), iconRes = R.drawable.ic_file, top = 0) {
            BlackboxStore.addAudit(this, "EXPORT_JSON", "Exported JSON evidence bundle for ${fc.code}.")
            ReportExporter.shareJsonBundle(this, fc)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = Ui.dp(this@MainActivity, 6) }
        }
        exRow.addView(htmlBtn); exRow.addView(jsonBtn)
        add(exRow)

        // Settings & Tools
        add(Ui.sectionTitle(this, "AI Model, Hardware & Security", top = 20))
        val (sc, si) = Ui.card(this, padH = 0, padV = 4, top = 0)
        si.addView(Ui.listRow(this, R.drawable.ic_sparkle, Ui.primary(this), Ui.primarySoft(this), "AI & Groq API Settings", AiEngine.providerBadge(this) + " · Future custom model slot") {
            nav("ai_settings", Transition.FORWARD)
        })
        si.addView(Ui.divider(this, 72))
        si.addView(Ui.listRow(this, R.drawable.ic_chip, Ui.iot(this), Ui.iotSoft(this), "ESP32 Hardware Endpoint", BlackboxStore.iotEndpoint(this)) {
            showIotEndpointDialog()
        })
        si.addView(Ui.divider(this, 72))
        si.addView(Ui.listRow(this, R.drawable.ic_shield_nav, Ui.doc(this), Ui.docSoft(this), "Tamper-Evident Audit Log", "${BlackboxStore.auditLog(this).size} chained entries") {
            nav("audit", Transition.FORWARD)
        })
        si.addView(Ui.divider(this, 72))
        si.addView(Ui.listRow(this, R.drawable.ic_refresh, Ui.amber(this), Ui.amberSoft(this), "Reload Clean Synthetic Cases", "Resets demo cases A, B & C for next judge") {
            BlackboxStore.resetSyntheticCases(this); latestAiResponse = null; toast("Reloaded 3 clean synthetic cases")
            build(withAnim = false, transition = Transition.NONE)
        })
        si.addView(Ui.divider(this, 72))
        si.addView(Ui.listRow(this, R.drawable.ic_logout, Ui.red(this), Ui.redSoft(this), "Lock Officer Vault", "Requires PIN to re-enter") {
            unlocked = false; duressMode = false; pin = ""; nav("lock", Transition.FADE)
        })
        add(sc)

        add(Ui.text(this, "BLACKBOX v3.0 · Poppins (OFL) · Groq Llama + Offline Engine", 11f, Ui.muted(this), top = 16).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    // ------------------------------------------------------------------ AI SETTINGS & AUDIT PAGES

    private fun aiSettingsPage() {
        setHeader("AI Settings", backTo = "lab")
        var selected = BlackboxStore.aiProvider(this)
        val (pc, pi) = Ui.card(this, top = 8)
        pi.addView(Ui.text(this, "Choose AI Provider", 15f, Ui.ink(this), weight = 700))
        pi.addView(Ui.text(this, "Keys are encrypted with Android Keystore AES-256-GCM and stay only on this phone.", 12f, Ui.muted(this), top = 2))

        val pRow = Ui.row(this, 10)
        listOf(
            BlackboxStore.AI_GROQ to "Groq (Free)",
            BlackboxStore.AI_CUSTOM to "Custom Model",
            BlackboxStore.AI_OFFLINE to "Offline Only"
        ).forEach { (id, lbl) ->
            val sel = selected == id
            val chip = Ui.pillTag(this, lbl, if (sel) Color.WHITE else Ui.ink(this), if (sel) Ui.primary(this) else Ui.surfaceAlt(this)) {
                selected = id
                BlackboxStore.setAiProvider(this, id)
                build(withAnim = false, transition = Transition.NONE)
            }
            (chip.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
            pRow.addView(chip)
        }
        pi.addView(pRow)

        val (keyTil, keyEt) = Ui.input(this, "Groq API Key (gsk_...)", Ui.SECRET_INPUT, BlackboxStore.groqKey(this), top = 14)
        val (modelTil, modelEt) = Ui.input(this, "Groq Model", initial = BlackboxStore.groqModel(this), top = 10)
        val (urlTil, urlEt) = Ui.input(this, "Custom Model URL (Ollama / FastAPI / future AI)", initial = BlackboxStore.customEndpoint(this), top = 10)
        val (cmTil, cmEt) = Ui.input(this, "Custom Model Name", initial = BlackboxStore.customModel(this), top = 10)

        if (selected == BlackboxStore.AI_GROQ) {
            pi.addView(keyTil)
            pi.addView(modelTil)
            val mRow = Ui.row(this, 8)
            listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant").forEach { m ->
                val p = Ui.pillTag(this, m.substringBefore("-v").substringBefore("-i"), Ui.primary(this), Ui.primarySoft(this)) {
                    modelEt.setText(m)
                }
                (p.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 8)
                mRow.addView(p)
            }
            pi.addView(mRow)
            pi.addView(Ui.text(this, "Get a free key at console.groq.com → API Keys.", 11.5f, Ui.muted(this), top = 6))
        } else if (selected == BlackboxStore.AI_CUSTOM) {
            pi.addView(urlTil)
            pi.addView(cmTil)
            pi.addView(Ui.text(this, "Slot reserved for your own fine-tuned / local model (OpenAI-compatible /v1/chat/completions or future on-device TFLite/ONNX hook in AiEngine.kt).", 11.5f, Ui.muted(this), top = 6))
        } else {
            pi.addView(Ui.text(this, "100% offline deterministic rules & hash checks active. Zero network traffic.", 12.5f, Ui.iot(this), weight = 600, top = 10))
        }

        pi.addView(Ui.gradientButton(this, "Save & Test Connection", Ui.primary(this), Ui.primaryEnd(this), top = 16) {
            if (selected == BlackboxStore.AI_GROQ) {
                BlackboxStore.setGroqKey(this, keyEt.text?.toString().orEmpty())
                BlackboxStore.setGroqModel(this, modelEt.text?.toString().orEmpty().ifBlank { "llama-3.3-70b-versatile" })
            } else if (selected == BlackboxStore.AI_CUSTOM) {
                BlackboxStore.setCustomEndpoint(this, urlEt.text?.toString().orEmpty())
                BlackboxStore.setCustomModel(this, cmEt.text?.toString().orEmpty().ifBlank { "blackbox-local-v1" })
            }
            toast("Testing AI connection…")
            AiEngine.testConnection(this) { ok, msg ->
                BlackboxStore.addAudit(this, "AI_TEST", msg)
                MaterialAlertDialogBuilder(this)
                    .setTitle(if (ok) "Connection OK" else "Connection Failed")
                    .setMessage(msg)
                    .setPositiveButton("OK", null)
                    .show()
            }
        })
        add(pc)
    }

    private fun auditPage() {
        setHeader("Audit Log", backTo = "lab")
        val log = BlackboxStore.auditLog(this)
        val fmt = SimpleDateFormat("d MMM, h:mm:ss a", Locale.getDefault())
        log.forEach { a ->
            val (c, ci) = Ui.card(this, padH = 14, padV = 12, top = 8, radiusDp = 18)
            val r = Ui.row(this, 0)
            r.addView(Ui.pillTag(this, a.action, Ui.primary(this), Ui.primarySoft(this)))
            r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
            r.addView(Ui.mono(this, fmt.format(Date(a.timestampMs)), 10f, Ui.muted(this)).apply { layoutParams = Ui.wrapLp(this@MainActivity) })
            ci.addView(r)
            ci.addView(Ui.text(this, a.detail, 12.5f, Ui.ink(this), top = 5))
            ci.addView(Ui.mono(this, "Actor: ${a.actor} · #${CryptoUtils.shortHash(a.hash)}", 10f, Ui.muted(this), top = 3))
            add(c)
        }
    }

    // ------------------------------------------------------------------ sheets & dialogs

    private fun showSourceInspector(fc: ForensicCase, r: EvidenceRecord) {
        val dlg = BottomSheetDialog(this)
        val bad = r.id in CryptoUtils.findTamperedRecords(fc.records)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.surface(this@MainActivity))
            setPadding(Ui.dp(this@MainActivity, 20))
        }
        val top = Ui.row(this, 0)
        top.addView(Ui.pillTag(this, "${r.id} · ${r.source.label}", Ui.sourceColor(this, r.source), Ui.sourceSoft(this, r.source)))
        top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        top.addView(Ui.pillTag(this, if (bad) "HASH MISMATCH" else "VERIFIED", if (bad) Ui.red(this) else Ui.iot(this), if (bad) Ui.redSoft(this) else Ui.iotSoft(this)))
        box.addView(top)

        box.addView(Ui.headline(this, r.title, top = 12))
        box.addView(Ui.text(this, r.detail, 13f, Ui.muted(this), top = 4))
        box.addView(Ui.sectionTitle(this, "Original Source Location", top = 14))
        box.addView(Ui.mono(this, "File: ${r.sourceFile}  (line ${r.sourceLine})\nOriginal TZ: ${r.originalTimezone}\nTime: ${r.rawTimeText}", 11.5f, Ui.ink(this)))
        box.addView(Ui.sectionTitle(this, "Unedited Raw Payload", top = 12))
        val rawWrap = LinearLayout(this).apply {
            background = Ui.round(this@MainActivity, Ui.surfaceAlt(this@MainActivity), radiusDp = 14)
            setPadding(Ui.dp(this@MainActivity, 12))
            layoutParams = Ui.lp(this@MainActivity, 0)
            addView(Ui.mono(this@MainActivity, r.rawPayload, 11f, Ui.ink(this@MainActivity)))
        }
        box.addView(rawWrap)
        box.addView(Ui.sectionTitle(this, "Chain of Custody SHA-256", top = 12))
        box.addView(Ui.mono(this, "HASH: ${r.sha256}\nPREV: ${r.prevHash}", 10f, if (bad) Ui.red(this) else Ui.muted(this)))
        box.addView(Ui.primaryButton(this, "Close", top = 16) { dlg.dismiss() })
        dlg.setContentView(ScrollView(this).apply { addView(box) })
        dlg.show()
    }

    private fun handleImportedUri(uri: Uri) {
        try {
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "imported_evidence.txt"
            val content = contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (content.isBlank()) {
                toast("Selected file is empty"); return
            }
            val sources = arrayOf("SMS / Bank Document", "Phone Log", "IoT Blackbox CSV")
            MaterialAlertDialogBuilder(this)
                .setTitle("Import \"$fileName\" as…")
                .setItems(sources) { _, which ->
                    val src = when (which) {
                        1 -> EvidenceSource.PHONE
                        2 -> EvidenceSource.IOT
                        else -> EvidenceSource.DOC_SMS
                    }
                    val fc = BlackboxStore.activeCase(this)
                    BlackboxStore.preserveCopy(this, fc.id, fileName, content)
                    val parsed = ForensicsEngine.parseImportedFile(fc.records, fileName, content, src)
                    fc.records.addAll(parsed)
                    ForensicsEngine.analyze(fc)
                    BlackboxStore.addAudit(this, "FILE_IMPORT", "Preserved read-only copy of $fileName (${parsed.size} records) in ${fc.code}.")
                    toast("Imported ${parsed.size} SHA-256 chained records!")
                    nav("timeline", Transition.FADE)
                }
                .show()
        } catch (e: Exception) {
            toast("Could not read file: ${e.message}")
        }
    }

    private fun showAddFieldNoteDialog(fc: ForensicCase) {
        val (tTil, tEt) = Ui.input(this, "Event title", top = 4)
        val (dTil, dEt) = Ui.input(this, "Details / observation", Ui.MULTI_INPUT, top = 10)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(tTil); addView(dTil)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Add Field Note (${fc.code})")
            .setView(box)
            .setPositiveButton("Preserve") { _, _ ->
                val ttl = tEt.text?.toString().orEmpty().trim()
                val det = dEt.text?.toString().orEmpty().trim()
                if (ttl.isNotEmpty()) {
                    val prev = fc.records.lastOrNull()?.sha256 ?: "GENESIS"
                    val n = fc.records.count { it.source == EvidenceSource.DOC_SMS } + 1
                    val id = "D-${n.toString().padStart(2, '0')}"
                    val now = System.currentTimeMillis()
                    val raw = "NOTE|OFFICER=${BlackboxStore.officerBadge(this)}|$ttl|$det"
                    fc.records.add(
                        EvidenceRecord(
                            id = id, source = EvidenceSource.DOC_SMS,
                            sourceFile = "officer_field_notes.txt", sourceLine = n,
                            timestampUtcMs = now, originalTimezone = "IST",
                            rawTimeText = ForensicsEngine.formatFull(now, false),
                            title = ttl, detail = det.ifBlank { "Manual officer observation." },
                            rawPayload = raw,
                            sha256 = CryptoUtils.chainHash(prev, id, "officer_field_notes.txt", raw),
                            prevHash = prev
                        )
                    )
                    ForensicsEngine.analyze(fc)
                    BlackboxStore.addAudit(this, "FIELD_NOTE", "Added $id ($ttl) to ${fc.code}.")
                    toast("Note hashed & added as $id")
                    build(withAnim = false, transition = Transition.NONE)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCreateCaseDialog() {
        val (tTil, tEt) = Ui.input(this, "Case title", top = 4)
        val (sTil, sEt) = Ui.input(this, "Short summary", top = 10)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(tTil); addView(sTil)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("New Forensic Case")
            .setView(box)
            .setPositiveButton("Create") { _, _ ->
                val ttl = tEt.text?.toString().orEmpty().trim()
                if (ttl.isNotEmpty()) {
                    val idx = BlackboxStore.cases(this).size + 1
                    val code = "SB-2026-${idx.toString().padStart(2, '0')}"
                    val fc = ForensicCase(
                        id = "case_${System.currentTimeMillis()}",
                        code = code,
                        title = ttl,
                        summary = sEt.text?.toString().orEmpty().ifBlank { "Created locally for evidence intake." },
                        isSynthetic = true,
                        createdAtMs = System.currentTimeMillis(),
                        officerBadge = BlackboxStore.officerBadge(this)
                    )
                    BlackboxStore.cases(this).add(0, fc)
                    BlackboxStore.setActiveCaseId(this, fc.id)
                    BlackboxStore.addAudit(this, "CASE_CREATE", "Created $code ($ttl).")
                    build(withAnim = false, transition = Transition.NONE)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showFindingNoteDialog(fc: ForensicCase, f: Finding) {
        val (til, et) = Ui.input(this, "Investigator note", initial = f.reviewerNote, top = 4)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(til)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Reviewer Note · ${f.id}")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                f.reviewerNote = et.text?.toString().orEmpty().trim()
                f.reviewedAtMs = System.currentTimeMillis()
                BlackboxStore.addAudit(this, "REVIEW_NOTE", "Updated note on ${f.id} in ${fc.code}.")
                build(withAnim = false, transition = Transition.NONE)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showIotEndpointDialog() {
        val (til, et) = Ui.input(this, "ESP32 AP URL", initial = BlackboxStore.iotEndpoint(this), top = 4)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(til)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("IoT Hardware Endpoint")
            .setMessage("Default ESP32 SoftAP address is http://192.168.4.1")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val url = et.text?.toString().orEmpty().trim().ifBlank { "http://192.168.4.1" }
                BlackboxStore.setIotEndpoint(this, url)
                toast("Saved $url")
                build(withAnim = false, transition = Transition.NONE)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun askPin(title: String, onOk: (Boolean) -> Unit) {
        val (til, et) = Ui.input(this, "4-digit Officer PIN", Ui.PIN_INPUT, maxLength = 4, top = 4)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(til)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Verify") { _, _ ->
                val ok = BlackboxStore.checkPin(this, et.text?.toString().orEmpty()) == 1
                if (!ok) toast("Invalid PIN")
                onOk(ok)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmResetAll() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Reset BLACKBOX Vault?")
            .setMessage("Erases local profile, PIN, API key, and imported files on this device.")
            .setPositiveButton("Reset") { _, _ ->
                BlackboxStore.wipeAll(this)
                unlocked = false; duressMode = false; pin = ""; latestAiResponse = null
                nav("setup", Transition.FADE)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
