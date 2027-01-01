package dev.riku.screenpolice

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "ScreenPolice"

/** Watches which apps are visible, counts the use of the chosen ones and closes them during a block. */
class PoliceService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val check = Runnable { refresh() }
    private val saves = Channel<Pair<Progress, List<Night>>>(Channel.CONFLATED)
    private val store by lazy { RuleStore(this) }
    private val blockScreen by lazy { BlockScreen(this) }

    /** Null until loaded: nothing is counted or blocked before that. */
    private var rule: Rule? = null
    /** The rule before the latest change, until [refresh] moves progress across. */
    private var oldRule: Rule? = null
    private var progress = Progress()
    private var phase = Phase.OFF

    private var nights = emptyList<Night>()
    /** Since when limits have been on without a break (epoch ms), or null while they are off. */
    private var watchingSince: Long? = null
    private var notices = Notices()

    /** When the running count began (elapsedRealtime), or null while no chosen app is visible. */
    private var countingSince: Long? = null
    private var lastHomeAt = 0L

    /** Packages by window id: a window's root can be missing for a moment while it changes. */
    private val windowPackages = mutableMapOf<Int, String>()

    private val systemEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) blockScreen.hide()
            refresh()
        }
    }

    override fun onServiceConnected() {
        registerReceiver(
            systemEvents,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
            RECEIVER_NOT_EXPORTED,
        )
        scope.launch { for ((progress, nights) in saves) store.saveProgress(progress, nights) }
        scope.launch {
            progress = store.progress.first()
            nights = store.nights.first()
            launch { store.notices.collect { notices = it } }
            store.rule.collect { newRule ->
                val previous = rule
                if (previous != null && previous != newRule) oldRule = previous
                rule = newRule
                refresh()
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val name = event.packageName
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && event.windowId >= 0 && name != null) {
            windowPackages[event.windowId] = name.toString()
        }
        refresh()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacks(check)
        runCatching { unregisterReceiver(systemEvents) }
        blockScreen.hide()
        scope.cancel()
        super.onDestroy()
    }

    /** Brings everything up to now, and schedules the next time something can change. */
    private fun refresh() {
        handler.removeCallbacks(check)
        val rule = rule ?: return
        val now = SystemClock.elapsedRealtime()
        val chosen = visibleWindows().filter { it.second in rule.packages }
        val used = countingSince?.let { now - it } ?: 0
        countingSince = if (chosen.isEmpty()) null else now

        val nowTime = ZonedDateTime.now()
        val visible = chosen.isNotEmpty()
        val previousRule = oldRule
        oldRule = null
        val current = if (previousRule != null) {
            RuleEngine.changeRule(previousRule, rule, progress, nowTime, used, visible)
        } else {
            progress
        }
        val step = RuleEngine.step(rule, current, nowTime, if (previousRule != null) 0 else used, visible)
        if (step.phase != phase) Log.i(TAG, "$phase -> ${step.phase}")
        val isNewLock = step.phase == Phase.BLOCKED && progress.blockedUntil <= nowTime.toInstant().toEpochMilli()
        val allowedUse = if (phase == Phase.ALLOWED) used else 0
        val oldProgress = progress
        phase = step.phase
        progress = step.progress

        var isNewPage = false
        var next = step.nextCheckMs
        if (phase == Phase.BLOCKED) {
            if (chosen.isNotEmpty()) {
                isNewPage = close(rule, chosen, now)
                next = minOf(next, RECHECK_MS)
            }
        } else {
            blockScreen.hide()
            // Save the count now and then, so little is lost if the process dies.
            if (chosen.isNotEmpty()) next = minOf(next, SAVE_EVERY_MS)
        }
        val oldNights = nights
        logNight(rule, nowTime, Sighting(allowedUse, isNewLock, isNewPage && !isNewLock))
        if (progress != oldProgress || nights != oldNights) saves.trySend(progress to nights)
        if (next != Long.MAX_VALUE) handler.postDelayed(check, next.coerceAtLeast(1))
    }

    private fun logNight(rule: Rule, now: ZonedDateTime, seen: Sighting) {
        if (phase == Phase.OFF) {
            watchingSince = null
            return
        }
        val nowMs = now.toInstant().toEpochMilli()
        val since = watchingSince ?: nowMs.also { watchingSince = it }
        nights = NightLog.update(nights, rule, now, since, seen)
        sendReport(nowMs)
    }

    /** Sends the report when the phone is first used after the night. */
    private fun sendReport(nowMs: Long) {
        val night = NightLog.last(nights, nowMs) ?: return
        if (!notices.areOn || night.start <= notices.lastNight || nowMs - night.end > REPORT_WITHIN_MS) return
        if (!getSystemService(PowerManager::class.java).isInteractive) return
        val sent = notices.copy(lastNight = night.start)
        notices = sent
        scope.launch { store.setNotices(sent) }
        ReportNotice.show(this, night)
    }

    /** Whether the block screen is new, not one that was still open. */
    private fun close(rule: Rule, chosen: List<Pair<AccessibilityWindowInfo, String>>, now: Long): Boolean {
        val period = RuleEngine.periodAt(rule, ZonedDateTime.now())
        val isNewPage = blockScreen.show(
            appLabel(chosen.first().second),
            progress.blockedUntil,
            period.isNight,
        )
        // Windows stay listed while they animate away: don't press Home again for the same one.
        if (now - lastHomeAt < RECHECK_MS) return isNewPage
        lastHomeAt = now
        val (floating, full) = chosen.partition { it.first.isInPictureInPictureMode }
        floating.forEach { it.first.root?.performAction(AccessibilityNodeInfo.ACTION_DISMISS) }
        if (full.isNotEmpty()) performGlobalAction(GLOBAL_ACTION_HOME)
        return isNewPage
    }

    private fun visibleWindows(): List<Pair<AccessibilityWindowInfo, String>> {
        if (!getSystemService(PowerManager::class.java).isInteractive) return emptyList()
        val all = windows
        windowPackages.keys.retainAll(all.map { it.id }.toSet())
        return all.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.mapNotNull { window ->
            window.root?.packageName?.let { windowPackages[window.id] = it.toString() }
            windowPackages[window.id]?.let { window to it }
        }
    }

    private fun appLabel(name: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0)).toString()
    }.getOrDefault("This app")

    private companion object {
        const val RECHECK_MS = 800L
        const val SAVE_EVERY_MS = 15_000L
        const val REPORT_WITHIN_MS = 12 * 60 * MINUTE_MS
    }
}
