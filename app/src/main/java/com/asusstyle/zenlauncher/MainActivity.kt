package com.asusstyle.zenlauncher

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
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

data class AppItem(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable,
    val category: String
)

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var rootFrame: FrameLayout
    private lateinit var homeView: LinearLayout
    private lateinit var drawerView: LinearLayout
    private lateinit var prefView: ScrollView

    private lateinit var appRecycler: RecyclerView
    private lateinit var widgetListView: ListView
    private lateinit var searchBar: EditText
    private lateinit var tabApps: TextView
    private lateinit var tabWidgets: TextView
    private lateinit var dockContainer: LinearLayout

    private var allApps: List<AppItem> = emptyList()
    private var displayedApps: List<AppItem> = emptyList()

    private var gridCols = 5
    private var gridRows = 5
    private var sortDescending = false
    private var smartGroupMode = false
    private var uninstallMode = false
    private var editMode = false
    private var badgesEnabled = true
    private var iconScale = 1.0f

    private val gridOptions = listOf(
        "3 x 3" to (3 to 3),
        "3 x 4" to (3 to 4),
        "4 x 3" to (4 to 3),
        "4 x 4" to (4 to 4),
        "4 x 5" to (4 to 5),
        "5 x 4" to (5 to 4),
        "5 x 5" to (5 to 5)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("zen_launcher_prefs", Context.MODE_PRIVATE)
        loadSettings()

        rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        homeView = buildHomeScreen()
        drawerView = buildAppDrawer()
        prefView = buildPreferencesScreen()

        rootFrame.addView(homeView)
        rootFrame.addView(drawerView)
        rootFrame.addView(prefView)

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
                when {
                    prefView.visibility == View.VISIBLE -> showScreen(ScreenState.DRAWER)
                    drawerView.visibility == View.VISIBLE -> {
                        if (uninstallMode || editMode) {
                            uninstallMode = false
                            editMode = false
                            filterAndDisplayApps()
                        } else {
                            showScreen(ScreenState.HOME)
                        }
                    }
                    else -> { /* Tetap di layar beranda */ }
                }
            }
        })

        loadInstalledApps()
    }

    override fun onResume() {
        super.onResume()
        loadInstalledApps()
        refreshDock()
    }

    private enum class ScreenState { HOME, DRAWER, PREFERENCES }

    private fun showScreen(state: ScreenState) {
        homeView.visibility = if (state == ScreenState.HOME) View.VISIBLE else View.GONE
        drawerView.visibility = if (state == ScreenState.DRAWER) View.VISIBLE else View.GONE
        prefView.visibility = if (state == ScreenState.PREFERENCES) View.VISIBLE else View.GONE
        if (state == ScreenState.PREFERENCES) {
            rootFrame.removeView(prefView)
            prefView = buildPreferencesScreen()
            rootFrame.addView(prefView)
        }
    }

    private fun loadSettings() {
        gridCols = prefs.getInt("grid_cols", 5)
        gridRows = prefs.getInt("grid_rows", 5)
        sortDescending = prefs.getBoolean("sort_desc", false)
        smartGroupMode = prefs.getBoolean("smart_group", false)
        badgesEnabled = prefs.getBoolean("badges_enabled", true)
        iconScale = prefs.getFloat("icon_scale", 1.0f)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // =========================================================================
    // 1. LAYAR UTAMA (HOME SCREEN) + TOMBOL 6 TITIK TENGAH (:::)
    // =========================================================================
    private fun buildHomeScreen(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnLongClickListener {
                showScreen(ScreenState.PREFERENCES)
                true
            }
        }

        // Area kosong atas untuk menampilkan wallpaper penuh
        val topSpace = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            setOnLongClickListener {
                showScreen(ScreenState.PREFERENCES)
                true
            }
        }
        container.addView(topSpace)

        // Indikator Halaman (Lingkaran Putih Kecil di atas Dock)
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

        // Dock Bawah (5 Slot: Telepon, Message, [6 Titik Tengah], WhatsApp, Kamera)
        dockContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(18))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        container.addView(dockContainer)
        refreshDock()

        return container
    }

    private fun refreshDock() {
        dockContainer.removeAllViews()

        val dialerPkg = resolveDefaultApp(Intent(Intent.ACTION_DIAL))
        val smsPkg = resolveDefaultApp(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING))
        val cameraPkg = resolveDefaultApp(Intent(MediaStore.ACTION_IMAGE_CAPTURE))
        val waPkg = if (isPackageInstalled("com.whatsapp")) "com.whatsapp"
        else resolveDefaultApp(Intent(Intent.ACTION_VIEW, Uri.parse("https://")))

        dockContainer.addView(createDockAppSlot("Telepon", dialerPkg))
        dockContainer.addView(createDockAppSlot("Message", smsPkg))
        dockContainer.addView(createCenterSixDotsButton())
        dockContainer.addView(createDockAppSlot("WhatsApp", waPkg))
        dockContainer.addView(createDockAppSlot("Kamera", cameraPkg))
    }

    // Tombol 6 Titik Putih (2 Baris x 3 Kolom) persis seperti ASUS ZenUI Launcher
    private fun createCenterSixDotsButton(): View {
        val wrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(76), 1f)
            setOnClickListener {
                showScreen(ScreenState.DRAWER)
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

    private fun createDockAppSlot(fallbackLabel: String, pkgName: String?): View {
        val itemLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        val iconFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(54), dp(54))
        }

        val iconView = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        var appLabel = fallbackLabel
        if (pkgName != null) {
            try {
                val appInfo = packageManager.getApplicationInfo(pkgName, 0)
                iconView.setImageDrawable(packageManager.getApplicationIcon(appInfo))
                appLabel = packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                iconView.setImageResource(android.R.drawable.sym_def_app_icon)
            }
        } else {
            iconView.setImageResource(android.R.drawable.sym_def_app_icon)
        }

        iconFrame.addView(iconView)

        val badgeCount = if (badgesEnabled && pkgName != null) (BadgeNotificationService.badgeCounts[pkgName] ?: 0) else 0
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
            setTextColor(Color.WHITE)
            textSize = 11.5f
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
            if (pkgName != null) {
                packageManager.getLaunchIntentForPackage(pkgName)?.let { startActivity(it) }
            }
        }

        return itemLayout
    }

    // =========================================================================
    // 2. LACI APLIKASI (APLIKASI / WIDGET / PENCARIAN / GRUP PINTAR / MENU)
    // =========================================================================
    private fun buildAppDrawer(): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(120, 0, 0, 0))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // Baris Atas: Tab APLIKASI | WIDGET + Ikon Cari + Ikon Grid + Menu Tiga Titik
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(28), dp(10), dp(8))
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

        val btnSearch = TextView(this).apply {
            text = "🔍"
            textSize = 18f
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener {
                searchBar.visibility = if (searchBar.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                if (searchBar.visibility == View.VISIBLE) searchBar.requestFocus()
                else {
                    searchBar.setText("")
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

        topBar.addView(tabApps)
        topBar.addView(tabWidgets)
        topBar.addView(spacer)
        topBar.addView(btnSearch)
        topBar.addView(btnSmartGroup)
        topBar.addView(btnMenu)
        container.addView(topBar)

        // Bilah Pencarian
        searchBar = EditText(this).apply {
            hint = "Cari aplikasi..."
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.argb(140, 30, 30, 30))
            setPadding(dp(16), dp(10), dp(16), dp(10))
            visibility = View.GONE
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) = filterAndDisplayApps()
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            })
        }
        container.addView(searchBar)

        // Kisi Aplikasi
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

        // Daftar Widget Sistem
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

        // Indikator Halaman Bawah Laci
        val bottomDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(6)
                bottomMargin = dp(16)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                setStroke(dp(2), Color.WHITE)
            }
        }
        container.addView(bottomDot)

        return container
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

    // Menu Popup Tiga Titik (Persis seperti Screenshot 3)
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
                0 -> { // Edit
                    editMode = !editMode
                    uninstallMode = false
                    Toast.makeText(
                        this,
                        if (editMode) "Mode Edit aktif: ketuk aplikasi untuk info" else "Mode Edit selesai",
                        Toast.LENGTH_SHORT
                    ).show()
                    filterAndDisplayApps()
                }
                1 -> { // Grup pintar
                    smartGroupMode = !smartGroupMode
                    prefs.edit().putBoolean("smart_group", smartGroupMode).apply()
                    filterAndDisplayApps()
                }
                2 -> { // Urut berdasarkan
                    showSortDialog()
                }
                3 -> { // Sembunyikan aplikasi
                    showHideAppsDialog()
                }
                4 -> { // Copot pemasangan
                    uninstallMode = !uninstallMode
                    editMode = false
                    Toast.makeText(
                        this,
                        if (uninstallMode) "Ketuk aplikasi untuk mencopot pemasangan" else "Mode copot pemasangan nonaktif",
                        Toast.LENGTH_SHORT
                    ).show()
                    filterAndDisplayApps()
                }
                5 -> { // Ukuran kisi
                    showGridSizeDialog()
                }
                6 -> { // Play Store
                    val intent = packageManager.getLaunchIntentForPackage("com.android.vending")
                    if (intent != null) startActivity(intent)
                    else Toast.makeText(this, "Play Store tidak terpasang", Toast.LENGTH_SHORT).show()
                }
                7 -> { // Preferensi
                    showScreen(ScreenState.PREFERENCES)
                }
                8 -> { // PYSD
                    showPysdDialog()
                }
            }
            true
        }
        popup.show()
    }

    // Dialog Ukuran Kisi (Persis seperti Screenshot 2: 3x3 sampai 5x5)
    private fun showGridSizeDialog() {
        val labels = gridOptions.map { it.first }.toTypedArray()
        val currentIdx = gridOptions.indexOfFirst {
            it.second.first == gridCols && it.second.second == gridRows
        }.coerceAtLeast(6)

        AlertDialog.Builder(this)
            .setTitle("Ukuran kisi")
            .setSingleChoiceItems(labels, currentIdx) { dialog, which ->
                val selected = gridOptions[which].second
                gridCols = selected.first
                gridRows = selected.second
                prefs.edit()
                    .putInt("grid_cols", gridCols)
                    .putInt("grid_rows", gridRows)
                    .apply()
                appRecycler.layoutManager = GridLayoutManager(this, gridCols)
                filterAndDisplayApps()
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
                "Ukuran Kisi Aktif: $gridCols x $gridRows\n" +
                "Mode Grup Pintar: ${if (smartGroupMode) "Aktif" else "Nonaktif"}"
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
        if (query.isNotEmpty()) {
            filtered = filtered.filter { it.label.lowercase().contains(query) }
        }

        filtered = when {
            smartGroupMode -> filtered.sortedWith(compareBy({ it.category }, { it.label.lowercase() }))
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

            val iv = ImageView(this@MainActivity).apply {
                layoutParams = FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER)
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

            frame.addView(iv)
            frame.addView(badge)

            val tv = TextView(this@MainActivity).apply {
                setTextColor(Color.WHITE)
                textSize = 11.5f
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
            holder.nameTv.text = if (smartGroupMode) "${app.label}" else app.label

            val count = if (badgesEnabled) (BadgeNotificationService.badgeCounts[app.packageName] ?: 0) else 0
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
    // 3. HALAMAN PREFERENSI (PERSIS SEPERTI SCREENSHOT 1)
    // =========================================================================
    private fun buildPreferencesScreen(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(28))
        }

        val header = TextView(this).apply {
            text = "Preferensi"
            setTextColor(Color.parseColor("#00A8E8"))
            textSize = 24f
            setPadding(0, 0, 0, dp(18))
        }
        list.addView(header)

        // 1. Atur sebagai beranda default (dengan Switch)
        list.addView(createPrefRow("⌂", "Atur sebagai beranda default", hasSwitch = true, isChecked = isDefaultLauncher()) {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        })

        // 2. Layar Utama
        list.addView(createPrefRow("⌂", "Layar Utama") {
            showGridSizeDialog()
        })

        // 3. Folder / Ikon
        list.addView(createPrefRow("★", "Folder / Ikon") {
            val sizes = arrayOf("Kecil (85%)", "Normal (100%)", "Besar (115%)")
            AlertDialog.Builder(this)
                .setTitle("Ukuran Ikon")
                .setItems(sizes) { _, which ->
                    iconScale = when (which) {
                        0 -> 0.85f
                        2 -> 1.15f
                        else -> 1.0f
                    }
                    prefs.edit().putFloat("icon_scale", iconScale).apply()
                    filterAndDisplayApps()
                }
                .show()
        })

        // 4. Jumlah lencana belum dibaca
        list.addView(createPrefRow("1", "Jumlah lencana belum dibaca") {
            AlertDialog.Builder(this)
                .setTitle("Jumlah lencana belum dibaca")
                .setMessage("Aktifkan izin Akses Notifikasi agar angka lencana merah (seperti 131 pada Pesan) tampil otomatis di ikon aplikasi.")
                .setPositiveButton("Buka Izin Notifikasi") { _, _ ->
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                .setNeutralButton(if (badgesEnabled) "Matikan Lencana" else "Nyalakan Lencana") { _, _ ->
                    badgesEnabled = !badgesEnabled
                    prefs.edit().putBoolean("badges_enabled", badgesEnabled).apply()
                    refreshDock()
                    filterAndDisplayApps()
                }
                .show()
        })

        // 5. Pengaturan pencarian
        list.addView(createPrefRow("🔍", "Pengaturan pencarian") {
            showScreen(ScreenState.DRAWER)
            searchBar.visibility = View.VISIBLE
            searchBar.requestFocus()
        })

        // 6. Tampilkan ZenUI saya
        list.addView(createPrefRow("▣", "Tampilkan ZenUI saya") {
            showScreen(ScreenState.HOME)
        })

        // 7. Periksa update
        list.addView(createPrefRow("↻", "Periksa update") {
            Toast.makeText(this, "Peluncur ZenUI v1.0 sudah versi terbaru", Toast.LENGTH_SHORT).show()
        })

        // 8. Dukung kami
        list.addView(createPrefRow("👍", "Dukung kami") {
            AlertDialog.Builder(this)
                .setTitle("Dukung kami")
                .setMessage("Terima kasih telah menggunakan Peluncur ZenUI Kustom!")
                .setPositiveButton("OK", null)
                .show()
        })

        // 9. Tanggapan dan Bantuan
        list.addView(createPrefRow("💬", "Tanggapan dan Bantuan") {
            AlertDialog.Builder(this)
                .setTitle("Tanggapan dan Bantuan")
                .setMessage(
                    "• Tekan titik 6 putih (:::) di tengah layar utama untuk membuka semua aplikasi.\n" +
                    "• Tekan lama layar utama atau buka menu titik tiga (⋮) untuk masuk ke Preferensi.\n" +
                    "• Gunakan menu Ukuran kisi untuk mengubah jumlah kolom ikon dari 3x3 hingga 5x5."
                )
                .setPositiveButton("Mengerti", null)
                .show()
        })

        // 10. Tentang
        list.addView(createPrefRow("i", "Tentang") {
            AlertDialog.Builder(this)
                .setTitle("Tentang Peluncur ZenUI")
                .setMessage("Peluncur gaya ASUS ZenUI\nVersi: 1.0-ZenUI\nDibangun otomatis via GitHub Actions")
                .setPositiveButton("OK", null)
                .show()
        })

        scroll.addView(list)
        return scroll
    }

    private fun createPrefRow(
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

    private fun isPackageInstalled(pkg: String): Boolean {
        return try {
            packageManager.getPackageInfo(pkg, 0)
            true
        } catch (_: Exception) {
            false
        }
    }
}
