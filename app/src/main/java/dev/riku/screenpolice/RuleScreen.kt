package dev.riku.screenpolice

import android.content.Intent
import android.provider.Settings
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

private val Night = Color(Palette.NIGHT)
private val Day = Color(Palette.DAY)
private val Blocked = Color(Palette.BLOCKED)

@Composable
fun RuleScreen(
    rule: Rule,
    progress: Progress,
    apps: List<InstalledApp>?,
    hasAccess: Boolean,
    update: ((Rule) -> Rule) -> Unit,
    onPick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(0f to Color(Palette.BACKGROUND_TOP), 0.5f to colors.background)),
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Screen Police", color = colors.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Switch(
                    rule.enabled,
                    { on -> update { it.copy(enabled = on) } },
                    Modifier.semantics { contentDescription = "Limits on" },
                )
            }
            if (hasAccess) Status(rule, progress) else AccessNeeded()
            Column(Modifier.alpha(if (rule.enabled) 1f else 0.5f), Arrangement.spacedBy(16.dp)) {
                ChosenApps(rule, apps, onPick)
                Panel {
                    PanelTitle(R.drawable.ic_night, Night, "Night")
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                        TimeTile("From", rule.nightStart, Modifier.weight(1f)) { m -> update { it.copy(nightStart = m) } }
                        TimeTile("To", rule.nightEnd, Modifier.weight(1f)) { m -> update { it.copy(nightEnd = m) } }
                    }
                    LimitRows("Night", rule.night) { limit -> update { it.copy(night = limit) } }
                }
                Panel {
                    PanelTitle(R.drawable.ic_day, Day, "Day", "The rest of the time")
                    LimitRows("Day", rule.day) { limit -> update { it.copy(day = limit) } }
                }
            }
            Text(
                "Chosen apps share the allowed use. Only time with one of them on screen counts.",
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(28.dp))
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .padding(20.dp),
    Arrangement.spacedBy(16.dp),
    content = content,
)

@Composable
private fun PanelTitle(@DrawableRes icon: Int, tint: Color, title: String, detail: String? = null) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint)
        Text(title, Modifier.weight(1f), MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        detail?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    }

@Composable
private fun AccessNeeded() {
    val context = LocalContext.current
    Panel {
        Text("One step left", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall)
        Text(
            "Turn on Screen Police in Accessibility settings, under Installed apps. Until then nothing is counted or blocked.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button({ context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.fillMaxWidth()) {
            Text("Open settings")
        }
    }
}

