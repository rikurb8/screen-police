package dev.riku.screenpolice

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay

private const val NIGHTS_SHOWN = 7

@Composable
fun ReportScreen(nights: List<Night>, sendsReport: Boolean, onSendsReport: (Boolean) -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    WhileVisible {
        nowMs = System.currentTimeMillis()
        delay(10_000)
    }
    val done = nights.filter { it.end <= nowMs }.takeLast(NIGHTS_SHOWN)
    val last = done.lastOrNull()
    val verdict = last?.let(::verdict) ?: Verdict(Mood.WATCHING, "Nothing on file yet. Ask me again after tonight.")

    Column(
        Modifier.fillMaxSize().background(Color(Palette.DAY_SKY)).statusBarsPadding().background(Ink)
            .verticalScroll(rememberScrollState()),
    ) {
        Scene(
            verdict.mood,
            isNight = false,
            last?.let { bigTime(it.usedMs) } ?: "-- MIN",
            if (verdict.mood == Mood.SHOUTING) Red else Yellow,
            "REPORT",
            last?.let { "${clockAt(context, it.start)}-${clockAt(context, it.end)}" } ?: "",
        )
        Column(Modifier.padding(horizontal = 10.dp)) { MessageBox { Text(verdict.line) } }
        Column(Modifier.padding(horizontal = 10.dp, vertical = 14.dp).navigationBarsPadding(), Arrangement.spacedBy(8.dp)) {
            if (last != null) {
                Fact("Used", usedTime(last.usedMs))
                Fact("Locked", if (last.locks == 0) "never" else times(last.locks))
                Fact("Came back", if (last.comebacks == 0) "never" else times(last.comebacks))
                Fact("Last seen", if (last.lastSeen == 0L) "not at all" else clockAt(context, last.lastSeen))
            }
            if (done.size > 1) {
                Text("LAST ${done.size} NIGHTS", Modifier.padding(start = 8.dp, top = 14.dp), Yellow)
                val most = done.maxOf { it.usedMs }.coerceAtLeast(1)
                done.forEach { NightBar(it, it.usedMs.toFloat() / most, it === last) }
            }
            NoticeSwitch(sendsReport, onSendsReport)
            SlabButton("DONE", Modifier.fillMaxWidth(), onDone)
        }
    }
}

/** With units, as the clock in the same spot on the main screen shows minutes and seconds. */
private fun bigTime(ms: Long): String {
    val minutes = usedMinutes(ms)
    return if (minutes < 60) "$minutes MIN" else "${minutes / 60}H ${minutes % 60}M"
}

@Composable
private fun Fact(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics(mergeDescendants = true) {}) {
    Text(label, Modifier.weight(1f), Muted)
    Text(value)
}

/** Named after the morning it ended on. */
@Composable
private fun NightBar(night: Night, share: Float, isLast: Boolean) {
    val day = Instant.ofEpochMilli(night.end).atZone(ZoneId.systemDefault()).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Text(day, Modifier.widthIn(min = 34.dp), if (isLast) Cream else Muted)
        Box(Modifier.weight(1f).height(16.dp).background(Color(Palette.NIGHT_SKY))) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(if (isLast) Yellow else Empty))
        }
        // Room for "1 h 15 min" in every row, so that all bars have the same scale.
        val labelWidth = with(LocalDensity.current) { 110.sp.toDp() }
        Text(usedTime(night.usedMs), Modifier.width(labelWidth), if (isLast) Cream else Muted, textAlign = TextAlign.End)
    }
}

/** On only while Android lets the app send notifications. */
@Composable
private fun NoticeSwitch(isOn: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(canNotify(context)) }
    var wasRefused by remember { mutableStateOf(false) }
    WhileVisible {
        isAllowed = canNotify(context)
        delay(1_000)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        isAllowed = granted
        wasRefused = !granted
        if (granted) onChange(true)
    }
    Column(Modifier.padding(top = 8.dp)) {
        YesNo("Morning notice", isOn && isAllowed) { on ->
            if (on && !isAllowed) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else onChange(on)
        }
        if (wasRefused && !isAllowed) {
            Text("Android doesn't let me send notifications.", Modifier.padding(horizontal = 8.dp), Muted)
            SlabButton("ALLOW IN SETTINGS", Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }
    }
}

private fun canNotify(context: Context) = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
