package com.celzero.bravedns.viewmodel

import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.map
import androidx.lifecycle.switchMap
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import androidx.paging.liveData
import com.celzero.bravedns.customui.KojikiAppSort
import com.celzero.bravedns.customui.KojikiFrozenApps
import com.celzero.bravedns.database.AppInfo
import com.celzero.bravedns.database.AppInfoDAO
import com.celzero.bravedns.R
import com.celzero.bravedns.service.FirewallManager
import com.celzero.bravedns.ui.activity.AppListActivity
import com.celzero.bravedns.util.Constants
import com.celzero.bravedns.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import com.celzero.bravedns.util.Utilities
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class OneTimeEvent<out T>(private val content: T) {
    private var handled = false

    fun getIfNotHandled(): T? {
        if (handled) return null
        handled = true
        return content
    }
}

class AppInfoViewModel(private val appInfoDAO: AppInfoDAO) : ViewModel() {

    private val filter: MutableLiveData<String> = MutableLiveData()
    private val category: MutableSet<String> = mutableSetOf()
    private var topLevelFilter = AppListActivity.TopLevelFilter.ALL
    private var firewallFilter = AppListActivity.FirewallFilter.ALL
    private var search: String = ""
    private val rethinkUid = android.os.Process.myUid()
    private var sort: AppListActivity.SortOption = AppListActivity.SortOption.NAME
    // Fork (白い熊 考直): "only rows with a note" — bound straight into the paged query.
    private var notesOnly = false

    private val _notesErrorEvent = MutableLiveData<OneTimeEvent<Int>>()
    val notesErrorEvent: LiveData<OneTimeEvent<Int>> = _notesErrorEvent

    private val _notesSaveSuccessEvent = MutableLiveData<OneTimeEvent<String>>()
    val notesSaveSuccessEvent: LiveData<OneTimeEvent<String>> = _notesSaveSuccessEvent

    // Fork (白い熊 考直): the app-group (profile) filter. Group membership lives in a fork-private
    // prefs store keyed by package name — not in the AppInfo table — so it is applied as a post-query
    // filter rather than as SQL; that keeps every upstream DAO query untouched across rebases.
    // `active` is tracked apart from the package set on purpose: a group with no members must show an
    // empty list, whereas "no group selected" must show everything.
    private var groupFilterActive = false
    private var groupPackages: Set<String> = emptySet()

    // Fork (白い熊 考直): the "Non-app" top-level filter — the synthetic no_package_<uid> rows. Also a
    // post-query filter: isSystemApp does not identify them (it depends on whether the uid resolves
    // in AndroidUidConfig), and the package-name prefix does.
    private var nonAppOnly = false

    // Fork (白い熊 考直): the "Hidden / frozen" filter — the set is taken when the filter is set, so
    // the list keeps a stable answer until the activity re-reads it (KojikiFrozenApps).
    private var frozenOnly = false
    private var frozenPackages: Set<String> = emptySet()

    // Fork (白い熊 考直): the "roaming off" filter of the row-filter icons (the fold-under, KojikiFilterHead).
    private var roamingOnly = false
    private var roamingPackages: Set<String> = emptySet()

    // Fork (白い熊 考直): the fold-under's "blocked on Wi-Fi / mobile data" switches and 族.
    private var wifiOnly = false
    private var dataOnly = false
    private var sistersOnly = false
    private var sisterPackages: Set<String> = emptySet()

    // Fork (白い熊 考直): the sort order, bound straight into the DAO's ORDER BY. Unlike the group and
    // non-app filters this cannot be applied after the query — a page stream is fetched page by page,
    // so re-ordering in Kotlin would only ever sort within a page.
    private var sortKey = KojikiAppSort.By.NAME.id
    private var sortDesc = 0

    init {
        filter.value = ""
    }

    val appInfo = filter.switchMap { input: String -> getAppInfo(input) }

    private fun setFilterWithDebounce(searchString: String) {
        viewModelScope.launch {
            debounceFilter(searchString)
        }
    }

    private var debounceJob: Job? = null
    private fun debounceFilter(searchString: String) {
        debounceJob?.cancel()
        debounceJob = viewModelScope.launch {
            delay(300.milliseconds) // 300ms debounce delay
            filter.value = searchString
        }
    }

