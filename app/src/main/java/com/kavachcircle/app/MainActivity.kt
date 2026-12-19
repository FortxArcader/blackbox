package com.kavachcircle.app

import android.Manifest
import android.animation.Animator
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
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
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.navigation.NavigationBarView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Main app container using native Material 3 components, calm DayNight palette,
 * bottom tab navigation, and an automatic guided permission flow.
 *
 * Onboarding:  welcome -> signup -> signup2 (PIN) -> signup3 (Guided Permissions) -> home
 * Auth lock:   login (4-digit PIN keypad every 5 min idle)
 * Main tabs:   Victim: Home, Family, Safety, Account | Guardian: Home, Safety, Account
 * Sub-pages:   guardians, pins, shield, perms, how, person, profile, settings
 */
class MainActivity : AppCompatActivity() {

    companion object {
        private const val LOCK_AFTER_MS = 5 * 60 * 1000L
        private var unlocked = false
        private var lastActive = 0L
        private var fails = 0
        private var lockedUntil = 0L

        private val AUTH_PAGES = setOf("welcome", "signup", "signup2", "signup3", "login")
        private val TAB_PAGES = setOf("home", "family", "safety", "account")

        private const val TAB_HOME = 1
        private const val TAB_FAMILY = 2
        private const val TAB_SAFETY = 3
        private const val TAB_ACCOUNT = 4

        private const val STEP_OVERLAY = "overlay"
        private const val STEP_USAGE = "usage"
    }

    private lateinit var shell: LinearLayout
    private lateinit var headerBar: FrameLayout
    private lateinit var scroll: ScrollView
    private lateinit var root: LinearLayout
    private lateinit var bottomDivider: View
    private lateinit var bottomNav: BottomNavigationView

    private val handler = Handler(Looper.getMainLooper())
    private val anims = ArrayList<Animator>()
    private var page = "home"
    private var suppressNavEvent = false
    private var animIndex = 0
    private var animateItems = false

    // Live widgets on Victim Home
    private var liveTextView: TextView? = null
    private var signalChips: List<TextView> = emptyList()

    // Login state
    private var pin = ""
    private var pinDots: List<View> = emptyList()
    private var loginHint: TextView? = null

    // Signup state
    private var suRole = Prefs.ROLE_VICTIM

    // Guided permission flow state
    private var guidedFlow = false
    private var waitingSpecialStep: String? = null
    private var runtimeAskedOnce = false

