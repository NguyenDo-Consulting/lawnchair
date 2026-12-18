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

package app.lawnchair.overview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.annotation.Keep
import app.lawnchair.util.TaskUtilLockState
import com.android.quickstep.TaskOverlayFactory
import com.android.quickstep.views.TaskContainer
import com.android.systemui.shared.recents.model.Task

@Keep
class TaskOverlayFactoryImpl(@Suppress("UNUSED_PARAMETER") context: Context) : TaskOverlayFactory() {

    override fun createOverlay(taskContainer: TaskContainer) = TaskOverlay(taskContainer)

    class TaskOverlay(
        taskContainer: TaskContainer,
    ) : TaskOverlayFactory.TaskOverlay<LawnchairOverviewActionsView>(taskContainer) {

        override fun initOverlay(
            task: Task,
            thumbnail: Bitmap?,
            matrix: Matrix,
            rotated: Boolean,
        ) {
            super.initOverlay(task, thumbnail, matrix, rotated)
            if (thumbnail != null) {
                getActionsView().apply {
                    setCallbacks(OverlayUICallbacksImpl(isRealSnapshot, task))
                    updateLockAction(TaskUtilLockState.isTaskLocked(mApplicationContext, task))
                }
            }
        }

        private inner class OverlayUICallbacksImpl(
            isAllowedByPolicy: Boolean,
            task: Task,
        ) : TaskOverlayFactory.TaskOverlay<LawnchairOverviewActionsView>.OverlayUICallbacksImpl(
            isAllowedByPolicy,
            task,
        ),
            OverlayUICallbacks {

            override fun onShare() {
                if (mIsAllowedByPolicy) {
                    endLiveTileMode {
                        // Keep in mind, don't pass crop here, make it null to get the full size.
                        mImageApi.startShareActivity(null)
                    }
                } else {
                    showBlockedByPolicyMessage()
                }
            }

            override fun onLens() {
                if (mIsAllowedByPolicy) {
                    endLiveTileMode {
                        mImageApi.startLensActivity()
                    }
                } else {
                    showBlockedByPolicyMessage()
                }
            }

            override fun onLocked() {
                val component = mTask.key.component ?: return
                val newLockState = !TaskUtilLockState.isTaskLocked(mApplicationContext, mTask)
                TaskUtilLockState.setTaskLockState(
                    mApplicationContext,
                    component,
                    newLockState,
                    mTask.key,
                )
                getActionsView().updateLockAction(newLockState)
            }
        }
    }

    sealed interface OverlayUICallbacks : TaskOverlayFactory.OverlayUICallbacks {
        fun onShare()
        fun onLens()
        fun onLocked()
    }
}