    fun setFilter(filters: AppListActivity.Filters) {
        this.category.clear()
        this.category.addAll(filters.categoryFilters)

        this.firewallFilter = filters.firewallFilter
        this.topLevelFilter = filters.topLevelFilter
        this.sort = filters.sort
        this.notesOnly = filters.notesOnly

        this.groupFilterActive = filters.groupFilters.isNotEmpty()
        this.groupPackages = filters.groupPackages
        this.nonAppOnly = filters.topLevelFilter == AppListActivity.TopLevelFilter.NON_APP
        this.frozenOnly = filters.frozenOnly
        this.frozenPackages = KojikiFrozenApps.packages()
        this.roamingOnly = filters.roamingOnly
        this.roamingPackages = filters.roamingPackages
        this.wifiOnly = filters.wifiBlockedOnly
        this.dataOnly = filters.dataBlockedOnly
        this.sistersOnly = filters.sistersOnly
        this.sisterPackages = filters.sisterPackages

        this.sortKey = filters.sortBy.id
        this.sortDesc = if (filters.sortDesc) 1 else 0

        this.search = filters.searchString
        setFilterWithDebounce(filters.searchString)
    }

    /**
     * Fork (白い熊 考直): one paged query for every top-level filter, ordered by the selected sort key.
     *
     * Upstream branches here into `allApps` / `installedApps` / `systemApps`, each of which branches
     * again on whether a category filter is set — six methods, all hard-ordered by `lower(appName)`.
     * A user-selectable order has to be a bound ORDER BY, so those six collapse into
     * [AppInfoDAO.getSortedApps], which takes the app type and the category flag as parameters. The
     * upstream methods are consequently unused by this fork; the DAO comment carries the rebase note.
     */
    private fun getAppInfo(searchString: String): LiveData<PagingData<AppInfo>> {
        val paged =
            Pager(PagingConfig(Constants.LIVEDATA_PAGE_SIZE)) {
                    appInfoDAO.getSortedApps(
                        "%$searchString%",
                        category,
                        if (category.isEmpty()) 1 else 0,
                        appTypeFilter(),
                        firewallFilter.getFilter(),
                        firewallFilter.getConnectionStatusFilter(),
                        getBypassProxyFilter(),
                        if (notesOnly) 1 else 0,
                        sortKey,
                        sortDesc
                    )
                }
                .liveData
                .cachedIn(viewModelScope)
        return applyRowFilters(paged)
    }

    /** The `isSystemApp` values the current top-level filter admits. */
    private fun appTypeFilter(): Set<Int> =
        when (topLevelFilter) {
            AppListActivity.TopLevelFilter.ALL -> setOf(0, 1)
            AppListActivity.TopLevelFilter.INSTALLED -> setOf(0)
            AppListActivity.TopLevelFilter.SYSTEM -> setOf(1)
            // Non-app rows carry either isSystemApp value; applyRowFilters narrows them afterwards.
            AppListActivity.TopLevelFilter.NON_APP -> setOf(0, 1)
        }

    /**
     * Fork (白い熊 考直): narrow a page stream to the selected app groups and/or the non-app rows.
     * Applied after [cachedIn] so the cached pages stay filter-agnostic — a new selection re-filters
     * the same cache instead of re-querying.
     */
    private fun applyRowFilters(
        source: LiveData<PagingData<AppInfo>>
    ): LiveData<PagingData<AppInfo>> {
        if (!groupFilterActive && !nonAppOnly && !frozenOnly && !roamingOnly && !wifiOnly && !dataOnly && !sistersOnly) return source
        val wifi = wifiOnly
        val data = dataOnly
        val sisters = sistersOnly
        val sisterPkgs = sisterPackages
        val pkgs = groupPackages
        val groups = groupFilterActive
        val nonApp = nonAppOnly
        val frozen = frozenOnly
        val frozenPkgs = frozenPackages
        val roaming = roamingOnly
        val roamingPkgs = roamingPackages
        return source.map { pagingData ->
            pagingData.filter { app ->
                (!groups || pkgs.contains(app.packageName)) &&
                    (!nonApp || Utilities.isNonApp(app.packageName)) &&
                    (!frozen || frozenPkgs.contains(app.packageName)) &&
                    (!roaming || roamingPkgs.contains(app.packageName)) &&
                    (!wifi || app.connectionStatus == 0 || app.connectionStatus == 1) &&
                    (!data || app.connectionStatus == 0 || app.connectionStatus == 2) &&
                    (!sisters || sisterPkgs.contains(app.packageName))
            }
        }
    }

