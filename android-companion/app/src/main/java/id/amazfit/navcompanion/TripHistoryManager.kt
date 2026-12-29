package id.amazfit.navcompanion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class TripRecord(
    val id: String,
    val title: String,
    val modeLabel: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val movingSeconds: Long,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Int,
    val climbMeters: Int,
    val descentMeters: Int,
    val maxElevationM: Double,
    val minElevationM: Double,
    val maxGradientPct: Int,
    val points: List<RecordedTrackPoint>
)

data class KmSplit(
    val kmIndex: Int,
    val distanceMeters: Double,
    val durationSeconds: Long,
    val avgSpeedKmh: Double,
    val climbMeters: Int
)

data class TripBadge(
    val icon: String,
    val title: String,
    val value: String,
    val subtitle: String,
    val accentColorHex: String
)

/**
 * Local JSON persistence for completed trips (Strava-like Trip History),
 * per-KM splits calculator, achievement badges, and sample 3D demo generator.
 */
object TripHistoryManager {
    private const val FILE_NAME = "trip_history_v5.json"
    private const val MAX_TRIPS = 30
    private val lock = Any()

    fun saveTrip(context: Context, record: TripRecord) {
        synchronized(lock) {
            val list = loadTripsLocked(context).toMutableList()
            list.removeAll { it.id == record.id }
            list.add(0, record)
            val trimmed = if (list.size > MAX_TRIPS) list.subList(0, MAX_TRIPS) else list
            persistLocked(context, trimmed)
        }
    }

    fun updateTitle(context: Context, tripId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        synchronized(lock) {
            val list = loadTripsLocked(context).map {
                if (it.id == tripId) it.copy(title = clean) else it
            }
            persistLocked(context, list)
        }
    }

    fun deleteTrip(context: Context, tripId: String) {
        synchronized(lock) {
            val list = loadTripsLocked(context).filterNot { it.id == tripId }
            persistLocked(context, list)
        }
    }

    fun loadTrips(context: Context): List<TripRecord> {
        synchronized(lock) {
            return loadTripsLocked(context)
        }
    }

    fun getTripById(context: Context, tripId: String): TripRecord? {
        synchronized(lock) {
            return loadTripsLocked(context).firstOrNull { it.id == tripId }
        }
    }

