package com.betermux.deck

import android.app.Activity
import android.app.ActivityOptions
import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import androidx.compose.runtime.mutableIntStateOf
import com.termux.app.TermuxActivity
import com.termux.app.terminal.MiniTerminalPipView
import com.termux.shared.termux.extrakeys.ExtraKeysView
import com.termux.terminal.TerminalSession
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

/**
 * Links the terminal activity (top screen) with [ControlDeckPresentation] (second screen) for the
 * "Dual screen" landscape layout. Everything runs on the main thread.
 */
object DeckBridge {
    private const val TAG = "NT_DECK"

    private var activityRef: WeakReference<TermuxActivity>? = null
    private var deck: ControlDeckPresentation? = null
    private var closingByApp = false
    private val pips = ArrayList<MiniTerminalPipView>()
    private val main = Handler(Looper.getMainLooper())

    // Our activities (Settings, Files, Browser, and child screens in their task) living on the
    // second screen; the deck stays hidden while there are any, so it doesn't cover them.
    private val secondScreenActivities: MutableSet<Activity> = Collections.newSetFromMap(WeakHashMap())
    private val secondScreenTaskIds: MutableSet<Int> = HashSet()
    private var pendingLaunchDisplayId: Int? = null
    private var pendingRestoreRunnable: Runnable? = null
    private var secondScreenLaunchAt = 0L
    private var callbacksRegistered = false
    private const val SECOND_SCREEN_LAUNCH_TIMEOUT_MS = 3000L
    private const val EXTRA_SECOND_SCREEN_LAUNCH = "com.betermux.deck.EXTRA_SECOND_SCREEN_LAUNCH"

    /** Set when the user closed the deck; cleared when BeTermux is started again. */
    @JvmStatic var userHidden = false

    /** Bumped when sessions or drawer commands change, so the deck recomposes. */
    val version = mutableIntStateOf(0)

    /** The deck's extra keys while it is up; the terminal reads CTRL/ALT state from it. */
    @JvmStatic var deckKeys: ExtraKeysView? = null
        internal set

    @JvmStatic
    fun setActivity(activity: TermuxActivity?) {
        activityRef = activity?.let { WeakReference(it) }
    }

    @JvmStatic
    fun clearActivity(activity: TermuxActivity) {
        if (activityRef?.get() === activity) activityRef = null
    }

    fun activity(): TermuxActivity? = activityRef?.get()

