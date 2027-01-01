/*
Copyright 2020 RethinkDNS and its authors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

https://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
*/
package com.celzero.bravedns.ui.fragment

import android.content.Context.INPUT_METHOD_SERVICE
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.CompoundButton
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.paging.LoadState
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.celzero.bravedns.R
import com.celzero.bravedns.customui.CustomUi
import com.celzero.bravedns.customui.KojikiFilterHead
import com.celzero.bravedns.adapter.ConnectionLogAdapter
import com.celzero.bravedns.adapter.ConnectionTrackerAdapter
import com.celzero.bravedns.database.ConnectionTracker
import com.celzero.bravedns.database.ConnectionTrackerRepository
import com.celzero.bravedns.database.RethinkLogRepository
import com.celzero.bravedns.databinding.FragmentConnectionTrackerBinding
import com.celzero.bravedns.service.FirewallRuleset
import com.celzero.bravedns.service.LogActivityAggregator
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.ui.activity.NetworkLogsActivity
import com.celzero.bravedns.ui.activity.UniversalFirewallSettingsActivity
import com.celzero.bravedns.util.Constants
import com.celzero.bravedns.util.Logger
import com.celzero.bravedns.util.Logger.LOG_TAG_UI
import com.celzero.bravedns.util.UIUtils.formatToRelativeTime
import com.celzero.bravedns.viewmodel.ConnectionTrackerViewModel
import com.celzero.bravedns.viewmodel.ConnectionTrackerViewModel.TopLevelFilter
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
import kotlin.time.Duration.Companion.milliseconds

