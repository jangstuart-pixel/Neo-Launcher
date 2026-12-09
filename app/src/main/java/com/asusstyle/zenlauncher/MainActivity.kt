package com.asusstyle.zenlauncher

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

data class AppItem(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable,
    val category: String
)

class MainActivity : AppCompatActivity() {

    companion object {
        private const val CENTER_DRAWER_TOKEN = "__CENTER_6_DOTS__"
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var rootFrame: FrameLayout
    private lateinit var homeView: LinearLayout
    private lateinit var drawerView: LinearLayout
    private lateinit var subPageView: ScrollView

    private lateinit var appRecycler: RecyclerView
    private lateinit var widgetListView: ListView
    private lateinit var searchBar: EditText
    private lateinit var webSearchBtn: TextView
    private lateinit var btnSearchTop: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabWidgets: TextView
    private lateinit var dockContainer: LinearLayout
    private lateinit var drawerTopBar: LinearLayout
    private lateinit var drawerBottomDot: View

    private var sysTopInset = 0
    private var sysBottomInset = 0

    private var allApps: List<AppItem> = emptyList()
    private var displayedApps: List<AppItem> = emptyList()

    // Pengaturan Layar Utama & Hotseat (Distributed Alignment)
    private var layoutMode = "Mode Dua Lapisan"
    private var homeCols = 4
    private var homeRows = 5
    private var gridCols = 5
    private var gridRows = 5
    private var distributedHotseat = true
    private var hotseatPackages = mutableListOf<String>()
    private var infiniteDrawerScroll = true
    private var statusBarAlpha = 0
    private var drawerBgAlpha = 120
    private var homeSwipeDownAction = "Buka panel notifikasi"
    private var lockHomeScreen = false
    private var autoSmartFolder = false
    private var newAppHint = true
    private var scrollableWallpaper = false
    private var scrollMode = "Pengguliran tanpa batas"
    private var blurEffect = true
    private var scrollEffect = "Standar"

    // Pengaturan Folder / Ikon
    private var folderStyle = "Layar penuh"
    private var folderAnim = "Cepat"
    private var folderTheme = "Kotak (2x2)"
    private var fontFamilyName = "Default sistem"
    private var fontScale = 0.85f
    private var iconLabelColorName = "Sesuaikan warna teks ikon."
    private var iconScale = 1.0f
    private var iconFrameEnabled = true

    // Pengaturan Jumlah Lencana Belum Dibaca
    private var badgesEnabled = true
    private var allowedBadgePackages = mutableSetOf<String>()

    // Pengaturan Pencarian
    private var quickSearchSwipeDown = false
    private var showDrawerSearchButton = true
    private var searchEngine = "Yahoo!"
    private var trendingSearch = true
    private var searchRegion = "Gunakan kawasan sistem"
    private var frequentApps = true
    private var frequentContacts = true
    private var searchResultApps = true
    private var searchResultSuggestions = true
    private var searchResultContacts = true

    // Status Laci
    private var sortDescending = false
    private var smartGroupMode = false
    private var uninstallMode = false
    private var editMode = false

    private enum class ScreenState {
        HOME, DRAWER, PREFERENCES, PREF_HOME, PREF_FOLDER_ICON, PREF_BADGES, PREF_SEARCH
    }

    private var currentScreen = ScreenState.HOME

    private val gridOptions = listOf(
        "3 x 3" to (3 to 3),
        "3 x 4" to (3 to 4),
        "4 x 3" to (4 to 3),
        "4 x 4" to (4 to 4),
        "4 x 5" to (4 to 5),
        "5 x 4" to (5 to 4),
        "5 x 5" to (5 to 5)
    )

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("zen_launcher_prefs_v3", Context.MODE_PRIVATE)
        loadSettings()

        // Layar penuh edge-to-edge dari Android 8 (API 26) sampai Android 16 (API 36)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )
        window.statusBarColor = Color.argb(statusBarAlpha, 0, 0, 0)
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }

        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        homeView = buildHomeScreen()
        drawerView = buildAppDrawer()
        subPageView = ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        rootFrame.addView(homeView)
        rootFrame.addView(drawerView)
        rootFrame.addView(subPageView)

