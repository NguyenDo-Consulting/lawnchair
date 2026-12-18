/*
 * Modifications copyright 2026, Nguyen-Do Consulting
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.taskbar.allapps

import android.content.Context
import android.os.Handler
import android.util.AttributeSet
import app.lawnchair.preferences2.PreferenceManager2
import app.lawnchair.preferences2.firstCached
import app.lawnchair.search.algorithms.SearchUtils
import com.android.launcher3.LauncherAppState
import com.android.launcher3.Utilities
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.search.SearchAlgorithm
import com.android.launcher3.search.SearchCallback
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import java.util.concurrent.atomic.AtomicInteger

class TaskbarAppsSearchContainerLayout(context: Context, attrs: AttributeSet?) : AppsSearchContainerLayout(context, attrs) {

    override fun createSearchAlgorithm(): SearchAlgorithm<AdapterItem> {
        val appState = LauncherAppState.getInstance(context)
        val prefs = PreferenceManager2.getInstance(context)
        val handler = Handler(MAIN_EXECUTOR.looper)
        val generation = AtomicInteger()

        return object : SearchAlgorithm<AdapterItem> {
            override fun doSearch(query: String, callback: SearchCallback<AdapterItem>) {
                val request = generation.incrementAndGet()
                appState.model.enqueueModelUpdateTask { _, _, apps ->
                    if (generation.get() != request) return@enqueueModelUpdateTask

                    val hiddenApps = prefs.hiddenApps.firstCached()
                    // NDShades: locked apps follow the locked-apps search rules (upstream: hiddenAppsInSearch)
                    val lockedApps = prefs.lockedApps.firstCached()
                    val maxResults = prefs.maxAppSearchResultCount.firstCached()
                    val results = if (prefs.enableFuzzySearch.firstCached()) {
                        SearchUtils.fuzzySearch(apps.data, query, maxResults, hiddenApps, lockedApps)
                    } else {
                        SearchUtils.normalSearch(apps.data, query, maxResults, hiddenApps, lockedApps)
                    }
                    val items = ArrayList(results.map { AdapterItem.asApp(it) })
                    if (items.isEmpty()) {
                        items.add(
                            AdapterItem(BaseAllAppsAdapter.VIEW_TYPE_EMPTY_SEARCH).apply {
                                itemInfo = AppInfo().apply { title = query }
                            },
                        )
                    }
                    handler.post {
                        if (generation.get() == request && Utilities.trim(text) == query) {
                            callback.onSearchResult(query, items)
                        }
                    }
                }
            }

            override fun cancel(interruptActiveRequests: Boolean) {
                if (interruptActiveRequests) generation.incrementAndGet()
            }
        }
    }
}
