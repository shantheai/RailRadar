package com.railradar.android.core.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.railradar.android.domain.model.JourneyLogEntry
import com.railradar.android.domain.model.StationInfo
import java.io.File
import java.io.FileOutputStream

/**
 * Generates high-contrast Obsidian Carbon (#0A0F1A) & Signal Amber (#F59E0B) visual cards
 * for Android share sheets ("My Year by Rail" Passport poster & spoiler-free Mystery ticket).
 */
object ShareCardExporter {

  private const val BG = "#0A0F1A"
  private const val CARD = "#111827"
  private const val BORDER = "#2A364F"
  private const val AMBER = "#F59E0B"
  private const val AMBER_SOFT = "#FDE68A"
  private const val TEXT = "#F8FAFC"
  private const val MUTED = "#94A3B8"
  private const val EMERALD = "#10B981"

  fun shareYearByRailPoster(
    context: Context,
    journeys: List<JourneyLogEntry>,
    stations: List<StationInfo>,
    zonesUnlocked: Int,
    zonesTotal: Int = 17,
  ): Result<Unit> {
    val bmp = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.parseColor(BG))

    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(CARD) }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(BORDER)
      style = Paint.Style.STROKE
      strokeWidth = 3f
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(TEXT)
      textSize = 58f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(MUTED)
      textSize = 26f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(AMBER)
      textSize = 54f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    // Outer frame
    c.drawRoundRect(RectF(42f, 42f, 1038f, 1398f), 40f, 40f, cardPaint)
    c.drawRoundRect(RectF(42f, 42f, 1038f, 1398f), 40f, 40f, strokePaint)

    // Header bar
    c.drawText("RAILRADAR PASSPORT", 96f, 128f, labelPaint.apply { color = Color.parseColor(AMBER) })
    c.drawText("My Year by Rail", 96f, 200f, titlePaint)
    labelPaint.color = Color.parseColor(MUTED)
    c.drawText("Indian Railways Journey Log · Offline Verified", 96f, 246f, labelPaint)

    // India bounding-box map frame with glowing travelled route lines
    val mapRect = RectF(96f, 290f, 984f, 880f)
    val mapBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#060C18") }
    c.drawRoundRect(mapRect, 28f, 28f, mapBg)
    c.drawRoundRect(mapRect, 28f, 28f, strokePaint)

    // Subtle simplified India silhouette polygon
    val indiaOutline = listOf(
      34.0 to 74.5, 31.0 to 77.5, 28.5 to 80.5, 27.5 to 88.0, 28.0 to 94.5,
      24.5 to 93.0, 22.0 to 88.5, 19.0 to 84.8, 13.0 to 80.3, 8.2 to 77.5,
      11.5 to 75.5, 19.0 to 72.8, 22.8 to 69.5, 27.0 to 70.5, 31.5 to 74.0,
    )
    fun toScreen(lat: Double, lon: Double): Pair<Float, Float> {
      val x = mapRect.left + 60f + ((lon - 67.5) / 29.0).toFloat().coerceIn(0f, 1f) * (mapRect.width() - 120f)
      val y = mapRect.top + 48f + ((36.0 - lat) / 29.0).toFloat().coerceIn(0f, 1f) * (mapRect.height() - 96f)
      return x to y
    }
    val outlinePath = Path()
    indiaOutline.forEachIndexed { i, (lat, lon) ->
      val (x, y) = toScreen(lat, lon)
      if (i == 0) outlinePath.moveTo(x, y) else outlinePath.lineTo(x, y)
    }
    outlinePath.close()
    c.drawPath(outlinePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#132033")
      style = Paint.Style.FILL
    })
    c.drawPath(outlinePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#334155")
      style = Paint.Style.STROKE
      strokeWidth = 3f
    })

    // Glowing Signal Amber travelled routes
    val stByCode = stations.associateBy { it.code.uppercase(java.util.Locale.US) }
    val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(110, 245, 158, 11)
      style = Paint.Style.STROKE
      strokeWidth = 10f
      strokeCap = Paint.Cap.ROUND
    }
    val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(AMBER_SOFT)
      style = Paint.Style.STROKE
      strokeWidth = 4f
      strokeCap = Paint.Cap.ROUND
    }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(AMBER) }
    journeys.forEach { j ->
      val a = stByCode[j.fromCode.uppercase(java.util.Locale.US)] ?: return@forEach
      val b = stByCode[j.toCode.uppercase(java.util.Locale.US)] ?: return@forEach
      val (ax, ay) = toScreen(a.latitude, a.longitude)
      val (bx, by) = toScreen(b.latitude, b.longitude)
      c.drawLine(ax, ay, bx, by, glowPaint)
      c.drawLine(ax, ay, bx, by, corePaint)
      c.drawCircle(ax, ay, 7f, dotPaint)
      c.drawCircle(bx, by, 7f, dotPaint)
    }

    // Stats Grid
    val totalKm = journeys.sumOf { it.distanceKm }
    val uniqueStations = journeys.flatMap {
      listOf(it.fromCode.uppercase(java.util.Locale.US), it.toCode.uppercase(java.util.Locale.US))
    }.distinct().size
    val longest = journeys.maxByOrNull { it.distanceKm }

    val stats = listOf(
      "TOTAL DISTANCE" to String.format(java.util.Locale.US, "%,d km", totalKm),
      "TRAINS RIDDEN" to journeys.size.toString(),
      "STATIONS VISITED" to uniqueStations.toString(),
      "ZONES COVERED" to "$zonesUnlocked / $zonesTotal",
    )
    stats.forEachIndexed { idx, (lbl, v) ->
      val col = idx % 2
      val row = idx / 2
      val sx = 96f + col * 460f
      val sy = 960f + row * 150f
      c.drawRoundRect(RectF(sx, sy, sx + 428f, sy + 122f), 22f, 22f, mapBg)
      c.drawText(lbl, sx + 28f, sy + 42f, labelPaint)
      c.drawText(v, sx + 28f, sy + 96f, valPaint)
    }

    // Longest Ride footer
    c.drawRoundRect(RectF(96f, 1264f, 984f, 1344f), 20f, 20f, mapBg)
    val longestText = if (longest != null) {
      "LONGEST RIDE: ${longest.trainNumber} (${longest.fromCode} → ${longest.toCode} · ${longest.distanceKm} km)"
    } else {
      "Log your first ride to illuminate routes across India"
    }
    c.drawText(longestText, 124f, 1314f, labelPaint.apply {
      color = Color.parseColor(EMERALD)
      textSize = 24f
    })

    return shareBitmap(context, bmp, "railradar_year_by_rail.png", "My Year by Rail · $totalKm km across Indian Railways")
  }

  fun shareMysteryTicket(
    context: Context,
    dateKey: String,
    attemptsUsed: Int,
    streak: Int,
    solved: Boolean,
  ): Result<Unit> {
    val safeDate = dateKey.replace(Regex("[^0-9A-Za-z_-]"), "_")
    val bmp = Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.parseColor(BG))

    val card = RectF(32f, 32f, 928f, 508f)
    c.drawRoundRect(card, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(CARD) })
    c.drawRoundRect(card, 32f, 32f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(AMBER)
      style = Paint.Style.STROKE
      strokeWidth = 4f
    })

    val header = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(AMBER)
      textSize = 28f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val big = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(TEXT)
      textSize = 54f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(MUTED)
      textSize = 30f
    }

    c.drawText("RAILRADAR · DAILY MYSTERY TICKET", 80f, 108f, header)
    c.drawText(if (solved) "STATION IDENTIFIED ✓" else "IN PROGRESS", 80f, 198f, big)
    c.drawText("Date: $dateKey  ·  Spoiler-Free Pass", 80f, 260f, sub)

    val shownAttempts = attemptsUsed.coerceIn(0, 4)
    // Spoiler-free attempt pips
    for (i in 0 until 4) {
      val fill = when {
        i < shownAttempts - 1 -> "#EF4444"
        i == shownAttempts - 1 && solved -> EMERALD
        i < shownAttempts -> "#EF4444"
        else -> "#1E293B"
      }
      c.drawRoundRect(RectF(80f + i * 96f, 308f, 156f + i * 96f, 384f), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(fill)
      })
    }

    c.drawText("Attempts: $shownAttempts/4   ·   Streak: $streak days", 80f, 448f, header.apply {
      color = Color.parseColor(if (solved) EMERALD else MUTED)
    })

    return shareBitmap(
      context,
      bmp,
      "railradar_mystery_$safeDate.png",
      "RailRadar Daily Mystery ($dateKey): ${if (solved) "Solved in $shownAttempts" else "Playing"} · Streak $streak",
    )
  }

  private fun shareBitmap(context: Context, bmp: Bitmap, filename: String, shareText: String): Result<Unit> {
    return try {
      val dir = File(context.cacheDir, "shared").apply { mkdirs() }
      val outFile = File(dir, filename)
      FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 95, fos) }
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, shareText)
        clipData = android.content.ClipData.newRawUri("RailRadar Card", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      val chooser = Intent.createChooser(intent, "Share RailRadar Card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      android.os.Handler(android.os.Looper.getMainLooper()).post {
        runCatching { context.startActivity(chooser) }
      }
      Result.success(Unit)
    } catch (e: Throwable) {
      Result.failure(e)
    } finally {
      bmp.recycle()
    }
  }
}
