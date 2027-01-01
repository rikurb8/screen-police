package dev.riku.screenpolice

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime
import kotlinx.coroutines.delay

private const val SCENE_HEIGHT = 58

@Composable
fun RuleScreen(
    rule: Rule,
    progress: Progress,
    apps: List<InstalledApp>?,
    hasAccess: Boolean,
    update: ((Rule) -> Rule) -> Unit,
    onPick: () -> Unit,
) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = ZonedDateTime.now()
        }
    }
    val isNight = RuleEngine.periodAt(rule, now).isNight
    val sky = Color(if (isNight) Palette.NIGHT_SKY else Palette.DAY_SKY)

    Column(
        Modifier.fillMaxSize().background(sky).statusBarsPadding().background(Ink).verticalScroll(rememberScrollState()),
    ) {
        val duty = duty(rule, progress, now, hasAccess)
        Scene(duty, isNight)
        Column(Modifier.background(Ink).padding(horizontal = 10.dp)) {
            MessageBox {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(duty.line)
                    if (duty.total > 0) MinuteBar(duty.left, duty.total)
                    if (!hasAccess) {
                        SlabButton("OPEN SETTINGS", Modifier.fillMaxWidth()) {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                    }
                }
            }
        }
        Menu(rule, apps, update, onPick)
    }
}

/** What the cop is doing now. [total] is 0 when no time is running. */
private class Duty(val mood: Mood, val line: String, val title: String, val until: String, val left: Long = 0, val total: Long = 0)

@Composable
private fun duty(rule: Rule, progress: Progress, now: ZonedDateTime, hasAccess: Boolean): Duty {
    val context = LocalContext.current
    val period = RuleEngine.periodAt(rule, now)
    val limit = RuleEngine.limitIn(rule, period)
    val title = if (period.isNight) "NIGHT" else "DAY"
    val until = if (rule.nightStart == rule.nightEnd) "ALWAYS" else "TO " + clock(context, if (period.isNight) rule.nightEnd else rule.nightStart)
    if (!hasAccess) {
        return Duty(Mood.ASLEEP, "I can't see a thing. Turn on Screen Police in Accessibility settings, under Installed apps.", title, until)
    }
    if (!rule.enabled) return Duty(Mood.ASLEEP, "Zzz... Off duty. Nobody is watching the clock.", title, until)
    if (rule.packages.isEmpty()) return Duty(Mood.WATCHING, "Who am I looking for? Put some apps on the wanted list.", title, until)

    val step = RuleEngine.step(rule, progress, now, 0, false)
    if (step.phase == Phase.BLOCKED) {
        val end = clockAt(context, step.progress.blockedUntil)
        return Duty(
            Mood.SHOUTING, "Not so fast. Sit tight.", "LOCKED", "TO $end",
            step.nextCheckMs, RuleEngine.blockLength(rule, step.progress),
        )
    }
    val left = limit.allowanceMs - step.progress.usedMs
    val isLow = left <= minOf(5 * MINUTE_MS, limit.allowanceMs / 4)
    val minutes = ((left + MINUTE_MS - 1) / MINUTE_MS).toInt()
    val mood = if (isLow) Mood.STERN else if (period.isNight) Mood.WATCHING else Mood.RELAXED
    return Duty(mood, Lines.allowed(minutes, period.isNight, isLow), title, until, left, limit.allowanceMs)
}

@Composable
private fun Scene(duty: Duty, isNight: Boolean) = Box(Modifier.fillMaxWidth()) {
    val isBlocked = duty.mood == Mood.SHOUTING
    val scene = remember(isNight, duty.mood) { drawScene(SCENE_HEIGHT, isNight, duty.mood, isBlocked).asImageBitmap() }
    Image(
        scene,
        null,
        Modifier.fillMaxWidth().aspectRatio(SCENE_WIDTH / SCENE_HEIGHT.toFloat()),
        contentScale = ContentScale.FillBounds,
        filterQuality = FilterQuality.None,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.SpaceBetween) {
        val isLong = duty.left > 60 * MINUTE_MS
        Text(
            if (duty.total > 0) countdown(duty.left) else "--:--",
            color = if (isBlocked) Red else Yellow,
            fontFamily = Arcade,
            fontSize = if (isLong) 26.sp else 36.sp,
            lineHeight = 44.sp,
        )
        Column(Modifier.padding(top = 4.dp), horizontalAlignment = Alignment.End) {
            Text(duty.title, fontFamily = Arcade, fontSize = 12.sp, lineHeight = 20.sp)
            Text(duty.until, lineHeight = 20.sp)
        }
    }
}

/** One block per minute, or per more when they would get too thin. */
@Composable
private fun MinuteBar(left: Long, total: Long) {
    val minutes = (total / MINUTE_MS).toInt().coerceAtLeast(1)
    val blocks = if (minutes <= 30) minutes else 30
    val lit = Math.ceilDiv(left * blocks, total).toInt()
    Row(Modifier.fillMaxWidth().height(16.dp).clearAndSetSemantics {}, Arrangement.spacedBy(2.dp)) {
        repeat(blocks) { Box(Modifier.weight(1f).height(16.dp).background(if (it < lit) Yellow else Empty)) }
    }
}

