package dev.riku.screenpolice

import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

data class InstalledApp(val packageName: String, val label: String, val icon: ImageBitmap)

/** Apps with a launcher icon, without this one and the phone app (calls must always work). */
fun installedApps(context: Context): List<InstalledApp> {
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
                it.applicationInfo.loadIcon(packages).toBitmap(144, 144).asImageBitmap(),
            )
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun AppPicker(apps: List<InstalledApp>?, chosen: Set<String>, update: ((Rule) -> Rule) -> Unit, onDone: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    // Apps chosen before the picker opened come first; rows don't jump when tapped.
    val chosenAtOpen = remember { chosen }
    val shown = remember(apps, query) {
        apps.orEmpty().filter { it.label.contains(query.trim(), ignoreCase = true) }
            .sortedByDescending { it.packageName in chosenAtOpen }
    }
    Column(Modifier.fillMaxSize().background(Ink).systemBarsPadding().imePadding().padding(horizontal = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.padding(start = 8.dp)) {
                Text("WANTED", color = Yellow, fontFamily = Arcade, fontSize = 20.sp, lineHeight = 30.sp)
                Text("${chosen.size} on the list", color = Muted)
            }
            SlabButton("DONE", onClick = onDone)
        }
        BasicTextField(
            query,
            { query = it },
            Modifier.fillMaxWidth(),
            textStyle = LocalTextStyle.current,
            singleLine = true,
            cursorBrush = SolidColor(Yellow),
            decorationBox = { field ->
                MessageBox {
                    if (query.isEmpty()) Text("Search", color = Muted)
                    field()
                }
            },
        )
        if (apps == null) Hint("Loading apps...") else if (shown.isEmpty()) Hint("No apps match.")
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            items(shown, { it.packageName }) { app ->
                val on = app.packageName in chosen
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(on, role = Role.Checkbox) { now ->
                            update { it.copy(packages = if (now) it.packages + app.packageName else it.packages - app.packageName) }
                        }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    Arrangement.spacedBy(14.dp),
                    Alignment.CenterVertically,
                ) {
                    Image(app.icon, null, Modifier.size(40.dp))
                    Text(app.label, Modifier.weight(1f), if (on) Yellow else Cream)
                    Text(if (on) "[X]" else "[ ]", Modifier.clearAndSetSemantics {}, if (on) Yellow else Muted)
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, Modifier.padding(8.dp), Muted)