    /** Fork (白い熊 考直): the same row filters applied to a plain list — the bulk-rule path. */
    private fun applyRowFilters(apps: List<AppInfo>): List<AppInfo> {
        // notesOnly is checked here but NOT in the PagingData overload: the paged list comes from
        // the fork's own getSortedApps, which binds the predicate in SQL, while this bulk path runs
        // upstream's getFilteredApps, which knows nothing about notes. Both must agree, because the
        // bulk-rule toolbar acts on exactly what the list shows.
        if (!groupFilterActive && !nonAppOnly && !notesOnly && !frozenOnly && !roamingOnly && !wifiOnly && !dataOnly && !sistersOnly) return apps
        return apps.filter { app ->
            (!groupFilterActive || groupPackages.contains(app.packageName)) &&
                (!nonAppOnly || Utilities.isNonApp(app.packageName)) &&
                (!notesOnly || app.notes.isNotBlank()) &&
                (!frozenOnly || frozenPackages.contains(app.packageName)) &&
                (!roamingOnly || roamingPackages.contains(app.packageName)) &&
                (!wifiOnly || app.connectionStatus == 0 || app.connectionStatus == 1) &&
                (!dataOnly || app.connectionStatus == 0 || app.connectionStatus == 2) &&
                (!sistersOnly || sisterPackages.contains(app.packageName))
        }
    }

    private fun getBypassProxyFilter(): Set<Int> {
        // only upstream's own "Bypass" filter carries the proxy-excluded apps; the fork's states do not
        if (firewallFilter == AppListActivity.FirewallFilter.BYPASS) {
            return setOf(1)
        }
        return setOf() // empty set (as query uses or condition)
    }

    // apply the firewall rules to the filtered apps
    suspend fun updateUnmeteredStatus(blocked: Boolean) {
        val appList = getFilteredApps()
        appList
            .distinctBy { it.uid }
            .filter { it.uid != rethinkUid }
            .forEach {
                val connStatus = FirewallManager.connectionStatus(it.uid)
                val appStatus = getAppStateForWifi(blocked, connStatus)
                FirewallManager.updateFirewallStatus(it.uid, appStatus.fid, appStatus.cid)
            }
    }

    suspend fun updateMeteredStatus(blocked: Boolean) {
        val appList = getFilteredApps()
        appList
            .distinctBy { it.uid }
            .filter { it.uid != rethinkUid }
            .forEach {
                val connStatus = FirewallManager.connectionStatus(it.uid)
                val appStatus = getAppStateForMobileData(blocked, connStatus)
                FirewallManager.updateFirewallStatus(it.uid, appStatus.fid, appStatus.cid)
            }
    }

