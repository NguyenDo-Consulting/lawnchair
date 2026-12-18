/*
 * Copyright 2026, Nguyen-Do Consulting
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

package app.lawnchair.animation

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.components.controls.ListPreferenceEntry
import com.android.launcher3.R

enum class FolderAnimationSpeed(
    /** Delta to apply to base duration in milliseconds */
    val durationDelta: Int,
    @StringRes val labelResourceId: Int,
) {
    SLOW(
        durationDelta = 100,
        labelResourceId = R.string.folder_animation_speed_slow,
    ),
    NORMAL(
        durationDelta = 0,
        labelResourceId = R.string.folder_animation_speed_default,
    ),
    FAST(
        durationDelta = -100,
        labelResourceId = R.string.folder_animation_speed_fast,
    ),
    ;

    companion object {
        fun values() = listOf(
            SLOW,
            NORMAL,
            FAST,
        )

        fun fromString(string: String) = values().firstOrNull { it.name.equals(string, ignoreCase = true) }
            ?: if (string.equals("DEFAULT", ignoreCase = true)) NORMAL else null

        fun entries(): List<ListPreferenceEntry<FolderAnimationSpeed>> = values().map {
            ListPreferenceEntry(value = it) { stringResource(id = it.labelResourceId) }
        }
    }
}