    /** A presentation display other than the built-in default one (the Duo's bottom screen). */
    fun secondaryDisplay(ctx: Context): Display? {
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager ?: return null
        return dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
            .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY && (it.flags and Display.FLAG_PRIVATE) == 0 }
    }

    @JvmStatic
    fun hasSecondaryDisplay(ctx: Context): Boolean = secondaryDisplay(ctx) != null

    @JvmStatic
    fun isDeckShowing(): Boolean = deck?.isShowing == true

    /**
     * Shows the deck on the second display. Returns true when it is up; false when there is no
     * second display or the window could not be added.
     */
    @JvmStatic
    fun showDeck(activity: TermuxActivity): Boolean {
        if (isDeckShowing()) return true
        val display = secondaryDisplay(activity) ?: return false
        return try {
            val p = ControlDeckPresentation(activity, display)
            p.setOnDismissListener { onDismissed(p) }
            closingByApp = false
            p.show()
            deck = p
            Log.i(TAG, "deck shown on display ${display.displayId}")
            true
        } catch (e: Exception) {
            Log.w(TAG, "deck on display ${display.displayId} failed: $e")
            false
        }
    }

    /** Closes the deck because the layout no longer wants it (not a user action). */
    @JvmStatic
    fun hideDeck() {
        val p = deck ?: return
        closingByApp = true
        try { p.dismiss() } catch (_: Exception) { }
    }

    /** The deck's close button. */
    fun hideByUser() {
        userHidden = true
        try { deck?.dismiss() } catch (_: Exception) { }
    }

    /** Runs on the main thread after a dismiss, also when the display goes away. */
    private fun onDismissed(p: ControlDeckPresentation) {
        if (deck !== p) return
        deck = null
        deckKeys = null
        pips.clear()
        val byApp = closingByApp
        closingByApp = false
        if (!byApp) {
            // Closed with the close button or because the display went away: keep it closed until
            // BeTermux is started again, and give the top screen its controls back.
            userHidden = true
            activity()?.onDeckClosed()
        }
    }

    /** Settings (or another of our screens) is open on the second screen, or about to be. */
    @JvmStatic
    fun isSecondScreenBusy(): Boolean =
        secondScreenActivities.isNotEmpty() ||
            (secondScreenLaunchAt != 0L && System.currentTimeMillis() - secondScreenLaunchAt < SECOND_SCREEN_LAUNCH_TIMEOUT_MS)

    /**
     * Opens [intent] on the second screen in place of the deck, so the terminal stays readable on
     * the main screen; the deck comes back when the last such screen closes. Returns false when it
     * can't (no second display / launch refused) so the caller opens it normally.
     */
    @JvmStatic
    fun openOnSecondScreen(activity: TermuxActivity, intent: Intent): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        if (isSecondScreenBusy()) return true
        val display = secondaryDisplay(activity) ?: return false
        trackSecondScreenActivities(activity.application)
        return try {
            secondScreenLaunchAt = System.currentTimeMillis()
            pendingLaunchDisplayId = display.displayId
            val targetPackage = intent.component?.packageName ?: intent.`package`
            if (targetPackage == null || targetPackage == activity.packageName) {
                intent.putExtra(EXTRA_SECOND_SCREEN_LAUNCH, true)
            }
            hideDeck()
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(display.displayId)
            // A task can't span displays: start a separate one there.
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            activity.startActivity(intent, options.toBundle())
            Log.i(TAG, "${intent.component?.shortClassName} opened on display ${display.displayId}")
            // Launch refused without an exception: give the deck back after the timeout.
            cancelPendingRestore()
            val restore = Runnable {
                pendingRestoreRunnable = null
                if (secondScreenActivities.isEmpty() && secondScreenLaunchAt != 0L) {
                    resetSecondScreenTracking()
                    activity()?.onDeckClosed()
                }
            }
            pendingRestoreRunnable = restore
            main.postDelayed(restore, SECOND_SCREEN_LAUNCH_TIMEOUT_MS)
            true
        } catch (e: Exception) {
            Log.w(TAG, "open on display ${display.displayId} failed: $e")
            resetSecondScreenTracking()
            activity()?.onDeckClosed()
            false
        }
    }

    private fun cancelPendingRestore() {
        pendingRestoreRunnable?.let { main.removeCallbacks(it) }
        pendingRestoreRunnable = null
    }

    private fun resetSecondScreenTracking() {
        cancelPendingRestore()
        secondScreenLaunchAt = 0L
        pendingLaunchDisplayId = null
        secondScreenTaskIds.clear()
    }

    private fun trackSecondScreenActivities(app: Application) {
        if (callbacksRegistered) return
        callbacksRegistered = true
        val ownerPackage = app.packageName
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, savedInstanceState: Bundle?) {
                if (a is TermuxActivity) return
                // Only track BeTermux-owned activities launched onto the secondary display.
                if (a.packageName != ownerPackage || a.componentName?.packageName != ownerPackage) return
                val displayId = displayIdOf(a)
                if (displayId == Display.DEFAULT_DISPLAY || displayId == Display.INVALID_DISPLAY) return
                val expectedDisplay = pendingLaunchDisplayId
                val isTaggedLaunch = a.intent?.getBooleanExtra(EXTRA_SECOND_SCREEN_LAUNCH, false) == true &&
                    (expectedDisplay == null || displayId == expectedDisplay)
                val isTrackedTaskChild = a.taskId != -1 && a.taskId in secondScreenTaskIds
                if (!isTaggedLaunch && !isTrackedTaskChild) return
                secondScreenActivities.add(a)
                if (a.taskId != -1) secondScreenTaskIds.add(a.taskId)
                pendingLaunchDisplayId = displayId
                secondScreenLaunchAt = 0L
                cancelPendingRestore()
            }

            override fun onActivityDestroyed(a: Activity) {
                if (!secondScreenActivities.remove(a) || a.isChangingConfigurations) return
                // Last one gone (e.g. Settings/Files/Browser closed with Back): put the deck back.
                if (secondScreenActivities.isEmpty()) {
                    resetSecondScreenTracking()
                    main.post { activity()?.onDeckClosed() }
                }
            }

            override fun onActivityStarted(a: Activity) {}
            override fun onActivityResumed(a: Activity) {}
            override fun onActivityPaused(a: Activity) {}
            override fun onActivityStopped(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
        })
    }

    @Suppress("DEPRECATION")
    private fun displayIdOf(a: Activity): Int = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            a.display?.displayId ?: Display.INVALID_DISPLAY
        } else {
            a.windowManager?.defaultDisplay?.displayId ?: Display.INVALID_DISPLAY
        }
    } catch (_: Exception) {
        Display.INVALID_DISPLAY
    }

    @JvmStatic
    fun notifyChanged() {
        version.intValue++
    }

    @JvmStatic
    fun notifyPipUpdate(session: TerminalSession) {
        for (p in pips) if (p.session === session) p.notifyUpdate()
    }

    internal fun addPip(p: MiniTerminalPipView) { pips.add(p) }
    internal fun removePip(p: MiniTerminalPipView) { pips.remove(p) }
}
