/*
 * Copyright 2023 RethinkDNS and its authors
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
package com.celzero.bravedns.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.switchMap
import androidx.paging.filter
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import androidx.paging.liveData
import com.celzero.bravedns.R
import com.celzero.bravedns.database.ProxyApplicationMappingDAO
import com.celzero.bravedns.service.ProxyManager
import com.celzero.bravedns.util.Constants.Companion.LIVEDATA_PAGE_SIZE

class ProxyAppsMappingViewModel(private val mappingDAO: ProxyApplicationMappingDAO) : ViewModel() {

    enum class TopLevelFilter(val id: Int) {
        ALL_APPS(0),
        SELECTED_APPS(1),
        UNSELECTED_APPS(2);

        fun getLabelId(): Int {
            return when (this) {
                ALL_APPS -> R.string.lbl_all
                SELECTED_APPS -> R.string.rt_filter_parent_selected
                UNSELECTED_APPS -> R.string.lbl_unselected
            }
        }
    }

    private val filteredList: MutableLiveData<String> = MutableLiveData()
    private var filterType: TopLevelFilter = TopLevelFilter.ALL_APPS
    private var proxyId: String = ""

    init {
        filterType = TopLevelFilter.ALL_APPS
        proxyId = ""
        filteredList.postValue("%%")
    }

    var apps =
        filteredList.switchMap { searchTxt ->
            Pager(PagingConfig(LIVEDATA_PAGE_SIZE)) {
                when (filterType) {
                    TopLevelFilter.ALL_APPS -> mappingDAO.getAllAppsMapping(searchTxt, proxyId)
                    TopLevelFilter.SELECTED_APPS ->
                        mappingDAO.getSelectedAppsMapping(searchTxt, proxyId)
                    TopLevelFilter.UNSELECTED_APPS ->
                        mappingDAO.getUnSelectedAppsMapping(searchTxt, proxyId)
                }
            }
                .liveData
                .map { pd ->
                    // Fork (白い熊 考直): 族 — only the sister apps (KojikiSisterApps)
                    val only = sisters
                    if (only == null) pd else pd.filter { it.packageName in only }
                }
                .cachedIn(viewModelScope)
        }

    /** Fork (白い熊 考直): the 族 filter of the filter head; null = every app. */
    var sisters: Set<String>? = null
        private set

    fun setSisters(pkgs: Set<String>?) {
        sisters = pkgs
        filteredList.postValue(filteredList.value ?: "%%")
    }

    // helper to decide if an app is selected for a given proxyId using ProxyManager cache
    fun isAppSelectedForProxy(uid: Int, proxyId: String): Boolean {
        return ProxyManager.getProxyIdsForApp(uid).contains(proxyId)
    }

    fun setFilter(filter: String, type: TopLevelFilter, pid: String) {
        filterType = type
        this.proxyId = pid
        filteredList.postValue("%$filter%")
    }

    fun getAppCountById(configId: String): LiveData<Int> {
        return mappingDAO.getAppCountByIdLiveData(configId)
    }
}
