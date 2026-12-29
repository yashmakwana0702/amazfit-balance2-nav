package id.amazfit.navcompanion

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.MapTileProviderArray
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.tileprovider.util.SimpleRegisterReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), LocationListener, SensorEventListener, TextToSpeech.OnInitListener {

    companion object {
        private const val GTR1_CHANNEL_ID = "amazfit_gtr1_turn_channel"
        private const val GTR1_NOTIF_ID = 2002
    }

    private lateinit var mapView: MapView
    private lateinit var etSearch: EditText
    private lateinit var btnClearSearch: TextView
    private lateinit var lvSuggestions: ListView
    private lateinit var searchCard: View
    private lateinit var quickPlacesBar: View
    private lateinit var btnQuickHome: TextView
    private lateinit var btnQuickWork: TextView
    private lateinit var btnQuickFavs: TextView
    private lateinit var btnImportGpx: TextView
    private lateinit var btnQuickPoi: TextView
    private lateinit var btnRecordTrip: TextView
    private lateinit var btnTripHistory: TextView
    private var autoRecordedThisNav: Boolean = false
    private var hasShownArrivalReport: Boolean = false
    private lateinit var navTopBanner: View
    private lateinit var tvNavArrow: TextView
    private lateinit var tvNavDistance: TextView
    private lateinit var tvNavInstruction: TextView
    private lateinit var tvPhoneSpeedLimit: TextView
    private lateinit var btnVoiceToggle: TextView
    private lateinit var btnMapTheme: TextView
    private lateinit var btnCompassLock: TextView
    private lateinit var btnTilt3D: TextView
    private lateinit var view3DHorizonScrim: View
    @Volatile private var is3DPerspectiveEnabled: Boolean = true
    private var isPhoneTilted3D: Boolean = false
    private lateinit var btnSettings: TextView
    private lateinit var idleBottomBar: View
    private lateinit var tvIdleStatus: TextView
    private lateinit var routePreviewSheet: View
    private lateinit var tvPreviewTitle: TextView
    private lateinit var btnSavePlace: TextView
    private lateinit var btnDownloadRouteOffline: Button
    private lateinit var tvPreviewSummary: TextView
    private lateinit var tvPreviewNote: TextView
    private lateinit var tvPreviewWeather: TextView
    private lateinit var btnAddStop: TextView
    private lateinit var btnExportGpx: TextView
    private lateinit var cbAvoidTolls: CheckBox
    private lateinit var altRoutesContainer: LinearLayout
    private lateinit var chipCar: TextView
    private lateinit var chipMotor: TextView
    private lateinit var chipBike: TextView
    private lateinit var chipWalk: TextView
    private lateinit var chipHike: TextView
    private lateinit var chipBus: TextView
    private lateinit var activeNavBottomBar: View
    private lateinit var tvActiveEta: TextView
    private lateinit var tvActiveMeta: TextView
    private lateinit var btnHeadingBack: Button

    private lateinit var locationManager: LocationManager
    private var sensorManager: SensorManager? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    @Volatile private var voiceEnabled = true
    private var lastSpokenKey = ""
    private var lastGtr1Key = ""
    @Volatile private var lastOverspeedSpeakMs: Long = 0L
    @Volatile private var lastGtr1OverspeedMs: Long = 0L

    @Volatile private var currentLocation: GeoPoint = GeoPoint(21.145800, 79.088200)
    @Volatile private var hasLocationFix: Boolean = false
    @Volatile private var hasValidBearing: Boolean = false
    @Volatile private var currentHeading: Double = 0.0
    @Volatile private var hasCompassHeading: Boolean = false
    @Volatile private var compassHeadingDeg: Double = 0.0
    @Volatile private var northUpLocked: Boolean = false
    @Volatile private var lastCompassPushMs: Long = 0L
    private val rotMatrix = FloatArray(9)
    private val orientAngles = FloatArray(3)
    private var gravityVals: FloatArray? = null
    private var geomagVals: FloatArray? = null

    @Volatile private var currentSpeedKmh: Int = 0
    @Volatile private var currentSpeedMs: Float = 0f

    @Volatile private var selectedMode: VehicleMode = VehicleMode.MOTORCYCLE
    @Volatile private var avoidTolls: Boolean = true
    @Volatile private var darkMapMode: Boolean = true
    @Volatile private var watchZoom: Int = 16

    // Preview vs Active Navigation state
    @Volatile private var previewDest: GeoPoint? = null
    @Volatile private var previewLabel: String = ""
    @Volatile private var previewRoutes: List<RouteResult> = emptyList()
    @Volatile private var selectedRouteIdx: Int = 0

    @Volatile private var isNavigating: Boolean = false
    @Volatile private var activeRoute: RouteResult? = null
    @Volatile private var activeDestination: GeoPoint? = null
    @Volatile private var activeDestLabel: String = ""
    @Volatile private var currentStepIndex: Int = 0
    @Volatile private var lastRerouteMs: Long = 0L

    // v4.0 Hiking/Trail & Auto Heading Back state
    @Volatile private var maxRouteProgressMeters: Double = 0.0
    @Volatile private var reverseMotionStreak: Int = 0
    @Volatile private var lastClosestRouteIdx: Int = 0
    @Volatile private var isHeadingBackMode: Boolean = false
    @Volatile private var lastTurnStepIdx: Int = -1
    @Volatile private var currentStepInitialDist: Double = 200.0
    @Volatile private var lastWakeAlertMs: Long = 0L
    @Volatile private var lastOffRouteSpeakMs: Long = 0L
    @Volatile private var lastHazardSpeakMs: Long = 0L
    @Volatile private var lastHazardType: HazardType? = null
    @Volatile private var currentAltitudeM: Double = Double.NaN
    private val viaPoints = mutableListOf<GeoPoint>()
    private val viaLabels = mutableListOf<String>()
    @Volatile private var pendingGpxExportXml: String? = null

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim()
            if (!spoken.isNullOrEmpty()) {
                etSearch.setText(spoken)
                etSearch.setSelection(spoken.length)
                executeDirectSearch()
            }
        }
    }

    private val gpxPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            promptGpxImportMode(uri)
        }
    }

    private val gpxExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/gpx+xml")
    ) { uri: Uri? ->
        val xml = pendingGpxExportXml
        pendingGpxExportXml = null
        if (uri != null && !xml.isNullOrBlank()) {
            thread {
                val ok = try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(xml.toByteArray(Charsets.UTF_8))
                    }
                    true
                } catch (_: Exception) {
                    false
                }
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (ok) "GPX file saved!" else "Could not save the GPX file",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    @Volatile private var lastMapRenderMs: Long = 0L
    @Volatile private var lastMapPos: GeoPoint? = null
    @Volatile private var lastMapHeading: Double = -999.0
    @Volatile private var lastMapZoom: Int = -1
    @Volatile private var lastMapDark: Boolean = true
    @Volatile private var lastMapNorthUp: Boolean = false
    @Volatile private var isRenderingMap: Boolean = false

    private val routeLines = mutableListOf<Polyline>()
    private val waypointMarkers = mutableListOf<Marker>()
    private var userMarker: Marker? = null
    private var destMarker: Marker? = null

    private val suggestions = mutableListOf<PlaceSuggestion>()
    private lateinit var suggestionAdapter: SuggestionAdapter
    private var searchRequestSeq = 0
    private var pendingSearchRunnable: Runnable? = null

    private val uiHandler = Handler(Looper.getMainLooper())
    private val statusTicker = object : Runnable {
        override fun run() {
            refreshStatusLabels()
            uiHandler.postDelayed(this, 2000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val osmBase = File(filesDir, "osmdroid").apply { mkdirs() }
        val osmTiles = File(cacheDir, "osmdroid_tiles").apply { mkdirs() }
        Configuration.getInstance().apply {
            osmdroidBasePath = osmBase
            osmdroidTileCache = osmTiles
            userAgentValue = "$packageName/3.0.1"
        }
        NavMapRenderer.init(this)
        createGtr1NotificationChannel()

        northUpLocked = SavedPlacesManager.isNorthUpLocked(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        val handleWatchZoom: (Int) -> Unit = { newZoom ->
            if (newZoom != watchZoom) {
                watchZoom = newZoom
                pushPayload(active = isNavigating, forceMapRender = true)
            }
        }
        val handleWatchToggleCompass: (Boolean?) -> Unit = { forcedState ->
            runOnUiThread {
                val next = forcedState ?: !northUpLocked
                if (next != northUpLocked) {
                    setNorthUpLockedState(next, showToast = false)
                }
            }
        }
        NavLocalServer.onZoomRequested = handleWatchZoom
        NavLocalServer.onCompassLockRequested = handleWatchToggleCompass
        NavLocalServer.start()

        HuaweiWearBridge.onZoomRequested = handleWatchZoom
        HuaweiWearBridge.onToggleCompassRequested = { handleWatchToggleCompass(null) }
        if (SavedPlacesManager.isHuaweiEnabled(this)) {
            HuaweiWearBridge.connectAndAuthorize(this)
        }

        setContentView(R.layout.activity_main)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        val topOverlay = findViewById<View>(R.id.topOverlay)
        val bottomOverlay = findViewById<View>(R.id.bottomOverlay)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootLayout)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            topOverlay.setPadding(dp(12), bars.top + dp(8), dp(12), 0)
            bottomOverlay.setPadding(0, 0, 0, bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        bindViews()
        setupMap()
        setupSearch()
        setupQuickPlaces()
        setupVehicleControls()
        setupActionButtons()
        updateCompassLockUI()

        tts = TextToSpeech(this, this)

        requestPermissionsAndStart()
        uiHandler.post(statusTicker)
        handleIncomingMapsIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingMapsIntent(intent)
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun bindViews() {
        mapView = findViewById(R.id.mapView)
        etSearch = findViewById(R.id.etSearch)
        btnClearSearch = findViewById(R.id.btnClearSearch)
        lvSuggestions = findViewById(R.id.lvSuggestions)
        searchCard = findViewById(R.id.searchCard)
        quickPlacesBar = findViewById(R.id.quickPlacesBar)
        btnQuickHome = findViewById(R.id.btnQuickHome)
        btnQuickWork = findViewById(R.id.btnQuickWork)
        btnQuickFavs = findViewById(R.id.btnQuickFavs)
        btnImportGpx = findViewById(R.id.btnImportGpx)
        btnQuickPoi = findViewById(R.id.btnQuickPoi)
        btnRecordTrip = findViewById(R.id.btnRecordTrip)
        btnTripHistory = findViewById(R.id.btnTripHistory)
        navTopBanner = findViewById(R.id.navTopBanner)
        tvNavArrow = findViewById(R.id.tvNavArrow)
        tvNavDistance = findViewById(R.id.tvNavDistance)
        tvNavInstruction = findViewById(R.id.tvNavInstruction)
        tvPhoneSpeedLimit = findViewById(R.id.tvPhoneSpeedLimit)
        btnVoiceToggle = findViewById(R.id.btnVoiceToggle)
        btnMapTheme = findViewById(R.id.btnMapTheme)
        btnCompassLock = findViewById(R.id.btnCompassLock)
        btnTilt3D = findViewById(R.id.btnTilt3D)
        view3DHorizonScrim = findViewById(R.id.view3DHorizonScrim)
        btnSettings = findViewById(R.id.btnSettings)
        idleBottomBar = findViewById(R.id.idleBottomBar)
        tvIdleStatus = findViewById(R.id.tvIdleStatus)
        routePreviewSheet = findViewById(R.id.routePreviewSheet)
        tvPreviewTitle = findViewById(R.id.tvPreviewTitle)
        btnSavePlace = findViewById(R.id.btnSavePlace)
        btnDownloadRouteOffline = findViewById(R.id.btnDownloadRouteOffline)
        tvPreviewSummary = findViewById(R.id.tvPreviewSummary)
        tvPreviewNote = findViewById(R.id.tvPreviewNote)
        tvPreviewWeather = findViewById(R.id.tvPreviewWeather)
        btnAddStop = findViewById(R.id.btnAddStop)
        btnExportGpx = findViewById(R.id.btnExportGpx)
        cbAvoidTolls = findViewById(R.id.cbAvoidTolls)
        altRoutesContainer = findViewById(R.id.altRoutesContainer)
        chipCar = findViewById(R.id.chipCar)
        chipMotor = findViewById(R.id.chipMotor)
        chipBike = findViewById(R.id.chipBike)
        chipWalk = findViewById(R.id.chipWalk)
        chipHike = findViewById(R.id.chipHike)
        chipBus = findViewById(R.id.chipBus)
        activeNavBottomBar = findViewById(R.id.activeNavBottomBar)
        tvActiveEta = findViewById(R.id.tvActiveEta)
        tvActiveMeta = findViewById(R.id.tvActiveMeta)
        btnHeadingBack = findViewById(R.id.btnHeadingBack)
    }

    private fun setupMap() {
        // Direct in-process tile provider backed by NavMapRenderer's shared disk cache
        // (filesDir/offline_tiles) + 4-mirror HTTPS fallback. No 127.0.0.1 HTTP loopback or SqlTileWriter!
        val sharedTileSource = XYTileSource(
            "AmazfitSharedOSM",
            0,
            19,
            256,
            ".png",
            arrayOf("https://tile.openstreetmap.org/")
        )
        val directProvider = MapTileProviderArray(
            sharedTileSource,
            SimpleRegisterReceiver(this),
            arrayOf(SharedTileModuleProvider())
        )
        mapView.setTileProvider(directProvider)
        mapView.setUseDataConnection(true)
        mapView.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        applyMapTheme()
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(16.0)
        mapView.controller.setCenter(currentLocation)

        userMarker = Marker(mapView).apply {
            position = currentLocation
            title = "Your position"
            icon = createUserDotDrawable()
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        mapView.overlays.add(userMarker)

        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                lvSuggestions.visibility = View.GONE
                hideKeyboard()
                return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean {
                if (p != null && !isNavigating) {
                    lvSuggestions.visibility = View.GONE
                    hideKeyboard()
                    openRoutePreview(p, "Map point (%.4f, %.4f)".format(p.latitude, p.longitude))
                }
                return true
            }
        })
        mapView.overlays.add(eventsOverlay)
    }

    private fun createUserDotDrawable(): BitmapDrawable {
        val sz = dp(28)
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val r = sz / 2f
        c.drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4400E5FF")
        })
        c.drawCircle(r, r, r * 0.56f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        })
        c.drawCircle(r, r, r * 0.42f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E676")
        })
        return BitmapDrawable(resources, bmp)
    }

    private fun applyMapTheme() {
        val overlay = mapView.overlayManager.tilesOverlay
        if (darkMapMode) {
            overlay.setColorFilter(NavMapRenderer.createDarkMapColorFilter())
            // Loading tiles also pass through the invert filter, so pre-invert tones render deep AMOLED dark
            overlay.loadingBackgroundColor = Color.parseColor("#EFECE8")
            overlay.loadingLineColor = Color.parseColor("#DCD7D0")
        } else {
            overlay.setColorFilter(null)
            overlay.loadingBackgroundColor = Color.parseColor("#E8ECEF")
            overlay.loadingLineColor = Color.parseColor("#CFD8DC")
        }
        btnMapTheme.text = if (darkMapMode) "🌙" else "☀️"
        mapView.invalidate()
    }

    private fun setupSearch() {
        suggestionAdapter = SuggestionAdapter()
        lvSuggestions.adapter = suggestionAdapter

        lvSuggestions.setOnItemClickListener { _, _, position, _ ->
            val item = suggestions.getOrNull(position) ?: return@setOnItemClickListener
            lvSuggestions.visibility = View.GONE
            hideKeyboard()
            etSearch.setText(item.name)
            saveRecentPlace(item)
            openRoutePreview(item.location, item.name)
        }

        etSearch.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus && etSearch.text.isNullOrBlank()) {
                showRecentSearches()
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim().orEmpty()
                btnClearSearch.visibility = if (q.isNotEmpty()) View.VISIBLE else View.GONE
                pendingSearchRunnable?.let { uiHandler.removeCallbacks(it) }
                if (q.length < 2) {
                    if (etSearch.hasFocus() && q.isEmpty()) showRecentSearches()
                    else lvSuggestions.visibility = View.GONE
                    return
                }
                val r = Runnable { fetchAutocomplete(q) }
                pendingSearchRunnable = r
                uiHandler.postDelayed(r, 350L)
            }
        })

        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                executeDirectSearch()
                true
            } else false
        }

        btnClearSearch.setOnClickListener {
            etSearch.setText("")
            lvSuggestions.visibility = View.GONE
        }

        findViewById<View>(R.id.btnSearchAction).setOnClickListener {
            executeDirectSearch()
        }

        findViewById<View>(R.id.btnVoiceSearch).setOnClickListener {
            startVoiceDestinationSearch()
        }

        findViewById<View>(R.id.btnShareSos).setOnClickListener {
            shareEmergencyLocationAndMdpl()
        }
    }

    private fun setupVehicleControls() {
        val chips = mapOf(
            VehicleMode.CAR to chipCar,
            VehicleMode.MOTORCYCLE to chipMotor,
            VehicleMode.BIKE to chipBike,
            VehicleMode.WALK to chipWalk,
            VehicleMode.HIKE to chipHike,
            VehicleMode.BUS to chipBus
        )
        for ((mode, view) in chips) {
            view.setOnClickListener {
                if (selectedMode != mode) {
                    selectedMode = mode
                    if (mode == VehicleMode.MOTORCYCLE) {
                        avoidTolls = true
                        cbAvoidTolls.isChecked = true
                    }
                    updateVehicleChipUI()
                    recalculatePreviewRoute()
                }
            }
        }
        cbAvoidTolls.isChecked = avoidTolls
        cbAvoidTolls.setOnCheckedChangeListener { _, isChecked ->
            avoidTolls = isChecked
            recalculatePreviewRoute()
        }
        updateVehicleChipUI()
    }

    private fun updateVehicleChipUI() {
        val pairs = listOf(
            VehicleMode.CAR to chipCar,
            VehicleMode.MOTORCYCLE to chipMotor,
            VehicleMode.BIKE to chipBike,
            VehicleMode.WALK to chipWalk,
            VehicleMode.HIKE to chipHike,
            VehicleMode.BUS to chipBus
        )
        for ((mode, chip) in pairs) {
            val active = mode == selectedMode
            chip.setBackgroundResource(if (active) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
            chip.setTextColor(if (active) Color.parseColor("#0B0F14") else Color.parseColor("#D9E2EC"))
        }
        cbAvoidTolls.visibility = when (selectedMode) {
            VehicleMode.CAR, VehicleMode.BUS -> View.VISIBLE
            else -> View.GONE
        }
    }

    private fun setupQuickPlaces() {
        refreshQuickPlacesUI()

        btnQuickHome.setOnClickListener {
            val home = SavedPlacesManager.getHome(this)
            if (home != null) {
                openRoutePreview(home.toGeoPoint(), home.name)
            } else {
                promptSetHomeOrWork(isHome = true)
            }
        }
        btnQuickHome.setOnLongClickListener {
            promptEditHomeOrWork(isHome = true)
            true
        }

        btnQuickWork.setOnClickListener {
            val work = SavedPlacesManager.getWork(this)
            if (work != null) {
                openRoutePreview(work.toGeoPoint(), work.name)
            } else {
                promptSetHomeOrWork(isHome = false)
            }
        }
        btnQuickWork.setOnLongClickListener {
            promptEditHomeOrWork(isHome = false)
            true
        }

        btnQuickFavs.setOnClickListener {
            showFavoritesDialog()
        }

        btnImportGpx.setOnClickListener {
            try {
                gpxPickerLauncher.launch(arrayOf("application/gpx+xml", "application/xml", "text/xml", "*/*"))
            } catch (_: Exception) {
                Toast.makeText(this, "Could not open the GPX file picker", Toast.LENGTH_SHORT).show()
            }
        }

        btnQuickPoi.setOnClickListener {
            showPoiCategoryDialog(addAsViaStop = false)
        }

        btnRecordTrip.setOnClickListener {
            toggleTripRecording()
        }

        btnTripHistory.setOnClickListener {
            showTripHistoryDialog()
        }

        btnAddStop.setOnClickListener {
            showMultiStopDialog()
        }

        btnExportGpx.setOnClickListener {
            val route = previewRoutes.getOrNull(selectedRouteIdx)
            if (route == null || route.geometry.size < 2) {
                Toast.makeText(this, "Wait for the route to finish calculating", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val title = previewLabel.ifBlank { "Touring route" }
            pendingGpxExportXml = GpxAndElevationManager.exportRouteToGpx(route, title)
            val safeFile = title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "route" } + ".gpx"
            try {
                gpxExportLauncher.launch(safeFile)
            } catch (_: Exception) {
                Toast.makeText(this, "Could not open the GPX save dialog", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun promptGpxImportMode(uri: Uri) {
        val modes = arrayOf(
            "⛰️ Hiking / Trail (3.5 km/h + Elevation)",
            "🏍️ Motorbike Touring (Avoids Expressways + Speed Sign)",
            "🚴 Cycling (20 km/h + ClimbPro)"
        )
        AlertDialog.Builder(this)
            .setTitle("Choose a Mode for the GPX File")
            .setItems(modes) { _, which ->
                val targetMode = when (which) {
                    1 -> VehicleMode.MOTORCYCLE
                    2 -> VehicleMode.BIKE
                    else -> VehicleMode.HIKE
                }
                importGpxUri(uri, targetMode)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun importGpxUri(uri: Uri, targetMode: VehicleMode) {
        val displayName = resolveDisplayName(uri) ?: "GPX track"
        Toast.makeText(this, "Reading GPX (${targetMode.shortLabel}): $displayName...", Toast.LENGTH_SHORT).show()
        thread {
            val parsed = try {
                contentResolver.openInputStream(uri)?.use { input ->
                    GpxAndElevationManager.parseGpx(input, displayName, targetMode)
                }
            } catch (_: Exception) {
                null
            }
            val enriched = if (parsed != null) {
                GpxAndElevationManager.enrichRouteWithElevation(parsed)
            } else null

            runOnUiThread {
                if (enriched == null || enriched.geometry.size < 2) {
                    Toast.makeText(this, "GPX file is invalid or empty", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                viaPoints.clear()
                viaLabels.clear()
                updateAddStopButtonUI()
                selectedMode = targetMode
                updateVehicleChipUI()
                previewDest = enriched.geometry.last()
                previewLabel = enriched.summaryLabel.removePrefix("GPX: ").ifBlank { displayName }
                val prefix = when (targetMode) {
                    VehicleMode.MOTORCYCLE -> "🏍️ "
                    VehicleMode.BIKE -> "🚴 "
                    else -> "⛰️ "
                }
                tvPreviewTitle.text = "$prefix$previewLabel"
                updateSaveStarUI()
                previewRoutes = listOf(enriched)
                selectedRouteIdx = 0
                idleBottomBar.visibility = View.GONE
                routePreviewSheet.visibility = View.VISIBLE
                renderPreviewRoutesOnMap()
                updatePreviewSummaryUI()
                fetchAndShowDestinationWeather(enriched.geometry.last())
                val wpInfo = if (enriched.waypoints.isNotEmpty()) " • ${enriched.waypoints.size} waypoint" else ""
                Toast.makeText(this, "GPX loaded$wpInfo! Tap ▶ Start", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showPoiCategoryDialog(addAsViaStop: Boolean) {
        val categories = PoiCategory.values()
        val labels = categories.map { "${it.icon} ${it.label}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (addAsViaStop) "➕ Add a Stop from POI" else "⛽ Find Nearby POI (3.5 km)")
            .setItems(labels) { _, which ->
                val cat = categories[which]
                val searchCenter = if (addAsViaStop && previewDest != null) {
                    GeoPoint(
                        (currentLocation.latitude + previewDest!!.latitude) / 2.0,
                        (currentLocation.longitude + previewDest!!.longitude) / 2.0
                    )
                } else {
                    currentLocation
                }
                Toast.makeText(this, "Finding nearby: ${cat.label}...", Toast.LENGTH_SHORT).show()
                thread {
                    val pois = TouringServicesManager.searchNearbyPois(searchCenter, cat)
                    runOnUiThread {
                        if (pois.isEmpty()) {
                            Toast.makeText(this, "No ${cat.label} found within 3.5 km", Toast.LENGTH_SHORT).show()
                            return@runOnUiThread
                        }
                        val poiLabels = pois.map { "${it.category.icon} ${it.name} (${formatDistance(it.distanceMeters)})" }.toTypedArray()
                        AlertDialog.Builder(this)
                            .setTitle("${cat.icon} Nearby: ${cat.label}")
                            .setItems(poiLabels) { _, idx ->
                                val picked = pois[idx]
                                if (addAsViaStop && previewDest != null) {
                                    viaPoints.add(picked.location)
                                    viaLabels.add(picked.name)
                                    updateAddStopButtonUI()
                                    recalculatePreviewRoute()
                                    Toast.makeText(this, "Stop added: ${picked.name}", Toast.LENGTH_SHORT).show()
                                } else {
                                    openRoutePreview(picked.location, picked.name)
                                }
                            }
                            .setNegativeButton("Close", null)
                            .show()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showMultiStopDialog() {
        val opts = mutableListOf(
            "⛽ Add from POI (Fuel / Mosque / Rest Area)",
            "📍 Add from Favourites / Home / Work"
        )
        if (viaPoints.isNotEmpty()) {
            opts.add("🗑️ Remove All Stops (${viaPoints.size})")
        }
        val title = if (viaLabels.isEmpty()) "➕ Multi-Stop Touring Planner" else "Stops: ${viaLabels.joinToString(" → ")}"
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(opts.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showPoiCategoryDialog(addAsViaStop = true)
                    1 -> {
                        val saved = mutableListOf<SavedPlace>()
                        SavedPlacesManager.getHome(this)?.let { saved.add(it) }
                        SavedPlacesManager.getWork(this)?.let { saved.add(it) }
                        saved.addAll(SavedPlacesManager.getFavorites(this))
                        if (saved.isEmpty()) {
                            Toast.makeText(this, "No saved places yet", Toast.LENGTH_SHORT).show()
                        } else {
                            val names = saved.map { it.name }.toTypedArray()
                            AlertDialog.Builder(this)
                                .setTitle("Choose a Stop")
                                .setItems(names) { _, idx ->
                                    val sp = saved[idx]
                                    viaPoints.add(sp.toGeoPoint())
                                    viaLabels.add(sp.name)
                                    updateAddStopButtonUI()
                                    recalculatePreviewRoute()
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }
                    }
                    2 -> {
                        viaPoints.clear()
                        viaLabels.clear()
                        updateAddStopButtonUI()
                        recalculatePreviewRoute()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun updateAddStopButtonUI() {
        if (::btnAddStop.isInitialized) {
            btnAddStop.text = "➕ Stop (${viaPoints.size})"
        }
    }

    private fun toggleTripRecording() {
        if (!TripRecorder.isRecording) {
            autoRecordedThisNav = false
            TripRecorder.start()
            btnRecordTrip.text = "⏹️ Stop"
            btnRecordTrip.setTextColor(Color.parseColor("#00FF88"))
            Toast.makeText(this, "⏺️ Recording trip (3D report & GPX on)!", Toast.LENGTH_SHORT).show()
        } else {
            val defaultTitle = activeDestLabel.ifBlank {
                "Recording ${SimpleDateFormat("dd MMM HH:mm", Locale.ENGLISH).format(Date())}"
            }
            val modeLbl = activeRoute?.mode?.shortLabel ?: selectedMode.shortLabel
            val record = TripRecorder.buildTripRecord(defaultTitle, modeLbl)
            val summary = TripRecorder.stop()
            autoRecordedThisNav = false
            btnRecordTrip.text = "⏺️ Record"
            btnRecordTrip.setTextColor(Color.parseColor("#FF5252"))
            if (record != null && summary.pointCount >= 2) {
                TripHistoryManager.saveTrip(this, record)
                openTripReport(record.id, isDemo = false)
            } else {
                Toast.makeText(
                    this,
                    "Recording too short (${summary.pointCount} GPS points). Move more than 15 m for a 3D report.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showTripHistoryDialog() {
        val trips = TripHistoryManager.loadTrips(this)
        val items = mutableListOf<String>()
        val dateFmt = SimpleDateFormat("dd MMM HH:mm", Locale.ENGLISH)
        for (t in trips) {
            items.add("🏔️ ${t.title}\n    ${t.modeLabel} • ${formatDistance(t.distanceMeters)} • +${t.climbMeters} m • ${dateFmt.format(Date(t.endTimeMs))}")
        }
        items.add("✨ 3D Demo Preview (Mount Bromo Tour 18.4 km)")

        AlertDialog.Builder(this)
            .setTitle("📊 History & 3D Reports (${trips.size})")
            .setItems(items.toTypedArray()) { _, which ->
                if (which < trips.size) {
                    openTripReport(trips[which].id, isDemo = false)
                } else {
                    openTripReport(null, isDemo = true)
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun openTripReport(tripId: String?, isDemo: Boolean) {
        val i = Intent(this, TripReportActivity::class.java).apply {
            if (!tripId.isNullOrBlank()) putExtra(TripReportActivity.EXTRA_TRIP_ID, tripId)
            putExtra(TripReportActivity.EXTRA_DEMO_MODE, isDemo)
        }
        startActivity(i)
    }

    private fun finalizeTripAndOpenReportIfEligible(minDistMeters: Double, minPoints: Int) {
        if (!TripRecorder.isRecording) return
        val summary = TripRecorder.getSummary()
        val destTitle = activeDestLabel.ifBlank { "Amazfit Nav Trip" }
        val modeLbl = activeRoute?.mode?.shortLabel ?: selectedMode.shortLabel
        val record = if (summary.pointCount >= minPoints && summary.distanceMeters >= minDistMeters) {
            TripRecorder.buildTripRecord(destTitle, modeLbl)
        } else {
            null
        }
        TripRecorder.stop()
        autoRecordedThisNav = false
        runOnUiThread {
            btnRecordTrip.text = "⏺️ Record"
            btnRecordTrip.setTextColor(Color.parseColor("#FF5252"))
            if (record != null) {
                TripHistoryManager.saveTrip(this, record)
                openTripReport(record.id, isDemo = false)
            }
        }
    }

    private fun fetchAndShowDestinationWeather(dest: GeoPoint) {
        tvPreviewWeather.visibility = View.GONE
        thread {
            val summary = TouringServicesManager.fetchWeatherSummary(dest.latitude, dest.longitude)
            runOnUiThread {
                if (previewDest != dest || summary.isNullOrBlank()) return@runOnUiThread
                tvPreviewWeather.text = summary
                tvPreviewWeather.visibility = View.VISIBLE
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun refreshQuickPlacesUI() {
        val home = SavedPlacesManager.getHome(this)
        val work = SavedPlacesManager.getWork(this)
        val favCount = SavedPlacesManager.getFavorites(this).size
        btnQuickHome.text = if (home != null) "🏠 Home ✓" else "🏠 Home"
        btnQuickWork.text = if (work != null) "🏢 Work ✓" else "🏢 Work"
        btnQuickFavs.text = if (favCount > 0) "⭐ Favourites ($favCount)" else "⭐ Favourites"
    }

    private fun promptSetHomeOrWork(isHome: Boolean) {
        val title = if (isHome) "Home" else "Work"
        AlertDialog.Builder(this)
            .setTitle("$title Location Not Saved")
            .setMessage("You can save your current GPS position as $title, or search for an address and tap ☆.")
            .setPositiveButton("Save Current Position") { _, _ ->
                val place = SavedPlace(
                    name = title,
                    subtitle = "%.5f, %.5f".format(currentLocation.latitude, currentLocation.longitude),
                    lat = currentLocation.latitude,
                    lon = currentLocation.longitude
                )
                if (isHome) SavedPlacesManager.setHome(this, place) else SavedPlacesManager.setWork(this, place)
                refreshQuickPlacesUI()
                Toast.makeText(this, "$title location saved", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun promptEditHomeOrWork(isHome: Boolean) {
        val title = if (isHome) "Home" else "Work"
        val current = if (isHome) SavedPlacesManager.getHome(this) else SavedPlacesManager.getWork(this)
        val options = mutableListOf("Save Current GPS Position as $title")
        if (current != null) options.add("Delete $title Location")
        AlertDialog.Builder(this)
            .setTitle("Manage $title Location")
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0) {
                    val place = SavedPlace(
                        name = title,
                        subtitle = "%.5f, %.5f".format(currentLocation.latitude, currentLocation.longitude),
                        lat = currentLocation.latitude,
                        lon = currentLocation.longitude
                    )
                    if (isHome) SavedPlacesManager.setHome(this, place) else SavedPlacesManager.setWork(this, place)
                    refreshQuickPlacesUI()
                    Toast.makeText(this, "$title location updated", Toast.LENGTH_SHORT).show()
                } else {
                    if (isHome) SavedPlacesManager.setHome(this, null) else SavedPlacesManager.setWork(this, null)
                    refreshQuickPlacesUI()
                    Toast.makeText(this, "$title location deleted", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun showFavoritesDialog() {
        val favs = SavedPlacesManager.getFavorites(this)
        if (favs.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("⭐ Favourite Places")
                .setMessage("No favourite places saved yet.\n\nSearch for a place and tap ☆ in the route panel, or save your current position.")
                .setPositiveButton("+ Save This Position") { _, _ -> showSaveCurrentAsFavoriteDialog() }
                .setNegativeButton("Close", null)
                .show()
            return
        }
        val names = favs.map { "⭐ ${it.name}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("⭐ Favourite Places (${favs.size})")
            .setItems(names) { _, idx ->
                val chosen = favs[idx]
                openRoutePreview(chosen.toGeoPoint(), chosen.name)
            }
            .setPositiveButton("+ This Position") { _, _ -> showSaveCurrentAsFavoriteDialog() }
            .setNeutralButton("Delete...") { _, _ ->
                AlertDialog.Builder(this)
                    .setTitle("Choose a Favourite to Delete")
                    .setItems(names) { _, idx ->
                        SavedPlacesManager.removeFavorite(this, favs[idx].name)
                        refreshQuickPlacesUI()
                        updateSaveStarUI()
                        Toast.makeText(this, "${favs[idx].name} deleted", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showSaveCurrentAsFavoriteDialog() {
        val input = EditText(this).apply {
            hint = "Place name (e.g. Garage, Mall...)"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Save Current Position")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "Favourite" }
                SavedPlacesManager.addFavorite(
                    this,
                    SavedPlace(
                        name = name,
                        subtitle = "%.5f, %.5f".format(currentLocation.latitude, currentLocation.longitude),
                        lat = currentLocation.latitude,
                        lon = currentLocation.longitude
                    )
                )
                refreshQuickPlacesUI()
                Toast.makeText(this, "$name saved to Favourites", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSavePreviewPlaceDialog() {
        val dest = previewDest ?: return
        val label = previewLabel.ifBlank { "Selected location" }
        val alreadyFav = SavedPlacesManager.isFavorite(this, label)
        val options = arrayOf(
            if (alreadyFav) "🗑️ Remove from ⭐ Favourites" else "⭐ Save to Favourites",
            "🏠 Set as Home",
            "🏢 Set as Work"
        )
        AlertDialog.Builder(this)
            .setTitle("Save \"$label\"")
            .setItems(options) { _, which ->
                val place = SavedPlace(
                    name = label,
                    subtitle = "%.5f, %.5f".format(dest.latitude, dest.longitude),
                    lat = dest.latitude,
                    lon = dest.longitude
                )
                when (which) {
                    0 -> {
                        if (alreadyFav) {
                            SavedPlacesManager.removeFavorite(this, label)
                            Toast.makeText(this, "Removed from Favourites", Toast.LENGTH_SHORT).show()
                        } else {
                            SavedPlacesManager.addFavorite(this, place)
                            Toast.makeText(this, "Saved to Favourites ⭐", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        SavedPlacesManager.setHome(this, place)
                        Toast.makeText(this, "Home address saved 🏠", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        SavedPlacesManager.setWork(this, place)
                        Toast.makeText(this, "Work address saved 🏢", Toast.LENGTH_SHORT).show()
                    }
                }
                refreshQuickPlacesUI()
                updateSaveStarUI()
            }
            .show()
    }

    private fun updateSaveStarUI() {
        val label = previewLabel
        val isSaved = label.isNotBlank() && (
            SavedPlacesManager.isFavorite(this, label) ||
                SavedPlacesManager.getHome(this)?.name.equals(label, ignoreCase = true) ||
                SavedPlacesManager.getWork(this)?.name.equals(label, ignoreCase = true)
            )
        btnSavePlace.text = if (isSaved) "★" else "☆"
    }

    private fun setupActionButtons() {
        btnMapTheme.setOnClickListener {
            darkMapMode = !darkMapMode
            applyMapTheme()
            Toast.makeText(
                this,
                if (darkMapMode) "AMOLED dark map (phone & watch)" else "Light map (phone & watch)",
                Toast.LENGTH_SHORT
            ).show()
            pushPayload(active = isNavigating, forceMapRender = true)
        }

        btnCompassLock.setOnClickListener {
            setNorthUpLockedState(!northUpLocked, showToast = true)
        }

        btnTilt3D.setOnClickListener {
            is3DPerspectiveEnabled = !is3DPerspectiveEnabled
            if (is3DPerspectiveEnabled && northUpLocked) {
                northUpLocked = false
                SavedPlacesManager.setNorthUpLocked(this, false)
                updateCompassLockUI()
            }
            updateTilt3DButtonUI()
            applyPhone3DPerspective(is3DPerspectiveEnabled, animate = true)
            Toast.makeText(
                this,
                if (is3DPerspectiveEnabled) "🧊 Tilted 3D map on (phone & watch)" else "🗺️ Flat 2D map on (phone & watch)",
                Toast.LENGTH_SHORT
            ).show()
            pushPayload(active = isNavigating, forceMapRender = true)
        }

        findViewById<View>(R.id.btnMyLocation).setOnClickListener {
            requestPermissionsAndStart()
            mapView.controller.animateTo(currentLocation)
            mapView.controller.setZoom(17.0)
            if (!hasLocationFix) {
                Toast.makeText(this, "Waiting for GPS/network signal...", Toast.LENGTH_SHORT).show()
            }
        }

        btnSettings.setOnClickListener {
            showSettingsDialog()
        }

        findViewById<View>(R.id.btnGuide).setOnClickListener {
            showGuideDialog()
        }

        btnVoiceToggle.setOnClickListener {
            voiceEnabled = !voiceEnabled
            btnVoiceToggle.text = if (voiceEnabled) "🔊" else "🔇"
            Toast.makeText(this, if (voiceEnabled) "Voice guidance on" else "Voice muted", Toast.LENGTH_SHORT).show()
        }

        btnSavePlace.setOnClickListener {
            showSavePreviewPlaceDialog()
        }

        btnDownloadRouteOffline.setOnClickListener {
            val route = previewRoutes.getOrNull(selectedRouteIdx)
            if (route == null || route.geometry.isEmpty()) {
                Toast.makeText(this, "Wait for the route to finish calculating", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startOfflineDownloadDialog("Download Maps Along the Route") { onProgress ->
                NavMapRenderer.downloadOfflineRoute(route.geometry, onProgress = onProgress)
            }
        }

        findViewById<View>(R.id.btnClosePreview).setOnClickListener {
            closePreview()
        }

        findViewById<Button>(R.id.btnStartNav).setOnClickListener {
            startActiveNavigation()
        }

        findViewById<Button>(R.id.btnShowSteps).setOnClickListener {
            val route = previewRoutes.getOrNull(selectedRouteIdx) ?: return@setOnClickListener
            val items = route.steps.mapIndexed { idx, s ->
                "${idx + 1}. ${s.instruction} (${formatDistance(s.distanceMeters)})"
            }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Turn List (${route.mode.label})")
                .setItems(items, null)
                .setPositiveButton("Close", null)
                .show()
        }

        findViewById<Button>(R.id.btnStopNav).setOnClickListener {
            stopActiveNavigation()
        }

        btnHeadingBack.setOnClickListener {
            triggerHeadingBack(auto = false)
        }
    }

    private fun speedLimitLabel(setting: Int): String = when {
        setting < 0 -> "Automatic (road data)"
        setting == 0 -> "Off"
        else -> "$setting km/h"
    }

    private fun showSettingsDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }

        // 0. Smart Battery Saver: Auto Screen Off & Wake-on-Turn
        val tvBatteryTitle = TextView(this).apply {
            text = "🔋 Auto Screen Off (Saves Watch Battery)"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        val swAutoScreenOff = Switch(this).apply {
            text = "Turn screen off automatically, wake before turns"
            isChecked = SavedPlacesManager.isAutoScreenOffEnabled(this@MainActivity)
            setPadding(0, dp(4), 0, dp(2))
            setOnCheckedChangeListener { _, checked ->
                SavedPlacesManager.setAutoScreenOffEnabled(this@MainActivity, checked)
                pushPayload(active = isNavigating, forceMapRender = false)
                Toast.makeText(
                    this@MainActivity,
                    if (checked) "Auto Screen Off on: screen wakes before turns" else "Watch screen always on",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
        val tvBatteryHint = TextView(this).apply {
            text = "On straight stretches the watch screen dims or turns off to save battery. Near a turn (≤120 m), a waypoint or when heading back, it wakes and vibrates."
            textSize = 12f
            alpha = 0.78f
            setPadding(0, 0, 0, dp(12))
        }
        container.addView(tvBatteryTitle)
        container.addView(swAutoScreenOff)
        container.addView(tvBatteryHint)

        // 1. Speed limit row
        val tvSpeedTitle = TextView(this).apply {
            text = "🚨 Speed Limit Warning"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        val btnSpeedMode = Button(this).apply {
            text = "Limit: ${speedLimitLabel(SavedPlacesManager.getSpeedLimitSetting(this@MainActivity))}"
        }
        btnSpeedMode.setOnClickListener {
            val values = intArrayOf(-1, 40, 50, 60, 80, 100, 0)
            val labels = values.map { speedLimitLabel(it) }.toTypedArray()
            val currentIdx = values.indexOf(SavedPlacesManager.getSpeedLimitSetting(this)).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("Choose a Speed Limit")
                .setSingleChoiceItems(labels, currentIdx) { dlg, which ->
                    SavedPlacesManager.setSpeedLimitSetting(this, values[which])
                    btnSpeedMode.text = "Limit: ${speedLimitLabel(values[which])}"
                    pushPayload(active = isNavigating, forceMapRender = false)
                    dlg.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // 2. Huawei Watch (Fit 5 / Fit 3-4 / GT 3-6 / Watch 3-6) Wear Engine section
        val tvHuaweiTitle = TextView(this).apply {
            text = "⌚ Huawei Watch (Fit 5 / GT / Watch — Wear Engine)"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, dp(14), 0, dp(2))
        }
        val tvHuaweiStatus = TextView(this).apply {
            text = "Status: ${HuaweiWearBridge.getLastStatus()}"
            textSize = 12f
            alpha = 0.85f
            setPadding(0, 0, 0, dp(4))
        }
        val swHuawei = Switch(this).apply {
            text = "Turn on full-screen map for Huawei Watch"
            isChecked = SavedPlacesManager.isHuaweiEnabled(this@MainActivity)
            setPadding(0, dp(4), 0, dp(4))
            setOnCheckedChangeListener { _, checked ->
                SavedPlacesManager.setHuaweiEnabled(this@MainActivity, checked)
                if (checked) {
                    tvHuaweiStatus.text = "Status: Connecting to Huawei Health..."
                    HuaweiWearBridge.connectAndAuthorize(this@MainActivity) { _, msg ->
                        runOnUiThread {
                            tvHuaweiStatus.text = "Status: $msg"
                            refreshStatusLabels()
                        }
                    }
                } else {
                    HuaweiWearBridge.release()
                    tvHuaweiStatus.text = "Status: Off"
                    refreshStatusLabels()
                }
            }
        }
        val btnHuaweiConfig = Button(this).apply {
            text = "🔧 Set Package / Fingerprint & Connect Huawei"
        }

        // 3. Universal / Legacy Watch turn notifications toggle
        val swGtr1 = Switch(this).apply {
            text = "🔔 Universal Notifications (Redmi Watch / Mi Band / GTR 1)"
            isChecked = SavedPlacesManager.isGtr1NotifEnabled(this@MainActivity)
            setPadding(0, dp(14), 0, dp(4))
            setOnCheckedChangeListener { _, checked ->
                SavedPlacesManager.setGtr1NotifEnabled(this@MainActivity, checked)
                if (checked) {
                    Toast.makeText(
                        this@MainActivity,
                        "On! Allow 'Amazfit Nav' in Mi Fitness / Zepp / Huawei Health → App Notifications",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
        val tvGtr1Hint = TextView(this).apply {
            text = "Sends turn, ETA, remaining distance, elevation and waypoint notifications to Redmi Watch 3 Active, Mi Band, Amazfit GTR 1/2, Garmin, etc."
            textSize = 12f
            alpha = 0.78f
            setPadding(0, 0, 0, dp(14))
        }

        // 4. Offline Maps cache section
        val (tileCount, sizeMb) = NavMapRenderer.getOfflineCacheStats()
        val tvOfflineTitle = TextView(this).apply {
            text = "📥 Offline Maps (Phone, Amazfit & Huawei)"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        val tvOfflineStats = TextView(this).apply {
            text = String.format(Locale.US, "Saved: %d tiles (%.1f MB) — shared by phone & watch", tileCount, sizeMb)
            textSize = 12f
            setPadding(0, dp(4), 0, dp(8))
        }
        val btnDownloadArea = Button(this).apply {
            text = "📥 Download Nearby Area (3.5 km radius)"
        }
        val btnClearCache = Button(this).apply {
            text = "🗑️ Clear Offline Map Cache"
        }

        container.addView(tvSpeedTitle)
        container.addView(btnSpeedMode)
        container.addView(tvHuaweiTitle)
        container.addView(tvHuaweiStatus)
        container.addView(swHuawei)
        container.addView(btnHuaweiConfig)
        container.addView(swGtr1)
        container.addView(tvGtr1Hint)
        container.addView(tvOfflineTitle)
        container.addView(tvOfflineStats)
        container.addView(btnDownloadArea)
        container.addView(btnClearCache)

        val scroll = ScrollView(this).apply { addView(container) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("⚙️ Settings & Offline Maps")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .create()

        btnHuaweiConfig.setOnClickListener {
            showHuaweiConfigDialog {
                tvHuaweiStatus.text = "Status: ${HuaweiWearBridge.getLastStatus()}"
                swHuawei.isChecked = SavedPlacesManager.isHuaweiEnabled(this)
                refreshStatusLabels()
            }
        }

        btnDownloadArea.setOnClickListener {
            dialog.dismiss()
            val center = GeoPoint(mapView.mapCenter.latitude, mapView.mapCenter.longitude)
            startOfflineDownloadDialog("Downloading Nearby Area (3.5 km)") { onProgress ->
                NavMapRenderer.downloadOfflineArea(center, radiusKm = 3.5, onProgress = onProgress)
            }
        }

        btnClearCache.setOnClickListener {
            NavMapRenderer.clearOfflineCache()
            mapView.tileProvider.clearTileCache()
            tvOfflineStats.text = "Saved: 0 tiles (0.0 MB) — cache cleared"
            Toast.makeText(this, "Offline map cache cleared", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    private fun showHuaweiConfigDialog(onUpdated: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }
        val tvPkg = TextView(this).apply { text = "Huawei watch app bundle / package name:" }
        val etPkg = EditText(this).apply {
            setText(SavedPlacesManager.getHuaweiWatchPkg(this@MainActivity))
            hint = "id.amazfit.navcompanion"
            setSingleLine(true)
        }
        val tvFp = TextView(this).apply {
            text = "Fingerprint (Lite Wearable) or App ID (HarmonyOS 5+):"
            setPadding(0, dp(10), 0, 0)
        }
        val etFp = EditText(this).apply {
            setText(SavedPlacesManager.getHuaweiWatchFingerprint(this@MainActivity))
            hint = "Paste the fingerprint / App ID from AppGallery Connect"
        }
        val tvNote = TextView(this).apply {
            text = "Make sure Huawei Health is connected to the watch (Fit 5 / GT / Watch) and the watch app is installed from DevEco Studio."
            textSize = 12f
            alpha = 0.78f
            setPadding(0, dp(8), 0, 0)
        }
        box.addView(tvPkg)
        box.addView(etPkg)
        box.addView(tvFp)
        box.addView(etFp)
        box.addView(tvNote)

        AlertDialog.Builder(this)
            .setTitle("⌚ Huawei Watch Setup")
            .setView(box)
            .setPositiveButton("Save & Connect") { _, _ ->
                SavedPlacesManager.setHuaweiWatchPkg(this, etPkg.text.toString())
                SavedPlacesManager.setHuaweiWatchFingerprint(this, etFp.text.toString())
                SavedPlacesManager.setHuaweiEnabled(this, true)
                HuaweiWearBridge.connectAndAuthorize(this) { _, msg ->
                    runOnUiThread {
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                        onUpdated()
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun startOfflineDownloadDialog(
        title: String,
        task: ((Int, Int) -> Unit) -> Pair<Int, Int>
    ) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        val tvProg = TextView(this).apply {
            text = "Preparing offline map list..."
            textSize = 14f
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            setPadding(0, dp(10), 0, dp(6))
        }
        box.addView(tvProg)
        box.addView(bar)

        val dlg = AlertDialog.Builder(this)
            .setTitle(title)
            .setView(box)
            .setCancelable(false)
            .setNegativeButton("Cancel") { _, _ ->
                NavMapRenderer.cancelOfflineDownload()
            }
            .create()
        dlg.show()

        thread(isDaemon = true, name = "OfflineTileDownloader") {
            val (ok, total) = task { done, tot ->
                runOnUiThread {
                    if (!isFinishing && dlg.isShowing) {
                        val pct = if (tot > 0) (done * 100 / tot) else 0
                        bar.progress = pct
                        tvProg.text = "Downloading $done / $tot tiles ($pct%)..."
                    }
                }
            }
            runOnUiThread {
                if (dlg.isShowing) dlg.dismiss()
                mapView.invalidate()
                Toast.makeText(
                    this,
                    "Offline map ready: $ok / $total tiles saved (phone & watch)",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun fetchAutocomplete(query: String) {
        val seq = ++searchRequestSeq
        thread {
            val bias = if (hasLocationFix) currentLocation else null
            val list = OsmRouter.searchSuggestions(query, bias, limit = 6)
            runOnUiThread {
                if (seq != searchRequestSeq || isNavigating) return@runOnUiThread
                suggestions.clear()
                suggestions.addAll(list)
                suggestionAdapter.notifyDataSetChanged()
                lvSuggestions.visibility = if (suggestions.isNotEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun handleIncomingMapsIntent(intent: Intent?) {
        if (intent == null) return
        val raw = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return

        if (GoogleMapsLinkResolver.looksLikeMapsInput(raw)) {
            resolveAndOpenMapsLink(raw)
        }
    }

    private fun resolveAndOpenMapsLink(rawText: String) {
        Toast.makeText(this, "Opening Google Maps link...", Toast.LENGTH_SHORT).show()
        thread {
            val resolved = GoogleMapsLinkResolver.resolve(rawText)
            runOnUiThread {
                if (resolved == null) {
                    Toast.makeText(this, "The Maps link has no valid coordinates", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                if (resolved.location != null) {
                    etSearch.setText(resolved.label)
                    lvSuggestions.visibility = View.GONE
                    openRoutePreview(resolved.location, resolved.label)
                } else if (!resolved.fallbackQuery.isNullOrBlank()) {
                    etSearch.setText(resolved.fallbackQuery)
                    executeDirectSearch()
                }
            }
        }
    }

    private fun startVoiceDestinationSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a destination (e.g. railway station / petrol pump)")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Voice search is not available on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareEmergencyLocationAndMdpl() {
        if (!hasLocationFix) {
            Toast.makeText(this, "Waiting for the phone's GPS signal...", Toast.LENGTH_SHORT).show()
            return
        }
        val lat = String.format("%.6f", currentLocation.latitude)
        val lon = String.format("%.6f", currentLocation.longitude)
        val mdplStr = if (!currentAltitudeM.isNaN()) "${currentAltitudeM.roundToInt()} m above sea level" else "Unavailable"
        val destLine = if (isNavigating && activeDestLabel.isNotBlank()) "\n🧭 Active route: $activeDestLabel" else ""
        val msg = buildString {
            append("📍 MY LOCATION (Amazfit Nav)\n")
            append("Coordinates: $lat, $lon\n")
            append("⛰️ Altitude: $mdplStr\n")
            append("🏍️ Speed: $currentSpeedKmh km/h")
            append(destLine)
            append("\n🗺️ Open in Maps:\nhttps://maps.google.com/?q=$lat,$lon")
        }
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, msg)
        }
        startActivity(Intent.createChooser(share, "Share location & altitude"))
    }

    private fun executeDirectSearch() {
        hideKeyboard()
        val q = etSearch.text.toString().trim()
        if (q.isEmpty()) {
            Toast.makeText(this, "Type a destination first", Toast.LENGTH_SHORT).show()
            return
        }
        if (GoogleMapsLinkResolver.looksLikeMapsInput(q)) {
            resolveAndOpenMapsLink(q)
            return
        }
        if (suggestions.isNotEmpty()) {
            val first = suggestions[0]
            lvSuggestions.visibility = View.GONE
            saveRecentPlace(first)
            openRoutePreview(first.location, first.name)
            return
        }
        Toast.makeText(this, "Searching \"$q\"...", Toast.LENGTH_SHORT).show()
        thread {
            val bias = if (hasLocationFix) currentLocation else null
            val list = OsmRouter.searchSuggestions(q, bias, limit = 5)
            runOnUiThread {
                if (list.isEmpty()) {
                    Toast.makeText(this, "\"$q\" not found", Toast.LENGTH_SHORT).show()
                } else {
                    lvSuggestions.visibility = View.GONE
                    val first = list[0]
                    saveRecentPlace(first)
                    openRoutePreview(first.location, first.name)
                }
            }
        }
    }

    private fun openRoutePreview(dest: GeoPoint, label: String) {
        viaPoints.clear()
        viaLabels.clear()
        updateAddStopButtonUI()
        previewDest = dest
        previewLabel = label
        tvPreviewTitle.text = label
        updateSaveStarUI()
        tvPreviewSummary.text = "Calculating route (${selectedMode.label})..."
        tvPreviewNote.text = if (selectedMode == VehicleMode.MOTORCYCLE) "Avoiding expressways" else "Finding the best route..."
        altRoutesContainer.removeAllViews()
        idleBottomBar.visibility = View.GONE
        routePreviewSheet.visibility = View.VISIBLE
        recalculatePreviewRoute()
        fetchAndShowDestinationWeather(dest)
    }

    private fun recalculatePreviewRoute() {
        val dest = previewDest ?: return
        val mode = selectedMode
        val noTolls = avoidTolls || mode == VehicleMode.MOTORCYCLE
        val stopsCopy = viaPoints.toList()
        val stopNamesCopy = viaLabels.toList()
        tvPreviewSummary.text = "Calculating ${mode.label} route..."
        thread {
            val rawRoutes = OsmRouter.fetchRoutes(currentLocation, dest, mode, noTolls, stopsCopy)
            // Enrich primary route with real terrain elevation profile + multi-stop waypoints
            val routes = if (rawRoutes.isNotEmpty()) {
                val baseEnriched = GpxAndElevationManager.enrichRouteWithElevation(rawRoutes.first())
                val enrichedFirst = if (stopsCopy.isNotEmpty()) {
                    val stopWps = stopsCopy.mapIndexed { idx, pt ->
                        val (si, _) = OsmRouter.findClosestPoint(pt, baseEnriched.geometry)
                        RouteWaypoint(
                            name = stopNamesCopy.getOrElse(idx) { "Stop ${idx + 1}" },
                            location = pt,
                            elevationM = baseEnriched.elevations.getOrElse(si) { Double.NaN },
                            shapeIndex = si
                        )
                    }.sortedBy { it.shapeIndex }
                    baseEnriched.copy(waypoints = (stopWps + baseEnriched.waypoints).sortedBy { it.shapeIndex })
                } else {
                    baseEnriched
                }
                listOf(enrichedFirst) + rawRoutes.drop(1)
            } else {
                emptyList()
            }
            runOnUiThread {
                if (previewDest != dest) return@runOnUiThread
                if (routes.isEmpty()) {
                    tvPreviewSummary.text = "Route not found"
                    tvPreviewNote.text = "Try another destination or vehicle type"
                    clearRouteOverlays()
                    return@runOnUiThread
                }
                previewRoutes = routes
                selectedRouteIdx = 0
                renderPreviewRoutesOnMap()
                updatePreviewSummaryUI()
            }
        }
    }

    private fun renderPreviewRoutesOnMap() {
        clearRouteOverlays()
        val dest = previewDest ?: return

        // Draw alternate routes first in muted gray, then selected route on top in bright cyan/blue
        previewRoutes.forEachIndexed { index, r ->
            if (index != selectedRouteIdx) {
                val line = Polyline().apply {
                    setPoints(r.geometry)
                    outlinePaint.color = Color.parseColor("#627D98")
                    outlinePaint.strokeWidth = 9f
                }
                routeLines.add(line)
                mapView.overlays.add(line)
            }
        }
        previewRoutes.getOrNull(selectedRouteIdx)?.let { selected ->
            val line = Polyline().apply {
                setPoints(selected.geometry)
                outlinePaint.color = if (darkMapMode) Color.parseColor("#00E5FF") else Color.parseColor("#1A73E8")
                outlinePaint.strokeWidth = 13f
            }
            routeLines.add(line)
            mapView.overlays.add(line)

            // Draw waypoint markers (e.g. Summit, Pos 1, Start)
            for (wp in selected.waypoints) {
                val m = Marker(mapView).apply {
                    position = wp.location
                    title = if (!wp.elevationM.isNaN()) "${wp.name} (${wp.elevationM.roundToInt()} m)" else wp.name
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
                waypointMarkers.add(m)
                mapView.overlays.add(m)
            }

            if (selected.geometry.size >= 2) {
                val box = BoundingBox.fromGeoPoints(selected.geometry)
                mapView.zoomToBoundingBox(box, true, 160)
            }
        }

        destMarker?.let { mapView.overlays.remove(it) }
        destMarker = Marker(mapView).apply {
            position = dest
            title = previewLabel
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        mapView.overlays.add(destMarker)
        mapView.invalidate()
    }

    private fun updatePreviewSummaryUI() {
        val route = previewRoutes.getOrNull(selectedRouteIdx) ?: return
        val etaStr = formatDuration(route.totalDurationSeconds)
        val distStr = formatDistance(route.totalDistanceMeters)
        val arrivalStr = formatArrivalClock(route.totalDurationSeconds)
        val elevInfo = GpxAndElevationManager.computeElevationAhead(route, 0)
        val climbSuffix = if (elevInfo.hasElevation && elevInfo.climbAheadM > 5) "  •  ↑${elevInfo.climbAheadM}m" else ""
        tvPreviewSummary.text = "$etaStr  •  $distStr$climbSuffix  (Arrive $arrivalStr)"

        val modeHint = when (route.mode) {
            VehicleMode.MOTORCYCLE -> "Motorbike route (avoids expressways)"
            VehicleMode.CAR -> if (avoidTolls) "Car route (avoid tolls)" else "Car route (main roads/tolls)"
            VehicleMode.BIKE -> "Cycling (quiet roads + ClimbPro)"
            VehicleMode.WALK -> "Walking route (footpaths)"
            VehicleMode.HIKE -> "Hiking & Trail (elevation + waypoints + heading back)"
            VehicleMode.BUS -> "Bus corridor / main roads"
        }
        val wpNote = if (route.waypoints.isNotEmpty()) " • ${route.waypoints.size} waypoint" else ""
        tvPreviewNote.text = "$modeHint • ${route.engineUsed}$wpNote"

        altRoutesContainer.removeAllViews()
        if (previewRoutes.size > 1) {
            previewRoutes.forEachIndexed { idx, r ->
                val chip = TextView(this).apply {
                    text = "Route ${idx + 1} (${formatDuration(r.totalDurationSeconds)})"
                    textSize = 11f
                    setPadding(dp(10), dp(5), dp(10), dp(5))
                    val isSel = idx == selectedRouteIdx
                    setBackgroundResource(if (isSel) R.drawable.bg_chip_active else R.drawable.bg_chip_idle)
                    setTextColor(if (isSel) Color.parseColor("#0B0F14") else Color.parseColor("#D9E2EC"))
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    if (idx > 0) lp.marginStart = dp(6)
                    layoutParams = lp
                    setOnClickListener {
                        selectedRouteIdx = idx
                        renderPreviewRoutesOnMap()
                        updatePreviewSummaryUI()
                    }
                }
                altRoutesContainer.addView(chip)
            }
        }
    }

    private fun closePreview() {
        viaPoints.clear()
        viaLabels.clear()
        updateAddStopButtonUI()
        tvPreviewWeather.visibility = View.GONE
        previewDest = null
        previewRoutes = emptyList()
        clearRouteOverlays()
        destMarker?.let { mapView.overlays.remove(it) }
        destMarker = null
        mapView.invalidate()
        routePreviewSheet.visibility = View.GONE
        idleBottomBar.visibility = View.VISIBLE
    }

    private fun startActiveNavigation() {
        val route = previewRoutes.getOrNull(selectedRouteIdx) ?: return
        val dest = previewDest ?: return

        activeRoute = route
        activeDestination = dest
        activeDestLabel = previewLabel
        currentStepIndex = 0
        isNavigating = true
        lastSpokenKey = ""
        lastGtr1Key = ""
        maxRouteProgressMeters = 0.0
        reverseMotionStreak = 0
        lastClosestRouteIdx = 0
        isHeadingBackMode = route.isHeadingBack
        lastTurnStepIdx = -1
        currentStepInitialDist = 200.0
        hasShownArrivalReport = false
        if (!TripRecorder.isRecording) {
            TripRecorder.start()
            autoRecordedThisNav = true
            btnRecordTrip.text = "⏹️ Stop"
            btnRecordTrip.setTextColor(Color.parseColor("#00FF88"))
        }
        btnHeadingBack.text = if (isHeadingBackMode) "↩️ Back ✓" else "🔄 Back"

        searchCard.visibility = View.GONE
        quickPlacesBar.visibility = View.GONE
        lvSuggestions.visibility = View.GONE
        routePreviewSheet.visibility = View.GONE
        idleBottomBar.visibility = View.GONE
        navTopBanner.visibility = View.VISIBLE
        activeNavBottomBar.visibility = View.VISIBLE

        renderPreviewRoutesOnMap()
        mapView.controller.setZoom(17.5)
        mapView.controller.animateTo(currentLocation)
        applyPhone3DPerspective(is3DPerspectiveEnabled && !northUpLocked, animate = true)

        startNavServiceSafely("Navigating (${route.mode.shortLabel}) to $activeDestLabel")
        speak("Starting ${route.mode.label} navigation to $activeDestLabel")
        pushPayload(active = true, forceMapRender = true)
    }

    private fun triggerHeadingBack(auto: Boolean) {
        val route = activeRoute ?: return
        if (isHeadingBackMode) {
            if (!auto) {
                Toast.makeText(this, "Already heading back to the start", Toast.LENGTH_SHORT).show()
            }
            return
        }
        val (closestIdx, _) = OsmRouter.findClosestPoint(currentLocation, route.geometry)
        if (closestIdx < 2) {
            if (!auto) {
                runOnUiThread {
                    Toast.makeText(this, "You are still near the start point", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        val reversed = GpxAndElevationManager.buildHeadingBackRoute(route, closestIdx)
        activeRoute = reversed
        activeDestination = reversed.geometry.last()
        activeDestLabel = "Start"
        previewRoutes = listOf(reversed)
        selectedRouteIdx = 0
        currentStepIndex = 0
        isHeadingBackMode = true
        maxRouteProgressMeters = 0.0
        reverseMotionStreak = 0
        lastClosestRouteIdx = 0
        lastTurnStepIdx = -1
        lastWakeAlertMs = System.currentTimeMillis()

        runOnUiThread {
            btnHeadingBack.text = "↩️ Back ✓"
            renderPreviewRoutesOnMap()
            Toast.makeText(
                this,
                if (auto) "↩️ Turn-around detected — guiding you back to the start" else "↩️ Heading back — guiding you to the start",
                Toast.LENGTH_LONG
            ).show()
        }
        speak("Heading back, guiding you to the starting point")
        sendGtr1Notification("[U] HEADING BACK", "Guiding you back to the start")
        pushPayload(active = true, forceMapRender = true)
    }

    private fun stopActiveNavigation() {
        if (autoRecordedThisNav && TripRecorder.isRecording && !hasShownArrivalReport) {
            hasShownArrivalReport = true
            finalizeTripAndOpenReportIfEligible(minDistMeters = 150.0, minPoints = 5)
        }
        isNavigating = false
        activeRoute = null
        activeDestination = null
        activeDestLabel = ""
        isHeadingBackMode = false
        maxRouteProgressMeters = 0.0
        reverseMotionStreak = 0
        viaPoints.clear()
        viaLabels.clear()
        updateAddStopButtonUI()
        tvPreviewWeather.visibility = View.GONE
        previewDest = null
        previewRoutes = emptyList()
        clearRouteOverlays()
        destMarker?.let { mapView.overlays.remove(it) }
        destMarker = null
        mapView.mapOrientation = 0f
        applyPhone3DPerspective(false, animate = true)
        mapView.invalidate()

        navTopBanner.visibility = View.GONE
        tvPhoneSpeedLimit.visibility = View.GONE
        activeNavBottomBar.visibility = View.GONE
        routePreviewSheet.visibility = View.GONE
        searchCard.visibility = View.VISIBLE
        quickPlacesBar.visibility = View.VISIBLE
        idleBottomBar.visibility = View.VISIBLE

        pushPayload(active = false, forceMapRender = true)
        NavForegroundService.stop(this)
        NavLocalServer.start()
        refreshStatusLabels()
    }

    private fun clearRouteOverlays() {
        for (line in routeLines) {
            mapView.overlays.remove(line)
        }
        routeLines.clear()
        for (m in waypointMarkers) {
            mapView.overlays.remove(m)
        }
        waypointMarkers.clear()
    }

    override fun onLocationChanged(location: Location) {
        TripRecorder.onLocation(location)
        val firstFix = !hasLocationFix
        hasLocationFix = true
        currentLocation = GeoPoint(location.latitude, location.longitude)
        if (location.hasAltitude()) {
            currentAltitudeM = location.altitude
        }
        val speedMs = if (location.hasSpeed()) location.speed else 0f
        currentSpeedMs = speedMs
        currentSpeedKmh = (speedMs * 3.6).toInt()
        if (location.hasBearing() && speedMs >= 1.2f) {
            currentHeading = location.bearing.toDouble()
            hasValidBearing = true
        }

        userMarker?.position = currentLocation
        if (firstFix || isNavigating) {
            mapView.controller.animateTo(currentLocation)
        }
        if (firstFix && !isNavigating && previewDest == null) {
            mapView.controller.setZoom(16.5)
        }
        mapView.invalidate()

        pushPayload(active = isNavigating, forceMapRender = firstFix)
        refreshStatusLabels()
    }

    private fun computeSpeedLimitKmh(route: RouteResult, currentStep: NavStep): Int {
        val setting = SavedPlacesManager.getSpeedLimitSetting(this)
        if (setting == 0) return 0
        if (setting > 0) return setting
        if (route.mode == VehicleMode.WALK || route.mode == VehicleMode.HIKE || route.mode == VehicleMode.BIKE) return 0

        if (currentStep.durationSeconds >= 3.0 && currentStep.distanceMeters >= 30.0) {
            val estKmh = (currentStep.distanceMeters / currentStep.durationSeconds) * 3.6
            val rounded = ((estKmh / 10.0).roundToInt() * 10).coerceIn(40, 100)
            return if (route.mode == VehicleMode.MOTORCYCLE) rounded.coerceAtMost(80) else rounded
        }
        return when (route.mode) {
            VehicleMode.MOTORCYCLE, VehicleMode.BUS -> 60
            VehicleMode.CAR -> 80
            VehicleMode.WALK, VehicleMode.HIKE, VehicleMode.BIKE -> 0
        }
    }

    private fun formatPaceMinPerKm(speedMs: Float): String {
        if (speedMs < 0.35f) return "--:--"
        val secPerKm = (1000.0 / speedMs).roundToInt().coerceIn(120, 3599)
        val m = secPerKm / 60
        val s = secPerKm % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun pushPayload(active: Boolean, forceMapRender: Boolean = false, skipMapRender: Boolean = false) {
        val route = activeRoute
        val autoScreenOff = SavedPlacesManager.isAutoScreenOffEnabled(this)
        if (!active || route == null || route.steps.isEmpty()) {
            val idleLimit = SavedPlacesManager.getSpeedLimitSetting(this).coerceAtLeast(0)
            val idleOverspeed = idleLimit > 0 && currentSpeedKmh > idleLimit + 2
            val json = JSONObject().apply {
                put("active", false)
                put("maneuver", "straight")
                put("distanceToTurn", 0)
                put("turnProgress", 0)
                put("totalDistance", 0)
                put("etaSeconds", 0)
                put("speedKmh", currentSpeedKmh)
                put("paceText", formatPaceMinPerKm(currentSpeedMs))
                put("speedLimit", idleLimit)
                put("overspeed", idleOverspeed)
                put("streetName", "")
                put("nextStreet", "")
                put("vehicle", selectedMode.shortLabel)
                put("arrivalTime", "")
                put("zoom", watchZoom)
                put("heading", if (hasCompassHeading && currentSpeedMs < 1.5f) compassHeadingDeg else currentHeading)
                put("northUp", northUpLocked)
                put("trailMode", selectedMode == VehicleMode.HIKE || selectedMode == VehicleMode.BIKE)
                put("headingBack", false)
                put("offRoute", false)
                put("offRouteDist", 0)
                put("autoScreenOff", autoScreenOff)
                put("wakeAlert", false)
                put("nextWpName", "")
                put("nextWpDist", 0)
                put("nextWpClimb", 0)
                put("climbAhead", 0)
                put("descentAhead", 0)
                put("hasElevation", false)
                put("elevBins", JSONArray())
                put("mapSeq", NavLocalServer.getMapSeq())
                put("routePoints", JSONArray())
            }
            NavLocalServer.updatePayload(json.toString())
            HuaweiWearBridge.sendNavTelemetry(this, json)
            val idleHdg = if (hasCompassHeading && currentSpeedMs < 1.5f) compassHeadingDeg else currentHeading
            if (!skipMapRender && (forceMapRender || NavLocalServer.getMapSeq() == 0)) {
                maybeRenderMapImage(currentLocation, idleHdg, null, null, false, force = true)
            }
            return
        }

        val (closestIdx, distToRoute) = OsmRouter.findClosestPoint(currentLocation, route.geometry)
        val dest = activeDestination
        val now = System.currentTimeMillis()
        val isGpxTrail = route.engineUsed == "GPX Trail"
        if (!isGpxTrail && distToRoute > 65.0 && dest != null && (now - lastRerouteMs) > 10000L) {
            lastRerouteMs = now
            rerouteActive(dest)
            return
        }

        val traveled = route.cumulativeMeters.getOrElse(closestIdx) { 0.0 }
        if (traveled > maxRouteProgressMeters) {
            maxRouteProgressMeters = traveled
        }

        // Auto "Heading Back" detection for Hiking / Walk trails when user turns around and walks back > 45m
        if (!isHeadingBackMode && (route.mode == VehicleMode.HIKE || route.mode == VehicleMode.WALK) &&
            maxRouteProgressMeters >= 85.0 && route.geometry.size >= 4
        ) {
            val nextV = (closestIdx + 1).coerceAtMost(route.geometry.lastIndex)
            val forwardBearing = if (nextV > closestIdx) {
                OsmRouter.bearingDegrees(route.geometry[closestIdx], route.geometry[nextV])
            } else currentHeading
            val rawAng = abs(currentHeading - forwardBearing) % 360.0
            val angDiff = if (rawAng > 180.0) 360.0 - rawAng else rawAng
            val backedUpDist = maxRouteProgressMeters - traveled

            if (backedUpDist >= 45.0 && (!hasValidBearing || angDiff >= 120.0) && closestIdx < lastClosestRouteIdx) {
                reverseMotionStreak++
                if (reverseMotionStreak >= 2) {
                    triggerHeadingBack(auto = true)
                    return
                }
            } else if (closestIdx > lastClosestRouteIdx) {
                reverseMotionStreak = 0
            }
        }
        lastClosestRouteIdx = closestIdx

        // Advance step robustly using both polyline progress & physical proximity
        for (idx in (route.steps.size - 1) downTo (currentStepIndex + 1)) {
            val step = route.steps[idx]
            if (closestIdx >= step.shapeIndex || currentLocation.distanceToAsDouble(step.location) < 30.0) {
                currentStepIndex = idx
                break
            }
        }

        val currentStep = route.steps[currentStepIndex]
        val nextStep = route.steps.getOrNull(currentStepIndex + 1) ?: currentStep

        // Accurate single-ruler polyline distance to next turn
        val nextStepCum = route.cumulativeMeters.getOrElse(nextStep.shapeIndex) { traveled }
        val polyDistToTurn = (nextStepCum - traveled).coerceAtLeast(0.0)
        val directDist = currentLocation.distanceToAsDouble(nextStep.location)
        val distToTurn = if (polyDistToTurn > 1.0) polyDistToTurn else directDist

        // Track yellow turn progress bar (0..100%)
        if (currentStepIndex != lastTurnStepIdx) {
            lastTurnStepIdx = currentStepIndex
            currentStepInitialDist = distToTurn.coerceAtLeast(60.0)
        }
        val turnProgress = (100.0 * (1.0 - (distToTurn / currentStepInitialDist.coerceAtLeast(1.0))))
            .roundToInt().coerceIn(5, 100)

        val totalGeomDist = route.cumulativeMeters.lastOrNull() ?: route.totalDistanceMeters
        val remainingDist = (totalGeomDist - traveled).coerceAtLeast(directDist)
        val progressRatio = if (totalGeomDist > 1.0) (remainingDist / totalGeomDist).coerceIn(0.0, 1.0) else 0.0
        val remainingTime = route.totalDurationSeconds * progressRatio

        var effectiveHeading = when {
            hasCompassHeading && (currentSpeedMs < 1.5f || route.mode == VehicleMode.HIKE || route.mode == VehicleMode.WALK) -> compassHeadingDeg
            hasValidBearing -> currentHeading
            hasCompassHeading -> compassHeadingDeg
            else -> currentHeading
        }
        if (!hasValidBearing && !hasCompassHeading && route.geometry.size >= 2) {
            val nextVertexIdx = (closestIdx + 1).coerceAtMost(route.geometry.lastIndex)
            if (nextVertexIdx > closestIdx) {
                effectiveHeading = OsmRouter.bearingDegrees(
                    route.geometry[closestIdx],
                    route.geometry[nextVertexIdx]
                )
            }
        }

        val speedLimitKmh = computeSpeedLimitKmh(route, currentStep)
        val overspeed = speedLimitKmh > 0 && currentSpeedKmh > speedLimitKmh + 2

        if (overspeed) {
            if (now - lastOverspeedSpeakMs > 20000L) {
                lastOverspeedSpeakMs = now
                speak("Caution, you are over the $speedLimitKmh kilometres per hour limit")
            }
            if (now - lastGtr1OverspeedMs > 30000L) {
                lastGtr1OverspeedMs = now
                sendGtr1Notification(
                    "[!] Limit $speedLimitKmh km/h",
                    "Speed $currentSpeedKmh km/h - slow down!"
                )
            }
        }

        val elevInfo = GpxAndElevationManager.computeElevationAhead(route, closestIdx)
        val nextWp = GpxAndElevationManager.computeNextWaypoint(route, closestIdx)
        val isTrailMode = route.mode == VehicleMode.HIKE || route.mode == VehicleMode.WALK ||
            route.mode == VehicleMode.BIKE || isHeadingBackMode

        // Off-Route Alert for offline GPX trails (when > 55m away from polyline)
        val isOffRoute = isGpxTrail && distToRoute > 55.0
        val offRouteDistM = if (isOffRoute) distToRoute.roundToInt() else 0
        if (isOffRoute && (now - lastOffRouteSpeakMs) > 25000L) {
            lastOffRouteSpeakMs = now
            speak("Caution, you are $offRouteDistM metres off route")
            sendGtr1Notification("[!] OFF ROUTE", "You are $offRouteDistM m off the GPX track")
        }

        // v5.2.5 Sharp Curve, Hairpin & Extreme Descent/Climb Safety Analyzer
        val hazardAhead = if (!isOffRoute && !isHeadingBackMode) {
            RouteHazardAnalyzer.analyzeAhead(route, closestIdx)
        } else null
        if (hazardAhead != null) {
            val cooldownOk = (now - lastHazardSpeakMs) > 25000L ||
                (hazardAhead.type != lastHazardType && (now - lastHazardSpeakMs) > 10000L)
            if (cooldownOk) {
                lastHazardSpeakMs = now
                lastHazardType = hazardAhead.type
                speak(hazardAhead.speechText)
                sendGtr1Notification(hazardAhead.shortTitle, hazardAhead.speechText)
            }
        }

        // Smart Wake-on-Turn alert for Auto Screen-Off battery saver mode:
        val isTurnManeuver = nextStep.maneuver != "straight" && nextStep.maneuver != "idle"
        val wakeForTurn = (distToTurn <= 120.0 && isTurnManeuver) || distToTurn <= 40.0
        val wakeForWaypoint = nextWp != null && nextWp.distanceM <= 80
        val wakeForHeadingBack = isHeadingBackMode && (now - lastWakeAlertMs < 12000L)
        val wakeAlert = wakeForTurn || wakeForWaypoint || overspeed || wakeForHeadingBack || isOffRoute || (hazardAhead != null)

        val maneuver = when {
            isOffRoute -> "uturn"
            isHeadingBackMode && (now - lastWakeAlertMs < 12000L) -> "uturn"
            else -> nextStep.maneuver
        }
        val displayStreet = when {
            isOffRoute -> "Off route (${offRouteDistM}m)"
            isHeadingBackMode && (now - lastWakeAlertMs < 12000L) -> "Heading back"
            hazardAhead != null -> hazardAhead.shortTitle
            else -> nextStep.streetName.ifBlank { nextStep.instruction }
        }
        val arrivalStr = formatArrivalClock(remainingTime)
        val miniMapPoints = OsmRouter.projectNearbyRoutePoints(
            userPos = currentLocation,
            headingDeg = effectiveHeading,
            route = route.geometry
        )

        val json = JSONObject().apply {
            put("active", true)
            put("maneuver", maneuver)
            put("distanceToTurn", distToTurn.toInt())
            put("turnProgress", turnProgress)
            put("totalDistance", remainingDist.toInt())
            put("etaSeconds", remainingTime.toInt())
            put("speedKmh", currentSpeedKmh)
            put("paceText", formatPaceMinPerKm(currentSpeedMs))
            put("speedLimit", speedLimitKmh)
            put("overspeed", overspeed)
            put("streetName", currentStep.streetName)
            put("nextStreet", displayStreet)
            put("vehicle", route.mode.shortLabel)
            put("arrivalTime", arrivalStr)
            put("zoom", watchZoom)
            put("heading", effectiveHeading)
            put("northUp", northUpLocked)
            put("trailMode", isTrailMode)
            put("headingBack", isHeadingBackMode)
            put("offRoute", isOffRoute)
            put("offRouteDist", offRouteDistM)
            put("autoScreenOff", autoScreenOff)
            put("wakeAlert", wakeAlert)
            put("nextWpName", nextWp?.name ?: "")
            put("nextWpDist", nextWp?.distanceM ?: 0)
            put("nextWpClimb", nextWp?.climbM ?: 0)
            put("climbAhead", elevInfo.climbAheadM)
            put("descentAhead", elevInfo.descentAheadM)
            put("currentEle", elevInfo.currentEleM)
            put("hasElevation", elevInfo.hasElevation)
            put("elevBins", GpxAndElevationManager.binsToJsonArray(elevInfo.bins))
            put("mapSeq", NavLocalServer.getMapSeq())
            put("routePoints", miniMapPoints)
        }
        NavLocalServer.updatePayload(json.toString())
        HuaweiWearBridge.sendNavTelemetry(this, json)

        if (!skipMapRender) {
            maybeRenderMapImage(currentLocation, effectiveHeading, route.geometry, route.waypoints, isTrailMode, forceMapRender)
        }
        handleTurnAlerts(nextStep, distToTurn, remainingDist, arrivalStr, elevInfo, nextWp)

        runOnUiThread {
            tvNavArrow.text = maneuverGlyph(maneuver)
            tvNavDistance.text = when {
                isOffRoute -> "⚠️ Off route"
                isHeadingBackMode && (now - lastWakeAlertMs < 12000L) -> "Heading back"
                else -> formatDistance(distToTurn)
            }
            tvNavInstruction.text = when {
                isOffRoute -> "Go back ${offRouteDistM} m to the GPX track"
                nextWp != null && isTrailMode -> "${nextStep.instruction} • ${nextWp.name} (${formatDistance(nextWp.distanceM.toDouble())}, ↑${nextWp.climbM}m)"
                else -> nextStep.instruction
            }

            if (speedLimitKmh > 0) {
                tvPhoneSpeedLimit.visibility = View.VISIBLE
                tvPhoneSpeedLimit.text = speedLimitKmh.toString()
                tvPhoneSpeedLimit.setTextColor(
                    if (overspeed) Color.parseColor("#D50000") else Color.parseColor("#0B0F14")
                )
            } else {
                tvPhoneSpeedLimit.visibility = View.GONE
            }

            val climbTag = if (elevInfo.hasElevation) {
                if (isHeadingBackMode && elevInfo.descentAheadM > elevInfo.climbAheadM) " • ↓${elevInfo.descentAheadM}m"
                else " • ↑${elevInfo.climbAheadM}m"
            } else ""
            tvActiveEta.text = "${formatDuration(remainingTime)} (${formatDistance(remainingDist)})$climbTag"
            val watchLabel = when {
                NavLocalServer.isWatchConnected() && HuaweiWearBridge.isConnected() -> "⌚ Zepp+Huawei ✓"
                HuaweiWearBridge.isConnected() -> "⌚ ${HuaweiWearBridge.getDeviceName().take(12)} ✓"
                NavLocalServer.isWatchConnected() -> "⌚ Amazfit ✓"
                else -> "⌚ Waiting"
            }
            val speedWarn = if (overspeed) "⚠️ " else ""
            val batTag = if (autoScreenOff) " • 🔋" else ""
            tvActiveMeta.text = "${speedWarn}Arrive $arrivalStr • $currentSpeedKmh km/h • ${route.mode.shortLabel}$batTag • $watchLabel"
            tvActiveMeta.setTextColor(
                if (overspeed) Color.parseColor("#FF5252") else Color.parseColor("#9FB3C8")
            )
        }
    }

    private fun rerouteActive(dest: GeoPoint) {
        val mode = activeRoute?.mode ?: selectedMode
        val noTolls = avoidTolls || mode == VehicleMode.MOTORCYCLE
        speak("Recalculating route")
        thread {
            val routes = OsmRouter.fetchRoutes(currentLocation, dest, mode, noTolls)
            val bestRaw = routes.firstOrNull() ?: return@thread
            val best = GpxAndElevationManager.enrichRouteWithElevation(bestRaw)
            activeRoute = best
            currentStepIndex = 0
            previewRoutes = listOf(best) + routes.drop(1)
            selectedRouteIdx = 0
            runOnUiThread { renderPreviewRoutesOnMap() }
            pushPayload(active = true, forceMapRender = true)
        }
    }

    private fun handleTurnAlerts(
        nextStep: NavStep,
        distToTurn: Double,
        remainingDist: Double,
        arrivalStr: String,
        elevInfo: ElevationAheadInfo,
        nextWp: NextWaypointInfo?
    ) {
        val baseKey = "${nextStep.shapeIndex}_${nextStep.maneuver}"

        // 1. Indonesian Voice Guidance (TTS)
        if (voiceEnabled && ttsReady) {
            when {
                nextStep.maneuver == "arrive" && distToTurn <= 35.0 && lastSpokenKey != "${baseKey}_arr" -> {
                    lastSpokenKey = "${baseKey}_arr"
                    speak("You have arrived at your destination")
                }
                distToTurn <= 45.0 && lastSpokenKey != "${baseKey}_45" -> {
                    lastSpokenKey = "${baseKey}_45"
                    speak(nextStep.instruction)
                }
                distToTurn in 120.0..180.0 && lastSpokenKey != "${baseKey}_150" && lastSpokenKey != "${baseKey}_45" -> {
                    lastSpokenKey = "${baseKey}_150"
                    speak("In 150 metres, ${nextStep.instruction}")
                }
            }
        }

        // 2. Universal Watch Turn & Trail Notifications (100% Pure ASCII — zero '?' on GTR 1, Redmi Watch 3 Active, Mi Band)
        if (SavedPlacesManager.isGtr1NotifEnabled(this)) {
            val (dirIcon, dirWord) = when (nextStep.maneuver) {
                "turn-left" -> "<<<" to "TURN LEFT"
                "turn-right" -> ">>>" to "TURN RIGHT"
                "sharp-left" -> "v<<" to "SHARP LEFT"
                "sharp-right" -> ">>v" to "SHARP RIGHT"
                "slight-left" -> "<\\\\" to "KEEP LEFT"
                "slight-right" -> "//>" to "KEEP RIGHT"
                "uturn" -> "[U]" to "U-TURN"
                "roundabout" -> "(O)" to "BUNDARAN"
                "arrive" -> "[FIN]" to "ARRIVED"
                else -> "^^^" to "LURUS"
            }
            val metaLine = buildString {
                append(formatDistance(remainingDist))
                if (arrivalStr.isNotBlank()) append(" | Arrive ").append(arrivalStr)
                if (elevInfo.hasElevation) {
                    if (isHeadingBackMode && elevInfo.descentAheadM > elevInfo.climbAheadM) {
                        append("\nDown -").append(elevInfo.descentAheadM).append(" m")
                    } else if (elevInfo.climbAheadM > 0) {
                        append("\nUp +").append(elevInfo.climbAheadM).append(" m")
                    }
                }
                if (nextWp != null) {
                    append(" | ").append(nextWp.name.take(14))
                        .append(" (").append(formatDistance(nextWp.distanceM.toDouble())).append(")")
                }
            }
            val bodyWithMeta = "${nextStep.instruction}\n$metaLine"

            when {
                nextStep.maneuver == "arrive" && distToTurn <= 35.0 && lastGtr1Key != "${baseKey}_arr" -> {
                    lastGtr1Key = "${baseKey}_arr"
                    sendGtr1Notification("[FIN] ARRIVED", "${activeDestLabel.ifBlank { "You have arrived" }}\nNavigation finished")
                }
                distToTurn <= 50.0 && lastGtr1Key != "${baseKey}_50" -> {
                    lastGtr1Key = "${baseKey}_50"
                    sendGtr1Notification("$dirIcon ${formatDistance(distToTurn)} | $dirWord", bodyWithMeta)
                }
                distToTurn > 50.0 && distToTurn <= 200.0 && lastGtr1Key != "${baseKey}_180" && lastGtr1Key != "${baseKey}_50" -> {
                    lastGtr1Key = "${baseKey}_180"
                    sendGtr1Notification("$dirIcon ${formatDistance(distToTurn)} | SOON: $dirWord", bodyWithMeta)
                }
                distToTurn > 200.0 && !lastGtr1Key.startsWith(baseKey) -> {
                    lastGtr1Key = "${baseKey}_init"
                    sendGtr1Notification("$dirIcon ${formatDistance(distToTurn)} | $dirWord", bodyWithMeta)
                }
            }

            // Dedicated Waypoint Approaching alert (Pos 1, Summit, SPBU, Rest Area)
            if (nextWp != null && nextWp.distanceM <= 80) {
                val wpKey = "wp_${nextWp.name}"
                if (lastGtr1Key != wpKey) {
                    lastGtr1Key = wpKey
                    val climbTxt = if (nextWp.climbM > 0) " | +${nextWp.climbM} m" else ""
                    sendGtr1Notification(
                        "[WP] ${nextWp.name} (${nextWp.distanceM} m)",
                        "Approaching ${nextWp.name}$climbTxt\n${formatDistance(remainingDist)} | Arrive $arrivalStr"
                    )
                }
            }
        }

        // 3. Auto-Finish 3D Trip Report upon arriving at destination (independent of GTR 1 toggle)
        if (nextStep.maneuver == "arrive" && distToTurn <= 35.0 && !hasShownArrivalReport && TripRecorder.isRecording) {
            val summary = TripRecorder.getSummary()
            if (summary.pointCount >= 3 && summary.distanceMeters >= 100.0) {
                hasShownArrivalReport = true
                finalizeTripAndOpenReportIfEligible(minDistMeters = 100.0, minPoints = 3)
            }
        }
    }

    private fun sanitizeAsciiForWatch(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch == '\n' || (ch.code in 32..126)) {
                sb.append(ch)
            }
        }
        return sb.toString().replace(Regex(" {2,}"), " ").trim()
    }

    private fun createGtr1NotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                GTR1_CHANNEL_ID,
                "Universal Navigation Notifications (Redmi / Mi Band / GTR 1)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Turn, ETA, elevation and waypoint notifications for Redmi Watch, Mi Band, Amazfit GTR 1, etc."
                enableVibration(true)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun sendGtr1Notification(title: String, body: String) {
        if (!SavedPlacesManager.isGtr1NotifEnabled(this)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            val cleanTitle = sanitizeAsciiForWatch(title)
            val cleanBody = sanitizeAsciiForWatch(body)
            val mgr = getSystemService(NotificationManager::class.java)
            val notif = NotificationCompat.Builder(this, GTR1_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_directions)
                .setContentTitle(cleanTitle)
                .setContentText(cleanBody.substringBefore("\n"))
                .setStyle(NotificationCompat.BigTextStyle().bigText(cleanBody))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setOnlyAlertOnce(false)
                .setAutoCancel(true)
                .build()
            mgr.notify(GTR1_NOTIF_ID, notif)
        } catch (_: Exception) {
        }
    }

    private fun speak(text: String) {
        if (!voiceEnabled || !ttsReady) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav_${System.currentTimeMillis()}")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val candidates = listOf(Locale("en", "IN"), Locale.ENGLISH, Locale.getDefault())
            for (loc in candidates) {
                val res = tts?.setLanguage(loc)
                if (res != null && res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsReady = true
                    return
                }
            }
            ttsReady = false
        }
    }

    private fun maybeRenderMapImage(
        userPos: GeoPoint,
        headingDeg: Double,
        routeGeom: List<GeoPoint>?,
        waypoints: List<RouteWaypoint>?,
        trailMode: Boolean,
        force: Boolean
    ) {
        if (isRenderingMap) return
        val now = System.currentTimeMillis()
        val prevPos = lastMapPos
        val moved = prevPos == null || userPos.distanceToAsDouble(prevPos) >= 15.0
        val rawDiff = abs(headingDeg - lastMapHeading) % 360.0
        val headingDiff = if (rawDiff > 180.0) 360.0 - rawDiff else rawDiff
        val rotated = lastMapHeading < -100.0 || headingDiff >= 18.0
        val zoomChanged = watchZoom != lastMapZoom
        val themeChanged = darkMapMode != lastMapDark
        val northUpChanged = northUpLocked != lastMapNorthUp
        val elapsed = now - lastMapRenderMs

        if (!force && !zoomChanged && !themeChanged && !northUpChanged && ((!moved && !rotated) || elapsed < 3000L)) {
            return
        }

        isRenderingMap = true
        lastMapRenderMs = now
        lastMapPos = GeoPoint(userPos.latitude, userPos.longitude)
        lastMapHeading = headingDeg
        lastMapZoom = watchZoom
        lastMapDark = darkMapMode
        lastMapNorthUp = northUpLocked

        val z = watchZoom
        val dark = darkMapMode
        val lockedNorth = northUpLocked
        val use3D = is3DPerspectiveEnabled
        thread(isDaemon = true, name = "NavMapRender") {
            try {
                val png = NavMapRenderer.renderMapPng(
                    userPos = userPos,
                    headingDeg = headingDeg,
                    route = routeGeom,
                    zoom = z,
                    darkMode = dark,
                    waypoints = waypoints,
                    trailMode = trailMode,
                    northUpLocked = lockedNorth,
                    perspective3D = use3D
                )
                if (png != null && png.isNotEmpty()) {
                    NavLocalServer.updateMapPng(png)
                    HuaweiWearBridge.sendMapPng(this, png)
                    uiHandler.post {
                        pushPayload(active = isNavigating, forceMapRender = false, skipMapRender = true)
                    }
                }
            } finally {
                isRenderingMap = false
            }
        }
    }

    private fun refreshStatusLabels() {
        val watchBadge = when {
            NavLocalServer.isWatchConnected() && HuaweiWearBridge.isConnected() -> "⌚ Amazfit + Huawei ✓"
            HuaweiWearBridge.isConnected() -> "⌚ ${HuaweiWearBridge.getDeviceName()} ✓"
            NavLocalServer.isWatchConnected() -> "⌚ Amazfit Connected ✓"
            else -> "⌚ Waiting for watch"
        }
        val gpsBadge = if (hasLocationFix) "GPS on" else "Finding GPS..."
        val tileErr = NavMapRenderer.getLastFetchError()
        val tileHint = if (NavMapRenderer.getLoadedTileCount() == 0 && tileErr.isNotEmpty()) {
            " • ⚠️ Map: $tileErr"
        } else {
            " • Long-press map / search"
        }
        tvIdleStatus.text = "$watchBadge • $gpsBadge$tileHint"
    }

    private fun showRecentSearches() {
        val prefs = getSharedPreferences("nav_recent", Context.MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        suggestions.clear()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val pt = GeoPoint(o.getDouble("lat"), o.getDouble("lon"))
            suggestions.add(
                PlaceSuggestion(
                    name = o.getString("name"),
                    subtitle = "Recent • " + o.optString("sub", ""),
                    location = pt,
                    distanceMeters = if (hasLocationFix) currentLocation.distanceToAsDouble(pt) else null
                )
            )
        }
        suggestionAdapter.notifyDataSetChanged()
        lvSuggestions.visibility = if (suggestions.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun saveRecentPlace(item: PlaceSuggestion) {
        val prefs = getSharedPreferences("nav_recent", Context.MODE_PRIVATE)
        val raw = prefs.getString("items", "[]") ?: "[]"
        val old = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        val updated = JSONArray()
        updated.put(JSONObject().apply {
            put("name", item.name)
            put("sub", item.subtitle.removePrefix("Recent • "))
            put("lat", item.location.latitude)
            put("lon", item.location.longitude)
        })
        for (i in 0 until old.length()) {
            val o = old.getJSONObject(i)
            if (o.optString("name") != item.name && updated.length() < 6) {
                updated.put(o)
            }
        }
        prefs.edit().putString("items", updated.toString()).apply()
    }

    private fun requestPermissionsAndStart() {
        val needed = mutableListOf<String>()
        val fine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1001)
        }
        if (fine || coarse) {
            startLocationUpdates()
            startNavServiceSafely("Ready to connect to your Amazfit")
        }
    }

    private fun startNavServiceSafely(text: String) {
        try {
            NavForegroundService.start(this, text)
        } catch (_: Exception) {
            NavLocalServer.start()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        try { locationManager.removeUpdates(this) } catch (_: Exception) {}

        val providers = mutableListOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            providers.add(0, LocationManager.FUSED_PROVIDER)
        }

        var bestLast: Location? = null
        for (provider in providers) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(provider, 1000L, 2f, this)
                }
                val last = locationManager.getLastKnownLocation(provider)
                if (last != null && (bestLast == null || last.time > bestLast.time)) {
                    bestLast = last
                }
            } catch (_: Exception) {}
        }
        bestLast?.let { onLocationChanged(it) }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            val granted = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                startLocationUpdates()
                startNavServiceSafely("Ready to connect to your Amazfit")
            }
        }
    }

    private fun showGuideDialog() {
        AlertDialog.Builder(this)
            .setTitle("Amazfit & Huawei Nav Guide")
            .setMessage(
                """
                1. Search at the top, long-press a point on the map, share a place from Google Maps, or use 🏠 Home / 🏢 Work / ⭐ Favourites (tap ☆ in the route preview to save).
                2. Choose a vehicle: Car, Motorbike (avoids expressways), Walk or Bus, then compare routes. English voice guidance (🔊/🔇) is on by default.
                3. Offline maps: tap "📥 Offline" in the route preview, or open ⚙️ Settings to download the nearby area (3.5 km). The phone and watch share the cache.
                4. Speed limit: set it in ⚙️ Settings (automatic or 40–100 km/h). The sign shows on phone and watch, with voice and vibration warnings when speeding.
                5. Amazfit (28 models, Zepp OS 3.0+): open Amazfit Nav on the watch — map and zoom + / - sync automatically.
                6. Huawei Watch (Fit 5/4/3, GT 3–6, Watch 3–6): turn it on in ⚙️ Settings → Huawei Watch (Wear Engine) for the full-screen map, or use turn notifications and allow them in Huawei Health.
                7. Universal mode (Amazfit GTR 1 / GTR 2 / GTS 2e / other watches): turn on notifications in ⚙️ Settings and allow "Amazfit Nav" in Zepp / Huawei Health.
                """.trimIndent()
            )
            .setPositiveButton("Got it", null)
            .show()
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun formatDistance(meters: Double): String {
        return if (meters >= 1000.0) String.format(Locale.US, "%.1f km", meters / 1000.0)
        else "${meters.toInt()} m"
    }

    private fun formatDuration(seconds: Double): String {
        val mins = (seconds / 60.0).toInt().coerceAtLeast(1)
        return if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
    }

    private fun formatArrivalClock(secondsFromNow: Double): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date(System.currentTimeMillis() + (secondsFromNow * 1000).toLong()))
    }

    private fun maneuverGlyph(m: String): String = when (m) {
        "turn-left" -> "↰"
        "turn-right" -> "↱"
        "sharp-left" -> "↙"
        "sharp-right" -> "↘"
        "slight-left" -> "↖"
        "slight-right" -> "↗"
        "uturn" -> "↶"
        "roundabout" -> "⟲"
        "arrive" -> "⚑"
        else -> "↑"
    }

    inner class SuggestionAdapter : BaseAdapter() {
        override fun getCount(): Int = suggestions.size
        override fun getItem(position: Int): PlaceSuggestion = suggestions[position]
        override fun getItemId(position: Int): Long = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val v = convertView ?: LayoutInflater.from(this@MainActivity)
                .inflate(R.layout.item_suggestion, parent, false)
            val item = suggestions[position]
            v.findViewById<TextView>(R.id.tvPlaceName).text = item.name
            v.findViewById<TextView>(R.id.tvPlaceSub).text = item.subtitle
            val distTv = v.findViewById<TextView>(R.id.tvPlaceDist)
            distTv.text = item.distanceMeters?.let { formatDistance(it) } ?: ""
            return v
        }
    }

    private fun setNorthUpLockedState(locked: Boolean, showToast: Boolean) {
        northUpLocked = locked
        SavedPlacesManager.setNorthUpLocked(this, locked)
        updateCompassLockUI()
        mapView.mapOrientation = if (locked) 0f else if (isNavigating) -(if (hasCompassHeading && currentSpeedMs < 1.5f) compassHeadingDeg else currentHeading).toFloat() else 0f
        if (isNavigating || isPhoneTilted3D) {
            applyPhone3DPerspective(is3DPerspectiveEnabled && !locked, animate = true)
        }
        mapView.invalidate()
        if (showToast) {
            Toast.makeText(
                this,
                if (locked) "🔒 North-Up: map stays fixed, arrow rotates" else "🧭 Heading-Up: map follows your direction",
                Toast.LENGTH_SHORT
            ).show()
        }
        pushPayload(active = isNavigating, forceMapRender = true)
    }

    private fun updateTilt3DButtonUI() {
        if (!::btnTilt3D.isInitialized) return
        if (is3DPerspectiveEnabled) {
            btnTilt3D.text = "3D"
            btnTilt3D.setTextColor(Color.parseColor("#FF8A65"))
        } else {
            btnTilt3D.text = "2D"
            btnTilt3D.setTextColor(Color.parseColor("#94A3B8"))
        }
    }

    private fun applyPhone3DPerspective(enable3D: Boolean, animate: Boolean = true) {
        if (!::mapView.isInitialized) return
        isPhoneTilted3D = enable3D
        val density = resources.displayMetrics.density
        mapView.cameraDistance = 9500f * density
        val w = mapView.width.toFloat().coerceAtLeast(1f)
        val h = mapView.height.toFloat().coerceAtLeast(1f)
        mapView.pivotX = w * 0.5f
        mapView.pivotY = h * 0.72f

        val targetRotX = if (enable3D) 44f else 0f
        val targetScaleX = if (enable3D) 1.32f else 1.0f
        val targetScaleY = if (enable3D) 1.44f else 1.0f
        val targetTransY = if (enable3D) -h * 0.05f else 0f

        if (animate) {
            mapView.animate()
                .rotationX(targetRotX)
                .scaleX(targetScaleX)
                .scaleY(targetScaleY)
                .translationY(targetTransY)
                .setDuration(320L)
                .start()
        } else {
            mapView.rotationX = targetRotX
            mapView.scaleX = targetScaleX
            mapView.scaleY = targetScaleY
            mapView.translationY = targetTransY
        }
        if (::view3DHorizonScrim.isInitialized) {
            view3DHorizonScrim.visibility = if (enable3D) View.VISIBLE else View.GONE
        }
    }

    private fun updateCompassLockUI() {
        if (!::btnCompassLock.isInitialized) return
        if (northUpLocked) {
            btnCompassLock.text = "🔒N"
            btnCompassLock.setTextColor(Color.parseColor("#FFD60A"))
        } else {
            btnCompassLock.text = "🧭"
            btnCompassLock.setTextColor(Color.parseColor("#00E5FF"))
        }
    }

    private fun registerCompassSensors() {
        val mgr = sensorManager ?: return
        val rot = mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rot != null) {
            mgr.registerListener(this, rot, SensorManager.SENSOR_DELAY_UI)
        } else {
            val acc = mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            val mag = mgr.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            if (acc != null && mag != null) {
                mgr.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI)
                mgr.registerListener(this, mag, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    private fun unregisterCompassSensors() {
        try {
            sensorManager?.unregisterListener(this)
        } catch (_: Exception) {
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        var rawAzimuthDeg: Double? = null
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientAngles)
                rawAzimuthDeg = (Math.toDegrees(orientAngles[0].toDouble()) + 360.0) % 360.0
            }
            Sensor.TYPE_ACCELEROMETER -> {
                gravityVals = event.values.clone()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                geomagVals = event.values.clone()
                val g = gravityVals
                val m = geomagVals
                if (g != null && m != null && SensorManager.getRotationMatrix(rotMatrix, null, g, m)) {
                    SensorManager.getOrientation(rotMatrix, orientAngles)
                    rawAzimuthDeg = (Math.toDegrees(orientAngles[0].toDouble()) + 360.0) % 360.0
                }
            }
        }

        val az = rawAzimuthDeg ?: return
        if (!hasCompassHeading) {
            compassHeadingDeg = az
            hasCompassHeading = true
        } else {
            // Smooth circular low-pass filter so compass never jitters
            var delta = (az - compassHeadingDeg + 540.0) % 360.0 - 180.0
            compassHeadingDeg = (compassHeadingDeg + delta * 0.18 + 360.0) % 360.0
        }

        if (isNavigating && !northUpLocked && currentSpeedMs < 1.5f) {
            mapView.mapOrientation = -compassHeadingDeg.toFloat()
        } else if (northUpLocked && mapView.mapOrientation != 0f) {
            mapView.mapOrientation = 0f
        }

        val now = System.currentTimeMillis()
        if (isNavigating && currentSpeedMs < 1.5f && (now - lastCompassPushMs) >= 1200L) {
            lastCompassPushMs = now
            pushPayload(active = true, forceMapRender = false)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        registerCompassSensors()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
        if (!isNavigating) {
            unregisterCompassSensors()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterCompassSensors()
        uiHandler.removeCallbacks(statusTicker)
        tts?.stop()
        tts?.shutdown()
        if (::locationManager.isInitialized) {
            locationManager.removeUpdates(this)
        }
        if (!isNavigating) {
            NavForegroundService.stop(this)
            NavLocalServer.stop()
            HuaweiWearBridge.release()
        }
    }
}
