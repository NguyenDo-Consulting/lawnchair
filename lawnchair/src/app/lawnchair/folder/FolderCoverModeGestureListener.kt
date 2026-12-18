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

package app.lawnchair.folder

import app.lawnchair.gestures.DirectionalGestureListener
import com.android.launcher3.folder.FolderIcon

/**
 * Recognizes a swipe up on a cover-mode folder icon and opens the folder normally, while leaving
 * taps (which launch the cover app, see [FolderCoverMode]) and every other gesture untouched so
 * reordering and workspace-wide swipes keep working as usual.
 */
class FolderCoverModeGestureListener(
    private val folderIcon: FolderIcon,
) : DirectionalGestureListener(folderIcon.context) {

    override fun onSwipeTop(velocity: Float): Boolean {
        val folder = folderIcon.folder ?: return false
        if (folder.isOpen || folder.isDestroyed) return false
        folderIcon.cancelLongPress()
        folder.animateOpen()
        return true
    }

    override fun onSwipeDown(velocity: Float) = false
    override fun onSwipeLeft(velocity: Float) = false
    override fun onSwipeRight(velocity: Float) = false
}
