package id.amazfit.navcompanion

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Interactive 3D Share Card Studio.
 * Lets users customize their 9:16 shareable poster (3D Diorama, Gallery Photo + 3D Overlay,
 * or Neon Grid), rotate the 3D angle directly on the preview, toggle 3D/Curtain/Stats,
 * and export a crisp 1080x1920 PNG to WhatsApp / Instagram Story via FileProvider.
 */
class ShareStudio3DActivity : AppCompatActivity() {

    private lateinit var preview3D: Trip3DTerrainView
    private lateinit var btnThemeDiorama: TextView
    private lateinit var btnThemePhoto: TextView
    private lateinit var btnThemeNeon: TextView
    private lateinit var chipToggle3D: TextView
    private lateinit var chipToggleCurtain: TextView
    private lateinit var chipToggleStats: TextView

    private var loadedPhotoBitmap: Bitmap? = null
    private var currentTheme = TerrainVisualTheme.DIORAMA_3D
    private var show3D = true
    private var showCurtain = true
    private var showStats = true

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        loadSampledPhoto(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_share_studio_3d)

        preview3D = findViewById(R.id.studioPreview3D)
        btnThemeDiorama = findViewById(R.id.btnThemeDiorama)
        btnThemePhoto = findViewById(R.id.btnThemePhoto)
        btnThemeNeon = findViewById(R.id.btnThemeNeon)
        chipToggle3D = findViewById(R.id.chipToggle3D)
        chipToggleCurtain = findViewById(R.id.chipToggleCurtain)
        chipToggleStats = findViewById(R.id.chipToggleStats)

        val isDemo = intent.getBooleanExtra(TripReportActivity.EXTRA_DEMO_MODE, false)
        val tripId = intent.getStringExtra(TripReportActivity.EXTRA_TRIP_ID)
        val extraTitle = intent.getStringExtra("extra_title")
        val baseRec = when {
            isDemo -> TripHistoryManager.buildDemoBromoTrip()
            !tripId.isNullOrBlank() -> TripHistoryManager.getTripById(this, tripId)
            else -> TripHistoryManager.loadTrips(this).firstOrNull()
        } ?: TripHistoryManager.buildDemoBromoTrip()
        val rec = if (!extraTitle.isNullOrBlank()) baseRec.copy(title = extraTitle) else baseRec

        preview3D.setTripRecord(rec)
        preview3D.showTooltip = false
        preview3D.showShareStatsOverlay = true
        preview3D.yawDeg = intent.getFloatExtra("extra_yaw", -38f)
        preview3D.pitchDeg = intent.getFloatExtra("extra_pitch", 36f)

        findViewById<View>(R.id.btnStudioBack).setOnClickListener { finish() }

        btnThemeDiorama.setOnClickListener { selectTheme(TerrainVisualTheme.DIORAMA_3D) }
        btnThemePhoto.setOnClickListener {
            if (loadedPhotoBitmap == null) {
                photoPickerLauncher.launch("image/*")
            } else {
                selectTheme(TerrainVisualTheme.PHOTO_OVERLAY)
            }
        }
        btnThemeNeon.setOnClickListener { selectTheme(TerrainVisualTheme.NEON_GRID) }

        chipToggle3D.setOnClickListener {
            show3D = !show3D
            preview3D.is3DMode = show3D
            updateChipsUI()
        }
        chipToggleCurtain.setOnClickListener {
            showCurtain = !showCurtain
            preview3D.showElevationCurtain = showCurtain
            updateChipsUI()
        }
        chipToggleStats.setOnClickListener {
            showStats = !showStats
            preview3D.showShareStatsOverlay = showStats
            updateChipsUI()
        }

