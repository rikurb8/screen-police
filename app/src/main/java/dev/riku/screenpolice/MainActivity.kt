package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Color
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var hasAccess by mutableStateOf(false)
    private val accessibility by lazy { getSystemService(AccessibilityManager::class.java) }
    private val accessListener = AccessibilityManager.AccessibilityServicesStateChangeListener(::checkAccess)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val store = RuleStore(this)
        setContent { ScreenPoliceTheme { ScreenPoliceApp(store, hasAccess) } }
    }

    override fun onStart() {
        super.onStart()
        accessibility.addAccessibilityServicesStateChangeListener(accessListener)
        checkAccess(accessibility)
    }

    override fun onStop() {
        accessibility.removeAccessibilityServicesStateChangeListener(accessListener)
        super.onStop()
    }

    private fun checkAccess(manager: AccessibilityManager) {
        hasAccess = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }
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

    if (picking) {
        BackHandler { picking = false }
        AppPicker(apps, rule.packages, update, onDone = { picking = false })
    } else {
        RuleScreen(rule, progress, apps, hasAccess, update, onPick = { picking = true })
    }
}
