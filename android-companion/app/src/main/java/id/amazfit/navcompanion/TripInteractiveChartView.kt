package id.amazfit.navcompanion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Dual-layer interactive Touch-Scrubber chart for Elevation (orange area) and Speed (cyan curve).
 * Dragging horizontally live-syncs the glowing 3D marker on Trip3DTerrainView.
 */
class TripInteractiveChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var points: List<RecordedTrackPoint> = emptyList()
    private var eleValues: FloatArray = FloatArray(0)
    private var spdValues: FloatArray = FloatArray(0)
    private var cumKm: FloatArray = FloatArray(0)
    private var minEle = 0f
    private var maxEle = 100f
    private var maxSpd = 60f

    var selectedIndex: Int = -1
        set(value) {
            field = if (points.isEmpty()) -1 else value.coerceIn(0, points.lastIndex)
            invalidate()
        }

    var onScrubIndexChanged: ((Int) -> Unit)? = null

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1F2937")
        strokeWidth = 1.5f
    }
    private val eleFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val eleLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF7043")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val spdLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#00E5FF")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CCFFFFFF")
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }
    private val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E61E293B")
    }
    private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private val elePath = Path()
    private val eleFillPath = Path()
    private val spdPath = Path()

    fun setTripRecord(trip: TripRecord) {
        points = trip.points
        if (points.size < 2) {
            invalidate()
            return
        }
        val cumM = TripHistoryManager.computeCumulativeMeters(points)
        cumKm = FloatArray(points.size) { (cumM[it] / 1000.0).toFloat() }
        eleValues = FloatArray(points.size)
        spdValues = FloatArray(points.size)

        var mnE = Float.MAX_VALUE
        var mxE = -Float.MAX_VALUE
        var mxS = 10f
        var lastE = 0f
        for (i in points.indices) {
            val e = points[i].eleM
            val ef = if (!e.isNaN()) {
                lastE = e.toFloat()
                lastE
            } else {
                lastE
            }
            eleValues[i] = ef
            if (ef < mnE) mnE = ef
            if (ef > mxE) mxE = ef

            val s = points[i].speedKmh.coerceAtLeast(0f)
            spdValues[i] = s
            if (s > mxS) mxS = s
        }
        if (mnE == Float.MAX_VALUE) {
            mnE = 0f
            mxE = 100f
        }
        minEle = mnE
        maxEle = max(mxE, mnE + 20f)
        maxSpd = max(mxS * 1.12f, 20f)
        selectedIndex = (points.size * 0.42f).roundToInt().coerceIn(0, points.lastIndex)
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (points.size < 2) return super.onTouchEvent(event)
        val ds = resources.displayMetrics.density
        val leftPad = 36f * ds
        val rightPad = 32f * ds
        val chartW = (width - leftPad - rightPad).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val frac = ((event.x - leftPad) / chartW).coerceIn(0f, 1f)
                val idx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                if (idx != selectedIndex) {
                    selectedIndex = idx
                    onScrubIndexChanged?.invoke(idx)
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.size < 2 || width <= 0 || height <= 0) return

        val ds = resources.displayMetrics.density
        val leftPad = 38f * ds
        val rightPad = 34f * ds
        val topPad = 26f * ds
        val botPad = 20f * ds
        val chartW = (width - leftPad - rightPad).coerceAtLeast(1f)
        val chartH = (height - topPad - botPad).coerceAtLeast(1f)
        val bottomY = topPad + chartH

        // Horizontal gridlines & axis labels
        labelPaint.textSize = 9.5f * ds
        for (step in 0..3) {
            val frac = step / 3f
            val y = topPad + chartH * frac
            canvas.drawLine(leftPad, y, leftPad + chartW, y, gridPaint)

            val eleVal = (maxEle - (maxEle - minEle) * frac).roundToInt()
            labelPaint.textAlign = Paint.Align.RIGHT
            labelPaint.color = Color.parseColor("#FF8A65")
            canvas.drawText("${eleVal}m", leftPad - 5f * ds, y + 3f * ds, labelPaint)

            val spdVal = (maxSpd * (1f - frac)).roundToInt()
            labelPaint.textAlign = Paint.Align.LEFT
            labelPaint.color = Color.parseColor("#4DD0E1")
            canvas.drawText("$spdVal", leftPad + chartW + 5f * ds, y + 3f * ds, labelPaint)
        }

        // Build paths
        elePath.reset()
        eleFillPath.reset()
        spdPath.reset()
        val n = points.size
        val eleSpan = (maxEle - minEle).coerceAtLeast(1f)

        for (i in 0 until n) {
            val x = leftPad + (i.toFloat() / (n - 1).toFloat()) * chartW
            val ey = bottomY - ((eleValues[i] - minEle) / eleSpan).coerceIn(0f, 1f) * chartH
            val sy = bottomY - (spdValues[i] / maxSpd).coerceIn(0f, 1f) * chartH
            if (i == 0) {
                elePath.moveTo(x, ey)
                eleFillPath.moveTo(x, bottomY)
                eleFillPath.lineTo(x, ey)
                spdPath.moveTo(x, sy)
            } else {
                elePath.lineTo(x, ey)
                eleFillPath.lineTo(x, ey)
                spdPath.lineTo(x, sy)
            }
        }
        eleFillPath.lineTo(leftPad + chartW, bottomY)
        eleFillPath.close()

        eleFillPaint.shader = LinearGradient(
            0f, topPad, 0f, bottomY,
            Color.parseColor("#88FF7043"),
            Color.parseColor("#08FF7043"),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(eleFillPath, eleFillPaint)
        eleFillPaint.shader = null

        eleLinePaint.strokeWidth = 2.4f * ds
        spdLinePaint.strokeWidth = 2.0f * ds
        canvas.drawPath(elePath, eleLinePaint)
        canvas.drawPath(spdPath, spdLinePaint)

        // Bottom distance labels
        labelPaint.color = Color.parseColor("#94A3B8")
        labelPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("0 km", leftPad, height - 4f * ds, labelPaint)
        val totalKm = cumKm.lastOrNull() ?: 0f
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(String.format("%.1f km", totalKm), leftPad + chartW, height - 4f * ds, labelPaint)

        // Vertical scrubber needle & live badges
        if (selectedIndex in 0 until n) {
            val sx = leftPad + (selectedIndex.toFloat() / (n - 1).toFloat()) * chartW
            val ey = bottomY - ((eleValues[selectedIndex] - minEle) / eleSpan).coerceIn(0f, 1f) * chartH
            val sy = bottomY - (spdValues[selectedIndex] / maxSpd).coerceIn(0f, 1f) * chartH

            needlePaint.strokeWidth = 1.5f * ds
            canvas.drawLine(sx, topPad, sx, bottomY, needlePaint)

            // Dots
            dotPaint.color = Color.WHITE
            canvas.drawCircle(sx, ey, 5.2f * ds, dotPaint)
            dotPaint.color = Color.parseColor("#FF7043")
            canvas.drawCircle(sx, ey, 3.2f * ds, dotPaint)

            dotPaint.color = Color.WHITE
            canvas.drawCircle(sx, sy, 4.8f * ds, dotPaint)
            dotPaint.color = Color.parseColor("#00E5FF")
            canvas.drawCircle(sx, sy, 2.8f * ds, dotPaint)

            // Compact top scrub pill
            val pillTxt = String.format(
                "%.1f km  •  %d m  •  %d km/h",
                cumKm[selectedIndex],
                eleValues[selectedIndex].roundToInt(),
                spdValues[selectedIndex].roundToInt()
            )
            pillTextPaint.textSize = 10.5f * ds
            pillTextPaint.textAlign = Paint.Align.CENTER
            val pw = pillTextPaint.measureText(pillTxt) + 18f * ds
            val ph = 20f * ds
            val px = sx.coerceIn(leftPad + pw * 0.5f, leftPad + chartW - pw * 0.5f)
            val rect = RectF(px - pw * 0.5f, 2f * ds, px + pw * 0.5f, 2f * ds + ph)
            canvas.drawRoundRect(rect, 8f * ds, 8f * ds, pillBgPaint)
            pillTextPaint.color = Color.WHITE
            canvas.drawText(pillTxt, px, 2f * ds + ph * 0.72f, pillTextPaint)
        }
    }
}
