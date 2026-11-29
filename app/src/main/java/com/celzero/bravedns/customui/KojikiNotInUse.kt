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
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.preference.PreferenceManager
import com.celzero.bravedns.R
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.util.BackgroundAccessibilityService
import com.celzero.bravedns.util.Utilities

/**
 * Fork (白い熊 考直): "Block any app not in use" is **wanted** apart from being **in force**
 * (白い熊, 2026-11-29).
 *
 * The rule works only while the app's accessibility service is granted; upstream switches the
 * stored setting off whenever it is not — on the first connection of a fresh install, so the
 * default of "on" (Feature 29) never held. The fork keeps the intent in a flag of its own
 * (`kojiki_bg_block_wanted`): on by default on a fresh install, on an existing install what the
 * stored setting says, and from then on what the Universal screen's switch was last set to.
 * While it is wanted and the service is missing, opening the app shows a dialog — once per
 * process — that explains it and opens the accessibility settings; once the service is granted
 * the setting is switched on without another tap.
 */
object KojikiNotInUse {
    private const val PREFS = "kojiki_migrations"
    private const val KEY_WANTED = "kojiki_bg_block_wanted"
    private const val UPSTREAM_KEY = "background_mode"

    @Volatile private var askedThisProcess = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun wanted(context: Context): Boolean {
        val p = prefs(context)
        if (!p.contains(KEY_WANTED)) {
            // first run of this logic: an install that already stored a choice keeps it
            val stored = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            val w = if (stored.contains(UPSTREAM_KEY)) stored.getBoolean(UPSTREAM_KEY, false) else true
            p.edit().putBoolean(KEY_WANTED, w).apply()
            return w
        }
        return p.getBoolean(KEY_WANTED, false)
    }

    fun setWanted(context: Context, wanted: Boolean) {
        prefs(context).edit().putBoolean(KEY_WANTED, wanted).apply()
    }

    fun functional(context: Context): Boolean =
        Utilities.isAccessibilityServiceEnabled(context, BackgroundAccessibilityService::class.java) &&
            Utilities.isAccessibilityServiceEnabledViaSettingsSecure(
                context, BackgroundAccessibilityService::class.java)

    /**
     * Put the stored setting where it can be: on when it is wanted and the service is granted.
     * Returns true when it is wanted but the service is missing.
     */
    fun reconcile(context: Context, state: PersistentState): Boolean {
        if (!wanted(context)) return false
        if (!functional(context)) return true
        if (!state.getBlockAppWhenBackground()) state.setBlockAppWhenBackground(true)
        return false
    }

    /** From the home screen's resume: reconcile, and explain once per process what is missing. */
    fun check(activity: Activity, state: PersistentState) {
        if (!reconcile(activity, state) || askedThisProcess) return
        if (activity.isFinishing || activity.isDestroyed) return
        askedThisProcess = true
        val d = activity.resources.displayMetrics.density
        KojikiDialog.show(
            activity,
            activity.getString(R.string.kojiki_niu_title),
            listOf(
                KojikiDialog.Action(activity.getString(R.string.kojiki_niu_later), leading = true),
                KojikiDialog.Action(activity.getString(R.string.kojiki_niu_app_info)) {
                    open(activity, Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", activity.packageName, null)))
                },
                KojikiDialog.Action(activity.getString(R.string.kojiki_niu_open), main = true) {
                    open(activity, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }),
            maxContentFraction = 0.7f
        ) { box, dialog ->
            box.addView(TextView(activity).apply {
                text = activity.getString(R.string.kojiki_niu_text, activity.getString(R.string.app_name))
                setTextColor(KojikiDialog.textOf(activity))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            })
            box.addView(TextView(activity).apply {
                text = activity.getString(R.string.kojiki_niu_restricted)
                setTextColor(CustomUiConfig(activity).noteColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPaddingRelative(0, (8 * d).toInt(), 0, (10 * d).toInt())
            })
            box.addView(Button(activity).apply {
                text = activity.getString(R.string.kojiki_niu_off)
                minHeight = 0
                minimumHeight = 0
                KojikiDialog.stylePill(this, false)
                setOnClickListener {
                    setWanted(activity, false)
                    state.setBlockAppWhenBackground(false)
                    dialog.dismiss()
                }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun open(activity: Activity, intent: Intent) {
        try {
            activity.startActivity(intent)
        } catch (_: Exception) {
            Utilities.showToastUiCentered(
                activity, activity.getString(R.string.alert_firewall_accessibility_exception),
                android.widget.Toast.LENGTH_SHORT)
        }
    }
}