/** Captures network logs and stores in ConnectionTracker, a room database. */
class ConnectionTrackerFragment :
    Fragment(R.layout.fragment_connection_tracker), SearchView.OnQueryTextListener {
    private val b by viewBinding(FragmentConnectionTrackerBinding::bind)

    private var layoutManager: RecyclerView.LayoutManager? = null
    private val viewModel: ConnectionTrackerViewModel by viewModel()
    private var lastScrollHeaderUpdateMs = 0L

    private var filterQuery: String = ""
    private val filterCategories: MutableSet<String> = mutableSetOf()
    private var filterType: TopLevelFilter = TopLevelFilter.ALL
    private val connectionTrackerRepository by inject<ConnectionTrackerRepository>()
    private val rethinkLogRepository by inject<RethinkLogRepository>()
    private val persistentState by inject<PersistentState>()
    private val logActivityAggregator by inject<LogActivityAggregator>()

    private var fromWireGuardScreen: Boolean = false
    private var fromRpnScreen: Boolean = false
    private var fromProxyScreen: Boolean = false
    private var fromUniversalFirewallScreen: Boolean = false

    // Fork (白い熊 考直): tap an app's icon → filter to that app's uid. While that filter is active,
    // the app name shows in the search box; editing/clearing the box drops the filter. suppressSearch
    // stops the indicator text from being treated as a search query.
    private var appFilterActive = false
    // Fork (白い熊 考直): uid carried in from an app page deep link; applied after initView.
    private var pendingAppFilterUid: Int? = null
    private var suppressSearch = false

    companion object {
        private const val TAG = "ConnTrackFrag"
        const val PROTOCOL_FILTER_PREFIX = "P:"
        private const val QUERY_TEXT_DELAY: Long = 1000

        /**
         * When true, ConnectionTrackerFragment shows a unified list of both
         * ConnectionTracker and RethinkLog rows. When false, only ConnectionTracker
         * rows are shown (legacy behaviour).
         */
        const val MERGE_RETHINK_LOGS = true

        fun newInstance(param: String): ConnectionTrackerFragment {
            val args = Bundle()
            args.putString(Constants.SEARCH_QUERY, param)
            val fragment = ConnectionTrackerFragment()
            fragment.arguments = args
            return fragment
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (arguments != null) {
            val query = arguments?.getString(Constants.SEARCH_QUERY) ?: ""
            fromUniversalFirewallScreen = query.contains(UniversalFirewallSettingsActivity.RULES_SEARCH_ID)
            fromWireGuardScreen = query.contains(NetworkLogsActivity.RULES_SEARCH_ID_WIREGUARD)
            fromRpnScreen = query.contains(NetworkLogsActivity.RULES_SEARCH_ID_RPN)
            fromProxyScreen = query.contains(NetworkLogsActivity.RULES_SEARCH_ID_PROXY)
            if (fromUniversalFirewallScreen) {
                val rule = query.split(UniversalFirewallSettingsActivity.RULES_SEARCH_ID)[1]
                filterCategories.add(rule)
                filterType = TopLevelFilter.BLOCKED
                viewModel.setFilter(filterQuery, filterCategories, filterType)
                hideSearchLayout()
            } else if (fromWireGuardScreen) {
                val rule = query.split(NetworkLogsActivity.RULES_SEARCH_ID_WIREGUARD)[1]
                filterQuery = rule
                filterType = TopLevelFilter.ALL
                viewModel.setFilter(filterQuery, filterCategories, filterType)
                hideSearchLayout()
            } else if (fromRpnScreen) {
                val rule = query.split(NetworkLogsActivity.RULES_SEARCH_ID_RPN)[1]
                filterQuery = rule
                filterType = TopLevelFilter.ALL
                viewModel.setFilter(filterQuery, filterCategories, filterType)
                hideSearchLayout()
            } else if (fromProxyScreen) {
                val proxyId = query.substringAfter(NetworkLogsActivity.RULES_SEARCH_ID_PROXY)
                filterQuery = proxyId
                filterType = TopLevelFilter.ALL
                viewModel.setProxyFilter(proxyId)
                hideSearchLayout()
            } else if (query.startsWith(NetworkLogsActivity.RULES_SEARCH_ID_UID)) {
                // Fork (白い熊 考直): deep link from an app's own page -- hold the uid until the
                // chips and adapter exist, then apply the same filter the icon tap applies.
                pendingAppFilterUid =
                    query.removePrefix(NetworkLogsActivity.RULES_SEARCH_ID_UID).toIntOrNull()
            } else {
                b.connectionSearch.setQuery(query, true)
                filterQuery = query
                viewModel.setFilter(query, filterCategories, filterType)
                setQueryFilter()
            }
        }
        initView()
        // Fork (白い熊 考直): applied after initView, which builds the chips filterByApp resets.
        pendingAppFilterUid?.let { uid ->
            pendingAppFilterUid = null
            filterByApp(uid, getString(R.string.kojiki_app_log_uid_label, uid.toString()))
            setQueryFilter() // else the search box is dead once the app filter is dropped
        }
        Logger.v(LOG_TAG_UI, "$TAG, view created from univ? $fromUniversalFirewallScreen, from wg? $fromWireGuardScreen")
    }

    private fun initView() {
        if (!persistentState.logsEnabled) {
            b.connectionListLogsDisabledTv.visibility = View.VISIBLE
            b.connectionCardViewTop.visibility = View.GONE
            return
        }

        b.connectionListLogsDisabledTv.visibility = View.GONE

        if (fromWireGuardScreen || fromUniversalFirewallScreen || fromRpnScreen || fromProxyScreen) {
            hideSearchLayout()
        } else {
            b.connectionCardViewTop.visibility = View.VISIBLE
        }
        b.connectionSearch.setOnQueryTextListener(this)

        setupRecyclerView()

        b.connectionSearch.setOnClickListener {
            showParentChipsUi()
            showChildChipsIfNeeded()
            b.connectionSearch.requestFocus()
            b.connectionSearch.onActionViewExpanded()
        }

        b.connectionFilterIcon.setOnClickListener { toggleParentChipsUi() }

        b.connectionDeleteIcon.setOnClickListener { showDeleteDialog() }

        remakeParentFilterChipsUi()
        remakeChildFilterChipsUi(FirewallRuleset.getBlockedRules())
        if (!fromWireGuardScreen && !fromUniversalFirewallScreen && !fromRpnScreen) installFilterHead()
    }

    // ---- Fork (白い熊 考直): the filter head (KojikiFilterHead, black-yellow skill 2026-12-15) ----
    // Allowed / blocked are the exclusive states (the share bar); the rules that decided a
    // connection are the group "Rules", offered once a state is chosen — upstream's filter reads
    // them only then, and which rules there are depends on the state.

    private var filterHead: KojikiFilterHead? = null
    private var foundCount: Int? = null
    private var totalCount: Int? = null
    private var blockedCount = 0

    private fun stateKey(t: TopLevelFilter) = "s:${t.id}"

    private fun installFilterHead() {
        val ctx = requireContext()
        val spec =
            object : KojikiFilterHead.Spec {
                override val screen = "net_log"
                override val searchHint: String = getString(R.string.search_firewall_network_log)
                override val initialQuery: String get() = filterQuery

                override fun onSearch(query: String) {
                    onQueryTextChange(query)
                }

                override fun counts() = KojikiFilterHead.Counts(foundCount, totalCount)

                override fun states(): List<KojikiFilterHead.Chip> {
                    val total = totalCount ?: 0
                    return listOf(
                        KojikiFilterHead.stateChip(ctx, stateKey(TopLevelFilter.ALL), "all", getString(R.string.lbl_all), totalCount),
                        KojikiFilterHead.stateChip(ctx, stateKey(TopLevelFilter.ALLOWED), "allowed", getString(R.string.lbl_allowed),
                            (total - blockedCount).coerceAtLeast(0), opposite = stateKey(TopLevelFilter.BLOCKED)),
                        KojikiFilterHead.stateChip(ctx, stateKey(TopLevelFilter.BLOCKED), "blocked", getString(R.string.lbl_blocked), blockedCount,
                            opposite = stateKey(TopLevelFilter.ALLOWED)))
                }

                override fun chosenState() = stateKey(filterType)

                override fun chooseState(key: String) {
                    val t = TopLevelFilter.entries.firstOrNull { stateKey(it) == key } ?: TopLevelFilter.ALL
                    filterCategories.clear()
                    applyParentFilter(t.id)
                }

                override fun groups(): List<KojikiFilterHead.Group> {
                    val rules =
                        when (filterType) {
                            TopLevelFilter.ALLOWED -> FirewallRuleset.getAllowedRules()
                            TopLevelFilter.BLOCKED -> FirewallRuleset.getBlockedRules()
                            TopLevelFilter.ALL -> return emptyList()
                        }
                    val role = if (filterType == TopLevelFilter.BLOCKED) "filter_blocked" else "filter_allowed"
                    return listOf(
                        KojikiFilterHead.Group(
                            "rules", getString(R.string.kojiki_ff_rules), R.drawable.ic_kojiki_ff_rule, "section_frame",
                            KojikiFilterHead.Mode.MULTI,
                            rules.map { r ->
                                KojikiFilterHead.Chip(r.id, getString(r.title), FirewallRuleset.getRulesIcon(r.id), role)
                            }))
                }

                override fun isOn(key: String) = key in filterCategories

                override fun tap(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) =
                    applyChildFilter(chip.key, chip.key !in filterCategories)

                override fun off(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) =
                    applyChildFilter(chip.key, false)

                override fun clearAll() {
                    filterCategories.clear()
                    applyParentFilter(TopLevelFilter.ALL.id)
                }

                override fun menu() =
                    listOf(
                        CustomUi.MenuItem(1, getString(R.string.conn_track_clear_logs_title), icon = R.drawable.ic_delete, role = "icon_delete", danger = true))

                override fun onMenu(id: Int) {
                    if (id == 1) showDeleteDialog()
                }
            }
        filterHead = KojikiFilterHead.install(requireActivity(), spec, b.connectionCardViewTop, b.recyclerConnection)
        filterHead?.dateBadge(b.connectionListScrollHeader)
        connectionTrackerRepository.logsCount().observe(viewLifecycleOwner) { recountStates() }
        if (MERGE_RETHINK_LOGS) rethinkLogRepository.logsCount().observe(viewLifecycleOwner) { recountStates() }
    }

    private fun recountStates() {
        io {
            val a = connectionTrackerRepository.getWindowCounts(0, Long.MAX_VALUE)
            val r = if (MERGE_RETHINK_LOGS) rethinkLogRepository.getWindowCounts(0, Long.MAX_VALUE) else null
            withContext(Dispatchers.Main) {
                totalCount = (a.total + (r?.total ?: 0)).toInt()
                blockedCount = (a.blocked + (r?.blocked ?: 0)).toInt()
                filterHead?.refresh()
            }
        }
    }

    private fun noteFound(n: Int) {
        if (foundCount == n) return
        foundCount = n
        filterHead?.refresh()
    }

    private fun setupRecyclerView() {
        b.recyclerConnection.setHasFixedSize(true)
        b.recyclerConnection.setItemViewCacheSize(6)
        layoutManager = LinearLayoutManager(requireContext()).apply {
            isItemPrefetchEnabled = true
        }
        b.recyclerConnection.layoutManager = layoutManager
        b.recyclerConnection.itemAnimator = null
        b.recyclerConnection.layoutAnimation = null

        if (MERGE_RETHINK_LOGS) {
            setupMergedRecyclerView()
        } else {
            setupConnectionTrackerRecyclerView()
        }

        setupRecyclerScrollListener()
    }

    private fun setupConnectionTrackerRecyclerView() {
        val recyclerAdapter = ConnectionTrackerAdapter(requireContext()) { ct -> filterByApp(ct) }
        recyclerAdapter.stateRestorationPolicy =
            RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY

        b.recyclerConnection.adapter = recyclerAdapter

        viewModel.connectionTrackerList.observe(viewLifecycleOwner) { pagingData ->
            recyclerAdapter.submitData(viewLifecycleOwner.lifecycle, pagingData)
        }

        recyclerAdapter.addLoadStateListener { loadState ->
            val isEmpty = recyclerAdapter.itemCount < 1
            if (loadState.refresh is LoadState.NotLoading) noteFound(recyclerAdapter.itemCount)

            if (loadState.refresh is LoadState.Loading && isEmpty) {
                b.connectionListLogsDisabledTv.text = getString(R.string.loading)
                b.connectionListLogsDisabledTv.visibility = View.VISIBLE
                b.recyclerConnection.visibility = View.GONE
                return@addLoadStateListener
            }

            if (loadState.append.endOfPaginationReached && isEmpty) {
                if (fromUniversalFirewallScreen || fromWireGuardScreen || fromRpnScreen || fromProxyScreen) {
                    b.connectionListLogsDisabledTv.text = getString(R.string.ada_ip_no_connection)
                    b.connectionListLogsDisabledTv.visibility = View.VISIBLE
                    b.connectionCardViewTop.visibility = View.GONE
                } else {
                    b.connectionListLogsDisabledTv.visibility = View.GONE
                    b.connectionCardViewTop.visibility = View.VISIBLE
                }
                viewModel.connectionTrackerList.removeObservers(viewLifecycleOwner)
                b.recyclerConnection.visibility = View.GONE
            } else {
                b.connectionListLogsDisabledTv.visibility = View.GONE
                if (!b.recyclerConnection.isVisible) b.recyclerConnection.visibility = View.VISIBLE
                if (fromUniversalFirewallScreen || fromWireGuardScreen || fromRpnScreen || fromProxyScreen) {
                    b.connectionCardViewTop.visibility = View.GONE
                } else {
                    b.connectionCardViewTop.visibility = View.VISIBLE
                }
            }
        }

        b.recyclerConnection.post {
            try {
                if (recyclerAdapter.itemCount > 0) {
                    recyclerAdapter.stateRestorationPolicy =
                        RecyclerView.Adapter.StateRestorationPolicy.ALLOW
                }
            } catch (_: Exception) {
                Logger.e(LOG_TAG_UI, "$TAG; err in setting the recycler restoration policy")
            }
        }
    }

    private fun setupMergedRecyclerView() {
        val recyclerAdapter = ConnectionLogAdapter(requireContext())
        recyclerAdapter.stateRestorationPolicy =
            RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY

        b.recyclerConnection.adapter = recyclerAdapter

        viewModel.connectionTrackerListMerged.observe(viewLifecycleOwner) { pagingData ->
            recyclerAdapter.submitData(viewLifecycleOwner.lifecycle, pagingData)
        }

        recyclerAdapter.addLoadStateListener { loadState ->
            val isEmpty = recyclerAdapter.itemCount < 1
            if (loadState.refresh is LoadState.NotLoading) noteFound(recyclerAdapter.itemCount)

            // Show loading indicator during initial load
            if (loadState.refresh is LoadState.Loading && isEmpty) {
                b.connectionListLogsDisabledTv.text = getString(R.string.loading)
                b.connectionListLogsDisabledTv.visibility = View.VISIBLE
                b.recyclerConnection.visibility = View.GONE
                return@addLoadStateListener
            }

            if (loadState.append.endOfPaginationReached && isEmpty) {
                if (fromUniversalFirewallScreen || fromWireGuardScreen || fromRpnScreen || fromProxyScreen) {
                    b.connectionListLogsDisabledTv.text = getString(R.string.ada_ip_no_connection)
                    b.connectionListLogsDisabledTv.visibility = View.VISIBLE
                    b.connectionCardViewTop.visibility = View.GONE
                } else {
                    b.connectionListLogsDisabledTv.visibility = View.GONE
                    b.connectionCardViewTop.visibility = View.VISIBLE
                }
                b.recyclerConnection.visibility = View.GONE
            } else {
                b.connectionListLogsDisabledTv.visibility = View.GONE
                if (!b.recyclerConnection.isVisible) b.recyclerConnection.visibility = View.VISIBLE
                if (fromUniversalFirewallScreen || fromWireGuardScreen || fromRpnScreen || fromProxyScreen) {
                    b.connectionCardViewTop.visibility = View.GONE
                } else {
                    b.connectionCardViewTop.visibility = View.VISIBLE
                }
            }
        }

        b.recyclerConnection.post {
            try {
                if (recyclerAdapter.itemCount > 0) {
                    recyclerAdapter.stateRestorationPolicy =
                        RecyclerView.Adapter.StateRestorationPolicy.ALLOW
                }
            } catch (_: Exception) {
                Logger.e(LOG_TAG_UI, "$TAG; err in setting the recycler restoration policy")
            }
        }
    }


    private fun hideSearchLayout() {
        b.connectionCardViewTop.visibility = View.GONE
    }

    override fun onResume() {
        super.onResume()
        // fix for #1939, OEM-specific bug, especially on heavily customized Android
        // some ROMs kill or freeze the keyboard/IME process to save memory or battery,
        // causing SearchView to stop receiving input events
        // this is a workaround to restart the IME process
        //b.connectionSearch.setQuery("", false)
        b.connectionSearch.clearFocus()

        val imm = requireContext().getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.restartInput(b.connectionSearch)
        b.connectionListRl.requestFocus()
    }

    private fun setupRecyclerScrollListener() {
        val scrollListener =
            object : RecyclerView.OnScrollListener() {

                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    if (view == null) return

                    val now = System.currentTimeMillis()
                    if (now - lastScrollHeaderUpdateMs < 100L) return
                    lastScrollHeaderUpdateMs = now

                    val firstChild = recyclerView.getChildAt(0)
                    if (firstChild == null) {
                        Logger.v(LOG_TAG_UI, "$TAG; err; no child views found in recyclerView")
                        return
                    }

                    val tag = firstChild.tag as? Long
                    if (tag == null) {
                        Logger.v(LOG_TAG_UI, "$TAG; err; tag is null for first child, rv")
                        return
                    }

                    b.connectionListScrollHeader.text = formatToRelativeTime(recyclerView.context, tag)
                    b.connectionListScrollHeader.visibility = View.VISIBLE
                }

                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    super.onScrollStateChanged(recyclerView, newState)
                    if (view == null) return
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        b.connectionListScrollHeader.visibility = View.GONE
                    }
                }
            }
        b.recyclerConnection.addOnScrollListener(scrollListener)
    }

    private fun toggleParentChipsUi() {
        if (b.filterChipParentGroup.isVisible) {
            hideParentChipsUi()
            hideChildChipsUi()
        } else {
            showParentChipsUi()
            showChildChipsIfNeeded()
        }
    }

    private fun showChildChipsIfNeeded() {
        when (filterType) {
            TopLevelFilter.ALL -> {
                hideChildChipsUi()
            }
            TopLevelFilter.ALLOWED -> {
                showChildChipsUi()
            }
            TopLevelFilter.BLOCKED -> {
                showChildChipsUi()
            }
        }
    }

    private fun remakeParentFilterChipsUi() {
        b.filterChipParentGroup.removeAllViews()

        val all = makeParentChip(TopLevelFilter.ALL.id, getString(R.string.lbl_all), true)
        val allowed =
            makeParentChip(TopLevelFilter.ALLOWED.id, getString(R.string.lbl_allowed), false)
        val blocked =
            makeParentChip(TopLevelFilter.BLOCKED.id, getString(R.string.lbl_blocked), false)

        b.filterChipParentGroup.addView(all)
        b.filterChipParentGroup.addView(allowed)
        b.filterChipParentGroup.addView(blocked)
    }

    private fun makeParentChip(id: Int, label: String, checked: Boolean): Chip {
        val chip = this.layoutInflater.inflate(R.layout.item_chip_filter, b.root, false) as Chip
        chip.tag = id
        chip.text = label
        chip.isChecked = checked

        chip.setOnCheckedChangeListener { button: CompoundButton, isSelected: Boolean ->
            if (isSelected) { // apply filter only when the CompoundButton is selected
                applyParentFilter(button.tag)
            } else { // actions need to be taken when the button is unselected
                unselectParentsChipsUi(button.tag)
            }
        }

        return chip
    }

    private fun makeChildChip(id: String, titleResId: Int): Chip {
        val chip = this.layoutInflater.inflate(R.layout.item_chip_filter, b.root, false) as Chip
        chip.text = getString(titleResId)
        chip.chipIcon =
            ContextCompat.getDrawable(requireContext(), FirewallRuleset.getRulesIcon(id))
        chip.isCheckedIconVisible = false
        chip.tag = id

        chip.setOnCheckedChangeListener { compoundButton: CompoundButton, isSelected: Boolean ->
            applyChildFilter(compoundButton.tag, isSelected)
        }
        return chip
    }

    private fun applyParentFilter(tag: Any) {
        filterHead?.let { h -> b.recyclerConnection.post { h.refresh() } }
        when (tag) {
            TopLevelFilter.ALL.id -> {
                filterCategories.clear()
                filterType = TopLevelFilter.ALL
                viewModel.setFilter(filterQuery, filterCategories, filterType)
                hideChildChipsUi()
            }
            TopLevelFilter.ALLOWED.id -> {
                filterCategories.clear()
                filterType = TopLevelFilter.ALLOWED
                viewModel.setFilter(filterQuery, filterCategories, filterType)
                remakeChildFilterChipsUi(FirewallRuleset.getAllowedRules())
                showChildChipsUi()
            }
            TopLevelFilter.BLOCKED.id -> {
                filterType = TopLevelFilter.BLOCKED
                viewModel.setFilter(filterQuery, filterCategories, filterType)
                remakeChildFilterChipsUi(FirewallRuleset.getBlockedRules())
                showChildChipsUi()
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun setQueryFilter() {
        lifecycleScope.launch {
            searchQuery
                .debounce(QUERY_TEXT_DELAY.milliseconds)
                .distinctUntilChanged()
                .collect { query ->
                    // Fork (白い熊 考直): the flow replays its initial "" to a new collector. When
                    // the screen was opened already filtered to an app (deep link from that app's
                    // page), that replay would call setFilter and silently drop the filter a beat
                    // after it was applied. A user clearing the box goes through
                    // clearAppFilterIfActive first, which unsets appFilterActive, so this only
                    // ever swallows the replay.
                    if (appFilterActive && query.isEmpty()) return@collect
                    filterQuery = query
                    viewModel.setFilter(query, filterCategories, filterType)
                }
        }
    }

    val searchQuery = MutableStateFlow("")

    override fun onQueryTextSubmit(query: String): Boolean {
        if (suppressSearch) return true
        clearAppFilterIfActive(query)
        searchQuery.value = query
        return true
    }

    override fun onQueryTextChange(query: String): Boolean {
        if (suppressSearch) return true
        clearAppFilterIfActive(query)
        searchQuery.value = query
        return true
    }

    // Fork (白い熊 考直): tap an app's icon → drop any search + rule/state filter and show every
    // connection for that app's uid. The app name fills the search box as the active-app indicator;
    // editing/clearing the box (×) drops the app filter and shows everything again.
    private fun filterByApp(ct: ConnectionTracker) {
        filterByApp(ct.uid, ct.appName.ifEmpty { getString(R.string.network_log_app_name_unknown) })
    }

    private fun filterByApp(uid: Int, label: String) {
        appFilterActive = true
        filterQuery = ""
        filterCategories.clear()
        filterType = TopLevelFilter.ALL
        remakeParentFilterChipsUi() // reflect "All" (chip listeners attach after isChecked, so no callback)
        hideChildChipsUi()
        viewModel.setUidFilter(uid)
        suppressSearch = true
        b.connectionSearch.setQuery(label, false)
        filterHead?.setQuery(label)
        filterHead?.refresh()
        suppressSearch = false
        b.connectionSearch.clearFocus()
    }

    // When the user edits/clears the search box while an app filter is active, drop the app filter and
    // re-fetch with the (possibly empty) query — done directly so it works even when the box goes
    // empty→empty (which the debounced+distinct search flow would otherwise swallow).
    private fun clearAppFilterIfActive(query: String) {
        if (!appFilterActive) return
        appFilterActive = false
        filterQuery = query
        viewModel.setFilter(query, filterCategories, filterType)
    }

    private fun showDeleteDialog() {
        val rule = filterCategories.firstOrNull()
        if (fromUniversalFirewallScreen && rule != null) {
            // Rule-specific deletion for Universal Firewall Settings
            KojikiAlertDialogBuilder(requireContext(), R.style.App_Dialog_NoDim)
                .setTitle(R.string.conn_track_clear_rule_logs_title)
                .setMessage(R.string.conn_track_clear_rule_logs_message)
                .setCancelable(true)
                .setPositiveButton(getString(R.string.dns_log_dialog_positive)) { _, _ ->
                    io {
                        connectionTrackerRepository.clearLogsByRule(rule)
                        if (MERGE_RETHINK_LOGS) {
                            rethinkLogRepository.clearLogsByRule(rule)
                        }
                        // rebuild the home-screen activity wall
                        logActivityAggregator.forceRestoreFromDatabase()
                    }
                }
                .setNegativeButton(getString(R.string.lbl_cancel)) { _, _ -> }
                .create()
                .show()
        } else {
            // Default deletion behavior - delete all logs
            KojikiAlertDialogBuilder(requireContext(), R.style.App_Dialog_NoDim)
                .setTitle(R.string.conn_track_clear_logs_title)
                .setMessage(R.string.conn_track_clear_logs_message)
                .setCancelable(true)
                .setPositiveButton(getString(R.string.dns_log_dialog_positive)) { _, _ ->
                    io {
                        connectionTrackerRepository.clearAllData()
                        if (MERGE_RETHINK_LOGS) {
                            rethinkLogRepository.clearAllData()
                        }
                        // rebuild the home-screen activity wall
                        logActivityAggregator.forceRestoreFromDatabase()
                    }
                }
                .setNegativeButton(getString(R.string.lbl_cancel)) { _, _ -> }
                .create()
                .show()
        }
    }

    private fun remakeChildFilterChipsUi(categories: List<FirewallRuleset>) {
        with(b.filterChipGroup) {
            removeAllViews()
            for (c in categories) {
                addView(makeChildChip(c.id, c.title))
            }
        }
    }

    private fun applyChildFilter(tag: Any, show: Boolean) {
        filterHead?.let { h -> b.recyclerConnection.post { h.refresh() } }
        if (show) {
            filterCategories.add(tag.toString())
        } else {
            filterCategories.remove(tag.toString())
        }
        viewModel.setFilter(filterQuery, filterCategories, filterType)
    }

    // chips: all, allowed, blocked
    // when any chip other than "all" is selected, show the child chips.
    // ignore unselect events from allowed and blocked chip
    private fun unselectParentsChipsUi(tag: Any) {
        when (tag) {
            TopLevelFilter.ALL.id -> {
                showChildChipsUi()
            }
        }
    }

    private fun showChildChipsUi() {
        b.filterChipGroup.visibility = View.VISIBLE
    }

    private fun hideChildChipsUi() {
        b.filterChipGroup.visibility = View.GONE
    }

    private fun showParentChipsUi() {
        b.filterChipParentGroup.visibility = View.VISIBLE
    }

    private fun hideParentChipsUi() {
        b.filterChipParentGroup.visibility = View.GONE
    }

    private fun io(f: suspend () -> Unit) {
        lifecycleScope.launch(Dispatchers.IO) { f() }
    }
}