    suspend fun updateBypassStatus(bypass: Boolean) {
        val appList = getFilteredApps()
        // update the bypass status for the filtered apps
        // if the app is already in the bypass list, remove it
        // else add it to the bypass list
        val appStatus =
            if (bypass) {
                AppState(
                    FirewallManager.FirewallStatus.BYPASS_UNIVERSAL,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            } else {
                AppState(
                    FirewallManager.FirewallStatus.NONE,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            }
        appList
            .distinctBy { it.uid }
            .filter { it.uid != rethinkUid }
            .forEach { FirewallManager.updateFirewallStatus(it.uid, appStatus.fid, appStatus.cid) }
    }

    suspend fun updateBypassDnsFirewall(bypass: Boolean) {
        val appList = getFilteredApps()
        // update the bypass status for the filtered apps
        // if the app is already in the bypass list, remove it
        // else add it to the bypass list
        val appStatus =
            if (bypass) {
                AppState(
                    FirewallManager.FirewallStatus.BYPASS_DNS_FIREWALL,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            } else {
                AppState(
                    FirewallManager.FirewallStatus.NONE,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            }
        appList
            .distinctBy { it.uid }
            .filter { it.uid != rethinkUid }
            .forEach { FirewallManager.updateFirewallStatus(it.uid, appStatus.fid, appStatus.cid) }
    }

    suspend fun updateExcludeStatus(exclude: Boolean) {
        val appList = getFilteredApps()
        // update the exclude status for the filtered apps
        // if the app is already in the exclude list, remove it
        // else add it to the exclude list
        val appStatus =
            if (exclude) {
                AppState(
                    FirewallManager.FirewallStatus.EXCLUDE,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            } else {
                AppState(
                    FirewallManager.FirewallStatus.NONE,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            }
        appList
            .distinctBy { it.uid }
            .filter { it.uid != rethinkUid }
            .forEach { FirewallManager.updateFirewallStatus(it.uid, appStatus.fid, appStatus.cid) }
    }

    suspend fun updateLockdownStatus(lockdown: Boolean) {
        val appList = getFilteredApps()
        // update the lockdown status for the filtered apps
        // if the app is already in the lockdown list, remove it
        // else add it to the lockdown list
        val appStatus =
            if (lockdown) {
                AppState(
                    FirewallManager.FirewallStatus.ISOLATE,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            } else {
                AppState(
                    FirewallManager.FirewallStatus.NONE,
                    FirewallManager.ConnectionStatus.ALLOW
                )
            }

        appList
            .distinctBy { it.uid }
            .filter { it.uid != rethinkUid }
            .forEach { FirewallManager.updateFirewallStatus(it.uid, appStatus.fid, appStatus.cid) }
    }

    private fun getAppStateForWifi(
        blocked: Boolean,
        connStatus: FirewallManager.ConnectionStatus
    ): AppState {
        if (blocked) {
            return when (connStatus) {
                FirewallManager.ConnectionStatus.ALLOW -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.UNMETERED
                    )
                }
                FirewallManager.ConnectionStatus.UNMETERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.UNMETERED
                    )
                }
                FirewallManager.ConnectionStatus.METERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.BOTH
                    )
                }
                FirewallManager.ConnectionStatus.BOTH -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.BOTH
                    )
                }
            }
        } else {
            return when (connStatus) {
                FirewallManager.ConnectionStatus.ALLOW -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.ALLOW
                    )
                }
                FirewallManager.ConnectionStatus.UNMETERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.ALLOW
                    )
                }
                FirewallManager.ConnectionStatus.METERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.METERED
                    )
                }
                FirewallManager.ConnectionStatus.BOTH -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.METERED
                    )
                }
            }
        }
    }

    data class AppState(
        val fid: FirewallManager.FirewallStatus,
        val cid: FirewallManager.ConnectionStatus
    )

    private fun getAppStateForMobileData(
        blocked: Boolean,
        connStatus: FirewallManager.ConnectionStatus
    ): AppState {
        if (blocked) {
            return when (connStatus) {
                FirewallManager.ConnectionStatus.ALLOW -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.METERED
                    )
                }
                FirewallManager.ConnectionStatus.UNMETERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.BOTH
                    )
                }
                FirewallManager.ConnectionStatus.METERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.METERED
                    )
                }
                FirewallManager.ConnectionStatus.BOTH -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.BOTH
                    )
                }
            }
        } else {
            return when (connStatus) {
                FirewallManager.ConnectionStatus.ALLOW -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.ALLOW
                    )
                }
                FirewallManager.ConnectionStatus.UNMETERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.UNMETERED
                    )
                }
                FirewallManager.ConnectionStatus.METERED -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.ALLOW
                    )
                }
                FirewallManager.ConnectionStatus.BOTH -> {
                    AppState(
                        FirewallManager.FirewallStatus.NONE,
                        FirewallManager.ConnectionStatus.UNMETERED
                    )
                }
            }
        }
    }

    /**
     * Fork (白い熊 考直): exactly the rows a bulk rule would hit — what the toolbar's confirm dialog
     * needs in order to say how far past them the rule reaches (see [KojikiSharedUid.spill]; rules
     * bind to uids, and a uid's other packages need not be inside the filter).
     */
    suspend fun bulkTargets(): List<AppInfo> = getFilteredApps()

    private fun getFilteredApps(): List<AppInfo> {
        val appType = appTypeFilter()
        // Fork (白い熊 考直): the bulk-rule toolbar acts on exactly what the list shows, so an active
        // group filter narrows the target set here too — that is what makes "block every app in 仕事"
        // one tap on the group pill plus one on the toolbar.
        val apps =
            if (category.isEmpty()) {
                appInfoDAO.getFilteredApps(
                    "%$search%",
                    firewallFilter.getFilter(),
                    appType,
                    firewallFilter.getConnectionStatusFilter(),
                    sort.value
                )
            } else {
                appInfoDAO.getFilteredApps(
                    "%$search%",
                    category,
                    firewallFilter.getFilter(),
                    appType,
                    firewallFilter.getConnectionStatusFilter(),
                    sort.value
                )
            }
        return applyRowFilters(apps)
    }

    fun updateAppNotes(uid: Int, packageName: String, notes: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                FirewallManager.updateAppNotes(uid, packageName, notes)
                _notesSaveSuccessEvent.postValue(OneTimeEvent(notes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: SQLiteConstraintException) {
                Logger.w("AppInfoViewModel", "Notes length constraint hit for uid $uid, package $packageName", e)
                _notesErrorEvent.postValue(OneTimeEvent(R.string.ctbs_app_notes_too_long))
            } catch (e: Exception) {
                Logger.w("AppInfoViewModel", "Failed to save notes for uid $uid, package $packageName", e)
                _notesErrorEvent.postValue(OneTimeEvent(R.string.ctbs_app_notes_save_failed))
            }
        }
    }
}
