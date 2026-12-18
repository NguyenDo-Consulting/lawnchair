/*
 * Copyright 2022, Lawnchair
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
 *
 * Modifications copyright 2026, Nguyen-Do Consulting
 */

package app.lawnchair.preferences2

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.lawnchair.animation.FolderAnimationSpeed
import app.lawnchair.data.Converters
import app.lawnchair.font.FontCache
import app.lawnchair.gestures.config.GestureHandlerConfig
import app.lawnchair.gestures.handlers.SleepMode
import app.lawnchair.gestures.type.GestureType
import app.lawnchair.hotseat.HotseatMode
import app.lawnchair.icons.CustomAdaptiveIconDrawable
import app.lawnchair.icons.shape.IconShape
import app.lawnchair.icons.shape.IconShapeManager
import app.lawnchair.predictions.PredictionMode
import app.lawnchair.preferences.PreferenceManager as LawnchairPreferenceManager
import app.lawnchair.qsb.providers.QsbSearchProvider
import app.lawnchair.allapps.filters.DrawerFilter
import app.lawnchair.search.algorithms.LawnchairSearchAlgorithm
import app.lawnchair.search.algorithms.engine.provider.web.WebSearchProvider
import app.lawnchair.smartspace.model.SmartspaceCalendar
import app.lawnchair.smartspace.model.SmartspaceMode
import app.lawnchair.smartspace.model.SmartspaceTimeFormat
import app.lawnchair.theme.color.ColorMode
import app.lawnchair.theme.color.ColorOption
import app.lawnchair.theme.color.ColorStyle
import app.lawnchair.ui.popup.LauncherOptionsPopup
import app.lawnchair.ui.popup.toOptionOrderString
import app.lawnchair.ui.preferences.data.liveinfo.LiveInformationManager
import app.lawnchair.util.kotlinxJson
import app.lawnchair.views.overlay.FullScreenOverlayMode
import com.android.launcher3.BuildConfig
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.InvariantDeviceProfile.INDEX_DEFAULT
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.LauncherPrefs.Companion.ENABLE_TWOLINE_ALLAPPS_TOGGLE
import com.android.launcher3.R
import com.android.launcher3.Workspace
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.dagger.LauncherAppComponent
import com.android.launcher3.dagger.LauncherAppSingleton
import com.android.launcher3.graphics.ThemeManager as L3ThemeManager
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.DaggerSingletonObject
import com.android.launcher3.util.DynamicResource
import com.android.launcher3.util.SafeCloseable
import com.patrykmichalik.opto.core.PreferenceManager
import com.patrykmichalik.opto.core.firstBlocking
import com.patrykmichalik.opto.core.setBlocking
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

