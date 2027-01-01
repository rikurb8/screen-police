package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var hasAccess by mutableStateOf(false)
    private var page by mutableStateOf(Page.HOME)
    private val accessibility by lazy { getSystemService(AccessibilityManager::class.java) }
    private val accessListener = AccessibilityManager.AccessibilityServicesStateChangeListener(::checkAccess)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        page = savedInstanceState?.getString(PAGE)?.let(Page::valueOf) ?: if (opensReport(intent)) Page.REPORT else Page.HOME
        val store = RuleStore(this)
        setContent { ScreenPoliceTheme { ScreenPoliceApp(store, hasAccess, page) { page = it } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (opensReport(intent)) page = Page.REPORT
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PAGE, page.name)
    }

    private fun opensReport(intent: Intent) = intent.getBooleanExtra(OPEN_REPORT, false)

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

    companion object {
        const val OPEN_REPORT = "open_report"
        private const val PAGE = "page"
    }
}

enum class Page { HOME, PICKER, REPORT }

@Composable
private fun ScreenPoliceApp(store: RuleStore, hasAccess: Boolean, page: Page, onPage: (Page) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loadedRule by store.rule.collectAsState(null)
    val progress by store.progress.collectAsState(Progress())
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { installedApps(context) }
    }
    val nights by store.nights.collectAsState(emptyList())
    val notices by store.notices.collectAsState(Notices())
    val rule = loadedRule ?: return
    val update: ((Rule) -> Rule) -> Unit = { change -> scope.launch { store.updateRule(change) } }

    BackHandler(page != Page.HOME) { onPage(Page.HOME) }
    when (page) {
        Page.HOME -> RuleScreen(rule, progress, nights, apps, hasAccess, update, onPage)
        Page.PICKER -> AppPicker(apps, rule.packages, update, onDone = { onPage(Page.HOME) })
        Page.REPORT -> ReportScreen(
            nights,
            notices.areOn,
            // The report on screen now needs no notice.
            onSendsReport = { on ->
                val seen = NightLog.last(nights, System.currentTimeMillis())?.start ?: 0
                scope.launch { store.setNotices(Notices(on, seen)) }
            },
            onDone = { onPage(Page.HOME) },
        )
    }
}