    private fun loadTripsLocked(context: Context): List<TripRecord> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            val out = ArrayList<TripRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ptsArr = obj.optJSONArray("points") ?: JSONArray()
                val pts = ArrayList<RecordedTrackPoint>(ptsArr.length())
                for (j in 0 until ptsArr.length()) {
                    val p = ptsArr.optJSONObject(j) ?: continue
                    val ele = p.optDouble("e", Double.NaN)
                    pts.add(
                        RecordedTrackPoint(
                            lat = p.optDouble("a", 0.0),
                            lon = p.optDouble("o", 0.0),
                            eleM = ele,
                            timestampMs = p.optLong("t", 0L),
                            speedKmh = p.optDouble("s", 0.0).toFloat()
                        )
                    )
                }
                if (pts.size < 2) continue
                out.add(
                    TripRecord(
                        id = obj.optString("id", "trip_$i"),
                        title = obj.optString("title", "Trip"),
                        modeLabel = obj.optString("mode", "Navigation"),
                        startTimeMs = obj.optLong("startMs", 0L),
                        endTimeMs = obj.optLong("endMs", 0L),
                        distanceMeters = obj.optDouble("distM", 0.0),
                        durationSeconds = obj.optLong("durSec", 0L),
                        movingSeconds = obj.optLong("movSec", 0L),
                        avgSpeedKmh = obj.optDouble("avgKmh", 0.0),
                        maxSpeedKmh = obj.optInt("maxKmh", 0),
                        climbMeters = obj.optInt("climbM", 0),
                        descentMeters = obj.optInt("descentM", 0),
                        maxElevationM = obj.optDouble("maxEle", 0.0),
                        minElevationM = obj.optDouble("minEle", 0.0),
                        maxGradientPct = obj.optInt("maxGrad", 0),
                        points = pts
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistLocked(context: Context, list: List<TripRecord>) {
        try {
            val arr = JSONArray()
            for (rec in list) {
                val obj = JSONObject()
                obj.put("id", rec.id)
                obj.put("title", rec.title)
                obj.put("mode", rec.modeLabel)
                obj.put("startMs", rec.startTimeMs)
                obj.put("endMs", rec.endTimeMs)
                obj.put("distM", rec.distanceMeters)
                obj.put("durSec", rec.durationSeconds)
                obj.put("movSec", rec.movingSeconds)
                obj.put("avgKmh", rec.avgSpeedKmh)
                obj.put("maxKmh", rec.maxSpeedKmh)
                obj.put("climbM", rec.climbMeters)
                obj.put("descentM", rec.descentMeters)
                obj.put("maxEle", rec.maxElevationM)
                obj.put("minEle", rec.minElevationM)
                obj.put("maxGrad", rec.maxGradientPct)

                val ptsArr = JSONArray()
                for (p in rec.points) {
                    val po = JSONObject()
                    po.put("a", p.lat)
                    po.put("o", p.lon)
                    if (!p.eleM.isNaN()) po.put("e", p.eleM)
                    po.put("t", p.timestampMs)
                    po.put("s", p.speedKmh.toDouble())
                    ptsArr.put(po)
                }
                obj.put("points", ptsArr)
                arr.put(obj)
            }
            val file = File(context.filesDir, FILE_NAME)
            val tmp = File(context.filesDir, "$FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(arr.toString())
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun downsamplePoints(points: List<RecordedTrackPoint>, maxPoints: Int = 360): List<RecordedTrackPoint> {
        if (points.size <= maxPoints) return points
        val out = ArrayList<RecordedTrackPoint>(maxPoints)
        val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
        for (i in 0 until maxPoints) {
            val idx = (i * step).roundToInt().coerceIn(0, points.lastIndex)
            out.add(points[idx])
        }
        return out
    }

    fun computeCumulativeMeters(points: List<RecordedTrackPoint>): DoubleArray {
        val cum = DoubleArray(points.size)
        var acc = 0.0
        for (i in 1 until points.size) {
            val a = GeoPoint(points[i - 1].lat, points[i - 1].lon)
            val b = GeoPoint(points[i].lat, points[i].lon)
            acc += a.distanceToAsDouble(b)
            cum[i] = acc
        }
        return cum
    }

    fun computeKmSplits(record: TripRecord): List<KmSplit> {
        val pts = record.points
        if (pts.size < 2) return emptyList()
        val splits = mutableListOf<KmSplit>()
        var kmIdx = 1
        var segDist = 0.0
        var segClimb = 0.0
        var segStartTime = pts.first().timestampMs
        var lastEle = pts.first().eleM

        for (i in 1 until pts.size) {
            val d = GeoPoint(pts[i - 1].lat, pts[i - 1].lon)
                .distanceToAsDouble(GeoPoint(pts[i].lat, pts[i].lon))
            segDist += d
            val ele = pts[i].eleM
            if (!ele.isNaN() && !lastEle.isNaN()) {
                val diff = ele - lastEle
                if (diff in 1.5..45.0) segClimb += diff
            }
            if (!ele.isNaN()) lastEle = ele

            if (segDist >= 1000.0 || i == pts.lastIndex) {
                if (segDist >= 80.0 || splits.isEmpty()) {
                    val dtSec = ((pts[i].timestampMs - segStartTime) / 1000L).coerceAtLeast(1L)
                    val spd = ((segDist / 1000.0) / (dtSec / 3600.0)).coerceIn(0.0, 220.0)
                    splits.add(
                        KmSplit(
                            kmIndex = kmIdx++,
                            distanceMeters = segDist,
                            durationSeconds = dtSec,
                            avgSpeedKmh = spd,
                            climbMeters = segClimb.roundToInt()
                        )
                    )
                }
                segDist = 0.0
                segClimb = 0.0
                segStartTime = pts[i].timestampMs
            }
        }
        return splits
    }

    fun computeBadges(record: TripRecord): List<TripBadge> {
        val badges = mutableListOf<TripBadge>()
        if (record.maxElevationM > 50.0) {
            badges.add(
                TripBadge(
                    icon = "🏔️",
                    title = "Highest Point",
                    value = "${record.maxElevationM.roundToInt()} m",
                    subtitle = "Range ${record.minElevationM.roundToInt()}–${record.maxElevationM.roundToInt()} m",
                    accentColorHex = "#FF7043"
                )
            )
        }
        badges.add(
            TripBadge(
                icon = "⚡",
                title = "Top Speed",
                value = "${record.maxSpeedKmh} km/h",
                subtitle = String.format("Average %.1f km/h", record.avgSpeedKmh),
                accentColorHex = "#00E5FF"
            )
        )
        if (record.climbMeters > 10 || record.maxGradientPct > 2) {
            val gradLabel = if (record.maxGradientPct > 0) "${record.maxGradientPct}% Steep" else "+${record.climbMeters} m"
            badges.add(
                TripBadge(
                    icon = "🔥",
                    title = "Steepest Climb",
                    value = gradLabel,
                    subtitle = "Total climb +${record.climbMeters} m • Descent -${record.descentMeters} m",
                    accentColorHex = "#FFB300"
                )
            )
        }
        val efficiencyPct = if (record.durationSeconds > 0L) {
            ((record.movingSeconds * 100L) / record.durationSeconds).coerceIn(1L, 100L)
        } else {
            100L
        }
        badges.add(
            TripBadge(
                icon = "⏱️",
                title = "Moving Efficiency",
                value = "$efficiencyPct%",
                subtitle = "Moving ${formatCompactDuration(record.movingSeconds)} of ${formatCompactDuration(record.durationSeconds)}",
                accentColorHex = "#00E676"
            )
        )
        return badges
    }

    fun formatCompactDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return when {
            h > 0L -> String.format("%dh %02dm", h, m)
            m > 0L -> String.format("%dm %02ds", m, sec)
            else -> "${sec}s"
        }
    }

    /**
     * Generates a realistic 18.4 km Bromo mountain climb demo trip so users can
     * immediately experience the 3D Diorama, Flyover 3D, Touch Scrubber, and Studio Share 3D.
     */
    fun buildDemoBromoTrip(): TripRecord {
        val count = 120
        val now = System.currentTimeMillis()
        val durationSec = 47L * 60L + 12L
        val startMs = now - durationSec * 1000L
        val pts = ArrayList<RecordedTrackPoint>(count)

        val baseLat = -7.9425
        val baseLon = 112.9530
        for (i in 0 until count) {
            val t = i.toDouble() / (count - 1).toDouble()
            // Winding mountain switchback path
            val lat = baseLat + t * 0.082 + sin(t * PI * 4.5) * 0.011
            val lon = baseLon + t * 0.075 + cos(t * PI * 3.2) * 0.014
            // Realistic elevation climb from 820m to 2329m with ridge undulations
            val ele = 820.0 + t * 1350.0 + sin(t * PI * 3.0) * 145.0 + sin(t * PI * 9.0) * 32.0
            val spd = (24.0 + cos(t * PI * 5.0) * 18.0 + (1.0 - t) * 20.0).coerceIn(14.0, 68.0).toFloat()
            val ts = startMs + (t * durationSec * 1000.0).toLong()
            pts.add(RecordedTrackPoint(lat, lon, ele, ts, spd))
        }
        return TripRecord(
            id = "demo_bromo_3d",
            title = "Mount Bromo Tour (3D Demo)",
            modeLabel = "Motorbike",
            startTimeMs = startMs,
            endTimeMs = now,
            distanceMeters = 18420.0,
            durationSeconds = durationSec,
            movingSeconds = 41L * 60L + 18L,
            avgSpeedKmh = 36.8,
            maxSpeedKmh = 68,
            climbMeters = 842,
            descentMeters = 215,
            maxElevationM = 2329.0,
            minElevationM = 820.0,
            maxGradientPct = 14,
            points = pts
        )
    }
}