@LauncherAppSingleton
class PreferenceManager2 @Inject constructor(
    @ApplicationContext private val context: Context,
) : PreferenceManager,
    SafeCloseable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val resourceProvider = DynamicResource.provider(context)
    private var liveInformationManager: LiveInformationManager =
        LiveInformationManager.getInstance(context)

    private fun idpPreference(
        key: Preferences.Key<Int>,
        defaultSelector: InvariantDeviceProfile.GridOption.() -> Int,
        onSet: (Int) -> Unit = {},
    ): IdpPreference = IdpPreference(
        key = key,
        defaultSelector = defaultSelector,
        preferencesDataStore = preferencesDataStore,
        onSet = onSet,
    )

    override val preferencesDataStore = context.preferencesDataStore

    @Volatile
    private var cachedPreferences: Preferences = runBlocking {
        preferencesDataStore.data.first()
    }

    fun getCachedPreferences(): Preferences = cachedPreferences

    /**
     * Runs [block] on the main thread once the cache has every value written so far. A preference's
     * onSet runs right after its DataStore write, but the cache is updated by its own collector,
     * which may not have run yet: refresh it from the DataStore, which already has the new value.
     * If the collector stores a newer value while the read is suspended, that value is kept.
     */
    internal fun withFreshCache(block: () -> Unit) {
        scope.launch {
            val cacheBeforeRead = cachedPreferences
            val freshPreferences = preferencesDataStore.data.first()
            if (cachedPreferences === cacheBeforeRead) cachedPreferences = freshPreferences
            block()
        }
    }

    private val reloadHelper = ReloadHelper(context)

    val darkStatusBar = preference(
        key = booleanPreferencesKey(name = "dark_status_bar"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_dark_status_bar),
    )

    val hotseatMode = preference(
        key = stringPreferencesKey("hotseat_mode"),
        defaultValue = HotseatMode.fromString(context.getString(R.string.config_default_hotseat_mode)),
        parse = { HotseatMode.fromString(it) },
        save = { it.toString() },
    )

    val iconShape = preference(
        key = stringPreferencesKey(name = "icon_shape"),
        defaultValue = IconShape.fromString(
            value = context.getString(R.string.config_default_icon_shape),
            context = context,
        ) ?: IconShape.Circle,
        parse = {
            IconShape.fromString(value = it, context = context)
                ?: IconShapeManager.getSystemIconShape(context)
        },
        save = { it.toString() },
        onSet = {
            reloadHelper.reloadIcons()
        },
    )

    val folderShape = preference(
        key = stringPreferencesKey(name = "folder_shape"),
        defaultValue = IconShape.fromString(
            value = context.getString(R.string.config_default_folder_shape),
            context = context,
        ) ?: IconShape.Circle,
        parse = {
            IconShape.fromString(value = it, context = context)
                ?: IconShapeManager.getSystemIconShape(context)
        },
        save = { it.toString() },
        onSet = {
            reloadHelper.reloadIcons()
        },
    )

    val folderAnimationSpeed = preference(
        key = stringPreferencesKey(name = "folder_animation_speed"),
        defaultValue = FolderAnimationSpeed.NORMAL,
        parse = { FolderAnimationSpeed.fromString(it) ?: FolderAnimationSpeed.NORMAL },
        save = { it.toString() },
    )

    val customIconShape = preference(
        key = stringPreferencesKey(name = "custom_icon_shape"),
        defaultValue = null,
        parse = {
            IconShape.CustomCornerBased.fromStringOrNull(value = it)
                ?: IconShape.CustomCornerBased(
                    IconShapeManager.getSystemIconShape(context).findNearestShape(),
                )
        },
        save = { it.toString() },
        onSet = { it?.let(iconShape::setBlocking) },
    )

    val customFolderShape = preference(
        key = stringPreferencesKey(name = "custom_folder_shape"),
        defaultValue = null,
        parse = {
            IconShape.CustomCornerBased.fromStringOrNull(value = it)
                ?: IconShape.CustomCornerBased(
                    IconShapeManager.getSystemIconShape(context).findNearestShape(),
                )
        },
        save = { it.toString() },
        onSet = { it?.let(folderShape::setBlocking) },
    )

    val alwaysReloadIcons = preference(
        key = booleanPreferencesKey(name = "always_reload_icons"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_always_reload_icons),
    )

    val colorStyle = preference(
        key = stringPreferencesKey("color_style"),
        defaultValue = ColorStyle.fromString("tonal_spot"),
        parse = ColorStyle::fromString,
        save = ColorStyle::toString,
        onSet = { reloadHelper.restart() },
    )

    val strokeColorStyle = preference(
        key = stringPreferencesKey(name = "stroke_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.restart() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_accent_color)),
    )

    val hotseatBackgroundColor = preference(
        key = stringPreferencesKey(name = "hotseat_bg_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.reloadGrid() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_hotseat_bg_color)),
    )

    val hotseatBackgroundCornerRadius = preference(
        key = floatPreferencesKey(name = "hotseat_bg_corner_radius"),
        defaultValue = context.resources.getDimension(R.dimen.bg_round_rect_radius) /
            context.resources.displayMetrics.density, // This should hopefully match corner of all devices
        onSet = { reloadHelper.recreate() },
    )

    val appDrawerBackgroundColor = preference(
        key = stringPreferencesKey(name = "app_drawer_bg_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.recreate() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_app_drawer_bg_color)),
    )

    val appDrawerSearchBarBackground = preference(
        key = booleanPreferencesKey(name = "all_apps_search_bar_background"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_search_bar_background),
        onSet = { reloadHelper.recreate() },
    )

    val workProfileTabBackgroundColor = preference(
        key = stringPreferencesKey(name = "work_profile_tab_background_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.recreate() },
        defaultValue = ColorOption.SystemAccent,
    )

    val workProfileTabContainerBackground = preference(
        key = booleanPreferencesKey(name = "work_profile_tab_container_background"),
        defaultValue = true,
        onSet = { reloadHelper.recreate() },
    )

    val notificationDotColor = preference(
        key = stringPreferencesKey(name = "notification_dot_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.reloadGrid() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_notification_dot_color)),
    )

    val notificationDotTextColor = preference(
        key = stringPreferencesKey(name = "notification_dot_text_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.reloadGrid() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_notification_dot_text_color)),
    )

    val folderColor = preference(
        key = stringPreferencesKey(name = "folder_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.reloadGrid() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_folder_color)),
    )

    val showNotificationCount = preference(
        key = booleanPreferencesKey(name = "show_notification_count"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_notification_count),
        onSet = { reloadHelper.reloadGrid() },
    )

    val themedHotseatQsb = preference(
        key = booleanPreferencesKey(name = "themed_hotseat_qsb"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_themed_hotseat_qsb),
    )

    val isHotseatEnabled = preference(
        key = booleanPreferencesKey(name = "pref_show_hotseat"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_hotseat),
    )

    // NDShades: always App search, so the dock and drawer search bars open the drawer search. The
    // "Search provider" screen now picks the drawer's "Search with" row, see searchWithProviders.
    val hotseatQsbProvider = preference(
        key = stringPreferencesKey(name = "dock_search_bar_provider"),
        defaultValue = QsbSearchProvider.fromId(app.lawnchair.qsb.providers.AppSearch.id),
        parse = { QsbSearchProvider.fromId(app.lawnchair.qsb.providers.AppSearch.id) },
        save = { it.id },
    )

    val hotseatQsbForceWebsite = preference(
        key = booleanPreferencesKey(name = "dock_search_bar_force_website"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_dock_search_bar_force_website),
    )

    val accentColor = preference(
        key = stringPreferencesKey(name = "accent_color"),
        parse = ColorOption::fromString,
        save = ColorOption::toString,
        onSet = { reloadHelper.recreate() },
        defaultValue = ColorOption.fromString(context.getString(R.string.config_default_accent_color)),
    )

    val hiddenApps = preference(
        key = stringSetPreferencesKey(name = "hidden_apps"),
        defaultValue = setOf(),
    )

    /**
     * NDShades: Locked apps, by [ComponentKey] string like [hiddenApps]. Opening one asks for the
     * unlock, see [app.lawnchair.applock.AppLockManager]. Backed up; the unlock itself isn't.
     */
    val lockedApps = preference(
        key = stringSetPreferencesKey(name = "locked_apps"),
        defaultValue = setOf(),
    )

    /** NDShades: When an unlock of the locked apps expires, see [app.lawnchair.applock.RelockMode]. */
    val appLockRelock = preference(
        key = stringPreferencesKey(name = "app_lock_relock"),
        defaultValue = app.lawnchair.applock.RelockMode.SCREEN_OFF.id,
    )

    /** NDShades: User-made app drawer filters, in tab order. */
    val drawerFilters = serializablePreference<List<DrawerFilter>>(
        key = stringPreferencesKey(name = "drawer_filters"),
        defaultValue = emptyList(),
    )

    /** NDShades: Whether the "All" tab leaves out apps that are in any drawer filter. */
    val hideFilteredAppsFromAll = preference(
        key = booleanPreferencesKey(name = "drawer_filters_hide_from_all"),
        defaultValue = false,
    )

    /**
     * NDShades: Whether the drawer tab bar hides its labels and shrinks to a line, where the
     * underline only shows briefly when swiping to another tab. See [app.lawnchair.allapps.filters.DrawerTabStrip].
     */
    val hideDrawerTabLabels = preference(
        key = booleanPreferencesKey(name = "drawer_tabs_hide_labels"),
        defaultValue = false,
    )

    /** NDShades: How the app drawer orders its apps, see [app.lawnchair.allapps.DrawerSortMode]. */
    val drawerSortMode = preference(
        key = stringPreferencesKey(name = "drawer_sort_mode"),
        defaultValue = app.lawnchair.allapps.DrawerSortMode.ALPHABETICAL.id,
    )

    val roundedWidgets = preference(
        key = booleanPreferencesKey(name = "rounded_widgets"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_rounded_widgets),
        onSet = { reloadHelper.reloadGrid() },
    )

    val allowWidgetOverlap = preference(
        key = booleanPreferencesKey(name = "allow_widget_overlap"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_allow_widget_overlap),
        onSet = { reloadHelper.reloadGrid() },
    )

    val forceWidgetResize = preference(
        key = booleanPreferencesKey(name = "force_widget_resize"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_force_widget_resize),
    )

    val widgetUnlimitedSize = preference(
        key = booleanPreferencesKey(name = "widget_unlimited_size"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_widget_unlimited_size),
    )

    // NDShades: swiping past a widget stack's last widget goes back to the first (and the other way).
    val loopWidgetStacks = preference(
        key = booleanPreferencesKey(name = "loop_widget_stacks"),
        defaultValue = true,
    )

    val showStatusBar = preference(
        key = booleanPreferencesKey(name = "show_status_bar"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_status_bar),
    )

    val statusBarClock = preference(
        key = booleanPreferencesKey(name = "status_bar_clock"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_dynamic_hide_status_bar_clock),
        onSet = { reloadHelper.reloadGrid() },
    )

    val rememberPosition = preference(
        key = booleanPreferencesKey(name = "all_apps_remember_position"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_remember_position),
        onSet = { reloadHelper.reloadGrid() },
    )

    val showScrollbar = preference(
        key = booleanPreferencesKey(name = "all_apps_show_scrollbar"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_scrollbar),
        onSet = { reloadHelper.recreate() },
    )

    val showTopShadow = preference(
        key = booleanPreferencesKey(name = "show_top_shadow"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_top_shadow),
    )

    val lockHomeScreen = preference(
        key = booleanPreferencesKey(name = "lock_home_screen"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_lock_home_screen),
    )

    val defaultHomePage = preference(
        key = intPreferencesKey(name = "default_home_page"),
        defaultValue = Workspace.DEFAULT_PAGE,
    )

    val alwaysUseDefaultHomePage = preference(
        key = booleanPreferencesKey(name = "always_use_default_home_page"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_always_use_default_home_page),
    )

    val legacyPopupOptionsMigrated = preference(
        key = booleanPreferencesKey(name = "legacy_popup_options_migrated"),
        defaultValue = false,
    )

    val enableGlobalPrediction = preference(
        key = booleanPreferencesKey(name = "enable_global_prediction"),
        defaultValue = true,
    )

    val predictionMode = preference(
        key = stringPreferencesKey(name = "prediction_mode"),
        defaultValue = PredictionMode.fromString(context.getString(R.string.config_default_prediction_mode)),
        parse = { PredictionMode.fromString(it) },
        save = { it.toString() },
    )

    val lawnchairPredictorUseWeightedUsageStats = preference(
        key = booleanPreferencesKey(name = "lawnchair_prediction_use_weighted_usage"),
        defaultValue = false,
    )

    val launcherPopupOrder = preference(
        key = stringPreferencesKey(name = "launcher_popup_order"),
        defaultValue = LauncherOptionsPopup.DEFAULT_ORDER.toOptionOrderString(),
        onSet = { reloadHelper.reloadGrid() },
    )

    val lockHomeScreenButtonOnPopUp = preference(
        key = booleanPreferencesKey(name = "lock_home_screen_on_popup"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_lock_home_screen_on_popup),
        onSet = { reloadHelper.reloadGrid() },
    )

    val editHomeScreenButtonOnPopUp = preference(
        key = booleanPreferencesKey(name = "edit_home_screen_on_popup"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_edit_home_screen_on_popup),
        onSet = { reloadHelper.reloadGrid() },
    )

    val showSystemSettingsEntryOnPopUp = preference(
        key = booleanPreferencesKey(name = "show_system_settings_entry_on_popup"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_system_settings_entry_on_popup),
        onSet = { reloadHelper.reloadGrid() },
    )

    val hideAppDrawerSearchBar = preference(
        key = booleanPreferencesKey(name = "hide_app_drawer_search_bar"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_hide_app_drawer_search_bar),
        onSet = { reloadHelper.recreate() },
    )

    val appDrawerHapticFeedback = preference(
        key = booleanPreferencesKey(name = "app_drawer_haptic_feedback"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_app_drawer_haptic_feedback),
    )

    // NDShades: hiddenAppsInSearch removed. Hidden apps are always found by search, and hidden
    // and locked apps only by their full name, see filterHiddenApps.

    /**
     * NDShades: The providers of the drawer search's "Search with" row, in order and checked or not,
     * see [app.lawnchair.search.searchwith.SearchWithOrder].
     */
    val searchWithProviders = preference(
        key = stringPreferencesKey(name = "search_with_providers"),
        defaultValue = with(app.lawnchair.search.searchwith.SearchWithOrder) { DEFAULT.toPrefString() },
    )

    val searchAlgorithm = preference(
        key = stringPreferencesKey(name = "search_algorithm"),
        defaultValue = LawnchairSearchAlgorithm.LOCAL_SEARCH,
        onSet = { reloadHelper.recreate() },
    )

    val showSuggestedAppsInDrawer = preference(
        key = booleanPreferencesKey(name = "show_suggested_apps_at_drawer_top"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_suggested_apps_at_drawer_top),
        onSet = { reloadHelper.recreate() },
    )

    val enableFontSelection = preference(
        key = booleanPreferencesKey(name = "enable_font_selection"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_enable_font_selection),
        onSet = { newValue ->
            if (!newValue) {
                val fontCache = FontCache.INSTANCE.get(context)
                LawnchairPreferenceManager.getInstance(context).fontWorkspace.set(newValue = fontCache.uiText)
            }
        },
    )

    val autoShowKeyboardInDrawer = preference(
        key = booleanPreferencesKey(name = "auto_show_keyboard_in_drawer"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_auto_show_keyboard_in_drawer),
    )

    val workspaceTextColor = preference(
        key = stringPreferencesKey(name = "workspace_text_color"),
        defaultValue = ColorMode.AUTO,
        parse = { ColorMode.fromString(it) ?: ColorMode.AUTO },
        save = { it.toString() },
        onSet = { reloadHelper.recreate() },
    )

    val homeIconSizeFactor = preference(
        key = floatPreferencesKey(name = "home_icon_size_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_home_icon_size_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val folderPreviewBackgroundOpacity = preference(
        key = floatPreferencesKey(name = "folder_preview_background_opacity"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_folder_preview_background_opacity),
        onSet = { reloadHelper.reloadGrid() },
    )

    val folderBackgroundOpacity = preference(
        key = floatPreferencesKey(name = "folder_background_opacity"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_folder_background_opacity),
        onSet = { reloadHelper.reloadGrid() },
    )

    // NDShades: optional blur behind open folders, see FolderBlur
    val folderBackgroundBlur = preference(
        key = booleanPreferencesKey(name = "folder_background_blur"),
        defaultValue = false,
    )

    val showIconLabelsOnHomeScreen = preference(
        key = booleanPreferencesKey(name = "show_icon_labels_on_home_screen"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_icon_labels_on_home_screen),
        onSet = { reloadHelper.reloadGrid() },
    )

    val showIconLabelsOnHomeScreenFolder = preference(
        key = booleanPreferencesKey(name = "show_icon_labels_on_home_screen_folder"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_icon_labels_on_home_screen),
        onSet = { reloadHelper.reloadGrid() },
    )

    val drawerIconSizeFactor = preference(
        key = floatPreferencesKey(name = "drawer_icon_size_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_drawer_icon_size_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val showIconLabelsInDrawer = preference(
        key = booleanPreferencesKey(name = "show_icon_labels_in_drawer"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_icon_labels_in_drawer),
        onSet = { reloadHelper.reloadGrid() },
    )

    val homeIconLabelSizeFactor = preference(
        key = floatPreferencesKey(name = "home_icon_label_size_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_home_icon_label_size_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val homeIconLabelFolderSizeFactor = preference(
        key = floatPreferencesKey(name = "home_icon_label_folder_size_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_home_icon_label_folder_size_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val pageIndicatorHeightFactor = preference(
        key = floatPreferencesKey(name = "page_indicator_height_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.page_indicator_height_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val drawerIconLabelSizeFactor = preference(
        key = floatPreferencesKey(name = "drawer_icon_label_size_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_drawer_icon_label_size_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    // NDShades: the space on each side of an app drawer label, in dp. Lawnchair's is 8dp; less
    // shows more of the app's name.
    val drawerLabelPadding = preference(
        key = intPreferencesKey(name = "drawer_label_padding"),
        defaultValue = 2,
        onSet = { reloadHelper.reloadGrid() },
    )

    val drawerCellHeightFactor = preference(
        key = floatPreferencesKey(name = "drawer_cell_height_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_drawer_cell_height_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val drawerLeftRightMarginFactor = preference(
        key = floatPreferencesKey(name = "drawer_left_right_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_drawer_left_right_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val hotseatBottomFactor = preference(
        key = floatPreferencesKey(name = "hotseat_bottom_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_hotseat_bottom_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val workspacePaddingHorizontalFactor = preference(
        key = floatPreferencesKey(name = "workspace_padding_horizontal"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_workspace_padding_horizontal),
        onSet = { reloadHelper.reloadGrid() },
    )

    val workspacePaddingVerticalFactor = preference(
        key = floatPreferencesKey(name = "workspace_padding_vertical"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_workspace_padding_vertical),
        onSet = { reloadHelper.reloadGrid() },
    )

    val widgetPaddingFactor = preference(
        key = floatPreferencesKey(name = "widget_padding_factor"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_widget_padding_factor),
        onSet = { reloadHelper.reloadGrid() },
    )

    val drawerPaddingTopFactor = preference(
        key = floatPreferencesKey(name = "drawer_padding_top"),
        defaultValue = resourceProvider.getFloat(R.dimen.config_default_drawer_padding_top),
        onSet = { reloadHelper.reloadGrid() },
    )

    val enableFuzzySearch = preference(
        key = booleanPreferencesKey(name = "enable_fuzzy_search"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_enable_fuzzy_search),
    )

    val closingAppOverlay = preference(
        key = stringPreferencesKey(name = "closing_app_overlay"),
        defaultValue = FullScreenOverlayMode.fromValue(context.resources.getString(R.string.config_default_overlay)),
        parse = { FullScreenOverlayMode.fromValue(it) },
        save = { it.value },
        onSet = { reloadHelper.reloadGrid() },
    )

    val matchHotseatQsbStyle = preference(
        key = booleanPreferencesKey(name = "use_drawer_search_icon"),
        defaultValue = false,
        onSet = { reloadHelper.recreate() },
    )

    val webSuggestionProvider = preference(
        key = stringPreferencesKey(name = "web_suggestion_provider"),
        defaultValue = WebSearchProvider.fromString(
            getRemoteDefault("web_suggestion_provider")
                ?: context.resources.getString(R.string.config_default_web_suggestion_provider),
        ),
        parse = { WebSearchProvider.fromString(it) },
        save = { it.toString() },
        onSet = { reloadHelper.recreate() },
    )

    val webSuggestionProviderUrl = preference(
        key = stringPreferencesKey(name = "web_suggestion_provider_url"),
        defaultValue = "",
    )

    val webSuggestionProviderSuggestionsUrl = preference(
        key = stringPreferencesKey(name = "web_suggestions_provider_suggestions_url"),
        defaultValue = "",
    )

    val webSuggestionProviderName = preference(
        key = stringPreferencesKey(name = "web_suggestion_provider_name"),
        defaultValue = context.resources.getString(R.string.custom),
    )

    val maxAppSearchResultCount = preference(
        key = intPreferencesKey(name = "max_search_result_count"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_search_max_result_count),
    )

    val maxWebSuggestionResultCount = preference(
        key = intPreferencesKey(name = "max_suggestion_result_count"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_suggestion_max_result_count),
    )

    val maxFileResultCount = preference(
        key = intPreferencesKey(name = "max_files_result_count"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_files_max_result_count),
    )

    val maxPeopleResultCount = preference(
        key = intPreferencesKey(name = "max_people_result_count"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_people_max_result_count),
    )

    val maxWebSuggestionDelay = preference(
        key = intPreferencesKey(name = "max_web_suggestion_delay"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_max_web_suggestion_delay),
    )

    val maxSettingsEntryResultCount = preference(
        key = intPreferencesKey(name = "max_settings_entry_result_count"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_settings_entry_max_result_count),
    )

    val maxRecentResultCount = preference(
        key = intPreferencesKey(name = "max_recent_result_count"),
        defaultValue = resourceProvider.getInt(R.dimen.config_default_recent_max_result_count),
    )

    val enableSmartspace = preference(
        key = booleanPreferencesKey(name = "enable_smartspace"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_enable_smartspace),
        onSet = { reloadHelper.restart() },
    )

    val twoLineAllApps = preference(
        key = booleanPreferencesKey(name = "two_line_all_apps"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_enable_two_line_allapps),
        onSet = { value ->
            LauncherPrefs.get(context).put(ENABLE_TWOLINE_ALLAPPS_TOGGLE, value)
        },
    )

    val enableFeed = preference(
        key = booleanPreferencesKey(name = "enable_feed"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_enable_feed),
    )

    val showComponentNames = preference(
        key = booleanPreferencesKey(name = "show_component_names"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_show_component_names),
    )

    val drawerColumns = idpPreference(
        key = intPreferencesKey(name = "drawer_columns"),
        defaultSelector = { numAllAppsColumns },
        onSet = { reloadHelper.reloadGrid() },
    )

    val drawerColumnsUnfolded = idpPreference(
        key = intPreferencesKey(name = "drawer_columns_unfolded"),
        defaultSelector = { numAllAppsColumns + 2 },
        onSet = { reloadHelper.reloadGrid() },
    )

    val folderColumns = idpPreference(
        key = intPreferencesKey(name = "folder_columns"),
        defaultSelector = { numFolderColumns[INDEX_DEFAULT] },
        onSet = { reloadHelper.reloadGrid() },
    )

    val additionalFonts = preference(
        key = stringPreferencesKey(name = "additional_fonts"),
        defaultValue = "",
    )

    val enableTaskbarOnPhone = preference(
        key = booleanPreferencesKey("enable_taskbar_on_phone"),
        defaultValue = false,
        onSet = {
            reloadHelper.reloadGrid()
            reloadHelper.reloadTaskbar()
            reloadHelper.recreate()
        },
    )

    val smartspaceMode = preference(
        key = stringPreferencesKey("smartspace_mode"),
        defaultValue = SmartspaceMode.fromString(context.getString(R.string.config_default_smartspace_mode)),
        parse = { SmartspaceMode.fromString(it) },
        save = { it.toString() },
        onSet = { reloadHelper.recreate() },
    )

    val smartspaceAagWidget = preference(
        key = booleanPreferencesKey("enable_smartspace_aag_widget"),
        defaultValue = true,
    )

    val smartspaceBatteryStatus = preference(
        key = booleanPreferencesKey("enable_smartspace_battery_status"),
        defaultValue = true,
    )

    val smartspaceTorch = preference(
        key = booleanPreferencesKey("enable_smartspace_torch"),
        defaultValue = true,
    )

    val smartspaceNowPlaying = preference(
        key = booleanPreferencesKey("enable_smartspace_now_playing"),
        defaultValue = true,
    )

    val smartspaceOnboarding = preference(
        key = booleanPreferencesKey("enable_smartspace_onboarding"),
        defaultValue = true,
    )

    val smartspaceShowDate = preference(
        key = booleanPreferencesKey("smartspace_show_date"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_smartspace_show_date),
    )

    val smartspaceShowTime = preference(
        key = booleanPreferencesKey("smartspace_show_time"),
        defaultValue = context.resources.getBoolean(R.bool.config_default_smartspace_show_time),
    )

    val smartspaceTimeFormat = preference(
        key = stringPreferencesKey("smartspace_time_format"),
        defaultValue = SmartspaceTimeFormat.fromString(context.getString(R.string.config_default_smartspace_time_format)),
        parse = { SmartspaceTimeFormat.fromString(it) },
        save = { it.toString() },
    )

    val smartspaceCalendar = preference(
        key = stringPreferencesKey(name = "smartspace_calendar"),
        defaultValue = SmartspaceCalendar.fromString(context.getString(R.string.config_default_smart_space_calendar)),
        parse = { SmartspaceCalendar.fromString(it) },
        save = { it.toString() },
    )

    val smartspacerMaxCount = preference(
        key = intPreferencesKey(name = "smartspace_max_count"),
        defaultValue = 5,
        onSet = { reloadHelper.recreate() },
    )

    val wallpaperDepthEffect = preference(
        key = booleanPreferencesKey(name = "enable_wallpaper_depth_effect"),
        defaultValue = true,
        onSet = { reloadHelper.recreate() },
    )

    val deckLayout = preference(
        key = booleanPreferencesKey(name = "enable_lawn_deck"),
        defaultValue = false,
        onSet = { reloadHelper.reloadIcons() },
    )

    val showDeckLayout = preference(
        key = booleanPreferencesKey(name = "show_deck_layout"),
        defaultValue = false,
    )

    val enableLabelInDock = preference(
        key = booleanPreferencesKey(name = "enable_label_dock"),
        defaultValue = false,
    )

    /** NDShades: Puts the dock search bar above the dock icons instead of below, on phones. */
    val dockSearchBarAboveIcons = preference(
        key = booleanPreferencesKey(name = "dock_search_bar_above_icons"),
        defaultValue = false,
    )

    val doubleTapGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("double_tap_gesture_handler"),
        defaultValue = GestureHandlerConfig.Sleep,
    )

    val sleepMode = preference(
        key = stringPreferencesKey(name = "sleep_mode"),
        defaultValue = SleepMode.AUTO,
        parse = { SleepMode.fromString(it) ?: SleepMode.AUTO },
        save = { it.toString() },
    )

    val swipeUpGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("swipe_up_gesture_handler"),
        defaultValue = GestureHandlerConfig.OpenAppDrawer,
    )

    /** Swipe down gesture handler
     *
     * Important: It is imperative swipe down gesture handler only passed over to or handled by the native touch controller at [com.android.launcher3.uioverrides.touchcontrollers.StatusBarTouchController]
     *
     * This is needed for ease of touch slop implementation and smooth notifications panel pulling for rooted device via SystemUI Proxy.
     * */
    val swipeDownGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("swipe_down_gesture_handler"),
        defaultValue = GestureHandlerConfig.OpenNotifications,
    )

    val twoFingerSwipeUpGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("two_finger_swipe_up_gesture_handler"),
        defaultValue = GestureHandlerConfig.NoOp,
    )

    val twoFingerSwipeDownGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("two_finger_swipe_down_gesture_handler"),
        defaultValue = GestureHandlerConfig.OpenQuickSettings,
    )

    val homePressGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("home_press_gesture_handler"),
        defaultValue = GestureHandlerConfig.NoOp,
    )

    val backPressGestureHandler = serializablePreference<GestureHandlerConfig>(
        key = stringPreferencesKey("back_press_gesture_handler"),
        defaultValue = GestureHandlerConfig.NoOp,
    )

    val autoUpdaterNightly = preference(
        key = booleanPreferencesKey(name = "enable_nightly_auto_updater"),
        defaultValue = if (BuildConfig.APPLICATION_ID.contains("nightly")) {
            context.resources.getBoolean(R.bool.config_default_enable_nightly_auto_updater)
        } else {
            false
        },
    )

    private inline fun <reified T> serializablePreference(
        key: Preferences.Key<String>,
        defaultValue: T,
    ) = preference(
        key = key,
        defaultValue = defaultValue,
        parse = { value ->
            runCatching { kotlinxJson.decodeFromString<T>(value) }.getOrDefault(defaultValue)
        },
        save = kotlinxJson::encodeToString,
    )

    init {
        preferencesDataStore.data
            .onEach { cachedPreferences = it }
            .launchIn(scope)

        initializeIconShape(iconShape.firstCached(this))
        // NDShades: each preference flow emits again on every DataStore write, e.g. an icon
        // gesture. Repeats are dropped before the current value is skipped; the other way round,
        // the first write after start went through as a change and recreated the launcher.
        iconShape.get()
            .distinctUntilChanged()
            .drop(1)
            .onEach { shape ->
                initializeIconShape(shape)
                L3ThemeManager.INSTANCE.get(context)
                LauncherAppState.getInstance(context).model.reloadIfActive()
            }
            .launchIn(scope)

        hotseatMode.get()
            .distinctUntilChanged()
            .drop(1) // NDShades: after distinctUntilChanged, see iconShape
            .onEach { reloadHelper.restart() }
            .launchIn(scope)

        isHotseatEnabled.get()
            .distinctUntilChanged()
            .drop(1) // NDShades: after distinctUntilChanged, see iconShape
            .onEach {
                reloadHelper.recreate()
                reloadHelper.reloadGrid()
            }
            .launchIn(scope)

        hotseatQsbProvider.get()
            .distinctUntilChanged()
            .drop(1) // NDShades: after distinctUntilChanged, see iconShape
            .onEach { reloadHelper.recreate() }
            .launchIn(scope)

        enableLabelInDock.get()
            .distinctUntilChanged()
            .drop(1) // NDShades: after distinctUntilChanged, see iconShape
            .onEach { reloadHelper.reloadGrid() }
            .launchIn(scope)

        // NDShades: dock search bar above the dock icons
        dockSearchBarAboveIcons.get()
            .distinctUntilChanged()
            .drop(1)
            .onEach { reloadHelper.reloadGrid() }
            .launchIn(scope)
    }

    // NDShades: the app gesture functions below now go through the icon key ones, so pinned
    // shortcuts and folders can have gestures too
    suspend fun setGestureForApp(
        key: ComponentKey,
        gestureType: GestureType,
        gesture: GestureHandlerConfig,
    ) = setGestureForIcon(Converters().fromComponentKey(key)!!, gestureType, gesture)

    fun getGestureForApp(key: ComponentKey, gestureType: GestureType): Flow<GestureHandlerConfig> =
        getGestureForIcon(Converters().fromComponentKey(key)!!, gestureType)

    fun getGestureForAppCached(key: ComponentKey, gestureType: GestureType): GestureHandlerConfig =
        getGestureForIconCached(Converters().fromComponentKey(key)!!, gestureType)

    /**
     * NDShades: Icon gestures are stored per icon key: an app's [ComponentKey] string, or
     * [app.lawnchair.gestures.IconGestureKeys.forShortcut] for a pinned shortcut.
     */
    suspend fun setGestureForIcon(
        iconKey: String,
        gestureType: GestureType,
        gesture: GestureHandlerConfig,
    ) {
        val key = stringPreferencesKey("$iconKey:${gestureType.name}")
        preferencesDataStore.edit { prefs ->
            prefs[key] = kotlinxJson.encodeToString(gesture)
        }
    }

    // NDShades: gesture lookups by icon key
    fun getGestureForIcon(iconKey: String, gestureType: GestureType): Flow<GestureHandlerConfig> {
        val key = stringPreferencesKey("$iconKey:${gestureType.name}")
        return preferencesDataStore.data.map { prefs -> decodeGesture(prefs[key]) }
    }

    fun getGestureForIconCached(iconKey: String, gestureType: GestureType): GestureHandlerConfig {
        val key = stringPreferencesKey("$iconKey:${gestureType.name}")
        return decodeGesture(getCachedPreferences()[key])
    }

    /** NDShades: Copies all swipe gestures of one icon to another, replacing what the other one had. */
    suspend fun copyGesturesForIcon(fromIconKey: String, toIconKey: String) {
        preferencesDataStore.edit { prefs ->
            GestureType.entries.forEach { type ->
                val value = prefs[stringPreferencesKey("$fromIconKey:${type.name}")]
                val toKey = stringPreferencesKey("$toIconKey:${type.name}")
                if (value != null) prefs[toKey] = value else prefs.remove(toKey)
            }
        }
    }

    /** NDShades: Removes the swipe gestures of every icon whose key [matches]. */
    suspend fun removeGesturesForIcons(matches: (iconKey: String) -> Boolean) {
        val suffixes = GestureType.entries.map { ":${it.name}" }
        preferencesDataStore.edit { prefs ->
            prefs.asMap().keys
                .filter { key ->
                    val suffix = suffixes.firstOrNull { key.name.endsWith(it) } ?: return@filter false
                    matches(key.name.removeSuffix(suffix))
                }
                .forEach { prefs.remove(it) }
        }
    }

    // NDShades: shared by the gesture getters above
    private fun decodeGesture(value: String?): GestureHandlerConfig = value?.let {
        runCatching { kotlinxJson.decodeFromString<GestureHandlerConfig>(it) }
            .getOrDefault(GestureHandlerConfig.NoOp)
    } ?: GestureHandlerConfig.NoOp

    private fun initializeIconShape(shape: IconShape) {
        CustomAdaptiveIconDrawable.sInitialized = true
        CustomAdaptiveIconDrawable.sMaskId = shape.getHashString()
        CustomAdaptiveIconDrawable.sMask = shape.getMaskPath()
    }

    override fun close() {
        scope.cancel()
    }

    // NDShades: a copy saved before live information was turned off is ignored too
    private fun getRemoteDefault(key: String): String? = liveInformationManager.liveInformation
        .firstBlocking()
        .features[key]
        .takeIf { liveInformationManager.enabled.firstBlocking() }
        .also { value ->
            if (value == null) {
                Log.d(TAG, "getRemoteDefault: $key -> no remote default")
            } else {
                Log.d(TAG, "getRemoteDefault: $key -> $value")
            }
        }

    companion object {
        private val Context.preferencesDataStore by preferencesDataStore(
            name = "preferences",
            produceMigrations = { listOf(SharedPreferencesMigration(context = it).produceMigration()) },
        )

        @JvmField
        val INSTANCE = DaggerSingletonObject(LauncherAppComponent::getPreferenceManager2)

        @JvmStatic
        fun getInstance(context: Context) = INSTANCE.get(context)!!

        private const val TAG = "PreferenceManager2"
    }
}

@Composable
fun preferenceManager2() = PreferenceManager2.getInstance(LocalContext.current)