@Composable
private fun Status(rule: Rule, progress: Progress) {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = ZonedDateTime.now()
        }
    }
    val step = RuleEngine.step(rule, progress, now, 0, false)
    val period = RuleEngine.periodAt(rule, now)
    val limit = RuleEngine.limitIn(rule, period)
    val nowMs = now.toInstant().toEpochMilli()
    val left = when (step.phase) {
        Phase.OFF -> 0
        Phase.ALLOWED -> limit.allowanceMs - step.progress.usedMs
        Phase.BLOCKED -> step.progress.blockedUntil - nowMs
    }
    val whole = if (step.phase == Phase.BLOCKED) RuleEngine.blockLength(rule, step.progress) else limit.allowanceMs
    val accent = if (step.phase == Phase.BLOCKED) Blocked else if (period.isNight) Night else Day
    val fraction by animateFloatAsState((left.toFloat() / whole).coerceIn(0f, 1f))
    val track = MaterialTheme.colorScheme.surfaceVariant

    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        Arrangement.spacedBy(20.dp),
        Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(228.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = Stroke(12.dp.toPx(), cap = StrokeCap.Round)
                val corner = Offset(stroke.width / 2, stroke.width / 2)
                val box = Size(size.width - stroke.width, size.height - stroke.width)
                drawArc(track, 0f, 360f, false, corner, box, style = stroke)
                if (fraction > 0) drawArc(accent, -90f, 360 * fraction, false, corner, box, style = stroke)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(if (period.isNight) R.drawable.ic_night else R.drawable.ic_day), null, Modifier.size(24.dp), accent)
                Text(
                    if (step.phase == Phase.OFF) "Off" else countdown(left),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = TextStyle(fontSize = 48.sp, fontWeight = FontWeight.Light, fontFeatureSettings = "tnum"),
                )
                Text(
                    when (step.phase) {
                        Phase.OFF -> if (rule.enabled) "no apps chosen" else "limits are off"
                        Phase.ALLOWED -> "of use left"
                        Phase.BLOCKED -> "until unblocked"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            when {
                rule.nightStart == rule.nightEnd -> "Night limit all day"
                period.isNight -> "Night limit until ${clock(rule.nightEnd)}"
                else -> "Day limit until ${clock(rule.nightStart)}"
            },
            Modifier.clip(CircleShape).background(track).padding(horizontal = 16.dp, vertical = 8.dp),
            MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun ChosenApps(rule: Rule, apps: List<InstalledApp>?, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val chosen = apps.orEmpty().filter { it.packageName in rule.packages }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainer)
            .clickable(role = Role.Button, onClick = onPick)
            .padding(20.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Limited apps", color = colors.onSurface, style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    rule.packages.isEmpty() -> "Choose the apps to limit"
                    chosen.size in 1..2 -> chosen.joinToString { it.label }
                    else -> "${rule.packages.size} chosen"
                },
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            chosen.take(4).forEach { Image(it.icon, null, Modifier.size(36.dp)) }
        }
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), colors.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeTile(label: String, minute: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceVariant)
            .clickable(role = Role.Button) { open = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Text(clock(minute), color = colors.onSurface, style = MaterialTheme.typography.titleLarge)
    }
    if (!open) return
    val state = rememberTimePickerState(minute / 60, minute % 60, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton({
                onChange(state.hour * 60 + state.minute)
                open = false
            }) { Text("Save") }
        },
        dismissButton = { TextButton({ open = false }) { Text("Cancel") } },
        text = { TimePicker(state) },
    )
}

@Composable
private fun LimitRows(period: String, limit: Limit, onChange: (Limit) -> Unit) {
    MinutesRow(period, "Allowed use", limit.allowanceMinutes) { onChange(limit.copy(allowanceMinutes = it)) }
    MinutesRow(period, "Then block for", limit.blockMinutes) { onChange(limit.copy(blockMinutes = it)) }
}

private val MINUTE_CHOICES = listOf(1, 2, 5, 10, 15, 20, 25, 30, 45, 60, 90, 120, 180, 240)

@Composable
private fun MinutesRow(period: String, label: String, minutes: Int, onChange: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), MaterialTheme.colorScheme.onSurface)
    StepButton("−", "$period, $label: less", MINUTE_CHOICES.lastOrNull { it < minutes }, onChange)
    Text(
        duration(minutes),
        Modifier.widthIn(min = 84.dp),
        MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
    )
    StepButton("+", "$period, $label: more", MINUTE_CHOICES.firstOrNull { it > minutes }, onChange)
}

@Composable
private fun StepButton(sign: String, description: String, target: Int?, onChange: (Int) -> Unit) = Box(
    Modifier.size(44.dp)
        .alpha(if (target == null) 0.4f else 1f)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.surfaceVariant)
        .clickable(enabled = target != null, role = Role.Button) { target?.let(onChange) }
        .semantics { contentDescription = description },
    Alignment.Center,
) {
    Text(sign, color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp)
}

private fun duration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

@Composable
private fun clock(minute: Int): String =
    if (DateFormat.is24HourFormat(LocalContext.current)) "%02d:%02d".format(minute / 60, minute % 60)
    else "%d:%02d %s".format((minute / 60 + 11) % 12 + 1, minute % 60, if (minute < 720) "AM" else "PM")
