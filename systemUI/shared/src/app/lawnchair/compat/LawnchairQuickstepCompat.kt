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

package app.lawnchair.compat

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import app.lawnchair.compatlib.ActivityManagerCompat
import app.lawnchair.compatlib.ActivityOptionsCompat
import app.lawnchair.compatlib.QuickstepCompatFactory
import app.lawnchair.compatlib.RemoteTransitionCompat
import app.lawnchair.compatlib.eleven.QuickstepCompatFactoryVR
import app.lawnchair.compatlib.fifteen.QuickstepCompatFactoryVV
import app.lawnchair.compatlib.fourteen.QuickstepCompatFactoryVU
import app.lawnchair.compatlib.sixteen.QuickstepCompatFactoryVBaklava
import app.lawnchair.compatlib.ten.QuickstepCompatFactoryVQ
import app.lawnchair.compatlib.thirteen.QuickstepCompatFactoryVT
import app.lawnchair.compatlib.twelve.QuickstepCompatFactoryVS

object LawnchairQuickstepCompat {

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.Q)
    @JvmField
    val ATLEAST_Q: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.R)
    @JvmField
    val ATLEAST_R: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
    @JvmField
    val ATLEAST_S: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.TIRAMISU)
    @JvmField
    val ATLEAST_T: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @JvmField
    val ATLEAST_U: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    @JvmField
    val ATLEAST_V: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.BAKLAVA)
    @JvmField
    val ATLEAST_BAKLAVA: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA

    @ChecksSdkIntAtLeast(api = 37, codename = "CINNAMON_BUN")
    @JvmField
    val ATLEAST_CINNAMON_BUN: Boolean = Build.VERSION.SDK_INT >= 37

    @JvmStatic
    val factory: QuickstepCompatFactory by lazy {
        when {
            ATLEAST_BAKLAVA -> QuickstepCompatFactoryVBaklava()
            ATLEAST_V -> QuickstepCompatFactoryVV()
            ATLEAST_U -> QuickstepCompatFactoryVU()
            ATLEAST_T -> QuickstepCompatFactoryVT()
            ATLEAST_S -> QuickstepCompatFactoryVS()
            ATLEAST_R -> QuickstepCompatFactoryVR()
            ATLEAST_Q -> QuickstepCompatFactoryVQ()
            else -> error("Unsupported SDK version")
        }
    }

    @JvmStatic
    val activityManagerCompat: ActivityManagerCompat by lazy { factory.activityManagerCompat }

    @JvmStatic
    val activityOptionsCompat: ActivityOptionsCompat by lazy { factory.activityOptionsCompat }

    @JvmStatic
    val remoteTransitionCompat: RemoteTransitionCompat by lazy { factory.remoteTransitionCompat }
}
