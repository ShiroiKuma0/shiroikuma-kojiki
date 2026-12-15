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

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock

/**
 * Fork (白い熊 考直): which installed apps are sister apps — the 族 filter (black-yellow skill,
 * "Filters", 2026-12-15).
 *
 * The same test as 白い熊 応用管理 (`AppDataContract.everSisterPackages`): an app is a sister app
 * when its manifest declares the shared automation contract, the meta-data
 * `shiroikuma.automation.contract`. Hidden and disabled apps count too (a frozen sister app is still
 * one). 応用管理 also counts an app known only from one of its backups; kojiki has no backups, so
 * that half does not apply here. One package-manager query answers for every app, kept 5 s.
 */
object KojikiSisterApps {

    const val META_CONTRACT = "shiroikuma.automation.contract"
    private const val CACHE_MS = 5_000L

    @Volatile private var cached: Set<String>? = null
    @Volatile private var cachedAt = 0L

    @Suppress("DEPRECATION")
    fun packages(context: Context): Set<String> {
        val c = cached
        if (c != null && SystemClock.elapsedRealtime() - cachedAt < CACHE_MS) return c
        val out = HashSet<String>()
        try {
            val apps =
                context.packageManager.getInstalledApplications(
                    PackageManager.GET_META_DATA or
                        PackageManager.MATCH_UNINSTALLED_PACKAGES or
                        PackageManager.MATCH_DISABLED_COMPONENTS)
            for (a in apps) {
                if (a.metaData?.containsKey(META_CONTRACT) == true) out.add(a.packageName)
            }
        } catch (_: Throwable) {
        }
        cached = out
        cachedAt = SystemClock.elapsedRealtime()
        return out
    }
}