        findViewById<View>(R.id.btnPickGalleryPhoto).setOnClickListener {
            try {
                photoPickerLauncher.launch("image/*")
            } catch (_: Exception) {
                Toast.makeText(this, "Could not open the photo gallery", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<View>(R.id.btnShareCardNow).setOnClickListener {
            shareRenderedCard()
        }

        selectTheme(TerrainVisualTheme.DIORAMA_3D)
        updateChipsUI()
    }

    private fun selectTheme(theme: TerrainVisualTheme) {
        currentTheme = theme
        preview3D.visualTheme = theme
        val map = listOf(
            TerrainVisualTheme.DIORAMA_3D to btnThemeDiorama,
            TerrainVisualTheme.PHOTO_OVERLAY to btnThemePhoto,
            TerrainVisualTheme.NEON_GRID to btnThemeNeon
        )
        for ((t, btn) in map) {
            val active = t == theme
            btn.setBackgroundResource(if (active) R.drawable.bg_pill_orange else R.drawable.bg_pill_dark)
            btn.setTextColor(if (active) Color.WHITE else Color.parseColor("#CBD5E1"))
        }
    }

    private fun updateChipsUI() {
        chipToggle3D.text = if (show3D) "✓ 3D angle" else "2D angle"
        chipToggle3D.setTextColor(if (show3D) Color.parseColor("#FF8A65") else Color.parseColor("#94A3B8"))

        chipToggleCurtain.text = if (showCurtain) "✓ Elevation curtain" else "Elevation curtain"
        chipToggleCurtain.setTextColor(if (showCurtain) Color.parseColor("#FF8A65") else Color.parseColor("#94A3B8"))

        chipToggleStats.text = if (showStats) "✓ Stats" else "Stats"
        chipToggleStats.setTextColor(if (showStats) Color.parseColor("#FF8A65") else Color.parseColor("#94A3B8"))
    }

    private fun loadSampledPhoto(uri: Uri) {
        thread {
            val decoded = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        // Software allocator required so offscreen software Canvas can draw it cleanly
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val w = info.size.width
                        val h = info.size.height
                        val maxSide = max(w, h)
                        if (maxSide > 1600) {
                            val scale = 1600f / maxSide.toFloat()
                            decoder.setTargetSize(
                                (w * scale).roundToInt().coerceAtLeast(1),
                                (h * scale).roundToInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    val maxSide = max(opts.outWidth, opts.outHeight)
                    var sample = 1
                    while (maxSide / sample > 1600) sample *= 2
                    val loadOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, loadOpts) }
                }
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    decoded?.recycle()
                    return@runOnUiThread
                }
                if (decoded == null) {
                    Toast.makeText(this, "Could not read the photo from the gallery", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val old = loadedPhotoBitmap
                loadedPhotoBitmap = decoded
                preview3D.backgroundPhoto = decoded
                if (old != null && old != decoded && !old.isRecycled) {
                    old.recycle()
                }
                selectTheme(TerrainVisualTheme.PHOTO_OVERLAY)
            }
        }
    }

    private fun shareRenderedCard() {
        Toast.makeText(this, "Preparing the HD 3D card (1080×1920)...", Toast.LENGTH_SHORT).show()
        val bmp = try {
            preview3D.renderShareCardBitmap()
        } catch (_: Exception) {
            Toast.makeText(this, "Could not render the 3D card", Toast.LENGTH_SHORT).show()
            return
        }
        thread {
            val outUri = try {
                val dir = File(cacheDir, "shared_cards").apply { mkdirs() }
                // Clean old cached share cards so cache doesn't grow indefinitely
                dir.listFiles()?.forEach { old -> old.delete() }
                val file = File(dir, "amazfit_nav_3d_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
                }
                FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            } catch (_: Exception) {
                null
            } finally {
                bmp.recycle()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (outUri == null) {
                    Toast.makeText(this, "Could not save the share card image", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, outUri)
                    putExtra(Intent.EXTRA_TEXT, "3D trip recording via Amazfit Nav 🧭🏔️")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    startActivity(Intent.createChooser(shareIntent, "Share 3D Card to..."))
                } catch (_: Exception) {
                    Toast.makeText(this, "No app available to share the image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        preview3D.backgroundPhoto = null
        loadedPhotoBitmap?.let {
            if (!it.isRecycled) it.recycle()
        }
        loadedPhotoBitmap = null
    }
}
