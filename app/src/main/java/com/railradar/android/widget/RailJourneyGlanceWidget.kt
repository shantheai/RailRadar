package com.railradar.android.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.railradar.android.MainActivity

object WidgetKeys {
  val TRAIN_NO = stringPreferencesKey("widget_train_no")
  val TRAIN_NAME = stringPreferencesKey("widget_train_name")
  val SPEED_KMH = intPreferencesKey("widget_speed_kmh")
  val DELAY_MIN = intPreferencesKey("widget_delay_min")
  val NEXT_STATION = stringPreferencesKey("widget_next_station")
  val PLATFORM = stringPreferencesKey("widget_platform")
}

class RailJourneyGlanceWidget : GlanceAppWidget() {

  override val stateDefinition = PreferencesGlanceStateDefinition

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    provideContent {
      GlanceTheme {
        val prefs = currentState<androidx.datastore.preferences.core.Preferences>()
        val trainNo = prefs[WidgetKeys.TRAIN_NO] ?: "22436"
        val trainName = prefs[WidgetKeys.TRAIN_NAME] ?: "Vande Bharat Express"
        val speed = prefs[WidgetKeys.SPEED_KMH] ?: 96
        val delay = prefs[WidgetKeys.DELAY_MIN] ?: 0
        val nextStation = prefs[WidgetKeys.NEXT_STATION] ?: "PRYJ"
        val platform = prefs[WidgetKeys.PLATFORM] ?: "1"

        JourneyWidgetContent(
          trainNo = trainNo,
          trainName = trainName,
          speedKmh = speed,
          delayMinutes = delay,
          nextStation = nextStation,
          platformNumber = platform,
        )
      }
    }
  }
}

@Composable
private fun JourneyWidgetContent(
  trainNo: String,
  trainName: String,
  speedKmh: Int,
  delayMinutes: Int,
  nextStation: String,
  platformNumber: String,
) {
  val delayText = if (delayMinutes <= 4) "On time" else "+$delayMinutes min"
  val delayColor = when {
    delayMinutes <= 4 -> Color(0xFF10B981)
    delayMinutes <= 30 -> Color(0xFFFBBF24)
    else -> Color(0xFFF87171)
  }

  Column(
    modifier = GlanceModifier
      .fillMaxSize()
      .background(Color(0xFF090E1A))
      .padding(14.dp)
      .clickable(actionStartActivity<MainActivity>()),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = GlanceModifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "RAILRADAR · $trainNo",
        style = TextStyle(
          color = ColorProvider(Color(0xFFF59E0B)),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        ),
      )
      Spacer(modifier = GlanceModifier.defaultWeight())
      Text(
        text = delayText,
        style = TextStyle(
          color = ColorProvider(delayColor),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        ),
      )
    }
    Spacer(modifier = GlanceModifier.height(4.dp))
    Text(
      text = trainName,
      maxLines = 1,
      style = TextStyle(
        color = ColorProvider(Color(0xFFF1F5F9)),
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
      ),
    )
    Spacer(modifier = GlanceModifier.height(8.dp))
    Row(
      modifier = GlanceModifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "$speedKmh km/h",
        style = TextStyle(
          color = ColorProvider(Color(0xFFF1F5F9)),
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
        ),
      )
      Spacer(modifier = GlanceModifier.width(12.dp))
      Text(
        text = "Next: $nextStation · PF $platformNumber",
        style = TextStyle(
          color = ColorProvider(Color(0xFF94A3B8)),
          fontSize = 13.sp,
        ),
      )
    }
  }
}

class RailJourneyGlanceReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = RailJourneyGlanceWidget()
}

object RailJourneyWidgetUpdater {
  suspend fun updateSnapshot(
    context: Context,
    trainNumber: String,
    trainName: String,
    speedKmh: Int,
    delayMinutes: Int,
    nextStation: String,
    platformNumber: String,
  ) {
    runCatching {
      val manager = GlanceAppWidgetManager(context)
      val ids = manager.getGlanceIds(RailJourneyGlanceWidget::class.java)
      val widget = RailJourneyGlanceWidget()
      ids.forEach { glanceId ->
        updateAppWidgetState(context, glanceId) { prefs ->
          prefs[WidgetKeys.TRAIN_NO] = trainNumber
          prefs[WidgetKeys.TRAIN_NAME] = trainName
          prefs[WidgetKeys.SPEED_KMH] = speedKmh
          prefs[WidgetKeys.DELAY_MIN] = delayMinutes
          prefs[WidgetKeys.NEXT_STATION] = nextStation
          prefs[WidgetKeys.PLATFORM] = platformNumber
        }
        widget.update(context, glanceId)
      }
    }
  }
}
