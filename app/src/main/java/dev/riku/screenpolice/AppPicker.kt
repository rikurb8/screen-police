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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    // Apps chosen before the picker opened come first; rows don't jump when tapped.
    val chosenAtOpen = remember { chosen }
    val shown = remember(apps, query) {
        apps.orEmpty().filter { it.label.contains(query.trim(), ignoreCase = true) }
            .sortedByDescending { it.packageName in chosenAtOpen }
    }
    Column(
        Modifier.fillMaxSize().background(colors.background).systemBarsPadding().imePadding().padding(horizontal = 20.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column {
                Text("Choose apps", color = colors.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text("${chosen.size} chosen", color = colors.onSurfaceVariant)
            }
            Button(onDone) { Text("Done") }
        }
        TextField(
            query,
            { query = it },
            Modifier.fillMaxWidth(),
            placeholder = { Text("Search") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainer,
                unfocusedContainerColor = colors.surfaceContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        if (apps == null) Hint("Loading apps…") else if (shown.isEmpty()) Hint("No apps match.")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(shown, { it.packageName }) { app ->
                val on = app.packageName in chosen
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (on) colors.surfaceContainer else Color.Transparent)
                        .toggleable(on, role = Role.Checkbox) { now ->
                            update { it.copy(packages = if (now) it.packages + app.packageName else it.packages - app.packageName) }
                        }
                        .padding(12.dp),
                    Arrangement.spacedBy(16.dp),
                    Alignment.CenterVertically,
                ) {
                    Image(app.icon, null, Modifier.size(44.dp))
                    Text(app.label, Modifier.weight(1f), colors.onSurface)
                    Checkbox(on, null)
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