        ViewCompat.setOnApplyWindowInsetsListener(rootFrame) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            sysTopInset = bars.top
            sysBottomInset = bars.bottom
            applySystemBarInsets()
            insets
        }

        showScreen(ScreenState.HOME)
        setContentView(rootFrame)

        BadgeNotificationService.onBadgeUpdated = {
            runOnUiThread {
                refreshDock()
                filterAndDisplayApps()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (currentScreen) {
                    ScreenState.PREF_HOME,
                    ScreenState.PREF_FOLDER_ICON,
                    ScreenState.PREF_BADGES,
                    ScreenState.PREF_SEARCH -> showScreen(ScreenState.PREFERENCES)
                    ScreenState.PREFERENCES -> showScreen(ScreenState.DRAWER)
                    ScreenState.DRAWER -> {
                        if (uninstallMode || editMode) {
                            uninstallMode = false
                            editMode = false
                            filterAndDisplayApps()
                        } else {
                            showScreen(ScreenState.HOME)
                        }
                    }
                    ScreenState.HOME -> { /* Tetap di layar beranda */ }
                }
            }
        })

        loadInstalledApps()
    }

    private fun applySystemBarInsets() {
        dockContainer.setPadding(dp(8), dp(6), dp(8), dp(12) + sysBottomInset)
        drawerTopBar.setPadding(dp(16), dp(10) + sysTopInset, dp(10), dp(8))
        (drawerBottomDot.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            lp.bottomMargin = dp(12) + sysBottomInset
            drawerBottomDot.layoutParams = lp
        }
        subPageView.setPadding(0, sysTopInset, 0, sysBottomInset)
    }

    override fun onResume() {
        super.onResume()
        loadInstalledApps()
        refreshDock()
    }

    private fun showScreen(state: ScreenState) {
        currentScreen = state
        homeView.visibility = if (state == ScreenState.HOME) View.VISIBLE else View.GONE
        drawerView.visibility = if (state == ScreenState.DRAWER) View.VISIBLE else View.GONE

        if (state == ScreenState.DRAWER) {
            drawerView.setBackgroundColor(Color.argb(drawerBgAlpha, 0, 0, 0))
            btnSearchTop.visibility = if (showDrawerSearchButton) View.VISIBLE else View.GONE
        }

        if (state in listOf(
                ScreenState.PREFERENCES,
                ScreenState.PREF_HOME,
                ScreenState.PREF_FOLDER_ICON,
                ScreenState.PREF_BADGES,
                ScreenState.PREF_SEARCH
            )
        ) {
            subPageView.visibility = View.VISIBLE
            subPageView.removeAllViews()
            subPageView.scrollTo(0, 0)
            val content = when (state) {
                ScreenState.PREFERENCES -> buildPreferencesMainContent()
                ScreenState.PREF_HOME -> buildPrefHomeContent()
                ScreenState.PREF_FOLDER_ICON -> buildPrefFolderIconContent()
                ScreenState.PREF_BADGES -> buildPrefBadgesContent()
                ScreenState.PREF_SEARCH -> buildPrefSearchContent()
                else -> buildPreferencesMainContent()
            }
            subPageView.addView(content)
        } else {
            subPageView.visibility = View.GONE
        }
    }

    @Suppress("DEPRECATION")
    private fun loadSettings() {
        layoutMode = prefs.getString("layout_mode", "Mode Dua Lapisan") ?: "Mode Dua Lapisan"
        homeCols = prefs.getInt("home_cols", 4)
        homeRows = prefs.getInt("home_rows", 5)
        gridCols = prefs.getInt("grid_cols", 5)
        gridRows = prefs.getInt("grid_rows", 5)
        distributedHotseat = prefs.getBoolean("distributed_hotseat", true)

        val savedHotseat = prefs.getString("hotseat_list", null)
        if (!savedHotseat.isNullOrEmpty()) {
            hotseatPackages = savedHotseat.split("|").filter { it.isNotBlank() }.toMutableList()
        } else {
            initDefaultHotseat()
        }

        infiniteDrawerScroll = prefs.getBoolean("infinite_drawer_scroll", true)
        statusBarAlpha = prefs.getInt("status_bar_alpha", 0)
        drawerBgAlpha = prefs.getInt("drawer_bg_alpha", 120)
        homeSwipeDownAction = prefs.getString("home_swipe_down", "Buka panel notifikasi") ?: "Buka panel notifikasi"
        lockHomeScreen = prefs.getBoolean("lock_home", false)
        autoSmartFolder = prefs.getBoolean("auto_smart_folder", false)
        newAppHint = prefs.getBoolean("new_app_hint", true)
        scrollableWallpaper = prefs.getBoolean("scrollable_wallpaper", false)
        scrollMode = prefs.getString("scroll_mode", "Pengguliran tanpa batas") ?: "Pengguliran tanpa batas"
        blurEffect = prefs.getBoolean("blur_effect", true)
        scrollEffect = prefs.getString("scroll_effect", "Standar") ?: "Standar"

        folderStyle = prefs.getString("folder_style", "Layar penuh") ?: "Layar penuh"
        folderAnim = prefs.getString("folder_anim", "Cepat") ?: "Cepat"
        folderTheme = prefs.getString("folder_theme", "Kotak (2x2)") ?: "Kotak (2x2)"
        fontFamilyName = prefs.getString("font_family", "Default sistem") ?: "Default sistem"
        fontScale = prefs.getFloat("font_scale", 0.85f)
        iconLabelColorName = prefs.getString("icon_label_color", "Sesuaikan warna teks ikon.") ?: "Sesuaikan warna teks ikon."
        iconScale = prefs.getFloat("icon_scale", 1.0f)
        iconFrameEnabled = prefs.getBoolean("icon_frame_enabled", true)

        badgesEnabled = prefs.getBoolean("badges_enabled", true)
        val savedBadges = prefs.getStringSet("allowed_badge_pkgs", null)
        if (savedBadges != null) {
            allowedBadgePackages = savedBadges.toMutableSet()
        }

        quickSearchSwipeDown = prefs.getBoolean("quick_search_swipe", false)
        showDrawerSearchButton = prefs.getBoolean("show_drawer_search_btn", true)
        searchEngine = prefs.getString("search_engine", "Yahoo!") ?: "Yahoo!"
        trendingSearch = prefs.getBoolean("trending_search", true)
        searchRegion = prefs.getString("search_region", "Gunakan kawasan sistem") ?: "Gunakan kawasan sistem"
        frequentApps = prefs.getBoolean("frequent_apps", true)
        frequentContacts = prefs.getBoolean("frequent_contacts", true)
        searchResultApps = prefs.getBoolean("search_res_apps", true)
        searchResultSuggestions = prefs.getBoolean("search_res_suggestions", true)
        searchResultContacts = prefs.getBoolean("search_res_contacts", true)

        sortDescending = prefs.getBoolean("sort_desc", false)
        smartGroupMode = prefs.getBoolean("smart_group", false)

        window.statusBarColor = Color.argb(statusBarAlpha, 0, 0, 0)
    }

    private fun initDefaultHotseat() {
        val dialerPkg = resolveDefaultApp(Intent(Intent.ACTION_DIAL)) ?: "com.android.dialer"
        val smsPkg = resolveDefaultApp(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING)) ?: "com.android.mms"
        val cameraPkg = resolveDefaultApp(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) ?: "com.android.camera"
        val waPkg = if (isPackageInstalled("com.whatsapp")) "com.whatsapp"
        else (resolveDefaultApp(Intent(Intent.ACTION_VIEW, Uri.parse("https://"))) ?: "com.android.chrome")

        hotseatPackages = mutableListOf(dialerPkg, smsPkg, waPkg, cameraPkg)
        saveHotseat()
    }

    private fun saveHotseat() {
        prefs.edit().putString("hotseat_list", hotseatPackages.joinToString("|")).apply()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun resolveLabelColor(): Int {
        return when (iconLabelColorName) {
            "Hitam" -> Color.BLACK
            "Biru ZenUI" -> Color.parseColor("#00A8E8")
            "Kuning" -> Color.YELLOW
            else -> Color.WHITE
        }
    }

    private fun resolveTypeface(): Typeface {
        return when (fontFamilyName) {
            "Sans Serif" -> Typeface.SANS_SERIF
            "Serif" -> Typeface.SERIF
            "Monospace" -> Typeface.MONOSPACE
            else -> Typeface.DEFAULT
        }
    }

    private fun isBadgeAllowedForPackage(pkg: String): Boolean {
        if (!badgesEnabled) return false
        if (prefs.contains("allowed_badge_pkgs")) {
            return allowedBadgePackages.contains(pkg)
        }
        val lower = pkg.lowercase()
        return !(lower.contains("dialer") || lower.contains("telecom") || lower.contains("phone"))
    }

    // =========================================================================
    // 1. LAYAR UTAMA + DISTRIBUTED ALIGNMENT OF HOT SEATS (:::)
    // =========================================================================
    @SuppressLint("ClickableViewAccessibility")
    private fun buildHomeScreen(): LinearLayout {
        val gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 != null && (e2.y - e1.y) > dp(60) && velocityY > 250) {
                    if (quickSearchSwipeDown || homeSwipeDownAction == "Cari Cepat") {
                        showScreen(ScreenState.DRAWER)
                        searchBar.visibility = View.VISIBLE
                        searchBar.requestFocus()
                    } else if (homeSwipeDownAction == "Buka panel notifikasi") {
                        expandStatusBarNotifications()
                    }
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                if (!lockHomeScreen) {
                    showScreen(ScreenState.PREFERENCES)
                } else {
                    Toast.makeText(this@MainActivity, "Layar Utama dikunci", Toast.LENGTH_SHORT).show()
                }
            }
        })

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnTouchListener { _, event ->
                gestureDetector.onTouchEvent(event)
                true
            }
        }

        val topSpace = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        container.addView(topSpace)

        val pageIndicator = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.WHITE)
            }
        }
        container.addView(pageIndicator)

        dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(12) + sysBottomInset)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(dockContainer)
        refreshDock()

        return container
    }

    @SuppressLint("WrongConstant")
    private fun expandStatusBarNotifications() {
        try {
            val service = getSystemService("statusbar")
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expand = statusBarManager.getMethod("expandNotificationsPanel")
            expand.invoke(service)
        } catch (_: Exception) {
        }
    }

    // Perataan terdistribusi pada hotseat (Distributed alignment of hot seats)
    private fun refreshDock() {
        dockContainer.removeAllViews()

        val validApps = hotseatPackages.filter { isPackageInstalled(it) }.toMutableList()
        if (validApps.isEmpty() && allApps.isNotEmpty()) {
            validApps.addAll(allApps.take(4).map { it.packageName })
        }

        val composedSlots = mutableListOf<String>()
        val midIndex = validApps.size / 2
        validApps.forEachIndexed { idx, pkg ->
            if (idx == midIndex) composedSlots.add(CENTER_DRAWER_TOKEN)
            composedSlots.add(pkg)
        }
        if (validApps.isEmpty()) composedSlots.add(CENTER_DRAWER_TOKEN)

        dockContainer.gravity = if (distributedHotseat) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL

        composedSlots.forEach { token ->
            if (token == CENTER_DRAWER_TOKEN) {
                dockContainer.addView(createCenterSixDotsButton(useEqualWeight = distributedHotseat))
            } else {
                val hotseatIdx = validApps.indexOf(token)
                dockContainer.addView(createDockAppSlot(token, hotseatIdx, useEqualWeight = distributedHotseat))
            }
        }
    }

    private fun createCenterSixDotsButton(useEqualWeight: Boolean): View {
        val wrapper = FrameLayout(this).apply {
            layoutParams = if (useEqualWeight) {
                LinearLayout.LayoutParams(0, dp(76), 1f)
            } else {
                LinearLayout.LayoutParams(dp(68), dp(76))
            }
            setOnClickListener {
                showScreen(ScreenState.DRAWER)
            }
            setOnLongClickListener {
                showHotseatManageDialog(-1)
                true
            }
        }

        val dotsView = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
                setShadowLayer(4f, 0f, 2f, Color.argb(120, 0, 0, 0))
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val cx = width / 2f
                val cy = height / 2f
                val radius = dp(4).toFloat()
                val spacingX = dp(13).toFloat()
                val spacingY = dp(13).toFloat()

                for (row in 0..1) {
                    for (col in -1..1) {
                        val x = cx + col * spacingX
                        val y = cy + (if (row == 0) -spacingY / 2f else spacingY / 2f)
                        canvas.drawCircle(x, y, radius, paint)
                    }
                }
            }
        }.apply {
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER)
        }

        wrapper.addView(dotsView)
        return wrapper
    }

    private fun createDockAppSlot(pkgName: String, hotseatIndex: Int, useEqualWeight: Boolean): View {
        val itemLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = if (useEqualWeight) {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            } else {
                LinearLayout.LayoutParams(dp(68), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }

        val iconFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        }

        val iconHolder = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER)
            if (iconFrameEnabled) {
                setPadding(dp(4), dp(4), dp(4), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(13).toFloat()
                    setColor(Color.argb(235, 250, 250, 250))
                }
            }
        }

        val iconView = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        var appLabel = pkgName
        try {
            val appInfo = packageManager.getApplicationInfo(pkgName, 0)
            iconView.setImageDrawable(packageManager.getApplicationIcon(appInfo))
            appLabel = packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            iconView.setImageResource(android.R.drawable.sym_def_app_icon)
        }

        iconHolder.addView(iconView)
        iconFrame.addView(iconHolder)

        val badgeCount = if (isBadgeAllowedForPackage(pkgName)) {
            BadgeNotificationService.badgeCounts[pkgName] ?: 0
        } else 0

        if (badgeCount > 0) {
            val badgeTv = TextView(this).apply {
                text = if (badgeCount > 999) "999+" else badgeCount.toString()
                setTextColor(Color.WHITE)
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(5), dp(1), dp(5), dp(1))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#E53935"))
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            }
            iconFrame.addView(badgeTv)
        }

        val labelTv = TextView(this).apply {
            text = appLabel
            setTextColor(resolveLabelColor())
            typeface = resolveTypeface()
            textSize = 13.5f * fontScale
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setShadowLayer(4f, 0f, 1.5f, Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(3)
            }
        }

        itemLayout.addView(iconFrame)
        itemLayout.addView(labelTv)

        itemLayout.setOnClickListener {
            packageManager.getLaunchIntentForPackage(pkgName)?.let { startActivity(it) }
        }

        itemLayout.setOnLongClickListener {
            if (!lockHomeScreen) {
                showHotseatManageDialog(hotseatIndex)
            } else {
                Toast.makeText(this, "Layar Utama dikunci", Toast.LENGTH_SHORT).show()
            }
            true
        }

        return itemLayout
    }

    private fun showHotseatManageDialog(slotIndex: Int) {
        val actions = if (slotIndex >= 0) {
            arrayOf("Ganti aplikasi di slot ini", "Tambah aplikasi ke dock", "Hapus dari dock", "Reset default dock")
        } else {
            arrayOf("Tambah aplikasi ke dock", "Reset default dock")
        }

        AlertDialog.Builder(this)
            .setTitle("Pengaturan Hotseat (Dock)")
            .setItems(actions) { _, which ->
                if (slotIndex >= 0) {
                    when (which) {
                        0 -> pickAppForHotseat(replaceIndex = slotIndex)
                        1 -> pickAppForHotseat(replaceIndex = -1)
                        2 -> {
                            if (hotseatPackages.size > 2 && slotIndex < hotseatPackages.size) {
                                hotseatPackages.removeAt(slotIndex)
                                saveHotseat()
                                refreshDock()
                            } else {
                                Toast.makeText(this, "Minimal 2 ikon aplikasi di dock", Toast.LENGTH_SHORT).show()
                            }
                        }
                        3 -> {
                            initDefaultHotseat()
                            refreshDock()
                        }
                    }
                } else {
                    when (which) {
                        0 -> pickAppForHotseat(replaceIndex = -1)
                        1 -> {
                            initDefaultHotseat()
                            refreshDock()
                        }
                    }
                }
            }
            .show()
    }

    private fun pickAppForHotseat(replaceIndex: Int) {
        if (replaceIndex < 0 && hotseatPackages.size >= 6) {
            Toast.makeText(this, "Maksimal 6 ikon aplikasi di hotseat", Toast.LENGTH_SHORT).show()
            return
        }
        val sorted = allApps.sortedBy { it.label.lowercase() }
        val names = sorted.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Pilih aplikasi untuk hotseat")
            .setItems(names) { _, which ->
                val chosenPkg = sorted[which].packageName
                if (replaceIndex in hotseatPackages.indices) {
                    hotseatPackages[replaceIndex] = chosenPkg
                } else {
                    hotseatPackages.add(chosenPkg)
                }
                saveHotseat()
                refreshDock()
            }
            .show()
    }

    // =========================================================================
    // 2. LACI APLIKASI (APLIKASI / WIDGET / PENCARIAN / GRUP PINTAR / MENU)
    // =========================================================================
    private fun buildAppDrawer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(drawerBgAlpha, 0, 0, 0))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        drawerTopBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(24) + sysTopInset, dp(10), dp(8))
        }

        tabApps = TextView(this).apply {
            text = "APLIKASI"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(4), dp(8), dp(16), dp(8))
            setOnClickListener { switchDrawerTab(isWidget = false) }
        }

        tabWidgets = TextView(this).apply {
            text = "WIDGET"
            setTextColor(Color.argb(170, 255, 255, 255))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(8), dp(16), dp(8))
            setOnClickListener { switchDrawerTab(isWidget = true) }
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        btnSearchTop = TextView(this).apply {
            text = "🔍"
            textSize = 18f
            setPadding(dp(10), dp(6), dp(10), dp(6))
            visibility = if (showDrawerSearchButton) View.VISIBLE else View.GONE
            setOnClickListener {
                val show = searchBar.visibility != View.VISIBLE
                searchBar.visibility = if (show) View.VISIBLE else View.GONE
                if (show) {
                    searchBar.requestFocus()
                } else {
                    searchBar.setText("")
                    webSearchBtn.visibility = View.GONE
                    filterAndDisplayApps()
                }
            }
        }

        val btnSmartGroup = TextView(this).apply {
            text = "⊞"
            setTextColor(Color.WHITE)
            textSize = 20f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener {
                smartGroupMode = !smartGroupMode
                prefs.edit().putBoolean("smart_group", smartGroupMode).apply()
                Toast.makeText(
                    this@MainActivity,
                    if (smartGroupMode) "Grup pintar aktif" else "Tampilan kisi standar",
                    Toast.LENGTH_SHORT
                ).show()
                filterAndDisplayApps()
            }
        }

        val btnMenu = TextView(this).apply {
            text = "⋮"
            setTextColor(Color.WHITE)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener { showDrawerOverflowMenu(it) }
        }

        drawerTopBar.addView(tabApps)
        drawerTopBar.addView(tabWidgets)
        drawerTopBar.addView(spacer)
        drawerTopBar.addView(btnSearchTop)
        drawerTopBar.addView(btnSmartGroup)
        drawerTopBar.addView(btnMenu)
        container.addView(drawerTopBar)

        searchBar = EditText(this).apply {
            hint = "Cari aplikasi atau web ($searchEngine)..."
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(160, 25, 25, 25))
            setPadding(dp(16), dp(10), dp(16), dp(10))
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setSingleLine(true)
            visibility = View.GONE
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    launchWebSearch(text.toString())
                    true
                } else false
            }
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    val q = s?.toString()?.trim() ?: ""
                    if (q.isNotEmpty() && searchResultSuggestions) {
                        webSearchBtn.visibility = View.VISIBLE
                        webSearchBtn.text = "Cari \"$q\" di $searchEngine"
                    } else {
                        webSearchBtn.visibility = View.GONE
                    }
                    filterAndDisplayApps()
                }
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        }
        container.addView(searchBar)

        webSearchBtn = TextView(this).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#00A8E8"))
            setPadding(dp(16), dp(10), dp(16), dp(10))
            textSize = 14f
            visibility = View.GONE
            setOnClickListener {
                launchWebSearch(searchBar.text.toString())
            }
        }
        container.addView(webSearchBtn)

        appRecycler = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@MainActivity, gridCols)
            setPadding(dp(8), dp(6), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        container.addView(appRecycler)

        widgetListView = ListView(this).apply {
            visibility = View.GONE
            setPadding(dp(16), dp(8), dp(16), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        container.addView(widgetListView)

        drawerBottomDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6)
                bottomMargin = dp(12) + sysBottomInset
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.WHITE)
            }
        }
        container.addView(drawerBottomDot)

        return container
    }

    private fun launchWebSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val history = prefs.getStringSet("search_history", emptySet())?.toMutableSet() ?: mutableSetOf()
        history.add(clean)
        prefs.edit().putStringSet("search_history", history).apply()

        val encoded = Uri.encode(clean)
        val url = if (searchEngine == "Google") {
            "https://www.google.com/search?q=$encoded"
        } else {
            "https://search.yahoo.com/search?p=$encoded"
        }
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun switchDrawerTab(isWidget: Boolean) {
        if (isWidget) {
            tabWidgets.setTextColor(Color.WHITE)
            tabApps.setTextColor(Color.argb(170, 255, 255, 255))
            appRecycler.visibility = View.GONE
            widgetListView.visibility = View.VISIBLE
            loadSystemWidgets()
        } else {
            tabApps.setTextColor(Color.WHITE)
            tabWidgets.setTextColor(Color.argb(170, 255, 255, 255))
            widgetListView.visibility = View.GONE
            appRecycler.visibility = View.VISIBLE
        }
    }

    private fun loadSystemWidgets() {
        val awm = AppWidgetManager.getInstance(this)
        val providers = awm.installedProviders
        val labels = providers.map { info ->
            val appName = try {
                packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(info.provider.packageName, 0)
                ).toString()
            } catch (_: Exception) {
                info.provider.packageName
            }
            "$appName — ${info.loadLabel(packageManager)} (${info.minWidth}x${info.minHeight})"
        }
        widgetListView.adapter = object : ArrayAdapter<String>(
            this, android.R.layout.simple_list_item_1, labels
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = super.getView(position, convertView, parent) as TextView
                tv.setTextColor(Color.WHITE)
                tv.textSize = 14f
                return tv
            }
        }
    }

    private fun showDrawerOverflowMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        val items = listOf(
            "Edit",
            "Grup pintar",
            "Urut berdasarkan",
            "Sembunyikan aplikasi",
            "Copot pemasangan",
            "Ukuran kisi",
            "Play Store",
            "Preferensi",
            "PYSD"
        )
        items.forEachIndexed { index, title ->
            popup.menu.add(0, index, index, title)
        }

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                0 -> {
                    editMode = !editMode
                    uninstallMode = false
                    Toast.makeText(
                        this,
                        if (editMode) "Mode Edit aktif: ketuk aplikasi untuk info" else "Mode Edit selesai",
                        Toast.LENGTH_SHORT
                    ).show()
                    filterAndDisplayApps()
                }
                1 -> {
                    smartGroupMode = !smartGroupMode
                    prefs.edit().putBoolean("smart_group", smartGroupMode).apply()
                    filterAndDisplayApps()
                }
                2 -> showSortDialog()
                3 -> showHideAppsDialog()
                4 -> {
                    uninstallMode = !uninstallMode
                    editMode = false
                    Toast.makeText(
                        this,
                        if (uninstallMode) "Ketuk aplikasi untuk mencopot pemasangan" else "Mode copot pemasangan nonaktif",
                        Toast.LENGTH_SHORT
                    ).show()
                    filterAndDisplayApps()
                }
                5 -> showGridSizeDialog(isHomeGrid = false)
                6 -> {
                    val intent = packageManager.getLaunchIntentForPackage("com.android.vending")
                    if (intent != null) startActivity(intent)
                    else Toast.makeText(this, "Play Store tidak terpasang", Toast.LENGTH_SHORT).show()
                }
                7 -> showScreen(ScreenState.PREFERENCES)
                8 -> showPysdDialog()
            }
            true
        }
        popup.show()
    }

    private fun showGridSizeDialog(isHomeGrid: Boolean, onUpdated: (() -> Unit)? = null) {
        val labels = gridOptions.map { it.first }.toTypedArray()
        val targetCols = if (isHomeGrid) homeCols else gridCols
        val targetRows = if (isHomeGrid) homeRows else gridRows
        val currentIdx = gridOptions.indexOfFirst {
            it.second.first == targetCols && it.second.second == targetRows
        }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(if (isHomeGrid) "Ukuran kisi" else "Ukuran kisi Semua layar aplikasi")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                val selected = gridOptions[which].second
                if (isHomeGrid) {
                    homeCols = selected.first
                    homeRows = selected.second
                    prefs.edit().putInt("home_cols", homeCols).putInt("home_rows", homeRows).apply()
                } else {
                    gridCols = selected.first
                    gridRows = selected.second
                    prefs.edit().putInt("grid_cols", gridCols).putInt("grid_rows", gridRows).apply()
                    appRecycler.layoutManager = GridLayoutManager(this, gridCols)
                    filterAndDisplayApps()
                }
                onUpdated?.invoke()
                dialog.dismiss()
            }
            .show()
    }

    private fun showSortDialog() {
        val options = arrayOf("Nama (A - Z)", "Nama (Z - A)")
        AlertDialog.Builder(this)
            .setTitle("Urut berdasarkan")
            .setSingleChoiceItems(options, if (sortDescending) 1 else 0) { dialog, which ->
                sortDescending = (which == 1)
                prefs.edit().putBoolean("sort_desc", sortDescending).apply()
                filterAndDisplayApps()
                dialog.dismiss()
            }
            .show()
    }

    private fun showHideAppsDialog() {
        val hiddenSet = prefs.getStringSet("hidden_apps", emptySet())?.toMutableSet() ?: mutableSetOf()
        val names = allApps.map { it.label }.toTypedArray()
        val checked = allApps.map { hiddenSet.contains(it.packageName) }.toBooleanArray()

        AlertDialog.Builder(this)
            .setTitle("Sembunyikan aplikasi")
            .setMultiChoiceItems(names, checked) { _, which, isChecked ->
                val pkg = allApps[which].packageName
                if (isChecked) hiddenSet.add(pkg) else hiddenSet.remove(pkg)
            }
            .setPositiveButton("Simpan") { _, _ ->
                prefs.edit().putStringSet("hidden_apps", hiddenSet).apply()
                filterAndDisplayApps()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun showPysdDialog() {
        val totalApps = allApps.size
        val hiddenCount = prefs.getStringSet("hidden_apps", emptySet())?.size ?: 0
        AlertDialog.Builder(this)
            .setTitle("PYSD — Pusat Pintasan & Sistem")
            .setMessage(
                "Total Aplikasi Terpasang: $totalApps\n" +
                "Aplikasi Disembunyikan: $hiddenCount\n" +
                "Ukuran Kisi Beranda: $homeCols x $homeRows\n" +
                "Ukuran Kisi Semua Aplikasi: $gridCols x $gridRows\n" +
                "Hotseat Terdistribusi: ${if (distributedHotseat) "Aktif" else "Nonaktif"}"
            )
            .setPositiveButton("Pengaturan Sistem") { _, _ ->
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun loadInstalledApps() {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(mainIntent, 0)
        val list = mutableListOf<AppItem>()

        for (ri in resolveInfos) {
            val pkg = ri.activityInfo.packageName
            if (pkg == packageName) continue
            val label = ri.loadLabel(packageManager).toString()
            val icon = ri.loadIcon(packageManager)
            val cat = detectCategory(pkg, label)
            list.add(AppItem(label, pkg, ri.activityInfo.name, icon, cat))
        }

        allApps = list
        filterAndDisplayApps()
    }

    private fun detectCategory(pkg: String, label: String): String {
        val lower = "$pkg $label".lowercase()
        return when {
            lower.contains("whatsapp") || lower.contains("message") || lower.contains("telepon") ||
                    lower.contains("dialer") || lower.contains("kontak") -> "Komunikasi"
            lower.contains("kamera") || lower.contains("galeri") || lower.contains("video") ||
                    lower.contains("musik") || lower.contains("perekam") -> "Media"
            lower.contains("settings") || lower.contains("pengaturan") || lower.contains("file") ||
                    lower.contains("kalkulator") || lower.contains("jam") -> "Alat & Sistem"
            else -> "Aplikasi Lainnya"
        }
    }

    private fun filterAndDisplayApps() {
        val hiddenSet = prefs.getStringSet("hidden_apps", emptySet()) ?: emptySet()
        val query = searchBar.text?.toString()?.trim()?.lowercase() ?: ""

        var filtered = allApps.filter { !hiddenSet.contains(it.packageName) }
        if (query.isNotEmpty() && searchResultApps) {
            filtered = filtered.filter { it.label.lowercase().contains(query) }
        }

        filtered = when {
            smartGroupMode || autoSmartFolder -> filtered.sortedWith(compareBy({ it.category }, { it.label.lowercase() }))
            sortDescending -> filtered.sortedByDescending { it.label.lowercase() }
            else -> filtered.sortedBy { it.label.lowercase() }
        }

        displayedApps = filtered
        appRecycler.adapter = AppGridAdapter(displayedApps)
    }

    inner class AppGridAdapter(private val items: List<AppItem>) :
        RecyclerView.Adapter<AppGridAdapter.AppVH>() {

        inner class AppVH(val root: LinearLayout, val iconImg: ImageView, val badgeTv: TextView, val nameTv: TextView) :
            RecyclerView.ViewHolder(root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppVH {
            val cell = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(8), dp(4), dp(10))
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            val iconSize = (dp(48) * iconScale).toInt()
            val frame = FrameLayout(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(iconSize + dp(8), iconSize + dp(6))
            }

            val iconHolder = FrameLayout(this@MainActivity).apply {
                layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
                if (iconFrameEnabled) {
                    setPadding(dp(4), dp(4), dp(4), dp(4))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(13).toFloat()
                        setColor(Color.argb(235, 250, 250, 250))
                    }
                }
            }

            val iv = ImageView(this@MainActivity).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                scaleType = ImageView.ScaleType.FIT_CENTER
            }

            val badge = TextView(this@MainActivity).apply {
                setTextColor(Color.WHITE)
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(5), dp(1), dp(5), dp(1))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#E53935"))
                }
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            }

            iconHolder.addView(iv)
            frame.addView(iconHolder)
            frame.addView(badge)

            val tv = TextView(this@MainActivity).apply {
                setTextColor(resolveLabelColor())
                typeface = resolveTypeface()
                textSize = 13.5f * fontScale
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setShadowLayer(4f, 0f, 1.5f, Color.BLACK)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(4)
                }
            }

            cell.addView(frame)
            cell.addView(tv)
            return AppVH(cell, iv, badge, tv)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: AppVH, position: Int) {
            val app = items[position]
            holder.iconImg.setImageDrawable(app.icon)
            holder.nameTv.text = app.label

            val count = if (isBadgeAllowedForPackage(app.packageName)) {
                BadgeNotificationService.badgeCounts[app.packageName] ?: 0
            } else 0

            when {
                uninstallMode -> {
                    holder.badgeTv.visibility = View.VISIBLE
                    holder.badgeTv.text = "✕"
                }
                count > 0 -> {
                    holder.badgeTv.visibility = View.VISIBLE
                    holder.badgeTv.text = if (count > 999) "999+" else count.toString()
                }
                else -> {
                    holder.badgeTv.visibility = View.GONE
                }
            }

            holder.root.setOnClickListener {
                when {
                    uninstallMode -> {
                        val delIntent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                        startActivity(delIntent)
                    }
                    editMode -> {
                        val infoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                        }
                        startActivity(infoIntent)
                    }
                    else -> {
                        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_LAUNCHER)
                            component = ComponentName(app.packageName, app.activityName)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                        }
                        startActivity(launchIntent)
                    }
                }
            }
        }
    }

    // =========================================================================
    // 3. HALAMAN UTAMA PREFERENSI
    // =========================================================================
    private fun buildPreferencesMainContent(): LinearLayout {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(28))
        }

        val header = TextView(this).apply {
            text = "Preferensi"
            setTextColor(Color.parseColor("#00A8E8"))
            textSize = 24f
            setPadding(0, 0, 0, dp(18))
        }
        list.addView(header)

        list.addView(createMainPrefRow("⌂", "Atur sebagai beranda default", hasSwitch = true, isChecked = isDefaultLauncher()) {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        })

        list.addView(createMainPrefRow("⌂", "Layar Utama") {
            showScreen(ScreenState.PREF_HOME)
        })

        list.addView(createMainPrefRow("★", "Folder / Ikon") {
            showScreen(ScreenState.PREF_FOLDER_ICON)
        })

        list.addView(createMainPrefRow("1", "Jumlah lencana belum dibaca") {
            showScreen(ScreenState.PREF_BADGES)
        })

        list.addView(createMainPrefRow("🔍", "Pengaturan pencarian") {
            showScreen(ScreenState.PREF_SEARCH)
        })

        list.addView(createMainPrefRow("▣", "Tampilkan ZenUI saya") {
            showScreen(ScreenState.HOME)
        })

        list.addView(createMainPrefRow("↻", "Periksa update") {
            Toast.makeText(this, "Peluncur ZenUI v3.0 (Android 8–16) sudah versi terbaru", Toast.LENGTH_SHORT).show()
        })

        list.addView(createMainPrefRow("👍", "Dukung kami") {
            AlertDialog.Builder(this)
                .setTitle("Dukung kami")
                .setMessage("Terima kasih telah menggunakan Peluncur ZenUI Kustom!")
                .setPositiveButton("OK", null)
                .show()
        })

        list.addView(createMainPrefRow("💬", "Tanggapan dan Bantuan") {
            AlertDialog.Builder(this)
                .setTitle("Tanggapan dan Bantuan")
                .setMessage(
                    "• Tekan tombol 6 titik putih (:::) di tengah bawah layar utama untuk masuk ke laci aplikasi.\n" +
                    "• Tekan lama ikon di dock bawah untuk menambah, mengganti, atau menghapus slot hotseat.\n" +
                    "• Masuk ke Preferensi untuk mengatur kisi, bingkai ikon, lencana belum dibaca, dan mesin pencari."
                )
                .setPositiveButton("Mengerti", null)
                .show()
        })

        list.addView(createMainPrefRow("i", "Tentang") {
            AlertDialog.Builder(this)
                .setTitle("Tentang Peluncur ZenUI")
                .setMessage("Peluncur gaya ASUS ZenUI\nVersi: 3.0-ZenUI\nFitur: Distributed Hotseat & Edge-to-Edge\nKompatibilitas: Android 8.0 – Android 16")
                .setPositiveButton("OK", null)
                .show()
        })

        return list
    }

    // =========================================================================
    // 4. SUB-HALAMAN: LAYAR UTAMA (+ PERATAAN TERDISTRIBUSI HOTSEAT)
    // =========================================================================
    @Suppress("DEPRECATION")
    private fun buildPrefHomeContent(): LinearLayout {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        list.addView(createSubPageHeader("Layar Utama") { showScreen(ScreenState.PREFERENCES) })

        list.addView(createSettingTextRow("Tata letak", layoutMode) {
            val opts = arrayOf("Mode Dua Lapisan", "Mode Satu Lapisan")
            AlertDialog.Builder(this)
                .setTitle("Tata letak")
                .setItems(opts) { _, which ->
                    layoutMode = opts[which]
                    prefs.edit().putString("layout_mode", layoutMode).apply()
                    showScreen(ScreenState.PREF_HOME)
                }.show()
        })

        list.addView(createSettingCheckBoxRow(
            "Perataan terdistribusi hotseat",
            "Sejajarkan dan sebarkan ikon dock bawah secara merata di sekitar tombol tengah",
            distributedHotseat
        ) { checked ->
            distributedHotseat = checked
            prefs.edit().putBoolean("distributed_hotseat", checked).apply()
            refreshDock()
        })

        list.addView(createSettingTextRow("Atur ikon hotseat", "${hotseatPackages.size} aplikasi terpasang di dock") {
            showHotseatManageDialog(-1)
        })

        list.addView(createSettingTextRow("Ukuran kisi", "$homeCols x $homeRows") {
            showGridSizeDialog(isHomeGrid = true) { showScreen(ScreenState.PREF_HOME) }
        })

        list.addView(createSettingTextRow("Ukuran kisi Semua layar aplikasi", "$gridCols x $gridRows") {
            showGridSizeDialog(isHomeGrid = false) { showScreen(ScreenState.PREF_HOME) }
        })

        list.addView(createSettingCheckBoxRow(
            "Pengguliran tanpa batas layar Semua aplikasi",
            "Gulir secara terus menerus pada Semua aplikasi",
            infiniteDrawerScroll
        ) { checked ->
            infiniteDrawerScroll = checked
            prefs.edit().putBoolean("infinite_drawer_scroll", checked).apply()
        })

        list.addView(createSettingTextRow("Transparansi panel status", "Sesuaikan transparansi panel status.") {
            showAlphaDialog("Transparansi panel status", statusBarAlpha) { alpha ->
                statusBarAlpha = alpha
                prefs.edit().putInt("status_bar_alpha", alpha).apply()
                window.statusBarColor = Color.argb(statusBarAlpha, 0, 0, 0)
            }
        })

        list.addView(createSettingTextRow("Transparansi latar belakang", "Sesuaikan transparansi latar belakang Semua layar aplikasi dan widget.") {
            showAlphaDialog("Transparansi latar belakang", drawerBgAlpha) { alpha ->
                drawerBgAlpha = alpha
                prefs.edit().putInt("drawer_bg_alpha", alpha).apply()
            }
        })

        list.addView(createSettingTextRow("Gerakan geser ke bawah", homeSwipeDownAction) {
            val opts = arrayOf("Buka panel notifikasi", "Cari Cepat", "Tidak ada")
            AlertDialog.Builder(this)
                .setTitle("Gerakan geser ke bawah")
                .setItems(opts) { _, which ->
                    homeSwipeDownAction = opts[which]
                    prefs.edit().putString("home_swipe_down", homeSwipeDownAction).apply()
                    showScreen(ScreenState.PREF_HOME)
                }.show()
        })

        list.addView(createSettingCheckBoxRow(
            "Kunci Layar Utama",
            "Cegah perubahan acak atau tarik dan lepas tanpa disengaja.",
            lockHomeScreen
        ) { checked ->
            lockHomeScreen = checked
            prefs.edit().putBoolean("lock_home", checked).apply()
        })

        list.addView(createSettingCheckBoxRow(
            "Folder pintar otomatis",
            "Mengumpulkan aplikasi terkait menjadi satu secara otomatis.",
            autoSmartFolder
        ) { checked ->
            autoSmartFolder = checked
            prefs.edit().putBoolean("auto_smart_folder", checked).apply()
            filterAndDisplayApps()
        })

        list.addView(createSettingCheckBoxRow(
            "Petunjuk aplikasi baru terinstal",
            "Petunjuk pop-up ketika aplikasi baru terinstal",
            newAppHint
        ) { checked ->
            newAppHint = checked
            prefs.edit().putBoolean("new_app_hint", checked).apply()
        })

        list.addView(createSettingCheckBoxRow(
            "Wallpaper dapat digulirkan",
            "Pengguliran wallpaper dengan layar",
            scrollableWallpaper
        ) { checked ->
            scrollableWallpaper = checked
            prefs.edit().putBoolean("scrollable_wallpaper", checked).apply()
        })

        list.addView(createSettingTextRow("Mode pengguliran", scrollMode) {
            val opts = arrayOf("Pengguliran tanpa batas", "Berhenti di ujung halaman")
            AlertDialog.Builder(this)
                .setTitle("Mode pengguliran")
                .setItems(opts) { _, which ->
                    scrollMode = opts[which]
                    prefs.edit().putString("scroll_mode", scrollMode).apply()
                    showScreen(ScreenState.PREF_HOME)
                }.show()
        })

        list.addView(createSettingCheckBoxRow(
            "Efek blur",
            "Terapkan efek blur di latar belakang",
            blurEffect
        ) { checked ->
            blurEffect = checked
            prefs.edit().putBoolean("blur_effect", checked).apply()
        })

        list.addView(createSettingTextRow("Efek gulir", "Ubah efek gulir untuk layar awal dan Semua layar aplikasi.") {
            val opts = arrayOf("Standar", "Kubus", "Putar", "Kaskade", "Pudar")
            AlertDialog.Builder(this)
                .setTitle("Efek gulir")
                .setItems(opts) { _, which ->
                    scrollEffect = opts[which]
                    prefs.edit().putString("scroll_effect", scrollEffect).apply()
                    Toast.makeText(this, "Efek gulir: $scrollEffect", Toast.LENGTH_SHORT).show()
                }.show()
        })

        return list
    }

    // =========================================================================
    // 5. SUB-HALAMAN: FOLDER / IKON
    // =========================================================================
    private fun buildPrefFolderIconContent(): LinearLayout {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        list.addView(createSubPageHeader("Folder / Ikon") { showScreen(ScreenState.PREFERENCES) })

        list.addView(createSettingTextRow("Gaya folder", folderStyle) {
            val opts = arrayOf("Layar penuh", "Pop-up")
            AlertDialog.Builder(this).setTitle("Gaya folder").setItems(opts) { _, w ->
                folderStyle = opts[w]
                prefs.edit().putString("folder_style", folderStyle).apply()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingTextRow("Buka animasi folder", folderAnim) {
            val opts = arrayOf("Cepat", "Normal", "Lambat", "Mati")
            AlertDialog.Builder(this).setTitle("Buka animasi folder").setItems(opts) { _, w ->
                folderAnim = opts[w]
                prefs.edit().putString("folder_anim", folderAnim).apply()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingTextRow("Tema folder", folderTheme) {
            val opts = arrayOf("Kotak (2x2)", "Kisi (3x3)", "Lingkaran")
            AlertDialog.Builder(this).setTitle("Tema folder").setItems(opts) { _, w ->
                folderTheme = opts[w]
                prefs.edit().putString("folder_theme", folderTheme).apply()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingTextRow("Pilih font", fontFamilyName) {
            val opts = arrayOf("Default sistem", "Sans Serif", "Serif", "Monospace")
            AlertDialog.Builder(this).setTitle("Pilih font").setItems(opts) { _, w ->
                fontFamilyName = opts[w]
                prefs.edit().putString("font_family", fontFamilyName).apply()
                refreshDock()
                filterAndDisplayApps()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingTextRow("Ukuran font", String.format(Locale.US, "%.2f", fontScale)) {
            val labels = arrayOf("0.75", "0.85", "1.00", "1.15")
            val vals = floatArrayOf(0.75f, 0.85f, 1.00f, 1.15f)
            AlertDialog.Builder(this).setTitle("Ukuran font").setItems(labels) { _, w ->
                fontScale = vals[w]
                prefs.edit().putFloat("font_scale", fontScale).apply()
                refreshDock()
                filterAndDisplayApps()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingTextRow("Warna label ikon", iconLabelColorName) {
            val opts = arrayOf("Sesuaikan warna teks ikon.", "Hitam", "Biru ZenUI", "Kuning")
            AlertDialog.Builder(this).setTitle("Warna label ikon").setItems(opts) { _, w ->
                iconLabelColorName = opts[w]
                prefs.edit().putString("icon_label_color", iconLabelColorName).apply()
                refreshDock()
                filterAndDisplayApps()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingTextRow("Ukuran ikon", "${(iconScale * 100).toInt()}%") {
            val labels = arrayOf("85%", "100%", "115%", "125%")
            val vals = floatArrayOf(0.85f, 1.00f, 1.15f, 1.25f)
            AlertDialog.Builder(this).setTitle("Ukuran ikon").setItems(labels) { _, w ->
                iconScale = vals[w]
                prefs.edit().putFloat("icon_scale", iconScale).apply()
                filterAndDisplayApps()
                showScreen(ScreenState.PREF_FOLDER_ICON)
            }.show()
        })

        list.addView(createSettingCheckBoxRow(
            "Bingkai ikon",
            "Beri bingkai semua ikon aplikasi pada Layar utama dan layar Semua Aplikasi untuk konsistensi visual yang lebih baik",
            iconFrameEnabled
        ) { checked ->
            iconFrameEnabled = checked
            prefs.edit().putBoolean("icon_frame_enabled", checked).apply()
            refreshDock()
            filterAndDisplayApps()
        })

        return list
    }

    // =========================================================================
    // 6. SUB-HALAMAN: JUMLAH LENCANA BELUM DIBACA
    // =========================================================================
    private fun buildPrefBadgesContent(): LinearLayout {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        list.addView(createSubPageHeader("Jumlah lencana belum dibaca") { showScreen(ScreenState.PREFERENCES) })

        list.addView(createBlueCategoryHeader("Aktifkan fungsi aplikasi lencana"))

        list.addView(createSettingSwitchRow(
            "Ikon aplikasi lencana",
            "Aktifkan fungsi ini untuk mendapatkan notifikasi jumlah pesan yang belum dibaca.",
            badgesEnabled
        ) { checked ->
            badgesEnabled = checked
            prefs.edit().putBoolean("badges_enabled", checked).apply()
            if (checked) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            refreshDock()
            filterAndDisplayApps()
        })

        list.addView(createBlueCategoryHeader("Daftar aplikasi"))

        if (!prefs.contains("allowed_badge_pkgs")) {
            allowedBadgePackages = allApps.filter { app ->
                val lower = app.packageName.lowercase()
                !(lower.contains("dialer") || lower.contains("telecom") || lower.contains("phone"))
            }.map { it.packageName }.toMutableSet()
            prefs.edit().putStringSet("allowed_badge_pkgs", allowedBadgePackages).apply()
        }

        val sortedForBadge = allApps.sortedBy { it.label.lowercase() }
        for (app in sortedForBadge) {
            val isDialer = app.packageName.lowercase().let {
                it.contains("dialer") || it.contains("telecom") || it.contains("phone")
            }
            val sub = if (isDialer) "Diperlukan izin untuk mengakses jumlah panggilan tak terjawab" else null
            val checked = allowedBadgePackages.contains(app.packageName)

            list.addView(createAppBadgeRow(app, sub, checked) { isChecked ->
                if (isChecked) allowedBadgePackages.add(app.packageName)
                else allowedBadgePackages.remove(app.packageName)
                prefs.edit().putStringSet("allowed_badge_pkgs", allowedBadgePackages).apply()
                refreshDock()
                filterAndDisplayApps()
            })
        }

        return list
    }

    // =========================================================================
    // 7. SUB-HALAMAN: PENGATURAN PENCARIAN
    // =========================================================================
    private fun buildPrefSearchContent(): LinearLayout {
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        list.addView(createSubPageHeader("Pengaturan pencarian") { showScreen(ScreenState.PREFERENCES) })

        list.addView(createBlueCategoryHeader("Terapkan Cari Cepat"))

        list.addView(createSettingCheckBoxRow("Gerakan geser ke bawah", null, quickSearchSwipeDown) { checked ->
            quickSearchSwipeDown = checked
            prefs.edit().putBoolean("quick_search_swipe", checked).apply()
        })

        list.addView(createSettingCheckBoxRow("Tombol pencarian Semua menu aplikasi", null, showDrawerSearchButton) { checked ->
            showDrawerSearchButton = checked
            prefs.edit().putBoolean("show_drawer_search_btn", checked).apply()
            btnSearchTop.visibility = if (checked) View.VISIBLE else View.GONE
        })

        list.addView(createBlueCategoryHeader("Pilih mesin pencari"))

        list.addView(createSearchEngineRow(
            badgeText = "Y",
            badgeColor = "#6001D2",
            title = "Yahoo!",
            selected = (searchEngine == "Yahoo!")
        ) {
            searchEngine = "Yahoo!"
            prefs.edit().putString("search_engine", searchEngine).apply()
            searchBar.hint = "Cari aplikasi atau web ($searchEngine)..."
            showScreen(ScreenState.PREF_SEARCH)
        })

        list.addView(createSearchEngineRow(
            badgeText = "g",
            badgeColor = "#1A73E8",
            title = "Google",
            selected = (searchEngine == "Google")
        ) {
            searchEngine = "Google"
            prefs.edit().putString("search_engine", searchEngine).apply()
            searchBar.hint = "Cari aplikasi atau web ($searchEngine)..."
            showScreen(ScreenState.PREF_SEARCH)
        })

        list.addView(createBlueCategoryHeader("Pengaturan"))

        list.addView(createSettingSwitchRow("Pencarian tren", null, trendingSearch) { checked ->
            trendingSearch = checked
            prefs.edit().putBoolean("trending_search", checked).apply()
        })

        list.addView(createSettingTextRow("Kawasan", searchRegion) {
            val opts = arrayOf("Gunakan kawasan sistem", "Indonesia", "Global")
            AlertDialog.Builder(this).setTitle("Kawasan").setItems(opts) { _, w ->
                searchRegion = opts[w]
                prefs.edit().putString("search_region", searchRegion).apply()
                showScreen(ScreenState.PREF_SEARCH)
            }.show()
        })

        list.addView(createSettingSwitchRow("Aplikasi yang sering dipakai", null, frequentApps) { checked ->
            frequentApps = checked
            prefs.edit().putBoolean("frequent_apps", checked).apply()
        })

        list.addView(createSettingSwitchRow("Kontak yang sering digunakan", null, frequentContacts) { checked ->
            frequentContacts = checked
            prefs.edit().putBoolean("frequent_contacts", checked).apply()
        })

        list.addView(createBlueCategoryHeader("Hasil pencarian"))

        list.addView(createSettingSwitchRow("Aplikasi", null, searchResultApps) { checked ->
            searchResultApps = checked
            prefs.edit().putBoolean("search_res_apps", checked).apply()
            filterAndDisplayApps()
        })

        list.addView(createSettingSwitchRow("Pencarian yang disarankan", null, searchResultSuggestions) { checked ->
            searchResultSuggestions = checked
            prefs.edit().putBoolean("search_res_suggestions", checked).apply()
        })

        list.addView(createSettingSwitchRow("Kontak", null, searchResultContacts) { checked ->
            searchResultContacts = checked
            prefs.edit().putBoolean("search_res_contacts", checked).apply()
        })

        list.addView(createSettingTextRow("Kosongkan riwayat pencarian", null) {
            AlertDialog.Builder(this)
                .setTitle("Kosongkan riwayat pencarian")
                .setMessage("Hapus semua riwayat pencarian tersimpan?")
                .setPositiveButton("Hapus") { _, _ ->
                    prefs.edit().remove("search_history").apply()
                    Toast.makeText(this, "Riwayat pencarian dikosongkan", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Batal", null)
                .show()
        })

        return list
    }

    // =========================================================================
    // KOMPONEN UI PEMBANTU HALAMAN PENGATURAN ZENUI
    // =========================================================================
    private fun createSubPageHeader(title: String, onBack: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(16))
        }
        val backBtn = TextView(this).apply {
            text = "←"
            setTextColor(Color.parseColor("#212121"))
            textSize = 24f
            setPadding(0, 0, dp(16), 0)
            setOnClickListener { onBack() }
        }
        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#00A8E8"))
            textSize = 22f
        }
        row.addView(backBtn)
        row.addView(titleTv)
        return row
    }

    private fun createBlueCategoryHeader(title: String): TextView {
        return TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#00A8E8"))
            textSize = 13.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(16), 0, dp(8))
        }
    }

    private fun createMainPrefRow(
        iconSymbol: String,
        title: String,
        hasSwitch: Boolean = false,
        isChecked: Boolean = false,
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, dp(13))
            setOnClickListener { onClick() }
        }

        val circleIcon = TextView(this).apply {
            text = iconSymbol
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00A8E8"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(18)
            }
        }

        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#212121"))
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        row.addView(circleIcon)
        row.addView(titleTv)

        if (hasSwitch) {
            val sw = Switch(this).apply {
                this.isChecked = isChecked
                setOnClickListener { onClick() }
            }
            row.addView(sw)
        }

        return row
    }

    private fun createSettingTextRow(title: String, subtitle: String?, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(14), 0, dp(14))
            setOnClickListener { onClick() }
        }
        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#212121"))
            textSize = 16f
        }
        row.addView(titleTv)
        if (!subtitle.isNullOrEmpty()) {
            val subTv = TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#757575"))
                textSize = 13.5f
                setPadding(0, dp(3), 0, 0)
            }
            row.addView(subTv)
        }
        return row
    }

    private fun createSettingCheckBoxRow(
        title: String,
        subtitle: String?,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, dp(13))
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#212121"))
            textSize = 16f
        })
        if (!subtitle.isNullOrEmpty()) {
            textCol.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#757575"))
                textSize = 13.5f
                setPadding(0, dp(3), 0, 0)
            })
        }

        val cb = CheckBox(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }

        row.setOnClickListener { cb.isChecked = !cb.isChecked }
        row.addView(textCol)
        row.addView(cb)
        return row
    }

    private fun createSettingSwitchRow(
        title: String,
        subtitle: String?,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(13), 0, dp(13))
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(12)
            }
        }
        textCol.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#212121"))
            textSize = 16f
        })
        if (!subtitle.isNullOrEmpty()) {
            textCol.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#757575"))
                textSize = 13.5f
                setPadding(0, dp(3), 0, 0)
            })
        }

        val sw = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }

        row.setOnClickListener { sw.isChecked = !sw.isChecked }
        row.addView(textCol)
        row.addView(sw)
        return row
    }

    private fun createAppBadgeRow(
        app: AppItem,
        subtitle: String?,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(11), 0, dp(11))
        }

        val iv = ImageView(this).apply {
            setImageDrawable(app.icon)
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                marginEnd = dp(14)
            }
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(10)
            }
        }
        textCol.addView(TextView(this).apply {
            text = app.label
            setTextColor(Color.parseColor("#212121"))
            textSize = 15.5f
        })
        if (!subtitle.isNullOrEmpty()) {
            textCol.addView(TextView(this).apply {
                text = subtitle
                setTextColor(Color.parseColor("#757575"))
                textSize = 12.5f
                setPadding(0, dp(2), 0, 0)
            })
        }

        val cb = CheckBox(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }

        row.setOnClickListener { cb.isChecked = !cb.isChecked }
        row.addView(iv)
        row.addView(textCol)
        row.addView(cb)
        return row
    }

    private fun createSearchEngineRow(
        badgeText: String,
        badgeColor: String,
        title: String,
        selected: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12))
            setOnClickListener { onClick() }
        }

        val logoBox = TextView(this).apply {
            text = badgeText
            setTextColor(Color.WHITE)
            textSize = 17f
            typeface = Typeface.SERIF
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                cornerRadius = dp(4).toFloat()
                setColor(Color.parseColor(badgeColor))
            }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                marginEnd = dp(18)
            }
        }

        val titleTv = TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#212121"))
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        row.addView(logoBox)
        row.addView(titleTv)

        if (selected) {
            val checkCircle = TextView(this).apply {
                text = "✓"
                setTextColor(Color.WHITE)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#00A8E8"))
                }
                layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            }
            row.addView(checkCircle)
        }

        return row
    }

    private fun showAlphaDialog(title: String, currentAlpha: Int, onSaved: (Int) -> Unit) {
        val seekBar = SeekBar(this).apply {
            max = 255
            progress = currentAlpha
            setPadding(dp(24), dp(20), dp(24), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(seekBar)
            .setPositiveButton("Simpan") { _, _ ->
                onSaved(seekBar.progress)
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun isDefaultLauncher(): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val res = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return res?.activityInfo?.packageName == packageName
    }

    private fun resolveDefaultApp(intent: Intent): String? {
        val res = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        val pkg = res?.activityInfo?.packageName
        return if (pkg != null && pkg != "android" && pkg != packageName) pkg else null
    }

    @Suppress("DEPRECATION")
    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }
}
