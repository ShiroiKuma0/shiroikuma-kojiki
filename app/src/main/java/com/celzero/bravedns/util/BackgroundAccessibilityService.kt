/*
 * Copyright 2020 RethinkDNS and its authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.celzero.bravedns.util

import com.celzero.bravedns.util.Logger.LOG_TAG_FIREWALL
import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.text.TextUtils
import android.view.accessibility.AccessibilityEvent
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.util.Utilities.isAtleastP
import com.celzero.bravedns.util.Utilities.isAtleastT
import org.koin.android.ext.android.inject
import org.koin.core.component.KoinComponent

class BackgroundAccessibilityService : AccessibilityService(), KoinComponent {

    private val persistentState by inject<PersistentState>()

    private var possibleUid: Int? = null
    private var possibleAppName: String? = null

    override fun onServiceConnected() {
        // Service connected
        kojikiInstance = this // fork: so the firewall can ask which app is in front right now
    }

    override fun onInterrupt() {
        Logger.w(LOG_TAG_FIREWALL, "BackgroundAccessibilityService Interrupted")
    }

    override fun onDestroy() {
        if (kojikiInstance === this) kojikiInstance = null
        kojikiRecheck.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        handleAccessibilityEvent(event)
    }

    // Handle the received event.
    // Earlier the event handling is taken care in FirewallManager.
    // Now, the firewall manager usage is modified, so moving this part here.
    private fun handleAccessibilityEvent(event: AccessibilityEvent) {

        // ref:
        // https://developer.android.com/reference/android/accessibilityservice/AccessibilityService.html#lifecycle
        // see:
        // https://stackoverflow.com/questions/40433449/how-can-i-programmatically-start-and-stop-an-accessibilityservice
        // no need to handle the events when the vpn is not running
        @Suppress("DEPRECATION")
        if (!VpnController.isOn()) return

        if (!persistentState.getBlockAppWhenBackground()) return

        val latestTrackedPackage = getEventPackageName(event)

        if (latestTrackedPackage.isNullOrEmpty()) return

        val hasContentChanged =
            if (isAtleastP()) {
                event.eventType == AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED ||
                    event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            } else {
                event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            }
        Logger.d(
            LOG_TAG_FIREWALL,
            "onAccessibilityEvent: ${event.packageName}, ${event.eventType}, $hasContentChanged")

        if (!hasContentChanged) return

        // If the package received is Rethink, do nothing.
        if (event.packageName == this.packageName) return

        possibleUid = getEventUid(latestTrackedPackage) ?: return

        possibleAppName = Utilities.getPackageInfoForUid(this, possibleUid!!)?.firstOrNull()

        // https://stackoverflow.com/a/27642535
        // top window is launcher? try revoke queued up permissions
        // FIXME: Figure out a fool-proof way to determine is launcher visible
        // TODO: Handle widgets on the homescreen
        if (isPackageLauncher(latestTrackedPackage)) {
            // Fork (白い熊 考直): the home screen also reports changes while it is NOT in front —
            // its icons change when an app is unfrozen, installed or updated. Upstream wiped
            // every "in use" mark on any such report: on 2026-12-02 an app launched by an
            // unfreeze-then-run shortcut lost its mark while opening, and its static first
            // screen never reported a change that would set it again — "app not in use"
            // refused it for 53 s on screen. So the marks are wiped only when the home screen
            // is the window in front; otherwise the app that is in front keeps (or gets) its
            // mark. With no window to ask, upstream's behaviour stands.
            val front = kojikiFrontPackage()
            if (front == null || front == latestTrackedPackage) {
                kojikiLastKept = null
                FirewallManager.untrackForegroundApps()
            } else {
                if (front != kojikiLastKept) {
                    kojikiLastKept = front
                    FirewallManager.kojikiInUse("kept: the home screen reported a change, in front is $front")
                }
                if (front != this.packageName) getEventUid(front)?.let { FirewallManager.trackForegroundApp(it) }
                // The report may have come while the home screen was still sliding in: look
                // once more shortly after, so a mark does not outlive the app's time in front.
                kojikiRecheck.removeCallbacksAndMessages(null)
                kojikiRecheck.postDelayed({
                    val now = kojikiFrontPackage()
                    if (now != null && isPackageLauncher(now)) {
                        kojikiLastKept = null
                        FirewallManager.untrackForegroundApps()
                    }
                }, KOJIKI_RECHECK_MS)
            }
        } else {
            kojikiLastKept = null
            val uid = possibleUid ?: return
            FirewallManager.trackForegroundApp(uid)
        }
    }

    // https://stackoverflow.com/questions/45620584/event-getsource-returns-null-in-accessibility-service-catch-source-for-a-3rd-p
    /**
     * If the event retrieved package name is null then the check for the package name is carried
     * out in (getRootInActiveWindow)AccessibilityNodeInfo
     */
    private fun getEventPackageName(event: AccessibilityEvent): String? {
        return if (event.packageName.isNullOrBlank()) {
            this.rootInActiveWindow?.packageName?.toString()
        } else {
            event.packageName.toString()
        }
    }

    // Fork (白い熊 考直): the package of the window in front, or null when it cannot be told.
    private var kojikiLastKept: String? = null
    private val kojikiRecheck = android.os.Handler(android.os.Looper.getMainLooper())

    companion object {
        private const val KOJIKI_RECHECK_MS = 1500L
        private const val KOJIKI_FRONT_CACHE_MS = 200L

        @Volatile private var kojikiInstance: BackgroundAccessibilityService? = null
        @Volatile private var kojikiFrontAt = 0L
        @Volatile private var kojikiFrontUid: Int? = null

        /**
         * Fork (白い熊 考直): the uid of the app whose window is in front **now**, asked of the
         * system and not read off the marks — or null when it cannot be told. The marks are set
         * from window-change reports, which arrive a moment after an app has come to the front;
         * its first lookup can be faster than that (see TunFirewallManager.kojikiInFrontNow).
         * The answer is kept for 200 ms, so a burst of lookups costs one question.
         */
        fun kojikiFrontUidNow(): Int? {
            val service = kojikiInstance ?: return null
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - kojikiFrontAt < KOJIKI_FRONT_CACHE_MS) return kojikiFrontUid
            val pkg = service.kojikiFrontPackage()
            val uid =
                if (pkg == null || pkg == service.packageName || service.isPackageLauncher(pkg)) null
                else service.getEventUid(pkg)
            kojikiFrontUid = uid
            kojikiFrontAt = now
            return uid
        }
    }

    private fun kojikiFrontPackage(): String? {
        return try {
            this.rootInActiveWindow?.packageName?.toString()?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    private fun getEventUid(pkgName: String): Int? {
        if (pkgName.isBlank()) return null

        // #428- Issue fix
        // there is a case where the accessibility services received event from the package
        // which is not part of Android's packageInfo. This method in utilities will handle the
        // error in that case and will return null instead of exception
        // return this.packageManager.getApplicationInfo(pkgName, PackageManager.GET_META_DATA).uid
        return Utilities.getApplicationInfo(this, pkgName)?.uid
    }

    private fun isPackageLauncher(packageName: String?): Boolean {
        if (TextUtils.isEmpty(packageName)) return false

        val intent = Intent("android.intent.action.MAIN")
        intent.addCategory("android.intent.category.HOME")
        // package manager returns null,
        val thisPackage =
            try {
                if (isAtleastT()) {
                    this.packageManager
                        .resolveActivity(
                            intent,
                            PackageManager.ResolveInfoFlags.of(
                                PackageManager.MATCH_DEFAULT_ONLY.toLong()))
                        ?.activityInfo
                        ?.packageName
                } else {
                    this.packageManager
                        .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                        ?.activityInfo
                        ?.packageName
                }
            } catch (e: Exception) {
                Logger.w(LOG_TAG_FIREWALL, "err resolving launcher activity: ${e.message}")
                null
            }
        return thisPackage == packageName
    }
}
