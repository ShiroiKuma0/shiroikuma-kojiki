/*
 * Copyright 2026 RethinkDNS and its authors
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
package com.celzero.bravedns.customui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.celzero.bravedns.R

/**
 * Fork (白い熊 考直): the access to all files is asked for at the start — black-yellow skill, "All files
 * access is requested at the start" (2026-12-31).
 *
 * Every start by hand ([started], from the home screen after the lock) asks once while the access is
 * missing, over the first screen that comes to rest: [check] runs when a screen gets the window focus, so
 * it waits behind Android's own permission requests, the lock and any other dialog, and comes right after
 * them. A start by another app, a tile or a notification never asks. "Not now" holds until the next start.
 */
object KojikiFileAccess {
    private const val SETTLE_MS = 400L

    /** Screens that only pass through, or that belong to someone else's request. */
    private val SKIP = setOf(
        "com.celzero.bravedns.ui.activity.AppLockActivity",
        "com.celzero.bravedns.ui.activity.WelcomeActivity",
        "com.celzero.bravedns.ui.activity.PauseActivity",
        "com.celzero.bravedns.ui.NotificationHandlerActivity",
        "com.celzero.bravedns.ui.activity.BubbleActivity",
        "com.celzero.bravedns.ui.activity.CheckoutActivity")

    // not answered yet; stays through a fold, which rebuilds the screen and takes the dialog with it
    private var asking = false
    private var shown: Dialog? = null

    fun started() {
        asking = !KojikiFiles.allFiles()
    }

    fun check(activity: ComponentActivity) {
        if (!asking || shown != null || activity.javaClass.name in SKIP) return
        // the home screen may only be on its way to the screen that was left
        activity.window.decorView.postDelayed({ if (activity.hasWindowFocus()) ask(activity) }, SETTLE_MS)
    }

    private fun ask(activity: ComponentActivity) {
        if (!asking || shown != null || activity.isFinishing || !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        if (KojikiFiles.allFiles()) {
            asking = false
            return
        }
        val dialog = KojikiDialog.show(
            activity, activity.getString(R.string.kojiki_access_title),
            listOf(
                KojikiDialog.Action(activity.getString(R.string.kojiki_access_later)) {},
                KojikiDialog.Action(activity.getString(R.string.kojiki_access_grant), main = true) { open(activity) })
        ) { box, _ ->
            box.addView(TextView(activity).apply {
                text = activity.getString(R.string.kojiki_access_text)
                textSize = 15f
                setTextColor(KojikiDialog.textOf(activity))
            })
        }
        shown = dialog
        val gone = object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                dialog.setOnDismissListener(null)
                dialog.dismiss()
                shown = null
            }
        }
        dialog.setOnDismissListener {
            asking = false
            shown = null
            activity.lifecycle.removeObserver(gone)
        }
        activity.lifecycle.addObserver(gone)
    }

    /** Android's page with the switch of this very app; it has no shorter way. */
    fun open(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        fun go(intent: Intent) {
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        runCatching { go(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", context.packageName, null))) }
            .onFailure { runCatching { go(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
    }
}