    private val permReq = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        runtimeAskedOnce = true
        val allGranted = missingRuntimePerms().isEmpty()
        if (guidedFlow && allGranted) {
            continueGuidedFlow()
        } else {
            if (guidedFlow && !allGranted) {
                guidedFlow = false
                toast("You can allow the remaining permissions below anytime.")
            }
            build(withAnim = false, transition = TransitionKind.NONE)
        }
        // Keep results referenced cleanly so no unused-lambda lint
        results.size
    }

    private val liveLoop = object : Runnable {
        override fun run() {
            liveTextView?.text = liveStatusText()
            updateSignalChips()
            handler.postDelayed(this, 2000)
        }
    }

    private enum class TransitionKind { NONE, FADE, FORWARD, BACK }

    private data class PermItem(
        val id: String,
        val title: String,
        val reason: String,
        val iconRes: Int,
        val optional: Boolean = false,
        val granted: () -> Boolean,
        val request: () -> Unit
    )

    private fun isVictim() = Prefs.role(this) == Prefs.ROLE_VICTIM

    private fun accountReady() = Prefs.role(this).isNotEmpty() &&
        Prefs.name(this).isNotEmpty() &&
        Prefs.phone(this).length == 10 &&
        Prefs.hasPins(this)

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
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setBackgroundColor(Ui.bg(this@MainActivity))
        }

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Ui.dp(this@MainActivity, 18),
                Ui.dp(this@MainActivity, 8),
                Ui.dp(this@MainActivity, 18),
                Ui.dp(this@MainActivity, 28)
            )
        }

        scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(root)
        }

        bottomDivider = View(this).apply {
            setBackgroundColor(Ui.outline(this@MainActivity))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this@MainActivity, 1).coerceAtLeast(1)
            )
        }

        bottomNav = buildBottomNav()

        shell.addView(headerBar)
        shell.addView(scroll)
        shell.addView(bottomDivider)
        shell.addView(bottomNav)
        setContentView(shell)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    page == "signup" -> nav("welcome", TransitionKind.BACK)
                    page == "signup2" -> nav("signup", TransitionKind.BACK)
                    page == "signup3" -> completeOnboardingAndGoHome()
                    page in AUTH_PAGES -> moveTaskToBack(true)
                    page == "home" -> moveTaskToBack(true)
                    page in TAB_PAGES -> nav("home", TransitionKind.FADE)
                    else -> nav(parentTabFor(page), TransitionKind.BACK)
                }
            }
        })
    }

    private fun buildBottomNav(): BottomNavigationView = BottomNavigationView(this).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        setBackgroundColor(Ui.surface(this@MainActivity))
        elevation = 0f
        labelVisibilityMode = NavigationBarView.LABEL_VISIBILITY_LABELED
        val states = arrayOf(
            intArrayOf(android.R.attr.state_checked),
            intArrayOf()
        )
        val tint = ColorStateList(states, intArrayOf(Ui.primary(this@MainActivity), Ui.muted(this@MainActivity)))
        itemIconTintList = tint
        itemTextColor = tint
        itemActiveIndicatorColor = ColorStateList.valueOf(Ui.primarySoft(this@MainActivity))
        setOnItemSelectedListener { item ->
            if (suppressNavEvent) return@setOnItemSelectedListener true
            val next = when (item.itemId) {
                TAB_HOME -> "home"
                TAB_FAMILY -> "family"
                TAB_SAFETY -> "safety"
                TAB_ACCOUNT -> "account"
                else -> "home"
            }
            if (next != page) nav(next, TransitionKind.FADE)
            true
        }
    }

    private fun refreshBottomMenu() {
        val m = bottomNav.menu
        val wantFamily = isVictim()
        val expectedCount = if (wantFamily) 4 else 3
        if (m.size() != expectedCount) {
            m.clear()
            m.add(0, TAB_HOME, 0, "Home").setIcon(R.drawable.ic_home)
            if (wantFamily) m.add(0, TAB_FAMILY, 1, "Family").setIcon(R.drawable.ic_users)
            m.add(0, TAB_SAFETY, 2, "Safety").setIcon(R.drawable.ic_shield_nav)
            m.add(0, TAB_ACCOUNT, 3, "Account").setIcon(R.drawable.ic_user)
        }
        val activeId = when (page) {
            "family", "guardians" -> if (wantFamily) TAB_FAMILY else TAB_HOME
            "safety", "perms", "pins", "shield", "how", "person" -> TAB_SAFETY
            "account", "profile", "settings" -> TAB_ACCOUNT
            else -> TAB_HOME
        }
        suppressNavEvent = true
        bottomNav.selectedItemId = activeId
        suppressNavEvent = false
    }

    private fun parentTabFor(sub: String): String = when (sub) {
        "guardians" -> if (isVictim()) "family" else "home"
        "perms", "pins", "shield", "how", "person" -> "safety"
        "profile", "settings" -> "account"
        else -> "home"
    }

    override fun onResume() {
        super.onResume()
        Ui.applySystemBars(this)
        val now = System.currentTimeMillis()
        if (!accountReady()) {
            if (page !in AUTH_PAGES || page == "login" || page == "signup3") {
                val half = Prefs.role(this).isNotEmpty() &&
                    Prefs.name(this).isNotEmpty() &&
                    Prefs.phone(this).length == 10
                page = if (half) "signup2" else "welcome"
            }
        } else if (!unlocked || now - lastActive > LOCK_AFTER_MS) {
            // Do not lock the user out while they briefly hopped into Android Settings for permissions.
            if (waitingSpecialStep == null) {
                unlocked = false
                pin = ""
                page = "login"
            }
        } else if (page == "login") {
            page = "home"
        }

        // Check if returning from a guided special permission Settings screen
        val prevStep = waitingSpecialStep
        waitingSpecialStep = null
        if (guidedFlow && prevStep != null) {
            val stepGranted = when (prevStep) {
                STEP_OVERLAY -> Settings.canDrawOverlays(this)
                STEP_USAGE -> hasUsageAccess()
                else -> false
            }
            if (stepGranted) {
                handler.postDelayed({ continueGuidedFlow() }, 220)
            } else {
                // User pressed back without granting — stop auto-looping so they stay in control.
                guidedFlow = false
            }
        }

        build(withAnim = prevStep == null && page !in TAB_PAGES, transition = TransitionKind.NONE)
        handler.removeCallbacks(liveLoop)
        handler.post(liveLoop)
    }

    override fun onPause() {
        super.onPause()
        lastActive = System.currentTimeMillis()
        handler.removeCallbacks(liveLoop)
    }

    override fun onDestroy() {
        stopAnims()
        super.onDestroy()
    }

    private fun stopAnims() {
        anims.forEach { it.cancel() }
        anims.clear()
    }

    // ------------------------------------------------------------------ navigation & chrome

    private fun nav(target: String, transition: TransitionKind = TransitionKind.FORWARD) {
        page = target
        build(withAnim = transition != TransitionKind.NONE, transition = transition)
        scroll.scrollTo(0, 0)
    }

    private fun add(v: View) {
        root.addView(v)
        if (animateItems) Ui.slideFadeIn(v, animIndex++)
    }

    private fun build(withAnim: Boolean, transition: TransitionKind = TransitionKind.FADE) {
        stopAnims()
        headerBar.removeAllViews()
        root.removeAllViews()
        animateItems = withAnim && transition != TransitionKind.NONE
        animIndex = 0
        liveTextView = null
        signalChips = emptyList()
        pinDots = emptyList()
        loginHint = null

        val showTabs = page in TAB_PAGES && unlocked && accountReady()
        bottomNav.visibility = if (showTabs) View.VISIBLE else View.GONE
        bottomDivider.visibility = if (showTabs) View.VISIBLE else View.GONE
        if (showTabs) refreshBottomMenu()

        when (page) {
            "welcome" -> welcomePage()
            "signup" -> signupPage()
            "signup2" -> signupPinPage()
            "signup3" -> signupPermsPage()
            "login" -> loginPage()
            "home" -> if (isVictim()) victimHome() else guardianHome()
            "family" -> if (isVictim()) guardiansPage(asTab = true) else guardianHome()
            "safety" -> safetyTab()
            "account" -> accountTab()
            "guardians" -> if (isVictim()) guardiansPage(asTab = false) else guardianHome()
            "pins" -> if (isVictim()) pinsPage() else guardianHome()
            "shield" -> if (isVictim()) shieldPage() else guardianHome()
            "perms" -> permsPage()
            "how" -> howPage()
            "person" -> if (isVictim()) victimHome() else personPage()
            "profile" -> profilePage()
            "settings" -> if (isVictim()) settingsPage() else accountTab()
            else -> if (isVictim()) victimHome() else guardianHome()
        }

        when (transition) {
            TransitionKind.FORWARD -> Ui.slidePage(root, fromRight = true)
            TransitionKind.BACK -> Ui.slidePage(root, fromRight = false)
            TransitionKind.FADE -> Ui.crossFade(root)
            TransitionKind.NONE -> {
                root.alpha = 1f
                root.translationX = 0f
                root.translationY = 0f
            }
        }
    }

    /** Clean top app bar for tabs (title + subtle avatar shortcut) or sub-pages (back arrow + title). */
    private fun setHeader(title: String, backTo: String? = null, showBrand: Boolean = false) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = Ui.dp(this@MainActivity, 60)
            setPadding(
                Ui.dp(this@MainActivity, if (backTo != null) 8 else 18),
                Ui.dp(this@MainActivity, 10),
                Ui.dp(this@MainActivity, 16),
                Ui.dp(this@MainActivity, 6)
            )
        }
        if (backTo != null) {
            bar.addView(Ui.iconButton(this, R.drawable.ic_back) { nav(backTo, TransitionKind.BACK) })
        } else if (showBrand) {
            bar.addView(Ui.logo(this, 32).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this@MainActivity, 10)
            })
        }
        bar.addView(Ui.text(this, title, if (backTo != null) 20f else 22f, Ui.ink(this), bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (backTo != null) marginStart = Ui.dp(this@MainActivity, 4)
            }
        })
        if (backTo == null && accountReady() && unlocked) {
            val initials = Prefs.name(this).trim().take(1).uppercase().ifBlank { "S" }
            val av = Ui.avatar(this, initials, Ui.primary(this), Ui.primarySoft(this), 38)
            av.isClickable = true
            av.setOnClickListener { nav("account", TransitionKind.FADE) }
            bar.addView(av)
        }
        headerBar.addView(bar)
    }

    // ------------------------------------------------------------------ onboarding

    private fun welcomePage() {
        val logoWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 36), 0, Ui.dp(this@MainActivity, 8))
        }
        val (orb, halo) = Ui.statusOrb(this, R.drawable.ic_stat, Ui.primary(this), Ui.primarySoft(this), 96)
        // Overlay crisp brand logo inside the calm circular container
        val brandLogo = Ui.logo(this, 56).apply {
            layoutParams = FrameLayout.LayoutParams(
                Ui.dp(this@MainActivity, 56),
                Ui.dp(this@MainActivity, 56),
                Gravity.CENTER
            )
        }
        orb.removeAllViews()
        orb.addView(halo)
        val innerBg = FrameLayout(this).apply {
            background = Ui.oval(this@MainActivity, Ui.surface(this@MainActivity), Ui.outline(this@MainActivity), 1)
            layoutParams = FrameLayout.LayoutParams(Ui.dp(this@MainActivity, 76), Ui.dp(this@MainActivity, 76), Gravity.CENTER)
            addView(brandLogo)
        }
        orb.addView(innerBg)
        anims.add(Ui.gentleHalo(halo))

        logoWrap.addView(orb)
        logoWrap.addView(Ui.text(this, "S.P.D", 30f, Ui.ink(this), bold = true, top = 18).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        logoWrap.addView(Ui.text(this, "Calm scam-call protection for the whole family", 15f, Ui.muted(this), top = 4).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        add(logoWrap)

        val (cv, inner) = Ui.card(this, padH = 16, padV = 12, top = 22)
        listOf(
            Triple(R.drawable.ic_phone, "Spotting risky calls", "Pauses payments if you open a UPI or bank app on a long call."),
            Triple(R.drawable.ic_users, "Brings family in early", "Sends a plain SMS alert so loved ones can help you verify."),
            Triple(R.drawable.ic_cast, "Screen-share safety", "Warns you immediately if your screen is shared during a call."),
            Triple(R.drawable.ic_lock, "Private on your phone", "No servers, no call recording, and chats are never read.")
        ).forEachIndexed { idx, item ->
            if (idx > 0) inner.addView(Ui.divider(this, 56))
            inner.addView(
                Ui.listRow(
                    this, item.first, Ui.primary(this), Ui.primarySoft(this),
                    item.second, item.third, showChevron = false
                )
            )
        }
        add(cv)

        add(Ui.primaryButton(this, "Get started", top = 20) { nav("signup", TransitionKind.FORWARD) })
        add(Ui.text(this, "Made to be simple and easy to read for all age groups.", 13f, Ui.muted(this), top = 12).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    private fun signupPage() {
        setHeader("Your details", backTo = "welcome")
        add(Ui.text(this, "Step 1 of 3", 13f, Ui.primary(this), medium = true))
        add(Ui.progress(this, 0.33f, Ui.primary(this), top = 6))
        add(Ui.headline(this, "Who will use this phone?", top = 16))
        add(Ui.text(this, "Choose the role that fits this device. You can always set up the other phone later.", 14.5f, Ui.muted(this), top = 4))

        var victimCard: com.google.android.material.card.MaterialCardView? = null
        var guardianCard: com.google.android.material.card.MaterialCardView? = null
        var victimBadge: TextView? = null
        var guardianBadge: TextView? = null

        fun refreshRoleCards() {
            val vSel = suRole == Prefs.ROLE_VICTIM
            victimCard?.strokeColor = if (vSel) Ui.primary(this) else Ui.outline(this)
            victimCard?.strokeWidth = Ui.dp(this, if (vSel) 2 else 1).coerceAtLeast(1)
            victimCard?.setCardBackgroundColor(if (vSel) Ui.primarySoft(this) else Ui.surface(this))
            victimBadge?.visibility = if (vSel) View.VISIBLE else View.GONE

            val gSel = suRole == Prefs.ROLE_GUARDIAN
            guardianCard?.strokeColor = if (gSel) Ui.primary(this) else Ui.outline(this)
            guardianCard?.strokeWidth = Ui.dp(this, if (gSel) 2 else 1).coerceAtLeast(1)
            guardianCard?.setCardBackgroundColor(if (gSel) Ui.primarySoft(this) else Ui.surface(this))
            guardianBadge?.visibility = if (gSel) View.VISIBLE else View.GONE
        }

        val (vc, vi) = Ui.card(this, padH = 14, padV = 12, top = 16) {
            suRole = Prefs.ROLE_VICTIM
            refreshRoleCards()
        }
        victimCard = vc
        val vr = Ui.listRow(
            this, R.drawable.ic_stat, Ui.primary(this), Ui.surface(this),
            "Protect this phone", "Guards calls, payments and screen sharing", showChevron = false
        )
        victimBadge = Ui.statusPill(this, "Selected", Ui.onPrimary(this), Ui.primary(this))
        vr.addView(victimBadge)
        vi.addView(vr)
        add(vc)

        val (gc, gi) = Ui.card(this, padH = 14, padV = 12, top = 10) {
            suRole = Prefs.ROLE_GUARDIAN
            refreshRoleCards()
        }
        guardianCard = gc
        val gr = Ui.listRow(
            this, R.drawable.ic_users, Ui.safe(this), Ui.safeSoft(this),
            "I'm a family guardian", "Receives urgent alerts and approves payments", showChevron = false
        )
        guardianBadge = Ui.statusPill(this, "Selected", Ui.onPrimary(this), Ui.primary(this))
        gr.addView(guardianBadge)
        gi.addView(gr)
        add(gc)
        refreshRoleCards()

        val (nameTil, nameEt) = Ui.input(this, "Full name (e.g. Sunita)", initial = Prefs.name(this), top = 18)
        val (phoneTil, phoneEt) = Ui.input(this, "10-digit mobile number", Ui.PHONE_INPUT, Prefs.phone(this), maxLength = 13, top = 12)
        add(nameTil)
        add(phoneTil)

        add(Ui.primaryButton(this, "Continue", top = 20) {
            val cleanPhone = Phone.norm(phoneEt.text?.toString().orEmpty())
            when {
                nameEt.text.isNullOrBlank() -> {
                    nameTil.error = "Please enter your name"
                    phoneTil.error = null
                }
                cleanPhone.length != 10 -> {
                    nameTil.error = null
                    phoneTil.error = "Enter a valid 10-digit mobile number"
                }
                else -> {
                    nameTil.error = null
                    phoneTil.error = null
                    Prefs.setIdentity(this, nameEt.text.toString(), cleanPhone)
                    Prefs.setRole(this, suRole)
                    nav("signup2", TransitionKind.FORWARD)
                }
            }
        })
    }

    private fun signupPinPage() {
        val victim = isVictim()
        setHeader("Create PIN", backTo = "signup")
        add(Ui.text(this, "Step 2 of 3", 13f, Ui.primary(this), medium = true))
        add(Ui.progress(this, 0.66f, Ui.primary(this), top = 6))
        add(Ui.headline(this, "Set your 4-digit PIN", top = 16))
        add(Ui.text(this, "This keeps strangers or callers from turning protection off.", 14.5f, Ui.muted(this), top = 4))

        val (realTil, realEt) = Ui.input(this, "4-digit PIN", Ui.PIN_INPUT, maxLength = 4, top = 18)
        val (secondTil, secondEt) = Ui.input(
            this,
            if (victim) "Duress PIN (4 digits, different)" else "Confirm 4-digit PIN",
            Ui.PIN_INPUT,
            maxLength = 4,
            top = 12
        )
        add(realTil)
        add(secondTil)

        if (victim) {
            val (dc, di) = Ui.card(this, fill = Ui.amberSoft(this), stroke = Ui.amber(this), top = 16)
            di.addView(Ui.text(this, "About your duress PIN", 14.5f, Ui.amber(this), bold = true))
            di.addView(
                Ui.text(
                    this,
                    "If someone ever pressures you to switch S.P.D off, enter this second PIN instead. It looks off on screen, keeps protecting you silently, and alerts your family.",
                    13.5f,
                    Ui.ink(this),
                    top = 4
                )
            )
            add(dc)
        }

        add(Ui.primaryButton(this, "Next: Quick permissions", top = 22) {
            val x = realEt.text?.toString().orEmpty()
            val y = secondEt.text?.toString().orEmpty()
            realTil.error = null
            secondTil.error = null
            when {
                x.length != 4 -> realTil.error = "Enter 4 digits"
                y.length != 4 -> secondTil.error = "Enter 4 digits"
                victim && x == y -> secondTil.error = "Must be different from your main PIN"
                !victim && x != y -> secondTil.error = "PINs do not match"
                else -> {
                    if (victim) Prefs.setPins(this, x, y) else Prefs.setPin(this, x)
                    unlocked = true
                    lastActive = System.currentTimeMillis()
                    nav("signup3", TransitionKind.FORWARD)
                }
            }
        })
    }

    /** Onboarding Step 3: Automatic guided setup for ONLY essential permissions. */
    private fun signupPermsPage() {
        setHeader("Quick permissions", backTo = null)
        add(Ui.text(this, "Step 3 of 3", 13f, Ui.primary(this), medium = true))
        add(Ui.progress(this, 1f, Ui.safe(this), top = 6))
        add(Ui.headline(this, "Allow essential access", top = 16))
        add(
            Ui.text(
                this,
                if (isVictim()) "S.P.D will guide you through only what it needs to spot scams and show warning banners."
                else "S.P.D only needs SMS, phone, notifications and display-over-apps to alert you quickly.",
                14.5f,
                Ui.muted(this),
                top = 4
            )
        )

        val essentials = essentialPermItems()
        val missing = essentials.count { !it.granted() }
        add(buildPermGroupCard(essentials))

        if (missing > 0) {
            add(Ui.primaryButton(this, "Allow automatically", iconRes = R.drawable.ic_check, top = 18) {
                startGuidedFlow()
            })
            add(Ui.textButton(this, "Skip for now") { completeOnboardingAndGoHome() })
        } else {
            add(Ui.primaryButton(this, "Start using S.P.D", fill = Ui.safe(this), fg = Ui.onSafe(this), top = 18) {
                completeOnboardingAndGoHome()
            })
        }

        add(
            Ui.text(
                this,
                "Optional extras like Screen-share watch or Uninstall warning can be turned on later from the Safety tab.",
                13f,
                Ui.muted(this),
                top = 8
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        )
    }

    private fun completeOnboardingAndGoHome() {
        guidedFlow = false
        waitingSpecialStep = null
        if (isVictim() && !Prefs.enabled(this)) {
            Prefs.setEnabled(this, true)
            Prefs.setFakeOff(this, false)
            MonitorService.start(this)
        }
        unlocked = true
        lastActive = System.currentTimeMillis()
        nav("home", TransitionKind.FORWARD)
    }

    // ------------------------------------------------------------------ PIN login

    private fun loginPage() {
        val topWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, Ui.dp(this@MainActivity, 32), 0, Ui.dp(this@MainActivity, 10))
        }
        topWrap.addView(Ui.logo(this, 68))
        topWrap.addView(Ui.text(this, "Welcome back, ${Prefs.name(this)}", 22f, Ui.ink(this), bold = true, top = 16).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        val msg = Ui.text(this, "Enter your 4-digit PIN", 14.5f, Ui.muted(this), top = 4).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        loginHint = msg
        topWrap.addView(msg)
        add(topWrap)

        val dotRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = Ui.lp(this@MainActivity, 18, 22)
        }
        val list = ArrayList<View>()
        repeat(4) {
            val d = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity, 16),
                    Ui.dp(this@MainActivity, 16)
                ).apply {
                    marginStart = Ui.dp(this@MainActivity, 10)
                    marginEnd = Ui.dp(this@MainActivity, 10)
                }
            }
            list.add(d)
            dotRow.addView(d)
        }
        pinDots = list
        add(dotRow)
        refreshDots(popIndex = -1)

        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "⌫")
        ).forEach { keys ->
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = Ui.lp(this@MainActivity, 10)
            }
            keys.forEach { k ->
                when (k) {
                    "" -> r.addView(View(this).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            Ui.dp(this@MainActivity, 70),
                            Ui.dp(this@MainActivity, 70)
                        ).apply {
                            marginStart = Ui.dp(this@MainActivity, 12)
                            marginEnd = Ui.dp(this@MainActivity, 12)
                        }
                    })
                    "⌫" -> r.addView(Ui.keypadBackspace(this) { onPinKey("⌫", dotRow) })
                    else -> r.addView(Ui.keypadKey(this, k) { onPinKey(k, dotRow) })
                }
            }
            add(r)
        }

        add(Ui.textButton(this, "Forgot PIN?", top = 16) { forgotPin() })

        if (isVictim() && Prefs.activeGuardians(this).isNotEmpty()) {
            add(
                Ui.primaryButton(
                    this, "SOS — Call my family now",
                    fill = Ui.red(this), fg = Ui.onRed(this),
                    iconRes = R.drawable.ic_phone, top = 8
                ) { sos() }
            )
        }
    }

    private fun refreshDots(popIndex: Int) {
        pinDots.forEachIndexed { i, d ->
            val filled = i < pin.length
            d.background = Ui.oval(
                this,
                if (filled) Ui.primary(this) else Ui.surfaceVar(this),
                if (filled) Ui.primary(this) else Ui.outline(this),
                1
            )
            if (i == popIndex && filled) Ui.popDot(d)
        }
    }

    private fun onPinKey(k: String, dotRow: View) {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) {
            loginHint?.text = "Too many tries. Wait ${(lockedUntil - now) / 1000 + 1}s."
            loginHint?.setTextColor(Ui.red(this))
            Ui.shake(dotRow)
            return
        }
        if (k == "⌫") {
            pin = pin.dropLast(1)
            refreshDots(popIndex = -1)
            return
        }
        if (pin.length >= 4) return
        pin += k
        refreshDots(popIndex = pin.length - 1)
        if (pin.length < 4) return
        val entered = pin
        handler.postDelayed({
            when (Prefs.checkPin(this, entered)) {
                1 -> openApp()
                2 -> {
                    Prefs.setFakeOff(this, true)
                    Messenger.toGuardians(this, "DURESS")
                    MonitorService.start(this)
                    openApp()
                }
                else -> {
                    fails++
                    if (fails >= 5) {
                        lockedUntil = System.currentTimeMillis() + 30_000
                        fails = 0
                    }
                    pin = ""
                    refreshDots(popIndex = -1)
                    loginHint?.text = "Wrong PIN. Please try again."
                    loginHint?.setTextColor(Ui.red(this))
                    Ui.shake(dotRow)
                }
            }
        }, 120)
    }

    private fun openApp() {
        fails = 0
        pin = ""
        unlocked = true
        lastActive = System.currentTimeMillis()
        nav("home", TransitionKind.FADE)
    }

    private fun logout() {
        unlocked = false
        pin = ""
        nav("login", TransitionKind.FADE)
    }

    private fun forgotPin() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Reset S.P.D?")
            .setMessage(
                "Your PIN cannot be recovered. Resetting removes your account on this phone so you can set it up again." +
                    if (isVictim()) " Your guardians will be notified by SMS." else ""
            )
            .setPositiveButton("Reset") { _, _ ->
                if (isVictim() && granted(Manifest.permission.SEND_SMS)) Messenger.toGuardians(this, "RESET")
                resetAll()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------ VICTIM: Home tab

    private fun victimHome() {
        setHeader("S.P.D", showBrand = true)
        val on = Prefs.enabled(this) && !Prefs.fakeOff(this)
        val gs = Prefs.guardians(this)
        val missingEssential = essentialMissingCount()

        // Calm Hero Protection Card
        val heroStroke = if (on) Ui.safe(this) else Ui.outline(this)
        val heroBg = if (on) Ui.safeSoft(this) else Ui.surface(this)
        val (hero, hi) = Ui.card(this, fill = heroBg, stroke = heroStroke, padH = 18, padV = 18, top = 8)

        val head = Ui.row(this, 0)
        val (orb, halo) = Ui.statusOrb(
            this,
            if (on) R.drawable.ic_check else R.drawable.ic_shield_nav,
            if (on) Ui.safe(this) else Ui.muted(this),
            if (on) Ui.surface(this) else Ui.surfaceVar(this),
            64
        )
        if (on) anims.add(Ui.gentleHalo(halo))
        (orb.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 14)
        head.addView(orb)

        val headText = Ui.col(this)
        headText.addView(
            Ui.text(
                this,
                if (on) "You are protected" else "Protection is paused",
                20f,
                if (on) Ui.safe(this) else Ui.ink(this),
                bold = true
            )
        )
        val lv = Ui.text(this, liveStatusText(), 13.5f, Ui.muted(this), top = 2)
        liveTextView = lv
        headText.addView(lv)
        head.addView(headText)
        hi.addView(head)

        if (on) {
            val row1 = Ui.row(this, 14)
            val c1 = Ui.signalChip(this, "Long call")
            val c2 = Ui.signalChip(this, "Payment app")
            (c2.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
            row1.addView(c1); row1.addView(c2)

            val row2 = Ui.row(this, 6)
            val c3 = Ui.signalChip(this, "Bank OTP")
            val c4 = Ui.signalChip(this, "Screen share")
            (c4.layoutParams as LinearLayout.LayoutParams).marginEnd = 0
            row2.addView(c3); row2.addView(c4)

            signalChips = listOf(c1, c2, c3, c4)
            updateSignalChips()
            hi.addView(row1)
            hi.addView(row2)
            hi.addView(
                Ui.outlinedButton(
                    this, "Pause protection (PIN needed)",
                    fg = Ui.safe(this), stroke = Ui.safe(this), top = 14
                ) { pinDialog() }
            )
        } else {
            hi.addView(
                Ui.primaryButton(this, "Turn on protection", fill = Ui.primary(this), top = 14) {
                    turnOn()
                }
            )
        }
        add(hero)

        // Setup prompt only if something essential is missing
        if (missingEssential > 0 || gs.isEmpty()) {
            val totalSteps = 2
            val doneSteps = (if (missingEssential == 0) 1 else 0) + (if (gs.isNotEmpty()) 1 else 0)
            val (sc, si) = Ui.card(this, fill = Ui.amberSoft(this), stroke = Ui.amber(this), top = 12)
            si.addView(Ui.text(this, "Finish quick setup · $doneSteps of $totalSteps", 16f, Ui.ink(this), bold = true))
            si.addView(Ui.progress(this, doneSteps.toFloat() / totalSteps, Ui.amber(this), top = 8))

            if (missingEssential > 0) {
                si.addView(
                    Ui.primaryButton(
                        this,
                        "Allow $missingEssential essential permission${if (missingEssential == 1) "" else "s"}",
                        fill = Ui.amber(this),
                        fg = Ui.onAmber(this),
                        top = 12
                    ) { startGuidedFlow() }
                )
            }
            if (gs.isEmpty()) {
                si.addView(
                    Ui.outlinedButton(this, "Add a family guardian", fg = Ui.ink(this), stroke = Ui.amber(this), top = 8) {
                        nav("family", TransitionKind.FADE)
                    }
                )
            }
            add(sc)
        }

        // Clear SOS button for stressful moments
        add(
            Ui.primaryButton(
                this, "SOS — Alert & call my family",
                fill = Ui.red(this), fg = Ui.onRed(this),
                iconRes = R.drawable.ic_phone, top = 14
            ) { sos() }
        )

        // Clean quick shortcuts list
        add(Ui.sectionTitle(this, "Quick actions", top = 22))
        val (qc, qi) = Ui.card(this, padH = 0, padV = 4, top = 0)
        qi.addView(
            Ui.listRow(
                this, R.drawable.ic_users, Ui.primary(this), Ui.primarySoft(this),
                "Family guardians",
                if (gs.isEmpty()) "Add someone you trust" else "${gs.size} added",
                badgeText = if (gs.isEmpty()) "Needed" else null,
                badgeFg = Ui.amber(this), badgeBg = Ui.amberSoft(this)
            ) { nav("family", TransitionKind.FADE) }
        )
        qi.addView(Ui.divider(this, 70))
        val overlayOk = Settings.canDrawOverlays(this)
        qi.addView(
            Ui.listRow(
                this, R.drawable.ic_warning,
                if (overlayOk) Ui.safe(this) else Ui.amber(this),
                if (overlayOk) Ui.safeSoft(this) else Ui.amberSoft(this),
                "Floating call warning",
                if (overlayOk) "Shows over payment & remote apps" else "Tap to enable overlay banner",
                badgeText = if (overlayOk) "On" else "Off",
                badgeFg = if (overlayOk) Ui.safe(this) else Ui.amber(this),
                badgeBg = if (overlayOk) Ui.safeSoft(this) else Ui.amberSoft(this)
            ) {
                if (overlayOk) previewOverlayBanner() else startGuidedFlow()
            }
        )
        qi.addView(Ui.divider(this, 70))
        qi.addView(
            Ui.listRow(
                this, R.drawable.ic_msg, Ui.primary(this), Ui.primarySoft(this),
                "Send a test SMS",
                "Check that your guardians receive alerts"
            ) { testSms() }
        )
        add(qc)

        add(
            Ui.text(
                this,
                if (Prefs.demo(this)) "Demo mode is on (1-minute call rule). Change it in Account."
                else "S.P.D never records calls or reads personal chats.",
                12.5f, Ui.muted(this), top = 14
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
        )
    }

    private fun previewOverlayBanner() {
        val i = Intent(this, InterventionActivity::class.java)
            .putExtra("app", "Demo payment app")
            .putExtra("kind", 0)
        OverlayBanner.show(
            this,
            "Floating warning active",
            "This banner appears over apps during risky calls.",
            urgent = false,
            target = i,
            autoHideMs = 6000L
        )
        toast("Showing a 6-second preview banner at the top")
    }

    private fun updateSignalChips() {
        if (signalChips.size < 4) return
        val call = Engine.onCall()
        Ui.setSignalChip(signalChips[0], call && Engine.minutes() >= Prefs.thresholdMinutes(this))
        Ui.setSignalChip(signalChips[1], call && Engine.paymentDuringCall)
        Ui.setSignalChip(signalChips[2], call && Engine.otpDuringCall)
        Ui.setSignalChip(signalChips[3], call && (Engine.remoteDuringCall || Engine.shareDuringCall), urgent = true)
    }

    private fun liveStatusText(): String {
        if (!isVictim()) return ""
        if (!Prefs.enabled(this) || Prefs.fakeOff(this)) return "Tap below to resume call & payment safety."
        if (!Engine.onCall()) return "Watching quietly. No call active right now."
        val m = Engine.minutes()
        val mins = m.toInt()
        val secs = ((m - mins) * 60).toInt()
        return "On a call · ${mins}m ${secs}s" +
            if (Engine.alertSent || Engine.remoteDuringCall || Engine.shareDuringCall) " · Family alerted" else ""
    }

    // ------------------------------------------------------------------ GUARDIAN: Home tab

    private fun guardianHome() {
        setHeader("S.P.D Guardian", showBrand = true)
        val linked = Prefs.victimPhone(this).isNotEmpty()
        val who = Prefs.victimName(this).ifBlank { "your family member" }
        val missing = essentialMissingCount()

        val (hero, hi) = Ui.card(
            this,
            fill = if (linked) Ui.primarySoft(this) else Ui.amberSoft(this),
            stroke = if (linked) Ui.primary(this) else Ui.amber(this),
            padH = 18, padV = 18, top = 8
        )
        val head = Ui.row(this, 0)
        val (orb, halo) = Ui.statusOrb(
            this,
            R.drawable.ic_users,
            if (linked) Ui.primary(this) else Ui.amber(this),
            Ui.surface(this),
            64
        )
        if (linked) anims.add(Ui.gentleHalo(halo))
        (orb.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 14)
        head.addView(orb)

        val t = Ui.col(this)
        t.addView(
            Ui.text(
                this,
                if (linked) "Watching over $who" else "Link a family member",
                20f,
                if (linked) Ui.primary(this) else Ui.ink(this),
                bold = true
            )
        )
        t.addView(
            Ui.text(
                this,
                if (linked) "Urgent SMS alerts from ${Prefs.victimPhone(this)} open full screen."
                else "Add the phone number of the person you protect.",
                13.5f, Ui.muted(this), top = 2
            )
        )
        head.addView(t)
        hi.addView(head)
        if (linked) {
            hi.addView(
                Ui.primaryButton(this, "Call $who now", iconRes = R.drawable.ic_phone, top = 14) {
                    call(Prefs.victimPhone(this))
                }
            )
        } else {
            hi.addView(
                Ui.primaryButton(
                    this, "Add person I protect",
                    fill = Ui.amber(this), fg = Ui.onAmber(this), top = 14
                ) { nav("person", TransitionKind.FORWARD) }
            )
        }
        add(hero)

        if (missing > 0) {
            val (pc, pi) = Ui.card(this, fill = Ui.amberSoft(this), stroke = Ui.amber(this), top = 12)
            pi.addView(Ui.text(this, "$missing essential permission${if (missing == 1) "" else "s"} needed", 15.5f, Ui.ink(this), bold = true))
            pi.addView(Ui.text(this, "Allow them so urgent alerts wake your screen right away.", 13f, Ui.muted(this), top = 2))
            pi.addView(
                Ui.primaryButton(this, "Allow automatically", fill = Ui.amber(this), fg = Ui.onAmber(this), top = 10) {
                    startGuidedFlow()
                }
            )
            add(pc)
        }

        add(Ui.sectionTitle(this, "Recent alerts", top = 22))
        val alerts = Prefs.alerts(this)
        if (alerts.isEmpty()) {
            val (ec, ei) = Ui.card(this, top = 0)
            ei.addView(Ui.text(this, "No alerts yet", 15.5f, Ui.ink(this), medium = true))
            ei.addView(Ui.text(this, "You will only hear from S.P.D if $who may be on a scam call.", 13.5f, Ui.muted(this), top = 4))
            add(ec)
        } else {
            val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
            alerts.take(10).forEach { a ->
                val isUrgent = a.second == "DURESS" || a.second == "TAMPER"
                val isWarn = a.second == "ALERT" || a.second == "HELP" || a.second == "APPROVE_REQ"
                val accent = when {
                    isUrgent -> Ui.red(this)
                    isWarn -> Ui.amber(this)
                    else -> Ui.primary(this)
                }
                val accentBg = when {
                    isUrgent -> Ui.redSoft(this)
                    isWarn -> Ui.amberSoft(this)
                    else -> Ui.primarySoft(this)
                }
                val (c, ci) = Ui.card(this, stroke = if (isUrgent) Ui.red(this) else Ui.outline(this), top = 8)
                val r = Ui.row(this, 0)
                r.addView(Ui.statusPill(this, AlertActivity.titleFor(a.second), accent, accentBg))
                r.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                r.addView(Ui.text(this, fmt.format(Date(a.first)), 12f, Ui.muted(this)).apply {
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                ci.addView(r)
                ci.addView(Ui.text(this, a.third, 13.5f, Ui.muted(this), top = 8))
                add(c)
            }
        }
    }

    // ------------------------------------------------------------------ tabs: Safety & Account

    private fun safetyTab() {
        setHeader("Safety")
        val missing = essentialMissingCount()
        val (gc, gi) = Ui.card(this, padH = 0, padV = 4, top = 8)

        gi.addView(
            Ui.listRow(
                this, R.drawable.ic_check,
                if (missing == 0) Ui.safe(this) else Ui.amber(this),
                if (missing == 0) Ui.safeSoft(this) else Ui.amberSoft(this),
                "Permissions",
                if (missing == 0) "All essential permissions are on" else "$missing essential still needed",
                badgeText = if (missing == 0) "All set" else "$missing left",
                badgeFg = if (missing == 0) Ui.safe(this) else Ui.amber(this),
                badgeBg = if (missing == 0) Ui.safeSoft(this) else Ui.amberSoft(this)
            ) { nav("perms", TransitionKind.FORWARD) }
        )

        if (isVictim()) {
            val shareOn = notifAccess()
            gi.addView(Ui.divider(this, 70))
            gi.addView(
                Ui.listRow(
                    this, R.drawable.ic_cast,
                    if (shareOn) Ui.safe(this) else Ui.primary(this),
                    if (shareOn) Ui.safeSoft(this) else Ui.primarySoft(this),
                    "Screen-share shield",
                    if (shareOn) "Watching video calls" else "Optional · Detect WhatsApp/Meet share",
                    badgeText = if (shareOn) "On" else "Optional",
                    badgeFg = if (shareOn) Ui.safe(this) else Ui.muted(this),
                    badgeBg = if (shareOn) Ui.safeSoft(this) else Ui.surfaceVar(this)
                ) { nav("shield", TransitionKind.FORWARD) }
            )
            gi.addView(Ui.divider(this, 70))
            gi.addView(
                Ui.listRow(
                    this, R.drawable.ic_lock, Ui.primary(this), Ui.primarySoft(this),
                    "PIN and duress PIN",
                    "Change your unlock and silent-alert PINs"
                ) { nav("pins", TransitionKind.FORWARD) }
            )
        } else {
            val linked = Prefs.victimPhone(this).isNotEmpty()
            gi.addView(Ui.divider(this, 70))
            gi.addView(
                Ui.listRow(
                    this, R.drawable.ic_users, Ui.primary(this), Ui.primarySoft(this),
                    "Person I protect",
                    if (linked) "${Prefs.victimName(this)} · ${Prefs.victimPhone(this)}" else "Not linked yet"
                ) { nav("person", TransitionKind.FORWARD) }
            )
        }
        gi.addView(Ui.divider(this, 70))
        gi.addView(
            Ui.listRow(
                this, R.drawable.ic_info, Ui.primary(this), Ui.primarySoft(this),
                "How S.P.D works",
                if (isVictim()) "Plain-language guide to protection" else "What each alert means"
            ) { nav("how", TransitionKind.FORWARD) }
        )
        add(gc)

        if (isVictim()) {
            add(Ui.sectionTitle(this, "Optional extra protection", top = 22))
            add(buildPermGroupCard(optionalPermItems(), isOptional = true))
        }
    }

    private fun accountTab() {
        setHeader("Account")
        val (pc, pi) = Ui.card(this, padH = 18, padV = 16, top = 8)
        val row = Ui.row(this, 0)
        val av = Ui.avatar(this, Prefs.name(this).take(1).uppercase().ifBlank { "S" }, Ui.onPrimary(this), Ui.primary(this), 56)
        (av.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 14)
        row.addView(av)
        val info = Ui.col(this)
        info.addView(Ui.text(this, Prefs.name(this), 19f, Ui.ink(this), bold = true))
        info.addView(Ui.text(this, Prefs.phone(this), 14f, Ui.muted(this), top = 2))
        row.addView(info)
        row.addView(
            Ui.statusPill(
                this,
                if (isVictim()) "Protected" else "Guardian",
                Ui.primary(this),
                Ui.primarySoft(this)
            )
        )
        pi.addView(row)
        pi.addView(Ui.outlinedButton(this, "Edit profile", top = 14) { nav("profile", TransitionKind.FORWARD) })
        add(pc)

        if (isVictim()) {
            add(Ui.sectionTitle(this, "Preferences", top = 22))
            val (sc, si) = Ui.card(this, padH = 16, padV = 14, top = 0)
            val sr = Ui.row(this, 0)
            val st = Ui.col(this)
            st.addView(Ui.text(this, "Demo mode", 15.5f, Ui.ink(this), medium = true))
            st.addView(Ui.text(this, "Pause screen triggers after 1 min instead of 30 min, and new guardians activate instantly.", 13f, Ui.muted(this), top = 2))
            sr.addView(st)
            sr.addView(MaterialSwitch(this).apply {
                isChecked = Prefs.demo(this@MainActivity)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = Ui.dp(this@MainActivity, 10) }
                setOnCheckedChangeListener { _, checked -> Prefs.setDemo(this@MainActivity, checked) }
            })
            si.addView(sr)
            add(sc)
        }

        add(Ui.sectionTitle(this, "Session", top = 22))
        val (ac, ai) = Ui.card(this, padH = 0, padV = 4, top = 0)
        ai.addView(
            Ui.listRow(
                this, R.drawable.ic_logout, Ui.ink(this), Ui.surfaceVar(this),
                "Lock app", "Require PIN to open S.P.D again"
            ) { logout() }
        )
        ai.addView(Ui.divider(this, 70))
        ai.addView(
            Ui.listRow(
                this, R.drawable.ic_warning, Ui.red(this), Ui.redSoft(this),
                "Reset this phone",
                if (isVictim()) "Erases local account (PIN required)" else "Erases local account"
            ) { if (isVictim()) resetWithPin() else forgotPin() }
        )
        add(ac)
        add(Ui.text(this, "S.P.D v2.0 · Everything stays on this phone.", 12.5f, Ui.muted(this), top = 16).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
    }

    // ------------------------------------------------------------------ sub-pages

    private fun guardiansPage(asTab: Boolean) {
        if (asTab) setHeader("Family") else setHeader("Family guardians", backTo = "home")
        add(
            Ui.text(
                this,
                "Trusted family members get a plain SMS if a call looks risky. They do not need this app and can reply YES or NO.",
                14f, Ui.muted(this), top = 4
            )
        )
        val gs = Prefs.guardians(this)
        if (gs.isEmpty()) {
            val (ec, ei) = Ui.card(this, top = 14)
            ei.addView(Ui.text(this, "No guardians added yet", 16f, Ui.ink(this), medium = true))
            ei.addView(Ui.text(this, "Add at least one trusted family member so someone is alerted if you need help.", 13.5f, Ui.muted(this), top = 4))
            add(ec)
        } else {
            val (lc, li) = Ui.card(this, padH = 0, padV = 4, top = 14)
            gs.forEachIndexed { idx, g ->
                if (idx > 0) li.addView(Ui.divider(this, 70))
                val pending = g.activeAt > System.currentTimeMillis()
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 14))
                }
                val av = Ui.avatar(
                    this, g.name.take(1).uppercase().ifBlank { "G" },
                    if (pending) Ui.amber(this) else Ui.primary(this),
                    if (pending) Ui.amberSoft(this) else Ui.primarySoft(this),
                    44
                )
                (av.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 14)
                r.addView(av)
                val t = Ui.col(this)
                t.addView(Ui.text(this, g.name, 16f, Ui.ink(this), medium = true))
                t.addView(Ui.text(this, g.phone + if (pending) " · Active in 24h" else "", 13f, if (pending) Ui.amber(this) else Ui.muted(this), top = 2))
                r.addView(t)
                r.addView(Ui.smallPillButton(this, "Remove", fg = Ui.red(this), fill = Ui.redSoft(this)) {
                    removeGuardianDialog(g)
                })
                li.addView(r)
            }
            add(lc)
        }

        add(Ui.primaryButton(this, "Add family member", iconRes = R.drawable.ic_add, top = 16) { addGuardianDialog() })
        if (gs.isNotEmpty()) {
            add(Ui.outlinedButton(this, "Send test SMS", iconRes = R.drawable.ic_msg, top = 10) { testSms() })
        }
    }

    private fun pinsPage() {
        setHeader("PIN and duress PIN", backTo = "safety")
        val (c1, i1) = Ui.card(this, top = 8)
        i1.addView(Ui.text(this, "Main PIN", 16f, Ui.ink(this), bold = true))
        i1.addView(Ui.text(this, "Unlocks S.P.D, pauses protection, and lets you remove guardians.", 13.5f, Ui.muted(this), top = 4))
        add(c1)

        val (c2, i2) = Ui.card(this, fill = Ui.amberSoft(this), stroke = Ui.amber(this), top = 12)
        i2.addView(Ui.text(this, "Duress PIN", 16f, Ui.amber(this), bold = true))
        i2.addView(
            Ui.text(
                this,
                "Use this if a caller forces you to turn protection off. The app looks paused on screen, keeps protecting you silently, and texts your family.",
                13.5f, Ui.ink(this), top = 4
            )
        )
        add(c2)

        add(Ui.primaryButton(this, "Change PINs", top = 16) {
            askPin("Enter your current PIN") { r ->
                when (r) {
                    1 -> setPinsDialog()
                    2 -> duressOff()
                    else -> toast("Wrong PIN")
                }
            }
        })
    }

    private fun shieldPage() {
        setHeader("Screen-share shield", backTo = "safety")
        val ok = notifAccess()
        val (c, ci) = Ui.card(
            this,
            fill = if (ok) Ui.safeSoft(this) else Ui.amberSoft(this),
            stroke = if (ok) Ui.safe(this) else Ui.amber(this),
            top = 8
        )
        val r = Ui.row(this, 0)
        val (orb, halo) = Ui.statusOrb(
            this, R.drawable.ic_cast,
            if (ok) Ui.safe(this) else Ui.amber(this),
            Ui.surface(this), 58
        )
        if (ok) anims.add(Ui.gentleHalo(halo))
        (orb.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 14)
        r.addView(orb)
        val t = Ui.col(this)
        t.addView(Ui.text(this, if (ok) "Watching video calls" else "Optional permission off", 17f, Ui.ink(this), bold = true))
        t.addView(
            Ui.text(
                this,
                if (ok) "S.P.D checks ongoing call notifications for screen-share text."
                else "Enable notification access to detect screen sharing in WhatsApp, Meet or Zoom.",
                13.5f, Ui.muted(this), top = 2
            )
        )
        r.addView(t)
        ci.addView(r)
        if (!ok) {
            ci.addView(
                Ui.primaryButton(this, "Enable notification access", fill = Ui.amber(this), fg = Ui.onAmber(this), top = 14) {
                    open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            )
        }
        add(c)

        val (info, ii) = Ui.card(this, top = 12)
        ii.addView(Ui.text(this, "How it protects you", 15.5f, Ui.ink(this), bold = true))
        ii.addView(
            Ui.text(
                this,
                "• Spots screen sharing in WhatsApp, Meet, Zoom, Telegram, Teams, Skype and Signal during a call.\n\n" +
                    "• Spots remote-control apps like AnyDesk, TeamViewer, RustDesk, AirDroid and Zoho Assist.\n\n" +
                    "• Shows a warning hidden from the caller and texts your family right away.",
                13.5f, Ui.muted(this), top = 6
            )
        )
        add(info)
    }

    private fun settingsPage() {
        accountTab()
    }

    private fun personPage() {
        setHeader("Person I protect", backTo = "safety")
        val (c, ci) = Ui.card(this, top = 8)
        ci.addView(
            Ui.text(
                this,
                "Enter the name and 10-digit number of the person who added you as their guardian. Alerts from that number will open full screen here.",
                13.5f, Ui.muted(this)
            )
        )
        val (nTil, nEt) = Ui.input(this, "Their name (e.g. Mom)", initial = Prefs.victimName(this), top = 14)
        val (pTil, pEt) = Ui.input(this, "Their 10-digit mobile number", Ui.PHONE_INPUT, Prefs.victimPhone(this), maxLength = 13, top = 12)
        ci.addView(nTil)
        ci.addView(pTil)
        ci.addView(
            Ui.primaryButton(this, "Save", top = 16) {
                val ph = Phone.norm(pEt.text?.toString().orEmpty())
                if (nEt.text.isNullOrBlank()) nTil.error = "Enter their name"
                else if (ph.length != 10) { nTil.error = null; pTil.error = "Enter a 10-digit number" }
                else {
                    Prefs.setVictim(this, nEt.text.toString(), ph)
                    toast("Saved")
                    nav("home", TransitionKind.FADE)
                }
            }
        )
        add(c)
    }

    private fun profilePage() {
        setHeader("Edit profile", backTo = "account")
        val (c, ci) = Ui.card(this, top = 8)
        val (nTil, nEt) = Ui.input(this, "Your name", initial = Prefs.name(this), top = 4)
        val (pTil, pEt) = Ui.input(this, "Your 10-digit mobile number", Ui.PHONE_INPUT, Prefs.phone(this), maxLength = 13, top = 12)
        ci.addView(nTil)
        ci.addView(pTil)
        ci.addView(
            Ui.primaryButton(this, "Save changes", top = 16) {
                val ph = Phone.norm(pEt.text?.toString().orEmpty())
                if (nEt.text.isNullOrBlank()) nTil.error = "Enter your name"
                else if (ph.length != 10) { nTil.error = null; pTil.error = "Enter a 10-digit number" }
                else {
                    Prefs.setIdentity(this, nEt.text.toString(), ph)
                    toast("Profile updated")
                    nav("account", TransitionKind.BACK)
                }
            }
        )
        add(c)
    }

    private fun howPage() {
        setHeader("How S.P.D works", backTo = "safety")
        val steps = if (isVictim()) listOf(
            "Three simple checks" to "A long call, opening a payment or bank app during it, and receiving a bank OTP.",
            "Pause before you pay" to "A calm warning screen and floating banner appear so you can slow down and check first.",
            "Ask family with one tap" to "Guardians receive a plain SMS and reply YES or NO. Only saved numbers are trusted.",
            "Instant screen-share stop" to "Screen sharing or remote-control apps during a call trigger an immediate alert.",
            "Duress PIN backup" to "If someone forces you to switch off S.P.D, use the duress PIN to look off while alerting family."
        ) else listOf(
            "Coercion alert" to "A long call, payment app and bank OTP happened together. Call them right away.",
            "Payment approval" to "Reply NO unless you know exactly who they are paying.",
            "Screen-share warning" to "A scammer may be watching their screen. Tell them to hang up immediately.",
            "Duress PIN used" to "Someone is pressuring them to turn S.P.D off. Call them or consider calling 1930.",
            "Tamper alarm" to "Someone tried to remove S.P.D from their phone."
        )
        val (cv, ci) = Ui.card(this, padH = 0, padV = 4, top = 8)
        steps.forEachIndexed { idx, s ->
            if (idx > 0) ci.addView(Ui.divider(this, 68))
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 14), Ui.dp(this@MainActivity, 16), Ui.dp(this@MainActivity, 14))
            }
            val num = Ui.avatar(this, "${idx + 1}", Ui.primary(this), Ui.primarySoft(this), 36)
            (num.layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(this, 14)
            r.addView(num)
            val t = Ui.col(this)
            t.addView(Ui.text(this, s.first, 15.5f, Ui.ink(this), medium = true))
            t.addView(Ui.text(this, s.second, 13.5f, Ui.muted(this), top = 3))
            r.addView(t)
            ci.addView(r)
        }
        add(cv)
    }

    // ------------------------------------------------------------------ automatic guided permissions

    private fun permsPage() {
        setHeader("Permissions", backTo = "safety")
        val essentials = essentialPermItems()
        val missing = essentials.count { !it.granted() }

        val (summary, si) = Ui.card(
            this,
            fill = if (missing == 0) Ui.safeSoft(this) else Ui.amberSoft(this),
            stroke = if (missing == 0) Ui.safe(this) else Ui.amber(this),
            top = 8
        )
        si.addView(
            Ui.text(
                this,
                if (missing == 0) "All essential permissions are on" else "$missing essential permission${if (missing == 1) "" else "s"} needed",
                17f,
                if (missing == 0) Ui.safe(this) else Ui.ink(this),
                bold = true
            )
        )
        si.addView(
            Ui.progress(
                this,
                (essentials.size - missing).toFloat() / essentials.size.coerceAtLeast(1),
                if (missing == 0) Ui.safe(this) else Ui.amber(this),
                top = 8
            )
        )
        if (missing > 0) {
            si.addView(
                Ui.primaryButton(
                    this, "Allow missing permissions",
                    fill = Ui.amber(this), fg = Ui.onAmber(this), top = 12
                ) { startGuidedFlow() }
            )
            if (runtimeAskedOnce && hasPermanentlyDeniedRuntime()) {
                si.addView(
                    Ui.textButton(this, "Open App Info if Android blocked a popup", fg = Ui.ink(this)) {
                        open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    }
                )
            }
        }
        add(summary)

        add(Ui.sectionTitle(this, "Essential", top = 20))
        add(buildPermGroupCard(essentials))

        add(Ui.sectionTitle(this, "Optional extras", top = 20))
        add(buildPermGroupCard(optionalPermItems(), isOptional = true))

        add(
            Ui.text(
                this,
                "Tip: If Android shows \"Restricted setting\" on a sideloaded APK, open Settings › Apps › S.P.D › ⋮ › Allow restricted settings.",
                12.5f, Ui.muted(this), top = 14
            )
        )
    }

    private fun buildPermGroupCard(items: List<PermItem>, isOptional: Boolean = false): View {
        val (cv, inner) = Ui.card(this, padH = 0, padV = 4, top = 0)
        items.forEachIndexed { idx, p ->
            if (idx > 0) inner.addView(Ui.divider(this, 70))
            val ok = p.granted()
            val iconTint = when {
                ok -> Ui.safe(this)
                isOptional -> Ui.muted(this)
                else -> Ui.amber(this)
            }
            val iconBg = when {
                ok -> Ui.safeSoft(this)
                isOptional -> Ui.surfaceVar(this)
                else -> Ui.amberSoft(this)
            }
            inner.addView(
                Ui.listRow(
                    this,
                    if (ok) R.drawable.ic_check else p.iconRes,
                    iconTint,
                    iconBg,
                    p.title,
                    p.reason,
                    badgeText = if (ok) "On" else if (isOptional) "Optional" else "Allow",
                    badgeFg = if (ok) Ui.safe(this) else if (isOptional) Ui.muted(this) else Ui.amber(this),
                    badgeBg = if (ok) Ui.safeSoft(this) else if (isOptional) Ui.surfaceVar(this) else Ui.amberSoft(this),
                    showChevron = !ok,
                    onClick = if (ok) null else p.request
                )
            )
        }
        return cv
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun notifAccess() = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)

    private fun requiredRuntimePerms(): List<String> = buildList {
        add(Manifest.permission.RECEIVE_SMS)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.CALL_PHONE)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun missingRuntimePerms(): List<String> = requiredRuntimePerms().filter { !granted(it) }

    private fun hasPermanentlyDeniedRuntime(): Boolean =
        missingRuntimePerms().any { !ActivityCompat.shouldShowRequestPermissionRationale(this, it) }

    private fun essentialPermItems(): List<PermItem> = buildList {
        add(
            PermItem(
                id = "runtime",
                title = "SMS, Phone & Notifications",
                reason = if (isVictim()) "Spot bank OTPs, text family and show alerts" else "Receive urgent alerts and call in one tap",
                iconRes = R.drawable.ic_msg,
                granted = { missingRuntimePerms().isEmpty() },
                request = { requestRuntimeBundle() }
            )
        )
        add(
            PermItem(
                id = STEP_OVERLAY,
                title = "Display over other apps",
                reason = if (isVictim()) "Shows floating call warning & instant pause screen" else "Opens urgent alerts full screen right away",
                iconRes = R.drawable.ic_warning,
                granted = { Settings.canDrawOverlays(this@MainActivity) },
                request = { openOverlaySettings(autoAdvance = false) }
            )
        )
        if (isVictim()) {
            add(
                PermItem(
                    id = STEP_USAGE,
                    title = "Usage access",
                    reason = "Notices when a payment or remote-control app opens on a call",
                    iconRes = R.drawable.ic_stat,
                    granted = { hasUsageAccess() },
                    request = { openUsageSettings(autoAdvance = false) }
                )
            )
        }
    }

    private fun optionalPermItems(): List<PermItem> = buildList {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        add(
            PermItem(
                id = "battery",
                title = "Unrestricted background",
                reason = "Helps avoid missed alerts on Xiaomi, Vivo, Oppo & OnePlus",
                iconRes = R.drawable.ic_clock,
                optional = true,
                granted = { pm.isIgnoringBatteryOptimizations(packageName) },
                request = { requestBatteryExemption() }
            )
        )
        if (isVictim()) {
            add(
                PermItem(
                    id = "share",
                    title = "Screen-share watch",
                    reason = "Detects screen sharing inside WhatsApp, Meet or Zoom calls",
                    iconRes = R.drawable.ic_cast,
                    optional = true,
                    granted = { notifAccess() },
                    request = { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                )
            )
            val admin = ComponentName(this@MainActivity, AdminReceiver::class.java)
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            add(
                PermItem(
                    id = "admin",
                    title = "Uninstall tamper alarm",
                    reason = "Texts your family before S.P.D can be removed",
                    iconRes = R.drawable.ic_lock,
                    optional = true,
                    granted = { dpm.isAdminActive(admin) },
                    request = {
                        open(
                            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                                .putExtra(
                                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                    "Lets S.P.D warn your family before it can be uninstalled."
                                )
                        )
                    }
                )
            )
        }
    }

    private fun essentialMissingCount(): Int = essentialPermItems().count { !it.granted() }

    private fun requestRuntimeBundle() {
        val missing = missingRuntimePerms()
        if (missing.isEmpty()) return
        permReq.launch(missing.toTypedArray())
    }

    /** Launches one automatic permission prompt, then walks cleanly through any missing special access. */
    private fun startGuidedFlow() {
        guidedFlow = true
        val missingRt = missingRuntimePerms()
        if (missingRt.isNotEmpty()) {
            permReq.launch(missingRt.toTypedArray())
        } else {
            continueGuidedFlow()
        }
    }

    private fun continueGuidedFlow() {
        when {
            !Settings.canDrawOverlays(this) -> {
                toast("Turn on 'Display over other apps' for S.P.D, then press Back")
                openOverlaySettings(autoAdvance = true)
            }
            isVictim() && !hasUsageAccess() -> {
                toast("One more step: allow 'Usage access' for S.P.D, then press Back")
                openUsageSettings(autoAdvance = true)
            }
            else -> {
                guidedFlow = false
                waitingSpecialStep = null
                toast("All essential permissions are ready!")
                if (page == "signup3") completeOnboardingAndGoHome()
                else build(withAnim = false, transition = TransitionKind.NONE)
            }
        }
    }

    private fun openOverlaySettings(autoAdvance: Boolean) {
        if (autoAdvance) waitingSpecialStep = STEP_OVERLAY
        open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    private fun openUsageSettings(autoAdvance: Boolean) {
        if (autoAdvance) waitingSpecialStep = STEP_USAGE
        val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(direct)
        } catch (_: Exception) {
            open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }

    @Suppress("DEPRECATION")
    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun open(i: Intent) {
        try {
            startActivity(i)
        } catch (_: Exception) {
            toast("Open Settings and enable this permission for S.P.D")
        }
    }

    // ------------------------------------------------------------------ actions & dialogs

    private fun call(number: String) {
        val action = if (granted(Manifest.permission.CALL_PHONE)) Intent.ACTION_CALL else Intent.ACTION_DIAL
        open(Intent(action, Uri.parse("tel:$number")))
    }

    private fun testSms() {
        when {
            Prefs.activeGuardians(this).isEmpty() -> {
                toast("Add a guardian first")
                nav("family", TransitionKind.FADE)
            }
            !granted(Manifest.permission.SEND_SMS) -> {
                toast("Allow SMS permission first")
                startGuidedFlow()
            }
            else -> {
                Messenger.toGuardians(this, "TEST")
                toast("Test SMS sent")
            }
        }
    }

    private fun sos() {
        val gs = Prefs.activeGuardians(this)
        if (gs.isEmpty()) {
            toast("Add a guardian first")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Alert your family now?")
            .setMessage("S.P.D will text your guardians and call ${gs[0].name}.")
            .setPositiveButton("Alert & call") { _, _ ->
                if (granted(Manifest.permission.SEND_SMS)) Messenger.toGuardians(this, "SOS")
                call(gs[0].phone)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun turnOn() {
        if (Prefs.guardians(this).isEmpty()) toast("Tip: add a family guardian so someone gets alerted")
        Prefs.setEnabled(this, true)
        Prefs.setFakeOff(this, false)
        MonitorService.start(this)
        build(withAnim = true, transition = TransitionKind.FADE)
    }

    private fun pinDialog() {
        askPin("Enter your PIN to pause protection") { r ->
            when (r) {
                1 -> {
                    Prefs.setEnabled(this, false)
                    MonitorService.stop(this)
                    OverlayBanner.hide()
                    if (granted(Manifest.permission.SEND_SMS)) Messenger.toGuardians(this, "DISABLED")
                    build(withAnim = true, transition = TransitionKind.FADE)
                }
                2 -> duressOff()
                else -> toast("Wrong PIN")
            }
        }
    }

    private fun duressOff() {
        Prefs.setFakeOff(this, true)
        Messenger.toGuardians(this, "DURESS")
        MonitorService.start(this)
        nav("home", TransitionKind.FADE)
    }

    private fun askPin(title: String, onResult: (Int) -> Unit) {
        val (til, et) = Ui.input(this, "4-digit PIN", Ui.PIN_INPUT, maxLength = 4, top = 4)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(til)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("Confirm") { _, _ -> onResult(Prefs.checkPin(this, et.text?.toString().orEmpty())) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setPinsDialog() {
        val (realTil, realEt) = Ui.input(this, "New PIN (4 digits)", Ui.PIN_INPUT, maxLength = 4, top = 4)
        val (duressTil, duressEt) = Ui.input(this, "New duress PIN (different)", Ui.PIN_INPUT, maxLength = 4, top = 10)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(realTil); addView(duressTil)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Change PINs")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val a = realEt.text?.toString().orEmpty()
                val b = duressEt.text?.toString().orEmpty()
                if (a.length != 4 || b.length != 4 || a == b) toast("Use two different 4-digit PINs")
                else {
                    Prefs.setPins(this, a, b)
                    toast("PINs updated")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun addGuardianDialog() {
        if (!granted(Manifest.permission.SEND_SMS)) {
            toast("Allow SMS permission first")
            startGuidedFlow()
            return
        }
        val (nTil, nEt) = Ui.input(this, "Guardian's name (e.g. Rahul)", top = 4)
        val (pTil, pEt) = Ui.input(this, "10-digit mobile number", Ui.PHONE_INPUT, maxLength = 13, top = 10)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 8), Ui.dp(this@MainActivity, 20), 0)
            addView(nTil); addView(pTil)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Add family member")
            .setView(box)
            .setPositiveButton("Add") { _, _ ->
                val number = Phone.norm(pEt.text?.toString().orEmpty())
                val nm = nEt.text?.toString().orEmpty()
                when {
                    nm.isBlank() || number.length != 10 -> toast("Enter a name and a 10-digit number")
                    number == Prefs.phone(this) -> toast("That is your own number")
                    else -> {
                        val before = Prefs.activeGuardians(this)
                        val g = Prefs.addGuardian(this, nm, number)
                        Messenger.sms(this, g.phone, Messenger.text(this, "ADDED"))
                        if (g.activeAt > System.currentTimeMillis()) {
                            val warn = "${Messenger.PREFIX}: ${g.name} (${g.phone}) is being added as ${Prefs.name(this)}'s guardian and will be active in 24 hours. If you did not expect this, call ${Prefs.phone(this)}."
                            before.forEach { Messenger.sms(this, it.phone, warn) }
                            toast("${g.name} will be active in 24 hours. Other guardians were told.")
                        } else {
                            toast("${g.name} added and notified by SMS")
                        }
                        build(withAnim = true, transition = TransitionKind.FADE)
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun removeGuardianDialog(g: Guardian) {
        askPin("Enter your PIN to remove ${g.name}") { r ->
            when (r) {
                1 -> {
                    Prefs.removeGuardian(this, g.phone)
                    if (granted(Manifest.permission.SEND_SMS)) {
                        Messenger.sms(this, g.phone, Messenger.text(this, "REMOVED"))
                    }
                    toast("${g.name} removed")
                    build(withAnim = true, transition = TransitionKind.FADE)
                }
                2 -> duressOff()
                else -> toast("Wrong PIN")
            }
        }
    }

    private fun resetWithPin() {
        askPin("Enter your PIN to reset") { r ->
            when (r) {
                1 -> {
                    if (isVictim() && granted(Manifest.permission.SEND_SMS)) Messenger.toGuardians(this, "RESET")
                    resetAll()
                }
                2 -> duressOff()
                else -> toast("Wrong PIN")
            }
        }
    }

    private fun resetAll() {
        MonitorService.stop(this)
        OverlayBanner.hide()
        Prefs.resetAll(this)
        unlocked = false
        pin = ""
        guidedFlow = false
        waitingSpecialStep = null
        suRole = Prefs.ROLE_VICTIM
        nav("welcome", TransitionKind.FADE)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
