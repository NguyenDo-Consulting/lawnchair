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

package app.lawnchair.qsb.providers

import android.content.Intent
import app.lawnchair.qsb.ThemingMethod
import com.android.launcher3.R

/**
 * Unified Kagi search provider that attempts to launch the Kagi mobile app first,
 * and falls back to opening the Kagi website if the app is not installed.
 */
data object Kagi : QsbSearchProvider(
    id = "kagi",
    name = R.string.search_provider_kagi,
    icon = R.drawable.ic_kagi,
    themedIcon = R.drawable.ic_kagi_tinted,
    themingMethod = ThemingMethod.TINT,
    packageName = "com.kagi.search",
    className = "com.kagi.search.HomeActivity",
    action = Intent.ACTION_VIEW,
    dataUri = "com.kagi.search://widget",
    website = "https://kagi.com",
    type = QsbSearchProviderType.APP_AND_WEBSITE,
    sponsored = false,
)
