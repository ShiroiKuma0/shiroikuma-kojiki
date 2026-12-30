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
package com.celzero.bravedns.ui.fragment

import android.content.Context.INPUT_METHOD_SERVICE
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.CompoundButton
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.celzero.bravedns.R
import com.celzero.bravedns.customui.CustomUi
import com.celzero.bravedns.customui.KojikiFilterHead
import com.celzero.bravedns.adapter.DnsLogAdapter
import com.celzero.bravedns.data.AppConfig
import com.celzero.bravedns.database.DnsLog
import com.celzero.bravedns.database.DnsLogRepository
import com.celzero.bravedns.databinding.FragmentDnsLogsBinding
import com.celzero.bravedns.service.LogActivityAggregator
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.ui.activity.NetworkLogsActivity.Companion.RULES_SEARCH_ID_PROXY
import com.celzero.bravedns.ui.activity.NetworkLogsActivity.Companion.RULES_SEARCH_ID_RPN
import com.celzero.bravedns.ui.activity.NetworkLogsActivity.Companion.RULES_SEARCH_ID_UID
import com.celzero.bravedns.ui.activity.NetworkLogsActivity.Companion.RULES_SEARCH_ID_WIREGUARD
import com.celzero.bravedns.ui.activity.UniversalFirewallSettingsActivity
import com.celzero.bravedns.util.Constants
import com.celzero.bravedns.util.Logger
import com.celzero.bravedns.util.Logger.LOG_TAG_UI
import com.celzero.bravedns.util.UIUtils.formatToRelativeTime
import com.celzero.bravedns.viewmodel.DnsLogViewModel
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

class DnsLogFragment : Fragment(R.layout.fragment_dns_logs), SearchView.OnQueryTextListener {
    private val b by viewBinding(FragmentDnsLogsBinding::bind)

    private var layoutManager: RecyclerView.LayoutManager? = null

    private val viewModel: DnsLogViewModel by viewModel()
    private var filterValue: String = ""
    private var filterType = DnsLogFilter.ALL

    private var fromWireGuardScreen: Boolean = false
    private var fromRpnScreen: Boolean = false
    private var fromProxyScreen: Boolean = false

    // Fork (白い熊 考直): tap an app's icon → filter to that app's uid. While that filter is active,
    // the app name shows in the search box; editing/clearing the box drops the filter. suppressSearch
    // stops the indicator text from being treated as a search query.
    private var appFilterActive = false
    private var suppressSearch = false

    private val dnsLogRepository by inject<DnsLogRepository>()
    private val persistentState by inject<PersistentState>()
    private val appConfig by inject<AppConfig>()
    private val logActivityAggregator by inject<LogActivityAggregator>()

    companion object {
        private const val QUERY_TEXT_DELAY: Long = 1000

        fun newInstance(param: String): DnsLogFragment {
            val args = Bundle()
            args.putString(Constants.SEARCH_QUERY, param)
            val fragment = DnsLogFragment()
            fragment.arguments = args
            return fragment
        }
    }

    enum class DnsLogFilter(val id: Int) {
        ALL(0),
        ALLOWED(1),
        BLOCKED(2),
        MAYBE_BLOCKED(3),
        UNKNOWN_RECORDS(4)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initView()
        if (arguments != null) {
            val query = arguments?.getString(Constants.SEARCH_QUERY) ?: ""
            fromWireGuardScreen = query.contains(RULES_SEARCH_ID_WIREGUARD)
            fromRpnScreen = query.contains(RULES_SEARCH_ID_RPN)
            fromProxyScreen = query.contains(RULES_SEARCH_ID_PROXY)
            if (fromWireGuardScreen) {
                val wgId = query.substringAfter(RULES_SEARCH_ID_WIREGUARD)
                hideSearchLayout()
                viewModel.setIsWireGuardLogs(true, wgId)
            } else if (fromRpnScreen) {
                val rpnId = query.substringAfter(RULES_SEARCH_ID_RPN)
                hideSearchLayout()
                viewModel.setIsRpnLogs(true, rpnId)
            } else if (fromProxyScreen) {
                val proxyId = query.substringAfter(RULES_SEARCH_ID_PROXY)
                hideSearchLayout()
                viewModel.setIsProxyLogs(true, proxyId)
            } else if (query.startsWith(RULES_SEARCH_ID_UID)) {
                // Fork (白い熊 考直): deep link from an app's own page. initView() has already run
                // here, so the filter can be applied straight away.
                val uid = query.removePrefix(RULES_SEARCH_ID_UID).toIntOrNull()
                if (uid != null) {
                    filterByApp(uid, getString(R.string.kojiki_app_log_uid_label, uid.toString()))
                }
            } else {
                if (query.isEmpty()) return
                if (query.contains(UniversalFirewallSettingsActivity.RULES_SEARCH_ID)) {
                    // do nothing, as the search is for the firewall rules and not for the dns
                    return
                }
                b.queryListSearch.setQuery(query, true)
                filterHead?.setQuery(query)
            }
        }
    }