@Composable
private fun Menu(rule: Rule, apps: List<InstalledApp>?, update: ((Rule) -> Rule) -> Unit, onPick: () -> Unit) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf("") }
    val toggle = { item: String -> open = if (open == item) "" else item }
    Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 16.dp).navigationBarsPadding()) {
        val names = apps.orEmpty().filter { it.packageName in rule.packages }.map { it.label }
        MenuItem(
            "Wanted apps",
            when {
                rule.packages.isEmpty() -> "Nobody yet"
                names.size in 1..3 -> names.joinToString()
                else -> "${rule.packages.size} on the list"
            },
            "EDIT",
            onClick = onPick,
        )
        val hours = if (rule.nightStart == rule.nightEnd) "always" else "${clock(context, rule.nightStart)}-${clock(context, rule.nightEnd)}"
        MenuItem("Night, $hours", summary(rule.night), if (open == "night") "CLOSE" else "EDIT", open == "night") { toggle("night") }
        if (open == "night") {
            Opened {
                TimeStepper("Starts", rule.nightStart) { minute -> update { it.copy(nightStart = minute) } }
                TimeStepper("Ends", rule.nightEnd) { minute -> update { it.copy(nightEnd = minute) } }
                LimitSteppers(rule.night) { limit -> update { it.copy(night = limit) } }
            }
        }
        MenuItem("Day, the rest", summary(rule.day), if (open == "day") "CLOSE" else "EDIT", open == "day") { toggle("day") }
        if (open == "day") {
            Opened { LimitSteppers(rule.day) { limit -> update { it.copy(day = limit) } } }
        }
        Row(
            Modifier.fillMaxWidth()
                .toggleable(rule.enabled, role = Role.Switch) { on -> update { it.copy(enabled = on) } }
                .heightIn(min = 60.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("On duty", Modifier.weight(1f))
            Row(Modifier.clearAndSetSemantics {}) {
                Choice("YES", rule.enabled)
                Choice("NO", !rule.enabled)
            }
        }
    }
}

/** Scrolls its content into view when it appears. */
@Composable
private fun Opened(content: @Composable () -> Unit) {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { view.bringIntoView() }
    Column(Modifier.bringIntoViewRequester(view)) { content() }
}

@Composable
private fun Choice(text: String, isOn: Boolean) = Text(
    text,
    Modifier.background(if (isOn) Yellow else Empty).padding(horizontal = 12.dp, vertical = 6.dp),
    if (isOn) Ink else Muted,
)

@Composable
private fun MenuItem(title: String, detail: String, action: String, isOpen: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
        Text(title, color = if (isOpen) Yellow else Cream)
        Text(detail, color = Muted, fontSize = 14.sp, lineHeight = 19.sp)
    }
    Text(action, Modifier.padding(start = 12.dp), Yellow)
}

private fun summary(limit: Limit) = "${duration(limit.allowanceMinutes)}, then locked ${duration(limit.blockMinutes)}"

@Composable
private fun LimitSteppers(limit: Limit, onChange: (Limit) -> Unit) {
    MinutesStepper("Allowed", limit.allowanceMinutes) { onChange(limit.copy(allowanceMinutes = it)) }
    MinutesStepper("Locked", limit.blockMinutes) { onChange(limit.copy(blockMinutes = it)) }
}

private val MINUTE_CHOICES = listOf(1, 2, 5, 10, 15, 20, 25, 30, 45, 60, 90, 120, 180, 240)

@Composable
private fun MinutesStepper(label: String, minutes: Int, onChange: (Int) -> Unit) = Stepper(
    label,
    duration(minutes),
    MINUTE_CHOICES.lastOrNull { it < minutes }?.let { { onChange(it) } },
    MINUTE_CHOICES.firstOrNull { it > minutes }?.let { { onChange(it) } },
)

private const val TIME_STEP = 15
private const val DAY_MINUTES = 24 * 60

/** Saves once the time has stood still: the times passed on the way could start a block. */
@Composable
private fun TimeStepper(label: String, minute: Int, onChange: (Int) -> Unit) {
    var draft by remember(minute) { mutableIntStateOf(minute) }
    val save by rememberUpdatedState { if (draft != minute) onChange(draft) }
    LaunchedEffect(draft) {
        delay(800)
        save()
    }
    DisposableEffect(Unit) { onDispose { save() } }
    Stepper(
        label,
        clock(LocalContext.current, draft),
        { draft = Math.floorMod(Math.ceilDiv(draft, TIME_STEP) * TIME_STEP - TIME_STEP, DAY_MINUTES) },
        { draft = (draft / TIME_STEP + 1) * TIME_STEP % DAY_MINUTES },
    )
}

@Composable
private fun Stepper(label: String, value: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f))
    StepButton("-", "$label: less", value, onLess)
    Text(value, Modifier.widthIn(min = 104.dp), textAlign = TextAlign.Center)
    StepButton("+", "$label: more", value, onMore)
}

/** Steps once per tap, and keeps stepping while held. */
@Composable
private fun StepButton(sign: String, description: String, value: String, onStep: (() -> Unit)?) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val step by rememberUpdatedState(onStep)
    var hasRepeated by remember { mutableStateOf(false) }
    LaunchedEffect(isPressed) {
        if (!isPressed) return@LaunchedEffect
        hasRepeated = false
        delay(450)
        while (true) {
            hasRepeated = true
            step?.invoke()
            delay(140)
        }
    }
    Box(
        Modifier.size(48.dp)
            .background(if (onStep == null) Ink else if (isPressed) Yellow else Empty)
            .clickable(interaction, null, role = Role.Button, onClickLabel = null, enabled = onStep != null) {
                if (!hasRepeated) step?.invoke()
            }
            .semantics {
                contentDescription = description
                stateDescription = value
            },
        Alignment.Center,
    ) {
        Text(sign, color = if (onStep == null) Empty else if (isPressed) Ink else Cream, fontSize = 22.sp)
    }
}

private fun duration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}
