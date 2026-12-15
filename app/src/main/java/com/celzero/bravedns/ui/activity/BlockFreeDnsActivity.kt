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
package com.celzero.bravedns.ui.activity

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.celzero.bravedns.R
import com.celzero.bravedns.customui.KojikiFilterHead
import com.celzero.bravedns.adapter.BlockFreeDnsAdapter
import com.celzero.bravedns.data.BlockFreeDnsItem
import com.celzero.bravedns.data.BlockFreeDnsType
import com.celzero.bravedns.databinding.ActivityBlockFreeDnsBinding
import com.celzero.bravedns.service.PersistentState
import com.celzero.bravedns.ui.BaseActivity
import com.celzero.bravedns.util.Logger
import com.celzero.bravedns.util.Logger.LOG_TAG_DNS
import com.celzero.bravedns.util.Themes
import com.celzero.bravedns.util.Utilities.isAtleastQ
import com.celzero.bravedns.util.handleFrostEffectIfNeeded
import com.celzero.bravedns.util.SnackbarHelper.applySystemBarEdgeInsets
import com.celzero.bravedns.viewmodel.BlockFreeDnsViewModel
import dev.androidbroadcast.vbpd.viewBinding
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.viewModel

class BlockFreeDnsActivity : BaseActivity(R.layout.activity_block_free_dns) {
    private val b by viewBinding(ActivityBlockFreeDnsBinding::bind)

    private val persistentState by inject<PersistentState>()
    private val viewModel: BlockFreeDnsViewModel by viewModel()

    private lateinit var adapter: BlockFreeDnsAdapter

    private fun Context.isDarkThemeOn(): Boolean {
        return resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        theme.applyStyle(Themes.getCurrentTheme(isDarkThemeOn(), persistentState.theme), true)
        super.onCreate(savedInstanceState)
        b.root.applySystemBarEdgeInsets()

        handleFrostEffectIfNeeded(persistentState.theme)

        if (isAtleastQ()) {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.isAppearanceLightNavigationBars = Themes.isActivityLightTheme(isDarkThemeOn(), persistentState.theme)
            window.isNavigationBarContrastEnforced = false
        }

        setupRecycler()
        setupFilterChips()
        observeViewModel()
        updateSelectedCard()
        installFilterHead()
    }

    // ---- Fork (白い熊 考直): the filter head (KojikiFilterHead, black-yellow skill 2026-12-15) ----
    // The protocol of a DNS is its exclusive state: the share bar, counted off the loaded list.
    // No search field (upstream has none) and nothing else to narrow by, so no filter row.

    private var filterHead: KojikiFilterHead? = null
    private var typeCounts: Map<BlockFreeDnsType, Int> = emptyMap()
    private var shown: Int? = null

    private fun installFilterHead() {
        val roles = listOf("section_base", "section_words", "section_frame", "section_reach", "section_controls", "section_warning", "filter_note")
        val spec =
            object : KojikiFilterHead.Spec {
                override val screen = "block_free_dns"
                override val searchHint: String? = null

                override fun counts() = KojikiFilterHead.Counts(shown, typeCounts.values.sum())

                override fun states(): List<KojikiFilterHead.Chip> =
                    listOf(KojikiFilterHead.Chip("t:all", getString(R.string.lbl_all), R.drawable.ic_kojiki_qf_all, "filter_base", typeCounts.values.sum())) +
                        BlockFreeDnsType.entries.mapIndexed { i, t ->
                            KojikiFilterHead.Chip("t:${t.name}", t.label, R.drawable.ic_kojiki_ff_server, roles[i % roles.size], typeCounts[t] ?: 0)
                        }

                override fun chosenState() = viewModel.activeFilter?.let { "t:${it.name}" } ?: "t:all"

                override fun chooseState(key: String) {
                    viewModel.setFilter(BlockFreeDnsType.entries.firstOrNull { "t:${it.name}" == key })
                }

                override fun clearAll() = viewModel.setFilter(null)
            }
        val old = b.bfdFilterChipGroup.parent as? View ?: return
        val parent = old.parent as? ViewGroup ?: return
        val host = android.widget.FrameLayout(this)
        parent.addView(host, parent.indexOfChild(old), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        old.visibility = View.GONE
        filterHead = KojikiFilterHead.install(this, spec, host, b.bfdRecycler)
        viewModel.allItems.observe(this) { items ->
            typeCounts = items.groupingBy { it.type }.eachCount()
            filterHead?.refresh()
        }
        viewModel.filteredItems.observe(this) { items ->
            shown = items.size
            filterHead?.refresh()
        }
    }


    private fun setupRecycler() {
        adapter = BlockFreeDnsAdapter(
            context = this,
            selectedKey = persistentState.blockFreeDns,
            onItemSelected = { item -> onDnsSelected(item) }
        )
        b.bfdRecycler.layoutManager = LinearLayoutManager(this)
        b.bfdRecycler.adapter = adapter
    }

    private fun setupFilterChips() {
        b.bfdFilterChipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            val filter = when {
                checkedIds.contains(R.id.bfd_chip_rethink) -> BlockFreeDnsType.RETHINK
                checkedIds.contains(R.id.bfd_chip_doh) -> BlockFreeDnsType.DOH
                checkedIds.contains(R.id.bfd_chip_dot) -> BlockFreeDnsType.DOT
                checkedIds.contains(R.id.bfd_chip_dnscrypt) -> BlockFreeDnsType.DNSCRYPT
                checkedIds.contains(R.id.bfd_chip_odoh) -> BlockFreeDnsType.ODOH
                checkedIds.contains(R.id.bfd_chip_dns_proxy) -> BlockFreeDnsType.DNS_PROXY
                else -> null // "All"
            }
            viewModel.setFilter(filter)
        }
    }

    private fun observeViewModel() {
        viewModel.filteredItems.observe(this) { items ->
            adapter.submitList(items)
            b.bfdEmptyTxt.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun onDnsSelected(item: BlockFreeDnsItem) {
        Logger.i(LOG_TAG_DNS, "Block-free DNS selected: ${item.key}")
        persistentState.blockFreeDns = item.key
        adapter.updateSelectedKey(item.key)
        updateSelectedCard()
    }

    private fun updateSelectedCard() {
        val key = persistentState.blockFreeDns
        if (key.isEmpty()) {
            b.bfdSelectedName.text = "NA"
            return
        }
        // get display name from the current list or fallback to URL portion
        val items = viewModel.allItems.value
        val found = items?.find { it.matchesSelection(key) }
        val displayName = found?.name ?: BlockFreeDnsType.urlFromKey(key)
        b.bfdSelectedName.text = displayName
        b.bfdSelectedCard.visibility = View.VISIBLE
    }

    override fun onResume() {
        super.onResume()
        // Refresh in case DNS list changed while away
        updateSelectedCard()
    }
}