    private fun hideSearchLayout() {
        b.queryListCardViewTop.visibility = View.GONE
    }

    private fun initView() {

        if (!persistentState.logsEnabled) {
            b.queryListLogsDisabledTv.visibility = View.VISIBLE
            b.queryListLogsDisabledTv.text = getString(R.string.show_logs_disabled_dns_message)
            b.queryListCardViewTop.visibility = View.GONE
            return
        }

        displayPerDnsUi()
        setupClickListeners()
        remakeFilterChipsUi()
        setQueryFilter()
        installFilterHead()
    }

    // ---- Fork (白い熊 考直): the filter head (KojikiFilterHead, black-yellow skill 2026-12-15) ----
    // States: allowed / maybe blocked / blocked are exclusive (isBlocked and blockLists), so they
    // make the share bar. "Unknown record types" cuts across them; the view model takes one filter
    // at a time, so choosing it returns the state to All, and choosing a state switches it off.

    private var filterHead: KojikiFilterHead? = null
    private var foundCount: Int? = null
    private var totalCount: Int? = null
    private var blockedCount = 0
    private var maybeCount = 0

    private fun installFilterHead() {
        val ctx = requireContext()
        val spec =
            object : KojikiFilterHead.Spec {
                override val screen = "dns_log"
                override val searchHint: String = getString(R.string.search_dns_logs)
                override val initialQuery: String get() = filterValue

                override fun onSearch(query: String) {
                    onQueryTextChange(query)
                }

                override fun counts() = KojikiFilterHead.Counts(foundCount, totalCount)

                override fun states(): List<KojikiFilterHead.Chip> {
                    val total = totalCount ?: 0
                    return listOf(
                        KojikiFilterHead.stateChip(ctx, "s:${DnsLogFilter.ALL.id}", "all", getString(R.string.lbl_all), totalCount),
                        KojikiFilterHead.stateChip(ctx, "s:${DnsLogFilter.ALLOWED.id}", "allowed", getString(R.string.lbl_allowed),
                            (total - blockedCount - maybeCount).coerceAtLeast(0)),
                        KojikiFilterHead.stateChip(ctx, "s:${DnsLogFilter.MAYBE_BLOCKED.id}", "maybe", getString(R.string.lbl_maybe_blocked), maybeCount),
                        KojikiFilterHead.stateChip(ctx, "s:${DnsLogFilter.BLOCKED.id}", "blocked", getString(R.string.lbl_blocked), blockedCount))
                }

                override fun chosenState() =
                    if (filterType == DnsLogFilter.UNKNOWN_RECORDS) "s:${DnsLogFilter.ALL.id}" else "s:${filterType.id}"

                override fun chooseState(key: String) {
                    val id = key.removePrefix("s:").toIntOrNull() ?: 0
                    applyFilter(id)
                }

                override fun groups() =
                    listOf(
                        KojikiFilterHead.Group(
                            "show", getString(R.string.kojiki_ff_show_only), R.drawable.ic_kojiki_ff_show, "section_controls",
                            KojikiFilterHead.Mode.MULTI,
                            listOf(
                                KojikiFilterHead.Chip(
                                    "unknown", getString(R.string.kojiki_ff_dns_unknown), R.drawable.ic_kojiki_ff_type,
                                    "filter_note", help = getString(R.string.kojiki_ff_dns_unknown_help)))))

                override fun isOn(key: String) = key == "unknown" && filterType == DnsLogFilter.UNKNOWN_RECORDS

                override fun tap(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) =
                    applyFilter(if (filterType == DnsLogFilter.UNKNOWN_RECORDS) DnsLogFilter.ALL.id else DnsLogFilter.UNKNOWN_RECORDS.id)

                override fun off(group: KojikiFilterHead.Group, chip: KojikiFilterHead.Chip) = applyFilter(DnsLogFilter.ALL.id)

                override fun clearAll() = applyFilter(DnsLogFilter.ALL.id)

                override fun menu() =
                    listOf(
                        CustomUi.MenuItem(1, getString(R.string.dns_query_clear_logs_title), icon = R.drawable.ic_delete, role = "icon_delete", danger = true))

                override fun onMenu(id: Int) {
                    if (id == 1) showDnsLogsDeleteDialog()
                }
            }
        filterHead = KojikiFilterHead.install(requireActivity(), spec, b.queryListCardViewTop, b.recyclerQuery)
        filterHead?.dateBadge(b.queryListRecyclerScrollHeader)
        dnsLogRepository.logsCount().observe(viewLifecycleOwner) {
            totalCount = it.toInt()
            recountStates()
        }
    }

