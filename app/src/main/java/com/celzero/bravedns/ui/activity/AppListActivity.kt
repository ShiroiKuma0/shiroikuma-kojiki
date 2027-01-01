/*
 * Copyright 2022 RethinkDNS and its authors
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
package com.celzero.bravedns.ui.activity

import android.content.Context
import com.celzero.bravedns.customui.KojikiLastScreen
import android.content.res.Configuration
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.Animation
import android.view.animation.RotateAnimation
import android.widget.CompoundButton
import android.widget.Toast
import androidx.appcompat.widget.TooltipCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SearchView
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.LoadState
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.adapter.FirewallAppListAdapter
import com.celzero.bravedns.customui.KojikiAppGroups
import com.celzero.bravedns.customui.KojikiAppNotes
import com.celzero.bravedns.customui.KojikiAppSort
import com.celzero.bravedns.customui.KojikiFirewallHelp
import com.celzero.bravedns.customui.KojikiFilterHead
import com.celzero.bravedns.customui.KojikiSisterApps
import com.celzero.bravedns.customui.KojikiFrozenApps
import com.celzero.bravedns.customui.KojikiSharedUid
import com.celzero.bravedns.database.EventSource
import com.celzero.bravedns.database.EventType
import com.celzero.bravedns.database.RefreshDatabase
import com.celzero.bravedns.database.Severity
import com.celzero.bravedns.databinding.ActivityAppListBinding
import com.celzero.bravedns.service.EventLogger
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.ui.BaseActivity
import com.celzero.bravedns.ui.bottomsheet.FirewallAppFilterBottomSheet
import com.celzero.bravedns.util.InstalledAppsPermission
import com.celzero.bravedns.util.Themes
import com.celzero.bravedns.util.UIUtils
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.service.KojikiRoaming
import com.celzero.bravedns.service.VpnController
import com.celzero.bravedns.customui.KojikiDialog
import com.celzero.bravedns.customui.KojikiToggleBadge
import com.celzero.bravedns.util.Utilities
import com.celzero.bravedns.util.Utilities.isAtleastQ
import com.celzero.bravedns.util.handleFrostEffectIfNeeded
import com.celzero.bravedns.util.SnackbarHelper.applyTopInsetOnly
import com.celzero.bravedns.viewmodel.AppInfoViewModel
import com.google.android.material.chip.Chip
import com.celzero.bravedns.customui.KojikiAlertDialogBuilder
import dev.androidbroadcast.vbpd.viewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel
import com.celzero.bravedns.util.SnackbarHelper.applySystemBarEdgeInsets

class AppListActivity :
    BaseActivity(R.layout.activity_app_list), SearchView.OnQueryTextListener {
    private val persistentState by inject<PersistentState>()
    private val eventLogger by inject<EventLogger>()
    private val b by viewBinding(ActivityAppListBinding::bind)

    private val appInfoViewModel: AppInfoViewModel by viewModel()
    private val refreshDatabase by inject<RefreshDatabase>()

    private var layoutManager: RecyclerView.LayoutManager? = null
    private var scrollToTopAfterSort = false
    private var previousSort = SortOption.NAME

    // Fork (白い熊 考直): kept so the filter sheet can force a pill re-render after a group edit.
    private var recyclerAdapter: FirewallAppListAdapter? = null

    private var showBypassToolTip = true
    private var permBannerDismissed = false
    private var openedSettingsForInstalledAppsPerm = false

    private lateinit var animation: Animation

    private val requestInstalledAppsPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                refreshDatabaseForce()
            } else {
                showInstalledAppsSettingsDialog()
            }
        }

    companion object {
        val filters = MutableLiveData<Filters>()

        private const val ANIMATION_DURATION = 750L
        private const val ANIMATION_REPEAT_COUNT = -1
        private const val ANIMATION_PIVOT_VALUE = 0.5f
        private const val ANIMATION_START_DEGREE = 0.0f
        private const val ANIMATION_END_DEGREE = 360.0f

        private const val REFRESH_TIMEOUT: Long = 4000
        private const val MENU_REFRESH = 1
        private const val MENU_BASE = 2
        private const val QUERY_TEXT_DELAY: Long = 1000
    }

    // enum class for bulk ui update
    enum class BlockType {
        UNMETER,
        METER,
        BYPASS,
        LOCKDOWN,
        EXCLUDE,
        BYPASS_DNS_FIREWALL
    }

    enum class TopLevelFilter(val id: Int) {
        ALL(0),
        INSTALLED(1),
        SYSTEM(2),

        // Fork (白い熊 考直): the synthetic "no_package_<uid>" rows — root, SYSTEM, and any uid whose
        // traffic could not be attributed to a package. They are neither "installed" nor reliably
        // "system" (isSystemApp depends on whether the uid resolves in AndroidUidConfig), so this is
        // a post-query filter on the package name rather than another DAO query.
        NON_APP(3);

        fun getLabel(context: Context): String {
            return when (this) {
                ALL -> {
                    // getLabel is used only to show the filtered details in ui,
                    // no need to show "all" tag.
                    ""
                }
                INSTALLED -> {
                    context.getString(R.string.fapps_filter_parent_installed)
                }
                SYSTEM -> {
                    context.getString(R.string.fapps_filter_parent_system)
                }
                NON_APP -> {
                    context.getString(R.string.kojiki_filter_non_app)
                }
            }
        }
    }

    @Suppress("MagicNumber")
    enum class FirewallFilter(val id: Int) {
        ALL(0),
        ALLOWED(1),
        BLOCKED(2),
        BLOCKED_WIFI(3),
        BLOCKED_MOBILE_DATA(4),
        BYPASS(5),
        EXCLUDED(6),
        LOCKDOWN(7),

        // Fork (白い熊 考直): the three filters of the former row-filter icons — Bypass Universal and
        // Bypass DNS & Firewall apart (BYPASS is both), and "no rule"; a stored one is read as a state.
        BYPASS_UNIVERSAL(8),
        BYPASS_DNS(9),
        NO_RULE(10),

        // Fork (白い熊 考直): the exclusive states of the share bar (KojikiFilterHead) — every app is
        // in exactly one of Allowed / Blocked / Bypassed / Excluded / Isolated. BLOCKED alone is
        // "blocked on both networks"; BLOCKED_ANY is blocked on at least one. BYPASSED_ANY is the two
        // bypasses without upstream's "proxy excluded" extra, which would put an app in two states.
        BLOCKED_ANY(11),
        BYPASSED_ANY(12);

        fun getFilter(): Set<Int> {
            return when (this) {
                ALL -> setOf(0, 1, 2, 3, 4, 5, 7)
                ALLOWED -> setOf(5)
                BLOCKED_WIFI -> setOf(5)
                BLOCKED_MOBILE_DATA -> setOf(5)
                BLOCKED -> setOf(5)
                BYPASS -> setOf(2, 7)
                EXCLUDED -> setOf(3)
                LOCKDOWN -> setOf(4)
                BYPASS_UNIVERSAL -> setOf(2)
                BYPASS_DNS -> setOf(7)
                NO_RULE -> setOf(5)
                BLOCKED_ANY -> setOf(5)
                BYPASSED_ANY -> setOf(2, 7)
            }
        }

        fun getConnectionStatusFilter(): Set<Int> {
            return when (this) {
                ALL -> setOf(0, 1, 2, 3)
                ALLOWED -> setOf(3)
                BLOCKED_WIFI -> setOf(1)
                BLOCKED_MOBILE_DATA -> setOf(2)
                BLOCKED -> setOf(0)
                BYPASS -> setOf(0, 1, 2, 3)
                EXCLUDED -> setOf(0, 1, 2, 3)
                LOCKDOWN -> setOf(0, 1, 2, 3)
                BYPASS_UNIVERSAL -> setOf(0, 1, 2, 3)
                BYPASS_DNS -> setOf(0, 1, 2, 3)
                NO_RULE -> setOf(0, 1, 2, 3)
                BLOCKED_ANY -> setOf(0, 1, 2)
                BYPASSED_ANY -> setOf(0, 1, 2, 3)
            }
        }

        fun getLabel(context: Context): String {
            return when (this) {
                ALL -> context.getString(R.string.lbl_all)
                ALLOWED -> context.getString(R.string.lbl_allowed)
                BLOCKED_WIFI -> context.getString(R.string.two_argument_colon, context.getString(R.string.lbl_blocked), context.getString(R.string.firewall_rule_block_unmetered))
                BLOCKED_MOBILE_DATA -> context.getString(R.string.two_argument_colon, context.getString(R.string.lbl_blocked), context.getString(R.string.firewall_rule_block_metered))
                BLOCKED -> context.getString(R.string.lbl_blocked)
                BYPASS -> context.getString(R.string.fapps_firewall_filter_bypass_universal)
                EXCLUDED -> context.getString(R.string.fapps_firewall_filter_excluded)
                LOCKDOWN -> context.getString(R.string.fapps_firewall_filter_isolate)
                BYPASS_UNIVERSAL -> context.getString(R.string.ada_app_bypass_univ)
                BYPASS_DNS -> context.getString(R.string.ada_app_bypass_dns_firewall)
                NO_RULE -> context.getString(R.string.kojiki_filter_no_rule)
                BLOCKED_ANY -> context.getString(R.string.lbl_blocked)
                BYPASSED_ANY -> context.getString(R.string.kojiki_ff_bypassed)
            }
        }

        companion object {
            fun filter(id: Int): FirewallFilter {
                return when (id) {
                    ALL.id -> ALL
                    ALLOWED.id -> ALLOWED
                    BLOCKED_WIFI.id -> BLOCKED_WIFI
                    BLOCKED_MOBILE_DATA.id -> BLOCKED_MOBILE_DATA
                    BLOCKED.id -> BLOCKED
                    BYPASS.id -> BYPASS
                    EXCLUDED.id -> EXCLUDED
                    LOCKDOWN.id -> LOCKDOWN
                    BYPASS_UNIVERSAL.id -> BYPASS_UNIVERSAL
                    BYPASS_DNS.id -> BYPASS_DNS
                    NO_RULE.id -> NO_RULE
                    BLOCKED_ANY.id -> BLOCKED_ANY
                    BYPASSED_ANY.id -> BYPASSED_ANY
                    else -> ALL
                }
            }
        }
    }

    enum class SortOption(val value: String) {
        NAME("name"),
        PACKAGE("package"),
        UID("uid")
    }

    class Filters {
        var categoryFilters: MutableSet<String> = mutableSetOf()
        var topLevelFilter = TopLevelFilter.ALL
        var firewallFilter = FirewallFilter.ALL
        var searchString: String = ""

        var sort: SortOption = SortOption.NAME
        // Fork (白い熊 考直): the app-group (profile) filter. `groupFilters` is what the UI shows and
        // what "is a group filter active?" is decided by (a group with no members must still filter
        // the list down to nothing, not silently show everything); `groupPackages` is the resolved
        // member set the view model matches rows against. Always set them together, via setGroups.
        var groupFilters: MutableSet<String> = mutableSetOf()
            private set
        var groupPackages: Set<String> = emptySet()
            private set

        // Fork (白い熊 考直): show only rows carrying a note. Orthogonal to every other filter —
        // "installed apps I have annotated" is the useful question — so it is a toggle rather than
        // another top-level filter, and it is a bound SQL predicate on AppInfo.notes rather than a
        // post-query pass, which the group filter has to be because its key lives outside the table.
        var notesOnly = false

        // Fork (白い熊 考直): show only apps that are hidden, suspended or disabled (frozen by
        // 白い熊 応用管理). A post-query filter like the group one: that state lives in the
        // PackageManager, not in the AppInfo table — see KojikiFrozenApps.
        var frozenOnly = false

        // Fork (白い熊 考直): show only apps whose Roaming toggle is off (KojikiRoaming). Prefs-backed,
        // not a column, so a post-query filter; the set is taken when the filter is set.
        var roamingOnly = false
            private set
        var roamingPackages: Set<String> = emptySet()
            private set

        // Fork (白い熊 考直): the "Show only" switches of the fold-under — blocked on Wi-Fi / on mobile
        // data (any rule), and 族, the sister apps (KojikiSisterApps). Post-query, like the rest.
        var wifiBlockedOnly = false
        var dataBlockedOnly = false
        var sistersOnly = false
            private set
        var sisterPackages: Set<String> = emptySet()
            private set

        fun setSisters(context: Context, on: Boolean) {
            sistersOnly = on
            sisterPackages = if (on) KojikiSisterApps.packages(context) else emptySet()
        }

        fun setRoaming(context: Context, on: Boolean) {
            roamingOnly = on
            roamingPackages = if (on) KojikiRoaming.blockedPackages(context).toSet() else emptySet()
        }

        // Fork (白い熊 考直): the list's sort order. It rides on Filters because that is the one
        // object the view model is handed, but its home is the persisted store — every place that
        // makes a fresh Filters calls loadSort, so a sort picked once outlives the activity.
        var sortBy = KojikiAppSort.By.NAME
        var sortDesc = false

        /** Select the app groups to filter by, resolving their member packages in one place. */
        fun setGroups(context: Context, names: Collection<String>) {
            groupFilters = names.toMutableSet()
            groupPackages = KojikiAppGroups.packagesIn(context, groupFilters)
        }

        /** Adopt the persisted sort order. */
        fun loadSort(context: Context): Filters {
            sortBy = KojikiAppSort.sortBy(context)
            sortDesc = KojikiAppSort.descending(context)
            return this
        }
    }

    private fun Context.isDarkThemeOn(): Boolean {
        return resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        theme.applyStyle(Themes.getCurrentTheme(isDarkThemeOn(), persistentState.theme), true)
        super.onCreate(savedInstanceState)
        b.root.applySystemBarEdgeInsets()

        handleFrostEffectIfNeeded(persistentState.theme)

        // Fork (白い熊 考直): fold the fork's former per-app notes store onto upstream's AppInfo.notes
        // column, once. Cheap and idempotent after the first run (a single flag read). Writing the
        // column invalidates the paging source, so any row already on screen re-renders with its
        // note rather than waiting for the next visit.
        lifecycleScope.launch { KojikiAppNotes.migrateLegacyStore(this@AppListActivity) }

        if (isAtleastQ()) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightNavigationBars = Themes.isActivityLightTheme(isDarkThemeOn(), persistentState.theme)
            window.isNavigationBarContrastEnforced = false
        }

        val restored = intent?.getBooleanExtra(KojikiLastScreen.EXTRA_RESTORED, false) == true
        filters.value = (if (restored) loadViewState() else null) ?: Filters().loadSort(this)
        initView()
        initObserver()
        setupClickListener()
        if (restored) filters.value?.searchString?.takeIf { it.isNotEmpty() }?.let {
            b.ffaSearch.setQuery(it, false)
            filterHead?.setQuery(it)
            searchQuery.value = it
        }
    }

    // Fork (白い熊 考直): the view's search and filters, kept so that coming back to the screen from
    // the launcher (KojikiLastScreen) shows it exactly as it was left.
    private fun saveViewState() {
        val f = filters.value ?: return
        val o = org.json.JSONObject()
            .put("search", f.searchString)
            .put("top", f.topLevelFilter.name)
            .put("fw", f.firewallFilter.name)
            .put("cats", org.json.JSONArray(f.categoryFilters.toList()))
            .put("groups", org.json.JSONArray(f.groupFilters.toList()))
            .put("notes", f.notesOnly)
            .put("frozen", f.frozenOnly)
            .put("roaming", f.roamingOnly)
            .put("wifi", f.wifiBlockedOnly)
            .put("data", f.dataBlockedOnly)
            .put("sisters", f.sistersOnly)
        getSharedPreferences("kojiki_apps_view", Context.MODE_PRIVATE).edit()
            .putString("state", o.toString()).apply()
    }

    private fun loadViewState(): Filters? {
        val raw = getSharedPreferences("kojiki_apps_view", Context.MODE_PRIVATE)
            .getString("state", null) ?: return null
        return try {
            val o = org.json.JSONObject(raw)
            fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            Filters().loadSort(this).also { f ->
                f.searchString = o.optString("search")
                f.topLevelFilter = TopLevelFilter.values().firstOrNull { it.name == o.optString("top") } ?: TopLevelFilter.ALL
                f.firewallFilter = asState(FirewallFilter.values().firstOrNull { it.name == o.optString("fw") } ?: FirewallFilter.ALL)
                f.categoryFilters = list("cats").toMutableSet()
                f.setGroups(this, list("groups"))
                f.notesOnly = o.optBoolean("notes")
                f.frozenOnly = o.optBoolean("frozen")
                f.setRoaming(this, o.optBoolean("roaming"))
                f.wifiBlockedOnly = o.optBoolean("wifi")
                f.dataBlockedOnly = o.optBoolean("data")
                f.setSisters(this, o.optBoolean("sisters"))
            }
        } catch (e: Exception) {
            null
        }
    }

    override fun onResume() {
        super.onResume()
        refreshFrozenState()
        filters.value = filters.value ?: Filters().loadSort(this)
        b.ffaAppList.requestFocus()

        val shouldRefreshAfterGrant =
            InstalledAppsPermission.shouldRefreshOnResume(
                this,
                openedSettingsForInstalledAppsPerm,
                refreshDatabase.isPackageQueryRestricted.value
            )
        openedSettingsForInstalledAppsPerm = false
        if (shouldRefreshAfterGrant) {
            refreshDatabaseForce()
        }
        updateInstalledAppsPermBanner()
    }

    private fun initObserver() {
        filters.observe(this) {
            if (it == null) return@observe

            if (it.sort != previousSort) {
                scrollToTopAfterSort = true
                previousSort = it.sort
            }

            appInfoViewModel.setFilter(it)
            updateFilterText(it)
            // the sheet writes the same Filters object, so the bar re-reads its checked states here
            recount()
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                refreshDatabase.isPackageQueryRestricted.collect {
                    updateInstalledAppsPermBanner()
                }
            }
        }
    }

    private fun updateFilterText(filter: Filters) {
        val filterLabel = filter.topLevelFilter.getLabel(this)
        val firewallLabel = filter.firewallFilter.getLabel(this)
        // Fork (白い熊 考直): the note filter combines with every other one, so rather than leading
        // the line like a group does it is appended to whichever line is built below — but appear it
        // must, for the same reason: a filter the toolbar is aimed at cannot be invisible.
        val note =
            (if (filter.notesOnly) getString(R.string.kojiki_note_filter_suffix) else "") +
                (if (filter.frozenOnly) getString(R.string.kojiki_frozen_filter_suffix) else "") +
                (if (filter.roamingOnly) getString(R.string.kojiki_roaming_filter_suffix) else "")
        // Fork (白い熊 考直): an active group filter leads the line — it is the narrowest filter and
        // the one the bulk-rule toolbar is then aimed at, so it must never be invisible.
        if (filter.groupFilters.isNotEmpty()) {
            b.firewallAppLabelTv.text =
                UIUtils.htmlToSpannedText(
                    getString(
                        R.string.kojiki_group_filter_desc,
                        filter.groupFilters.joinToString(", "),
                        firewallLabel.lowercase()) + note)
            b.firewallAppLabelTv.isSelected = true
            return
        }
        if (filter.categoryFilters.isEmpty()) {
            b.firewallAppLabelTv.text =
                UIUtils.htmlToSpannedText(
                    getString(
                        R.string.fapps_firewall_filter_desc,
                        firewallLabel.lowercase(),
                        filterLabel) + note)
        } else {
            b.firewallAppLabelTv.text =
                UIUtils.htmlToSpannedText(
                    getString(
                        R.string.fapps_firewall_filter_desc_category,
                        firewallLabel.lowercase(),
                        filterLabel,
                        filter.categoryFilters) + note)
        }
        b.firewallAppLabelTv.isSelected = true
    }

    override fun onPause() {
        saveViewState()
        b.ffaSearch.clearFocus()
        b.ffaAppList.requestFocus()
        super.onPause()
    }

    val searchQuery = MutableStateFlow("")

    override fun onQueryTextSubmit(query: String): Boolean {
        searchQuery.value = query
        b.ffaSearch.clearFocus()
        return true
    }

    override fun onQueryTextChange(query: String): Boolean {
        searchQuery.value = query
        return true
    }

    @OptIn(FlowPreview::class)
    private fun setQueryFilter() {
        lifecycleScope.launch {
            searchQuery
                .debounce(QUERY_TEXT_DELAY)
                .distinctUntilChanged()
                .collect { query ->
                    addQueryToFilters(query)
                }
        }
    }

    private fun addQueryToFilters(query: String) {
        if (filters.value == null) {
            val f = Filters().loadSort(this)
            f.searchString = query
            filters.postValue(f)
            return
        }

        filters.value?.searchString = query
        filters.postValue(filters.value)
    }

    private fun setupClickListener() {
        b.ffaFilterIcon.setOnClickListener { openFilterBottomSheet() }

        b.ffaPermBannerGrant.setOnClickListener { handleGrantInstalledAppsPermission() }

        b.ffaPermBannerDismiss.setOnClickListener {
            permBannerDismissed = true
            b.ffaInstalledAppsPermBanner.visibility = View.GONE
        }
        // Fork (白い熊 考直): pick the list's sort order.
        b.ffaSortIcon.setOnClickListener { openSortDialog() }
        // Fork (白い熊 考直): the header glyphs get a size of their own. Upstream draws each as tall
        // as the row less 7 dp, so a taller search field (One UI on Android 16: about 56 dp against
        // 45 dp) blew them up to 45 dp. 28 dp, centred, whatever the row's height.
        val glyphPx = (28 * resources.displayMetrics.density).toInt()
        for (glyph in listOf(b.ffaRefreshList, b.ffaSortIcon, b.ffaBaseIcon, b.ffaFilterIcon)) {
            glyph.addOnLayoutChangeListener { v, l, t, r, btm, _, _, _, _ ->
                val padV = ((btm - t) - glyphPx).coerceAtLeast(0) / 2
                val padH = ((r - l) - glyphPx).coerceAtLeast(0) / 2
                if (v.paddingTop != padV || v.paddingStart != padH) {
                    v.post { v.setPaddingRelative(padH, padV, padH, padV) }
                }
            }
        }
        // Fork (白い熊 考直): the base rules of a new phone
        b.ffaBaseIcon.setOnClickListener { com.celzero.bravedns.customui.KojikiBaseSet.show(this) }
        TooltipCompat.setTooltipText(b.ffaBaseIcon, getString(R.string.kojiki_base_title))
        updateSortTooltip()

        b.ffaRefreshList.setOnClickListener {
            permBannerDismissed = false
            b.ffaRefreshList.isEnabled = false
            b.ffaRefreshList.animation = animation
            b.ffaRefreshList.startAnimation(animation)
            if (InstalledAppsPermission.isOemPermissionSupported(this)) {
                refreshDatabaseForce()
            } else {
                refreshDatabase()
            }
            Utilities.delay(REFRESH_TIMEOUT, lifecycleScope) {
                if (!this.isFinishing) {
                    b.ffaRefreshList.isEnabled = true
                    b.ffaRefreshList.clearAnimation()
                    updateInstalledAppsPermBanner()
                    Utilities.showToastUiCentered(
                        this, getString(R.string.refresh_complete), Toast.LENGTH_SHORT)
                }
            }
        }

    }

    private fun getBulkActionDialogTitle(type: BlockType): String {
        return when (type) {
            BlockType.UNMETER -> {
                if (isInitTag(b.ffaToggleAllWifi)) {
                    getString(R.string.fapps_unmetered_block_dialog_title)
                } else {
                    getString(R.string.fapps_unmetered_unblock_dialog_title)
                }
            }
            BlockType.METER -> {
                if (isInitTag(b.ffaToggleAllMobileData)) {
                    getString(R.string.fapps_metered_block_dialog_title)
                } else {
                    getString(R.string.fapps_metered_unblock_dialog_title)
                }
            }
            BlockType.LOCKDOWN -> {
                if (isInitTag(b.ffaToggleAllLockdown)) {
                    getString(R.string.fapps_isolate_block_dialog_title)
                } else {
                    getString(R.string.fapps_unblock_dialog_title)
                }
            }
            BlockType.BYPASS -> {
                if (isInitTag(b.ffaToggleAllBypass)) {
                    getString(R.string.fapps_bypass_block_dialog_title)
                } else {
                    getString(R.string.fapps_unblock_dialog_title)
                }
            }
            BlockType.EXCLUDE -> {
                if (isInitTag(b.ffaToggleAllExclude)) {
                    getString(R.string.fapps_exclude_block_dialog_title)
                } else {
                    getString(R.string.fapps_unblock_dialog_title)
                }
            }
            BlockType.BYPASS_DNS_FIREWALL -> {
                if (isInitTag(b.ffaToggleAllBypassDnsFirewall)) {
                    getString(R.string.fapps_bypass_dns_firewall_dialog_title)
                } else {
                    getString(R.string.fapps_unblock_dialog_title)
                }
            }
        }
    }

    private fun getBulkActionDialogMessage(type: BlockType): String {
        return when (type) {
            BlockType.UNMETER -> {
                if (isInitTag(b.ffaToggleAllWifi)) {
                    getString(R.string.fapps_unmetered_block_dialog_message)
                } else {
                    getString(R.string.fapps_unmetered_unblock_dialog_message)
                }
            }
            BlockType.METER -> {
                if (isInitTag(b.ffaToggleAllMobileData)) {
                    getString(R.string.fapps_metered_block_dialog_message)
                } else {
                    getString(R.string.fapps_metered_unblock_dialog_message)
                }
            }
            BlockType.LOCKDOWN -> {
                if (isInitTag(b.ffaToggleAllLockdown)) {
                    getString(R.string.fapps_isolate_block_dialog_message)
                } else {
                    getString(R.string.fapps_unblock_dialog_message)
                }
            }
            BlockType.BYPASS -> {
                if (isInitTag(b.ffaToggleAllBypass)) {
                    getString(R.string.fapps_bypass_block_dialog_message)
                } else {
                    getString(R.string.fapps_unblock_dialog_message)
                }
            }
            BlockType.BYPASS_DNS_FIREWALL -> {
                if (isInitTag(b.ffaToggleAllBypassDnsFirewall)) {
                    getString(R.string.fapps_bypass_dns_firewall_dialog_message)
                } else {
                    getString(R.string.fapps_unblock_dialog_message)
                }
            }
            BlockType.EXCLUDE -> {
                if (isInitTag(b.ffaToggleAllExclude)) {
                    getString(R.string.fapps_exclude_block_dialog_message)
                } else {
                    getString(R.string.fapps_unblock_dialog_message)
                }
            }
        }
    }

    /**
     * Fork (白い熊 考直): the bulk toolbar acts on the filtered set, but the rules it writes bind to
     * **uids** — so any package sharing a uid with a selected app gets the rule too, however far
     * outside the filter it sits (filter to a group of one Huawei service and ten more come along).
     * That spill is computed here and named in the message; the dialog is otherwise upstream's.
     */
    private fun showBulkRulesUpdateDialog(title: String, message: String, type: BlockType) {
        io {
            val extras = KojikiSharedUid.spill(appInfoViewModel.bulkTargets())
            val warning = KojikiSharedUid.bulkWarning(this@AppListActivity, extras)
            withContext(Dispatchers.Main) {
                val builder =
                    KojikiAlertDialogBuilder(this@AppListActivity, R.style.App_Dialog_NoDim)
                        .setTitle(title)
                        .setMessage(if (warning.isEmpty()) message else "$message\n\n$warning")
                        .setPositiveButton(getString(R.string.lbl_apply)) { _, _ ->
                            updateBulkRules(type)
                        }
                        .setNegativeButton(getString(R.string.lbl_cancel)) { _, _ -> }
                        .setCancelable(true)

                builder.create().show()
            }
        }
    }

    private fun updateBulkRules(type: BlockType) {
        when (type) {
            BlockType.UNMETER -> {
                updateUnmeteredBulk()
            }
            BlockType.METER -> {
                updateMeteredBulk()
            }
            BlockType.LOCKDOWN -> {
                updateLockdownBulk()
            }
            BlockType.BYPASS -> {
                updateBypassBulk()
            }
            BlockType.BYPASS_DNS_FIREWALL -> {
                updateBypassDnsFirewallBulk()
            }
            BlockType.EXCLUDE -> {
                updateExcludedBulk()
            }
        }
    }

    private fun showInfoDialog() {
        val li = getSystemService(LAYOUT_INFLATER_SERVICE) as LayoutInflater
        val view: View = li.inflate(R.layout.dialog_info_firewall_rules, null)
        val builder = KojikiAlertDialogBuilder(this, R.style.App_Dialog_NoDim).setView(view)
        builder.setPositiveButton(getString(R.string.fapps_info_dialog_positive_btn)) { dialog, _ ->
            dialog.dismiss()
        }
        builder.setCancelable(true)
        builder.create().show()
    }

    // ---- Fork (白い熊 考直): the filter head (KojikiFilterHead) ----------------------------------
    // The black-yellow filter look of 2026-12-15 replaces the quick-filter pill bar, the row of
    // bare filter icons, the header glyphs and the filter sheet: the search field with the count,
    // the share bar of the five exclusive states, 族, the tokens of what is on, the fold-under.

    private var filterHead: KojikiFilterHead? = null
    private var pullRefresh: androidx.swiperefreshlayout.widget.SwipeRefreshLayout? = null
    private var refreshingByHand = false
    /** Every row of the app list, for the counts — the FirewallManager cache, kept current. */
    private var allApps: Collection<com.celzero.bravedns.database.AppInfo> = emptyList()
    private var categories: List<String> = emptyList()
    private var foundCount: Int? = null
    private var totalCount: Int? = null
    private var stateCounts: Map<FirewallFilter, Int> = emptyMap()
    private var chipCounts: Map<String, Int> = emptyMap()

    private val stateOrder =
        listOf(
            FirewallFilter.ALLOWED, FirewallFilter.BLOCKED_ANY, FirewallFilter.BYPASSED_ANY,
            FirewallFilter.EXCLUDED, FirewallFilter.LOCKDOWN)

    /** An older stored filter read as one of the five states. */
    private fun asState(f: FirewallFilter): FirewallFilter =
        when (f) {
            FirewallFilter.BLOCKED, FirewallFilter.BLOCKED_WIFI, FirewallFilter.BLOCKED_MOBILE_DATA ->
                FirewallFilter.BLOCKED_ANY
            FirewallFilter.BYPASS, FirewallFilter.BYPASS_UNIVERSAL, FirewallFilter.BYPASS_DNS ->
                FirewallFilter.BYPASSED_ANY
            FirewallFilter.NO_RULE -> FirewallFilter.ALL
            else -> f
        }

    private fun stateKey(f: FirewallFilter) = "state:${f.id}"

    private fun stateOf(a: com.celzero.bravedns.database.AppInfo): FirewallFilter? =
        when (a.firewallStatus) {
            FirewallManager.FirewallStatus.NONE.id ->
                if (a.connectionStatus == FirewallManager.ConnectionStatus.ALLOW.id) FirewallFilter.ALLOWED
                else FirewallFilter.BLOCKED_ANY
            FirewallManager.FirewallStatus.BYPASS_UNIVERSAL.id,
            FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL.id -> FirewallFilter.BYPASSED_ANY
            FirewallManager.FirewallStatus.EXCLUDE.id -> FirewallFilter.EXCLUDED
            FirewallManager.FirewallStatus.ISOLATE.id -> FirewallFilter.LOCKDOWN
            else -> null
        }

    private fun wifiBlocked(a: com.celzero.bravedns.database.AppInfo) =
        a.connectionStatus == FirewallManager.ConnectionStatus.BOTH.id ||
            a.connectionStatus == FirewallManager.ConnectionStatus.UNMETERED.id

    private fun dataBlocked(a: com.celzero.bravedns.database.AppInfo) =
        a.connectionStatus == FirewallManager.ConnectionStatus.BOTH.id ||
            a.connectionStatus == FirewallManager.ConnectionStatus.METERED.id

    /** The same predicates as the list (AppInfoDAO.getSortedApps + AppInfoViewModel.applyRowFilters). */
    private fun shown(a: com.celzero.bravedns.database.AppInfo, f: Filters, roaming: Set<String>): Boolean {
        val q = f.searchString
        if (q.isNotEmpty() && !a.appName.contains(q, true) && !a.packageName.contains(q, true) &&
            !a.uid.toString().contains(q)) return false
        if (f.categoryFilters.isNotEmpty() && a.appCategory !in f.categoryFilters) return false
        when (f.topLevelFilter) {
            TopLevelFilter.INSTALLED -> if (a.isSystemApp) return false
            TopLevelFilter.SYSTEM -> if (!a.isSystemApp) return false
            TopLevelFilter.NON_APP -> if (!Utilities.isNonApp(a.packageName)) return false
            TopLevelFilter.ALL -> {}
        }
        if (f.firewallFilter == FirewallFilter.ALL) {
            if (stateOf(a) == null) return false
        } else if (stateOf(a) != f.firewallFilter) return false
        if (f.notesOnly && a.notes.isBlank()) return false
        if (f.groupFilters.isNotEmpty() && a.packageName !in f.groupPackages) return false
        if (f.frozenOnly && a.packageName !in KojikiFrozenApps.packages()) return false
        if (f.roamingOnly && a.packageName !in roaming) return false
        if (f.wifiBlockedOnly && !wifiBlocked(a)) return false
        if (f.dataBlockedOnly && !dataBlocked(a)) return false
        if (f.sistersOnly && a.packageName !in f.sisterPackages) return false
        return true
    }

    /** Count off the cache: found, total, each state, each chip. Cheap — a few hundred rows. */
    private fun recount() {
        val f = filters.value ?: return
        val apps = allApps
        lifecycleScope.launch(Dispatchers.Default) {
            val roaming = KojikiRoaming.blockedPackages(this@AppListActivity).toSet()
            val sisters = KojikiSisterApps.packages(this@AppListActivity)
            val frozen = KojikiFrozenApps.packages()
            val listed = apps.filter { stateOf(it) != null }
            val states = listed.groupingBy { stateOf(it)!! }.eachCount()
            val found = listed.count { shown(it, f, roaming) }
            val chips = HashMap<String, Int>()
            chips["show:wifi"] = listed.count { wifiBlocked(it) }
            chips["show:data"] = listed.count { dataBlocked(it) }
            chips["show:roaming"] = listed.count { it.packageName in roaming }
            chips["show:note"] = listed.count { it.notes.isNotBlank() }
            chips["show:frozen"] = listed.count { it.packageName in frozen }
            chips["kind:installed"] = listed.count { !it.isSystemApp }
            chips["kind:system"] = listed.count { it.isSystemApp }
            chips["kind:nonapp"] = listed.count { Utilities.isNonApp(it.packageName) }
            chips["sisters"] = listed.count { it.packageName in sisters }
            for (g in KojikiAppGroups.groups(this@AppListActivity)) {
                val members = KojikiAppGroups.packagesIn(this@AppListActivity, listOf(g))
                chips["grp:$g"] = listed.count { it.packageName in members }
            }
            for ((cat, n) in listed.groupingBy { it.appCategory }.eachCount()) chips["cat:$cat"] = n
            withContext(Dispatchers.Main) {
                totalCount = listed.size
                foundCount = found
                stateCounts = states
                chipCounts = chips
                filterHead?.refresh()
            }
        }
    }

    private fun applyFilters(change: (Filters) -> Unit) {
        val f = filters.value ?: Filters().loadSort(this)
        change(f)
        filters.value = f
    }

    private fun installFilterHead() {
        val spec =
            object : KojikiFilterHead.Spec {
                override val screen = "apps"
                override val searchHint: String = getString(R.string.search_firewall_all_apps)
                override val initialQuery: String get() = filters.value?.searchString.orEmpty()

                override fun onSearch(query: String) {
                    searchQuery.value = query
                }

                override fun counts() = KojikiFilterHead.Counts(foundCount, totalCount)

                override fun states(): List<KojikiFilterHead.Chip> {
                    val all =
                        KojikiFilterHead.Chip(
                            stateKey(FirewallFilter.ALL), getString(R.string.lbl_all),
                            R.drawable.ic_kojiki_qf_all, "filter_base", totalCount)
                    return listOf(all) +
                        stateOrder.map { st ->
                            KojikiFilterHead.Chip(
                                stateKey(st), st.getLabel(this@AppListActivity), iconOf(st), roleOf(st),
                                stateCounts[st] ?: 0)
                        }
                }

                override fun chosenState() = stateKey(filters.value?.firewallFilter ?: FirewallFilter.ALL)

                override fun chooseState(key: String) =
                    applyFilters { f ->
                        f.firewallFilter =
                            FirewallFilter.filter(key.removePrefix("state:").toIntOrNull() ?: 0)
                    }

                override fun groups(): List<KojikiFilterHead.Group> = appsGroups()

                override fun isOn(key: String): Boolean {
                    val f = filters.value ?: return false
                    return when {
                        key == "show:wifi" -> f.wifiBlockedOnly
                        key == "show:data" -> f.dataBlockedOnly
                        key == "show:roaming" -> f.roamingOnly
                        key == "show:note" -> f.notesOnly
                        key == "show:frozen" -> f.frozenOnly
                        key == "kind:installed" -> f.topLevelFilter == TopLevelFilter.INSTALLED
                        key == "kind:system" -> f.topLevelFilter == TopLevelFilter.SYSTEM
                        key == "kind:nonapp" -> f.topLevelFilter == TopLevelFilter.NON_APP
                        key.startsWith("grp:") -> key.removePrefix("grp:") in f.groupFilters
                        key.startsWith("cat:") -> key.removePrefix("cat:") in f.categoryFilters
                        key.startsWith("sort:") -> f.sortBy.name == key.removePrefix("sort:")
                        else -> false
                    }
                }

                override fun tap(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) =
                    applyFilters { f -> toggle(f, chip.key, on = !isOn(chip.key), reverse = true) }

                override fun off(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) =
                    applyFilters { f -> toggle(f, chip.key, on = false, reverse = false) }

                override fun clearAll() =
                    applyFilters { f ->
                        f.firewallFilter = FirewallFilter.ALL
                        f.topLevelFilter = TopLevelFilter.ALL
                        f.categoryFilters.clear()
                        f.setGroups(this@AppListActivity, emptyList())
                        f.notesOnly = false
                        f.frozenOnly = false
                        f.setRoaming(this@AppListActivity, false)
                        f.wifiBlockedOnly = false
                        f.dataBlockedOnly = false
                        f.sortBy = KojikiAppSort.By.NAME
                        f.sortDesc = false
                        KojikiAppSort.save(this@AppListActivity, f.sortBy, f.sortDesc)
                    }

                override val hasSisters = true
                override fun sisters() = filters.value?.sistersOnly == true
                override fun setSisters(on: Boolean) =
                    applyFilters { f -> f.setSisters(this@AppListActivity, on) }

                override fun menu(): List<com.celzero.bravedns.customui.CustomUi.MenuItem> =
                    listOf(
                        com.celzero.bravedns.customui.CustomUi.MenuItem(MENU_REFRESH, getString(R.string.kojiki_ff_refresh_apps), icon = R.drawable.ic_refresh_white),
                        com.celzero.bravedns.customui.CustomUi.MenuItem(MENU_BASE, getString(R.string.kojiki_base_title), icon = R.drawable.ic_kojiki_base, role = "icon_connect", opens = true))

                override fun onMenu(id: Int) {
                    when (id) {
                        MENU_REFRESH -> refreshByHand()
                        MENU_BASE -> com.celzero.bravedns.customui.KojikiBaseSet.show(this@AppListActivity)
                    }
                }
            }
        // the old head (search row, glyphs, pill bar, label) and the row of filter icons go
        b.ffaToggleAllContainer.visibility = View.GONE
        (b.ffaAppList.layoutParams as android.widget.RelativeLayout.LayoutParams)
            .addRule(android.widget.RelativeLayout.BELOW, R.id.ffa_search_view_top)
        filterHead = KojikiFilterHead.install(this, spec, b.ffaSearchViewTop, b.ffaAppList)
        pullRefresh = filterHead?.pullToRefresh(b.ffaAppList) { refreshByHand() }
        FirewallManager.getApplistObserver().observe(this) {
            allApps = it
            recount()
        }
        io {
            val cats = FirewallManager.getAllCategories().toList()
            withContext(Dispatchers.Main) {
                categories = cats
                filterHead?.refresh()
            }
        }
    }

    private fun toggle(f: Filters, key: String, on: Boolean, reverse: Boolean) {
        when {
            key == "show:wifi" -> f.wifiBlockedOnly = on
            key == "show:data" -> f.dataBlockedOnly = on
            key == "show:roaming" -> f.setRoaming(this, on)
            key == "show:note" -> f.notesOnly = on
            key == "show:frozen" -> f.frozenOnly = on
            key.startsWith("kind:") -> {
                f.topLevelFilter =
                    if (!on) TopLevelFilter.ALL
                    else when (key) {
                        "kind:installed" -> TopLevelFilter.INSTALLED
                        "kind:system" -> TopLevelFilter.SYSTEM
                        else -> TopLevelFilter.NON_APP
                    }
                // non-app rows all sit in one category: a category could only narrow them to nothing
                if (f.topLevelFilter == TopLevelFilter.NON_APP) f.categoryFilters.clear()
            }
            key.startsWith("grp:") -> {
                val sel = f.groupFilters.toMutableSet()
                val name = key.removePrefix("grp:")
                if (on) sel.add(name) else sel.remove(name)
                f.setGroups(this, sel)
            }
            key.startsWith("cat:") -> {
                val name = key.removePrefix("cat:")
                if (on) f.categoryFilters.add(name) else f.categoryFilters.remove(name)
            }
            key.startsWith("sort:") -> {
                val by = KojikiAppSort.By.entries.firstOrNull { it.name == key.removePrefix("sort:") } ?: KojikiAppSort.By.NAME
                if (!on && !reverse) {
                    // the token's ✕: back to the default order
                    f.sortBy = KojikiAppSort.By.NAME
                    f.sortDesc = false
                } else if (f.sortBy == by) {
                    f.sortDesc = !f.sortDesc
                } else {
                    f.sortBy = by
                    f.sortDesc = false
                }
                KojikiAppSort.save(this, f.sortBy, f.sortDesc)
                scrollToTopAfterSort = true
            }
        }
    }

    private fun iconOf(st: FirewallFilter): Int =
        when (st) {
            FirewallFilter.ALLOWED -> R.drawable.ic_kojiki_qf_allowed
            FirewallFilter.BLOCKED_ANY -> R.drawable.ic_kojiki_qf_blocked
            FirewallFilter.BYPASSED_ANY -> R.drawable.ic_kojiki_qf_bypass
            FirewallFilter.EXCLUDED -> R.drawable.ic_kojiki_qf_excluded
            FirewallFilter.LOCKDOWN -> R.drawable.ic_kojiki_qf_isolate
            else -> R.drawable.ic_kojiki_qf_all
        }

    private fun roleOf(st: FirewallFilter): String =
        when (st) {
            FirewallFilter.ALLOWED -> "filter_allowed"
            FirewallFilter.BLOCKED_ANY -> "filter_blocked"
            FirewallFilter.BYPASSED_ANY -> "filter_bypassed"
            FirewallFilter.EXCLUDED -> "filter_excluded"
            FirewallFilter.LOCKDOWN -> "filter_isolated"
            else -> "filter_base"
        }

    private fun appsGroups(): List<KojikiFilterHead.Group> {
        val f = filters.value
        fun chip(key: String, label: Int, icon: Int, role: String, help: Int? = null, opposite: String? = null) =
            KojikiFilterHead.Chip(key, getString(label), icon, role, chipCounts[key], help?.let { getString(it) }, opposite)
        val out = mutableListOf<KojikiFilterHead.Group>()
        out.add(
            KojikiFilterHead.Group(
                "show", getString(R.string.kojiki_ff_show_only), R.drawable.ic_kojiki_ff_show, "section_controls",
                KojikiFilterHead.Mode.MULTI,
                listOf(
                    chip("show:wifi", R.string.kojiki_ff_wifi_blocked, R.drawable.ic_kojiki_qf_wifi_blocked, "filter_blocked", R.string.kojiki_ff_wifi_blocked_help),
                    chip("show:data", R.string.kojiki_ff_data_blocked, R.drawable.ic_kojiki_qf_data_blocked, "filter_blocked", R.string.kojiki_ff_data_blocked_help),
                    chip("show:roaming", R.string.kojiki_filter_roaming, R.drawable.ic_kojiki_ff_roaming, "filter_blocked"),
                    chip("show:note", R.string.kojiki_filter_has_note, R.drawable.ic_kojiki_qf_note, "filter_note"),
                    chip("show:frozen", R.string.kojiki_filter_frozen, R.drawable.ic_kojiki_qf_frozen, "filter_note"))))
        out.add(
            KojikiFilterHead.Group(
                "kind", getString(R.string.kojiki_ff_kind), R.drawable.ic_kojiki_ff_type, "section_words",
                KojikiFilterHead.Mode.SINGLE,
                listOf(
                    chip("kind:installed", R.string.fapps_filter_parent_installed, R.drawable.ic_kojiki_qf_installed, "filter_note", opposite = "kind:system"),
                    chip("kind:system", R.string.fapps_filter_parent_system, R.drawable.ic_kojiki_qf_system, "filter_note", opposite = "kind:installed"),
                    chip("kind:nonapp", R.string.kojiki_filter_non_app, R.drawable.ic_kojiki_qf_nonapp, "filter_note"))))
        val groups = KojikiAppGroups.groups(this)
        if (groups.isNotEmpty()) {
            out.add(
                KojikiFilterHead.Group(
                    "groups", getString(R.string.kojiki_ff_app_groups), R.drawable.ic_kojiki_qf_group, "section_reach",
                    KojikiFilterHead.Mode.MULTI,
                    groups.map { KojikiFilterHead.Chip("grp:$it", it, R.drawable.ic_kojiki_qf_group, "section_reach", chipCounts["grp:$it"]) }))
        }
        if (categories.isNotEmpty()) {
            out.add(
                KojikiFilterHead.Group(
                    "cats", getString(R.string.kojiki_ff_categories), R.drawable.ic_kojiki_qf_category, "section_frame",
                    KojikiFilterHead.Mode.MULTI,
                    categories.map { KojikiFilterHead.Chip("cat:$it", it, R.drawable.ic_kojiki_qf_category, "section_frame", chipCounts["cat:$it"]) }))
        }
        val by = f?.sortBy ?: KojikiAppSort.By.NAME
        val desc = f?.sortDesc == true
        out.add(
            KojikiFilterHead.Group(
                "sort", getString(R.string.kojiki_ff_sort_by), R.drawable.ic_kojiki_ff_sort, "filter_base",
                KojikiFilterHead.Mode.SORT,
                KojikiAppSort.By.entries.map { k ->
                    val label = getString(k.labelRes) + if (k == by) " " + KojikiAppSort.arrow(this, desc) else ""
                    KojikiFilterHead.Chip("sort:${k.name}", label, R.drawable.ic_kojiki_ff_sort, "filter_base")
                },
                defaultKey = if (by == KojikiAppSort.By.NAME && !desc) "sort:NAME" else null))
        return out
    }

    private fun colorUpChipIcon(chip: Chip) {
        val colorFilter =
            PorterDuffColorFilter(
                UIUtils.fetchColor(this, R.attr.primaryTextColor), PorterDuff.Mode.SRC_IN)
        chip.checkedIcon?.colorFilter = colorFilter
        chip.chipIcon?.colorFilter = colorFilter
    }

    private fun resetFirewallIcons(type: BlockType) {
        // reset all icons to default state based on selection
        when (type) {
            BlockType.UNMETER -> {
                b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_on_grey)
                b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_off)
                b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_off)
                b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_off)
                b.ffaToggleAllBypassDnsFirewall.setImageResource(
                    R.drawable.ic_bypass_dns_firewall_off)
            }
            BlockType.METER -> {
                b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_on_grey)
                b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_off)
                b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_off)
                b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_off)
                b.ffaToggleAllBypassDnsFirewall.setImageResource(
                    R.drawable.ic_bypass_dns_firewall_off)
            }
            BlockType.LOCKDOWN -> {
                b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_on_grey)
                b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_on_grey)
                b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_off)
                b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_off)
                b.ffaToggleAllBypassDnsFirewall.setImageResource(
                    R.drawable.ic_bypass_dns_firewall_off)
            }
            BlockType.BYPASS -> {
                b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_on_grey)
                b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_on_grey)
                b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_off)
                b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_off)
                b.ffaToggleAllBypassDnsFirewall.setImageResource(
                    R.drawable.ic_bypass_dns_firewall_off)
            }
            BlockType.BYPASS_DNS_FIREWALL -> {
                b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_on_grey)
                b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_on_grey)
                b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_off)
                b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_off)
                b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_off)
            }
            BlockType.EXCLUDE -> {
                b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_on_grey)
                b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_on_grey)
                b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_off)
                b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_off)
                b.ffaToggleAllBypassDnsFirewall.setImageResource(
                    R.drawable.ic_bypass_dns_firewall_off)
            }
        }
    }

    /**
     * Fork (白い熊 考直): allow or block roaming for every app the list shows (KojikiRoaming). Also
     * carries the test switch — treating plain mobile data as roaming — which is the only way to
     * see the rule work without leaving the country; it lives in memory and dies with the process.
     */
    private fun showKojikiRoamingBulkDialog() {
        io {
            val targets = appInfoViewModel.bulkTargets().filter { it.packageName != packageName }
            val uids = targets.map { it.uid }.distinct()
            val pkgs = HashSet<String>()
            targets.forEach { pkgs.add(it.packageName) }
            uids.forEach { pkgs.addAll(FirewallManager.getPackageNamesByUid(it)) }
            uiCtx {
                if (isFinishing || isDestroyed) return@uiCtx
                fun apply(block: Boolean) {
                    io {
                        KojikiRoaming.setBlocked(this, pkgs, block)
                        if (block && KojikiRoaming.onRoamingData) {
                            uids.forEach {
                                VpnController.closeConnectionsIfNeeded(it, "roaming-blocked")
                            }
                        }
                        logEvent("Bulk roaming rule update performed, blocked: $block, apps: ${pkgs.size}")
                        uiCtx { recyclerAdapter?.refreshGroupPills() }
                    }
                }
                val simulating = KojikiRoaming.simulate
                KojikiDialog.show(
                    this,
                    getString(R.string.kojiki_roaming_bulk_title, targets.size),
                    listOf(
                        KojikiDialog.Action(
                            getString(
                                if (simulating) R.string.kojiki_roaming_simulate_off
                                else R.string.kojiki_roaming_simulate_on),
                            leading = true) {
                            KojikiRoaming.setSimulate(!simulating)
                        },
                        KojikiDialog.Action(getString(R.string.lbl_cancel)),
                        KojikiDialog.Action(getString(R.string.kojiki_roaming_allow)) {
                            apply(false)
                        },
                        KojikiDialog.Action(getString(R.string.kojiki_roaming_block)) {
                            apply(true)
                        })) { box, _ ->
                    box.addView(
                        android.widget.TextView(this).apply {
                            text = getString(R.string.kojiki_roaming_bulk_msg)
                            textSize = 15f
                            setTextColor(KojikiDialog.textOf(this@AppListActivity))
                        })
                    box.addView(
                        KojikiDialog.helper(
                            this,
                            getString(
                                R.string.kojiki_roaming_bulk_state,
                                getString(
                                    if (KojikiRoaming.onRoamingData) R.string.kojiki_roaming_state_on
                                    else R.string.kojiki_roaming_state_off))))
                }
            }
        }
    }

    private fun updateMeteredBulk() {
        val metered = isInitTag(b.ffaToggleAllMobileData)
        if (metered) {
            b.ffaToggleAllMobileData.tag = 1
            b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_off)
            io { appInfoViewModel.updateMeteredStatus(true) }
        } else {
            b.ffaToggleAllMobileData.tag = 0
            b.ffaToggleAllMobileData.setImageResource(R.drawable.ic_firewall_data_on)
            io { appInfoViewModel.updateMeteredStatus(false) }
        }
        resetFirewallIcons(BlockType.METER)
        logEvent("Bulk metered rule update performed, isMetered: $metered")
    }

    private fun updateUnmeteredBulk() {
        val unmeter = isInitTag(b.ffaToggleAllWifi)
        if (unmeter) {
            b.ffaToggleAllWifi.tag = 1
            b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_off)
            io { appInfoViewModel.updateUnmeteredStatus(true) }
        } else {
            b.ffaToggleAllWifi.tag = 0
            b.ffaToggleAllWifi.setImageResource(R.drawable.ic_firewall_wifi_on)
            io { appInfoViewModel.updateUnmeteredStatus(false) }
        }
        resetFirewallIcons(BlockType.UNMETER)
        logEvent("Bulk unmetered rule update performed, isUnmetered: $unmeter")
    }

    private fun updateBypassBulk() {
        val bypass = isInitTag(b.ffaToggleAllBypass)
        if (bypass) {
            b.ffaToggleAllBypass.tag = 1
            b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_on)
            io { appInfoViewModel.updateBypassStatus(true) }
        } else {
            b.ffaToggleAllBypass.tag = 0
            b.ffaToggleAllBypass.setImageResource(R.drawable.ic_firewall_bypass_off)
            io { appInfoViewModel.updateBypassStatus(false) }
        }
        resetFirewallIcons(BlockType.BYPASS)
        logEvent("Bulk bypass rule update performed, isBypass: $bypass")
    }

    private fun updateBypassDnsFirewallBulk() {
        val bypassDnsFirewall = isInitTag(b.ffaToggleAllBypassDnsFirewall)
        if (bypassDnsFirewall) {
            b.ffaToggleAllBypassDnsFirewall.tag = 1
            b.ffaToggleAllBypassDnsFirewall.setImageResource(R.drawable.ic_bypass_dns_firewall_on)
            io { appInfoViewModel.updateBypassDnsFirewall(true) }
        } else {
            b.ffaToggleAllBypassDnsFirewall.tag = 0
            b.ffaToggleAllBypassDnsFirewall.setImageResource(R.drawable.ic_bypass_dns_firewall_off)
            io { appInfoViewModel.updateBypassDnsFirewall(false) }
        }
        resetFirewallIcons(BlockType.BYPASS_DNS_FIREWALL)
        logEvent("Bulk bypass DNS firewall rule update performed, isBypassDnsFirewall: $bypassDnsFirewall")
    }

    private fun updateExcludedBulk() {
        val exclude = isInitTag(b.ffaToggleAllExclude)
        if (exclude) {
            b.ffaToggleAllExclude.tag = 1
            b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_on)
            io { appInfoViewModel.updateExcludeStatus(true) }
        } else {
            b.ffaToggleAllExclude.tag = 0
            b.ffaToggleAllExclude.setImageResource(R.drawable.ic_firewall_exclude_off)
            io { appInfoViewModel.updateExcludeStatus(false) }
        }
        resetFirewallIcons(BlockType.EXCLUDE)
        logEvent("Bulk exclude rule update performed, isExclude: $exclude")
    }

    private fun updateLockdownBulk() {
        val lockdown = isInitTag(b.ffaToggleAllLockdown)
        if (lockdown) {
            b.ffaToggleAllLockdown.tag = 1
            b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_on)
            io { appInfoViewModel.updateLockdownStatus(true) }
        } else {
            b.ffaToggleAllLockdown.tag = 0
            b.ffaToggleAllLockdown.setImageResource(R.drawable.ic_firewall_lockdown_off)
            io { appInfoViewModel.updateLockdownStatus(false) }
        }
        resetFirewallIcons(BlockType.LOCKDOWN)
        logEvent("Bulk lockdown rule update performed, isLockdown: $lockdown")
    }

    private fun isInitTag(view: View): Boolean {
        return view.tag.equals("0") || view.tag == 0
    }

    private fun initView() {
        initListAdapter()
        b.ffaSearch.setOnQueryTextListener(this)
        addAnimation()
        installFilterHead()
        handleKeyboardEvent()
    }

    private fun handleKeyboardEvent() {
        // ref: stackoverflow.com/a/36259261
        val rootView = findViewById<View>(android.R.id.content)

        rootView.viewTreeObserver.addOnGlobalLayoutListener(object :
            ViewTreeObserver.OnGlobalLayoutListener {
            private var alreadyOpen = false
            private val defaultKeyboardHeightDP = 100
            private val EstimatedKeyboardDP = defaultKeyboardHeightDP + 48
            private val rect = Rect()

            override fun onGlobalLayout() {
                val estimatedKeyboardHeight = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    EstimatedKeyboardDP.toFloat(),
                    rootView.resources.displayMetrics
                ).toInt()
                rootView.getWindowVisibleDisplayFrame(rect)
                val heightDiff = rootView.rootView.height - (rect.bottom - rect.top)
                val isShown = heightDiff >= estimatedKeyboardHeight

                if (isShown == alreadyOpen) {
                    return // nothing to do
                }

                alreadyOpen = isShown

                if (!isShown) {
                    if (b.ffaSearch.hasFocus()) {
                        // clear focus from search view when keyboard is closed
                        b.ffaSearch.clearFocus()
                    }
                }
            }
        })
    }

    /**
     * Fork (白い熊 考直): re-read which apps are hidden / frozen — 白い熊 応用管理 may have frozen or
     * woken some while this screen was away. Only a change costs anything: the rows rebind for their
     * marker, and an active "Hidden / frozen" filter is re-applied against the new set.
     */
    private fun refreshFrozenState() {
        lifecycleScope.launch(Dispatchers.IO) {
            val changed = KojikiFrozenApps.refresh(this@AppListActivity)
            if (!changed) return@launch
            withContext(Dispatchers.Main) {
                recyclerAdapter?.refreshGroupPills()
                val f = filters.value
                if (f != null && f.frozenOnly) filters.value = f
            }
        }
    }

    /** Fork (白い熊 考直): re-render the rows' group pills — called by the filter sheet after it
     *  renames or deletes a group, which changes rows other than any the user tapped. */
    fun refreshGroupPills() {
        recyclerAdapter?.refreshGroupPills()
    }

    private fun initListAdapter() {
        val recyclerAdapter = FirewallAppListAdapter(this, this, eventLogger)
        this.recyclerAdapter = recyclerAdapter
        b.ffaAppList.setHasFixedSize(true)

        layoutManager = LinearLayoutManager(this)
        b.ffaAppList.layoutManager = layoutManager

        recyclerAdapter.stateRestorationPolicy =
            RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY

        recyclerAdapter.addLoadStateListener { loadStates ->
            if (
                scrollToTopAfterSort &&
                loadStates.refresh is LoadState.NotLoading &&
                recyclerAdapter.itemCount > 0
            ) {
                (b.ffaAppList.layoutManager as? LinearLayoutManager)
                    ?.scrollToPositionWithOffset(0, 0)

                scrollToTopAfterSort = false
            }
        }

        appInfoViewModel.appInfo.observe(this) {
            b.ffaAppList.post {
                recyclerAdapter.submitData(lifecycle, it)
            }
        }

        b.ffaAppList.adapter = recyclerAdapter
        if (!ProxyManager.isLoaded()) {
            io {
                ProxyManager.ensureLoaded()
                withContext(Dispatchers.Main) {
                    if (!isFinishing && !isDestroyed) {
                        recyclerAdapter.notifyDataSetChanged()
                    }
                }
            }
        }
        setQueryFilter()
    }

    /**
     * Fork (白い熊 考直): choose the sort key / direction, persist it, and re-run the query. The list
     * is paged, so the order is the DAO's — posting the filters is what re-issues it.
     */
    private fun openSortDialog() {
        val f = filters.value ?: Filters().loadSort(this)
        KojikiAppSort.showSortDialog(this, f.sortBy, f.sortDesc) { by, desc ->
            KojikiAppSort.save(this, by, desc)
            f.sortBy = by
            f.sortDesc = desc
            filters.postValue(f)
            updateSortTooltip()
            Utilities.showToastUiCentered(
                this, KojikiAppSort.describe(this, by, desc), Toast.LENGTH_SHORT)
        }
    }

    /** The sort icon's long-press tooltip names the order currently in force. */
    private fun updateSortTooltip() {
        TooltipCompat.setTooltipText(
            b.ffaSortIcon,
            KojikiAppSort.describe(this, KojikiAppSort.sortBy(this), KojikiAppSort.descending(this)))
    }

    private fun openFilterBottomSheet() {
        val bottomSheetFragment = FirewallAppFilterBottomSheet()
        bottomSheetFragment.show(this.supportFragmentManager, bottomSheetFragment.tag)
    }

    private fun addAnimation() {
        animation =
            RotateAnimation(
                ANIMATION_START_DEGREE,
                ANIMATION_END_DEGREE,
                Animation.RELATIVE_TO_SELF,
                ANIMATION_PIVOT_VALUE,
                Animation.RELATIVE_TO_SELF,
                ANIMATION_PIVOT_VALUE)
        animation.repeatCount = ANIMATION_REPEAT_COUNT
        animation.duration = ANIMATION_DURATION
    }

    private fun updateInstalledAppsPermBanner() {
        val needsPrompt =
            InstalledAppsPermission.shouldShowBanner(
                this,
                refreshDatabase.isPackageQueryRestricted.value,
                permBannerDismissed
            )
        b.ffaInstalledAppsPermBanner.visibility = if (needsPrompt) View.VISIBLE else View.GONE
    }

    private fun handleGrantInstalledAppsPermission() {
        when (InstalledAppsPermission.resolveGrantAction(this)) {
            InstalledAppsPermission.GrantAction.REQUEST_RUNTIME_PERMISSION -> {
                requestInstalledAppsPermissionLauncher.launch(
                    InstalledAppsPermission.PERMISSION_GET_INSTALLED_APPS
                )
            }
            InstalledAppsPermission.GrantAction.OPEN_SETTINGS_DIALOG -> {
                showInstalledAppsSettingsDialog()
            }
        }
    }

    private fun showInstalledAppsSettingsDialog() {
        if (isFinishing || isDestroyed) return
        val appName =
            if (Utilities.isAlphaBuild()) getString(R.string.app_name_alpha)
            else getString(R.string.app_name)
        val builder = KojikiAlertDialogBuilder(this, R.style.App_Dialog_NoDim)
        builder.setTitle(R.string.category_name_installed)
        builder.setMessage(getString(R.string.fapps_installed_apps_perm_dialog_msg, appName))
        builder.setPositiveButton(R.string.always_on_dialog_positive_btn) { _, _ ->
            openedSettingsForInstalledAppsPerm = true
            UIUtils.openAppInfo(this)
        }
        builder.setNegativeButton(R.string.lbl_dismiss, null)
        val dialog = builder.create()
        dialog.show()
        UIUtils.capDialogWidth(dialog)
    }

    private fun refreshDatabase() {
        io { refreshDatabase.refresh(RefreshDatabase.ACTION_REFRESH_INTERACTIVE) }
    }

    /**
     * Fork (白い熊 考直): the list pulled down, or "Refresh the app list" in the menu. Forced, since
     * the interactive refresh does nothing within a minute of the last one; the disc turns until the
     * refresh is really over, and only then is it called complete.
     */
    private fun refreshByHand() {
        if (refreshingByHand) return
        refreshingByHand = true
        permBannerDismissed = false
        pullRefresh?.isRefreshing = true
        io {
            refreshDatabase.refresh(RefreshDatabase.ACTION_REFRESH_FORCE) {
                KojikiFrozenApps.refresh(this@AppListActivity)
                withContext(Dispatchers.Main) {
                    refreshingByHand = false
                    if (isFinishing || isDestroyed) return@withContext
                    pullRefresh?.isRefreshing = false
                    refreshGroupPills()
                    // a filter on hidden / frozen apps is applied against the new set
                    filters.value?.let { if (it.frozenOnly) filters.value = it }
                    updateInstalledAppsPermBanner()
                    Utilities.showToastUiCentered(
                        this@AppListActivity, getString(R.string.refresh_complete), Toast.LENGTH_SHORT)
                }
            }
        }
    }

    private fun refreshDatabaseForce() {
        io {
            refreshDatabase.refresh(RefreshDatabase.ACTION_REFRESH_FORCE) {
                withContext(Dispatchers.Main) {
                    if (!isFinishing && !isDestroyed) {
                        updateInstalledAppsPermBanner()
                    }
                }
            }
        }
    }

    private suspend fun uiCtx(f: suspend () -> Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { f() }
    }

    private fun logEvent(details: String) {
        eventLogger.log(EventType.FW_RULE_MODIFIED, Severity.LOW, "App list, bulk change", EventSource.UI, true, details)
    }

    private fun io(f: suspend () -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) { f() }
    }
}
