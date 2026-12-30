package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import android.text.format.DateFormat
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var hasAccess by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = RuleStore(this)
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colors) { ScreenPoliceApp(store, hasAccess) }
        }
    }

    override fun onResume() {
        super.onResume()
        hasAccess = getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }
}

data class InstalledApp(val packageName: String, val label: String, val icon: ImageBitmap)

/** Apps with a launcher icon, without this one and the phone app (calls must always work). */
private fun installedApps(context: Context): List<InstalledApp> {
    val packages = context.packageManager
    val dialer = context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    return packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != context.packageName && it.packageName != dialer }
        .map {
            InstalledApp(
                it.packageName,
                it.applicationInfo.loadLabel(packages).toString(),
                it.applicationInfo.loadIcon(packages).toBitmap(96, 96).asImageBitmap(),
            )
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun ScreenPoliceApp(store: RuleStore, hasAccess: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loadedRule by store.rule.collectAsState(null)
    val progress by store.progress.collectAsState(Progress())
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { installedApps(context) }
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    val rule = loadedRule ?: return
    val update: ((Rule) -> Rule) -> Unit = { change -> scope.launch { store.updateRule(change) } }

    Scaffold { insets ->
        val modifier = Modifier.padding(insets).fillMaxSize()
        if (picking) {
            BackHandler { picking = false }
            AppPicker(apps, rule.packages, update, { picking = false }, modifier)
        } else {
            RuleScreen(rule, progress, apps, hasAccess, update, { picking = true }, modifier)
        }
    }
}

@Composable
private fun RuleScreen(
    rule: Rule,
    progress: Progress,
    apps: List<InstalledApp>?,
    hasAccess: Boolean,
    update: ((Rule) -> Rule) -> Unit,
    onPick: () -> Unit,
    modifier: Modifier,
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Screen Police", style = MaterialTheme.typography.headlineLarge)
        if (hasAccess) Status(rule, progress) else AccessNeeded()

        Card {
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(rule.enabled, role = Role.Switch) { on -> update { it.copy(enabled = on) } }
                    .padding(16.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                Text("Night limit", style = MaterialTheme.typography.titleMedium)
                Switch(rule.enabled, null)
            }
            HorizontalDivider()
            val names = apps?.filter { it.packageName in rule.packages }?.joinToString { it.label }.orEmpty()
            SettingRow("Apps", names.ifEmpty { if (rule.packages.isEmpty()) "None chosen" else "${rule.packages.size} chosen" }, onPick)
            HorizontalDivider()
            TimeRow("From", rule.startMinute) { minute -> update { it.copy(startMinute = minute) } }
            HorizontalDivider()
            TimeRow(if (rule.endMinute <= rule.startMinute) "Until (next day)" else "Until", rule.endMinute) { minute ->
                update { it.copy(endMinute = minute) }
            }
            HorizontalDivider()
            MinutesRow("Allowed use", rule.allowanceMinutes) { n -> update { it.copy(allowanceMinutes = n) } }
            HorizontalDivider()
            MinutesRow("Then block for", rule.blockMinutes) { n -> update { it.copy(blockMinutes = n) } }
        }
        Text(
            "The chosen apps share the allowed time. Only time with one of them on screen counts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccessNeeded() {
    val context = LocalContext.current
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text("Accessibility access is off", style = MaterialTheme.typography.titleMedium)
            Text("Nothing is blocked until you turn on Screen Police in Accessibility settings, under Installed apps.")
            Button({ context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Open settings") }
        }
    }
}

@Composable
private fun Status(rule: Rule, progress: Progress) {
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            tick++
        }
    }
    val step = remember(rule, progress, tick) { RuleEngine.step(rule, progress, ZonedDateTime.now(), 0, false) }
    val (title, detail) = when {
        !rule.enabled -> "Off" to "The night limit is switched off."
        rule.packages.isEmpty() -> "No apps chosen" to "Choose the apps to limit below."
        step.phase == Phase.BLOCKED ->
            "Blocked" to "Back in ${countdown(step.progress.blockedUntil - System.currentTimeMillis())}"
        step.phase == Phase.ALLOWED ->
            "${countdown(rule.allowanceMinutes * MINUTE_MS - step.progress.usedMs)} left" to "Used ${countdown(step.progress.usedMs)} so far."
        else -> "Ready for tonight" to "Starts at ${clock(rule.startMinute)}."
    }
    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(detail)
        }
    }
}

@Composable
private fun SettingRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Text(value, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun clock(minute: Int): String =
    if (DateFormat.is24HourFormat(LocalContext.current)) "%02d:%02d".format(minute / 60, minute % 60)
    else "%d:%02d %s".format((minute / 60 + 11) % 12 + 1, minute % 60, if (minute < 720) "AM" else "PM")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeRow(label: String, minute: Int, onChange: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(label, clock(minute)) { open = true }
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

private val MINUTE_CHOICES = listOf(1, 2, 5, 10, 15, 20, 25, 30, 45, 60, 90, 120)

@Composable
private fun MinutesRow(label: String, minutes: Int, onChange: (Int) -> Unit) {
    val less = MINUTE_CHOICES.lastOrNull { it < minutes }
    val more = MINUTE_CHOICES.firstOrNull { it > minutes }
    Row(
        Modifier.fillMaxWidth().padding(16.dp, 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        FilledTonalButton(
            { less?.let(onChange) },
            Modifier.semantics { contentDescription = "$label: less" },
            enabled = less != null,
        ) { Text("−") }
        Text("$minutes min", color = MaterialTheme.colorScheme.primary)
        FilledTonalButton(
            { more?.let(onChange) },
            Modifier.semantics { contentDescription = "$label: more" },
            enabled = more != null,
        ) { Text("+") }
    }
}

@Composable
private fun AppPicker(
    apps: List<InstalledApp>?,
    chosen: Set<String>,
    update: ((Rule) -> Rule) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Apps chosen before the picker opened come first; rows don't jump when tapped.
    val chosenAtOpen = remember { chosen }
    val shown = remember(apps, query) {
        apps.orEmpty().filter { it.label.contains(query.trim(), ignoreCase = true) }
            .sortedByDescending { it.packageName in chosenAtOpen }
    }
    Column(modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Choose apps", style = MaterialTheme.typography.headlineMedium)
            Button(onDone) { Text("Done") }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search") }, singleLine = true)
        if (apps == null) Text("Loading apps…") else if (shown.isEmpty()) Text("No apps match.")
        LazyColumn(Modifier.weight(1f)) {
            items(shown, { it.packageName }) { app ->
                val on = app.packageName in chosen
                Row(
                    Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { now ->
                        update { it.copy(packages = if (now) it.packages + app.packageName else it.packages - app.packageName) }
                    }.padding(vertical = 10.dp),
                    Arrangement.spacedBy(14.dp),
                    Alignment.CenterVertically,
                ) {
                    Image(app.icon, null, Modifier.size(40.dp))
                    Text(app.label, Modifier.weight(1f))
                    Checkbox(on, null)
                }
            }
        }
    }
}