    private fun recountStates() {
        io {
            val w = dnsLogRepository.getWindowCounts(0, Long.MAX_VALUE)
            val m = dnsLogRepository.kojikiMaybeCount()
            withContext(Dispatchers.Main) {
                blockedCount = w.blocked.toInt()
                maybeCount = m.toInt()
                filterHead?.refresh()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // fix for #1939, OEM-specific bug, especially on heavily customized Android
        // some ROMs kill or freeze the keyboard/IME process to save memory or battery,
        // causing SearchView to stop receiving input events
        // this is a workaround to restart the IME process
        b.queryListSearch.clearFocus()

        val imm = requireContext().getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.restartInput(b.queryListSearch)
        b.topRl.requestFocus()

        // keep an active tap-an-app-icon filter across resume; otherwise re-apply the normal filter
        if (!appFilterActive) viewModel.setFilter(filterValue, filterType)
    }

    private fun setupClickListeners() {
        b.queryListSearch.setOnQueryTextListener(this)
        b.queryListSearch.setOnClickListener {
            showChipsUi()
            b.queryListSearch.requestFocus()
            b.queryListSearch.onActionViewExpanded()
        }

        b.queryListFilterIcon.setOnClickListener { toggleChipsUi() }

        b.queryListDeleteIcon.setOnClickListener { showDnsLogsDeleteDialog() }
    }

    private fun displayPerDnsUi() {
        b.queryListLogsDisabledTv.visibility = View.GONE
        b.queryListCardViewTop.visibility = View.VISIBLE

        b.recyclerQuery.setHasFixedSize(true)
        layoutManager = LinearLayoutManager(requireContext()).apply {
            isItemPrefetchEnabled = true
        }
        b.recyclerQuery.layoutManager = layoutManager
        b.recyclerQuery.itemAnimator = null
        b.recyclerQuery.layoutAnimation = null

        val favIcon = persistentState.fetchFavIcon
        val isRethinkDns = appConfig.isRethinkDnsConnected()
        val recyclerAdapter =
            DnsLogAdapter(requireContext(), favIcon, isRethinkDns) { log -> filterByApp(log) }
        recyclerAdapter.stateRestorationPolicy =
                    RecyclerView.Adapter.StateRestorationPolicy.PREVENT_WHEN_EMPTY
        b.recyclerQuery.adapter = recyclerAdapter
        viewModel.dnsLogsList.observe(viewLifecycleOwner) {
            recyclerAdapter.submitData(viewLifecycleOwner.lifecycle, it)
        }

        recyclerAdapter.addLoadStateListener { loadState ->
            val isEmpty = recyclerAdapter.itemCount < 1
            // Fork (白い熊 考直): the found count of the filter head (placeholders on: the whole result)
            if (loadState.refresh is androidx.paging.LoadState.NotLoading && foundCount != recyclerAdapter.itemCount) {
                foundCount = recyclerAdapter.itemCount
                filterHead?.refresh()
            }
            if (loadState.append.endOfPaginationReached && isEmpty) {
                b.recyclerQuery.visibility = View.GONE
            } else {
                if (!b.recyclerQuery.isVisible) b.recyclerQuery.visibility = View.VISIBLE
            }
        }

        b.recyclerQuery.post {
            try {
                if (recyclerAdapter.itemCount > 0) {
                    recyclerAdapter.stateRestorationPolicy =
                        RecyclerView.Adapter.StateRestorationPolicy.ALLOW
                }
            } catch (_: Exception) {
                Logger.e(LOG_TAG_UI, "err in setting the recycler restoration policy")
            }
        }

        val scrollListener =
            object : RecyclerView.OnScrollListener() {

                override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                    super.onScrolled(recyclerView, dx, dy)
                    if (view == null) return

                    val firstChild = recyclerView.getChildAt(0)
                    if (firstChild == null) {
                        Logger.w(LOG_TAG_UI, "DnsLogs; err; no child views found in recyclerView")
                        return
                    }

                    val tag = firstChild.tag as? Long
                    if (tag == null) {
                        Logger.w(LOG_TAG_UI, "DnsLogs; err; tag is null")
                        return
                    }

                    b.queryListRecyclerScrollHeader.text =
                        formatToRelativeTime(recyclerView.context, tag)
                    b.queryListRecyclerScrollHeader.visibility = View.VISIBLE
                }

                override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                    super.onScrollStateChanged(recyclerView, newState)
                    if (view == null) return
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        b.queryListRecyclerScrollHeader.visibility = View.GONE
                    }
                }
            }
        b.recyclerQuery.addOnScrollListener(scrollListener)
    }

    private fun remakeFilterChipsUi() {
        b.filterChipGroup.removeAllViews()

        val all = makeChip(DnsLogFilter.ALL.id, getString(R.string.lbl_all), true)
        val allowed = makeChip(DnsLogFilter.ALLOWED.id, getString(R.string.lbl_allowed), false)
        val maybeBlocked =
            makeChip(DnsLogFilter.MAYBE_BLOCKED.id, getString(R.string.lbl_maybe_blocked), false)
        val blocked = makeChip(DnsLogFilter.BLOCKED.id, getString(R.string.lbl_blocked), false)
        val unknown =
            makeChip(
                DnsLogFilter.UNKNOWN_RECORDS.id,
                getString(R.string.network_log_app_name_unknown),
                false
            )

        b.filterChipGroup.addView(all)
        b.filterChipGroup.addView(allowed)
        b.filterChipGroup.addView(maybeBlocked)
        b.filterChipGroup.addView(blocked)
        b.filterChipGroup.addView(unknown)
    }

    private fun makeChip(id: Int, label: String, checked: Boolean): Chip {
        val chip = this.layoutInflater.inflate(R.layout.item_chip_filter, b.root, false) as Chip
        chip.tag = id
        chip.text = label
        chip.isChecked = checked

        chip.setOnCheckedChangeListener { button: CompoundButton, isSelected: Boolean ->
            if (isSelected) { // apply filter only when the CompoundButton is selected
                applyFilter(button.tag)
            }
        }

        return chip
    }

    private fun toggleChipsUi() {
        if (b.filterChipGroup.isVisible) {
            hideChipsUi()
        } else {
            showChipsUi()
        }
    }

    private fun applyFilter(tag: Any) {
        filterHead?.let { h -> b.recyclerQuery.post { h.refresh() } }
        when (tag) {
            DnsLogFilter.ALL.id -> {
                filterType = DnsLogFilter.ALL
                viewModel.setFilter(filterValue, filterType)
            }
            DnsLogFilter.ALLOWED.id -> {
                filterType = DnsLogFilter.ALLOWED
                viewModel.setFilter(filterValue, filterType)
            }
            DnsLogFilter.BLOCKED.id -> {
                filterType = DnsLogFilter.BLOCKED
                viewModel.setFilter(filterValue, filterType)
            }
            DnsLogFilter.MAYBE_BLOCKED.id -> {
                filterType = DnsLogFilter.MAYBE_BLOCKED
                viewModel.setFilter(filterValue, filterType)
            }
            DnsLogFilter.UNKNOWN_RECORDS.id -> {
                filterType = DnsLogFilter.UNKNOWN_RECORDS
                viewModel.setFilter(filterValue, filterType)
            }
        }
    }

    private fun showChipsUi() {
        b.filterChipGroup.visibility = View.VISIBLE
    }

    private fun hideChipsUi() {
        b.filterChipGroup.visibility = View.GONE
    }

    private fun showDnsLogsDeleteDialog() {
        KojikiAlertDialogBuilder(requireContext(), R.style.App_Dialog_NoDim)
            .setTitle(R.string.dns_query_clear_logs_title)
            .setMessage(R.string.dns_query_clear_logs_message)
            .setCancelable(true)
            .setPositiveButton(getString(R.string.dns_log_dialog_positive)) { _, _ ->
                io {
                    Glide.get(requireActivity()).clearDiskCache()
                    dnsLogRepository.clearAllData()
                    // deletion committed; rebuild the home-screen activity
                    // wall so its counts shed the deleted rows
                    logActivityAggregator.forceRestoreFromDatabase()
                }
            }
            .setNegativeButton(getString(R.string.lbl_cancel)) { _, _ -> }
            .create()
            .show()
    }

    override fun onQueryTextSubmit(query: String): Boolean {
        if (suppressSearch) return true
        clearAppFilterIfActive(query)
        searchQuery.value = query
        return true
    }

    // Fork (白い熊 考直): tap an app's icon → drop any search/filter and show every DNS query for that
    // app's uid. The app name fills the search box as the active-app indicator; editing/clearing the
    // box (×) drops the app filter and shows everything again.
    private fun filterByApp(log: DnsLog) {
        filterByApp(log.uid, log.appName.ifEmpty { getString(R.string.network_log_app_name_unknown) })
    }

    private fun filterByApp(uid: Int, label: String) {
        appFilterActive = true
        filterValue = ""
        filterType = DnsLogFilter.ALL
        remakeFilterChipsUi() // reflect "All" (chip listeners attach after isChecked, so no callback)
        hideChipsUi()
        viewModel.setUidFilter(uid)
        suppressSearch = true
        b.queryListSearch.setQuery(label, false)
        filterHead?.setQuery(label)
        filterHead?.refresh()
        suppressSearch = false
        b.queryListSearch.clearFocus()
    }

    // When the user edits/clears the search box while an app filter is active, drop the app filter and
    // re-fetch with the (possibly empty) query — done directly so it works even when the box goes
    // empty→empty (which the debounced+distinct search flow would otherwise swallow).
    private fun clearAppFilterIfActive(query: String) {
        if (!appFilterActive) return
        appFilterActive = false
        filterValue = query
        viewModel.setFilter(query, filterType)
    }

    @OptIn(FlowPreview::class)
    private fun setQueryFilter() {
        lifecycleScope.launch {
            searchQuery
                .debounce(QUERY_TEXT_DELAY)
                .distinctUntilChanged()
                .collect { query ->
                    // Fork (白い熊 考直): the flow replays its initial "" to a new collector. When
                    // the screen was opened already filtered to an app (deep link from that app's
                    // page), that replay would call setFilter and silently drop the filter a beat
                    // after it was applied. A user clearing the box goes through
                    // clearAppFilterIfActive first, which unsets appFilterActive, so this only
                    // ever swallows the replay.
                    if (appFilterActive && query.isEmpty()) return@collect
                    filterValue = query
                    viewModel.setFilter(filterValue, filterType)
                }
        }
    }

    val searchQuery = MutableStateFlow("")
    override fun onQueryTextChange(query: String): Boolean {
        if (suppressSearch) return true
        clearAppFilterIfActive(query)
        searchQuery.value = query
        return true
    }

    private fun io(f: suspend () -> Unit) {
        lifecycleScope.launch { withContext(Dispatchers.IO) { f() } }
    }
}
