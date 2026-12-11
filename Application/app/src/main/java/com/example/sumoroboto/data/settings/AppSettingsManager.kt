package com.example.sumoroboto.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.example.sumoroboto.ui.components.GraphMetric
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppSettingsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("sumo_roboto_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _accentColor = MutableStateFlow(loadAccentColor())
    val accentColor: StateFlow<AppAccentColor> = _accentColor.asStateFlow()

    private val _robotName = MutableStateFlow(loadRobotName())
    val robotName: StateFlow<String> = _robotName.asStateFlow()

    private val _hasNamedRobot = MutableStateFlow(loadHasNamedRobot())
    val hasNamedRobot: StateFlow<Boolean> = _hasNamedRobot.asStateFlow()

    private val _defaultGraphMetric = MutableStateFlow(loadDefaultGraphMetric())
    val defaultGraphMetric: StateFlow<GraphMetric> = _defaultGraphMetric.asStateFlow()

    private val _defaultSessionType = MutableStateFlow(loadDefaultSessionType())
    val defaultSessionType: StateFlow<String> = _defaultSessionType.asStateFlow()

    private fun loadThemeMode(): AppThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, AppThemeMode.DARK.name) ?: AppThemeMode.DARK.name
        return try {
            AppThemeMode.valueOf(name)
        } catch (_: Exception) {
            AppThemeMode.DARK
        }
    }

    private fun loadAccentColor(): AppAccentColor {
        val name = prefs.getString(KEY_ACCENT_COLOR, AppAccentColor.CYAN.name) ?: AppAccentColor.CYAN.name
        return try {
            AppAccentColor.valueOf(name)
        } catch (_: Exception) {
            AppAccentColor.CYAN
        }
    }

    private fun loadRobotName(): String {
        return prefs.getString(KEY_ROBOT_NAME, "Mini Sumo") ?: "Mini Sumo"
    }

    private fun loadHasNamedRobot(): Boolean {
        return prefs.getBoolean(KEY_HAS_NAMED_ROBOT, false)
    }

    private fun loadDefaultGraphMetric(): GraphMetric {
        val name = prefs.getString(KEY_DEFAULT_METRIC, GraphMetric.BATTERY.name) ?: GraphMetric.BATTERY.name
        return try {
            GraphMetric.valueOf(name)
        } catch (_: Exception) {
            GraphMetric.BATTERY
        }
    }

    private fun loadDefaultSessionType(): String {
        val saved = prefs.getString(KEY_DEFAULT_SESSION_TYPE, "MATCH") ?: "MATCH"
        return if (saved == "FREE_ROAM") "FREE_ROAM" else "MATCH"
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setAccentColor(color: AppAccentColor) {
        prefs.edit().putString(KEY_ACCENT_COLOR, color.name).apply()
        _accentColor.value = color
    }

    fun setRobotName(name: String) {
        val cleanName = name.trim().ifEmpty { "Mini Sumo" }
        prefs.edit()
            .putString(KEY_ROBOT_NAME, cleanName)
            .putBoolean(KEY_HAS_NAMED_ROBOT, true)
            .apply()
        _robotName.value = cleanName
        _hasNamedRobot.value = true
    }

    fun setDefaultGraphMetric(metric: GraphMetric) {
        prefs.edit().putString(KEY_DEFAULT_METRIC, metric.name).apply()
        _defaultGraphMetric.value = metric
    }

    fun setDefaultSessionType(sessionType: String) {
        val normalized = if (sessionType == "FREE_ROAM") "FREE_ROAM" else "MATCH"
        prefs.edit().putString(KEY_DEFAULT_SESSION_TYPE, normalized).apply()
        _defaultSessionType.value = normalized
    }

    fun resetToDefaults() {
        prefs.edit()
            .putString(KEY_THEME_MODE, AppThemeMode.DARK.name)
            .putString(KEY_ACCENT_COLOR, AppAccentColor.CYAN.name)
            .putString(KEY_ROBOT_NAME, "Mini Sumo")
            .putBoolean(KEY_HAS_NAMED_ROBOT, false)
            .putString(KEY_DEFAULT_METRIC, GraphMetric.BATTERY.name)
            .putString(KEY_DEFAULT_SESSION_TYPE, "MATCH")
            .apply()
        _themeMode.value = AppThemeMode.DARK
        _accentColor.value = AppAccentColor.CYAN
        _robotName.value = "Mini Sumo"
        _hasNamedRobot.value = false
        _defaultGraphMetric.value = GraphMetric.BATTERY
        _defaultSessionType.value = "MATCH"
    }

    companion object {
        private const val KEY_THEME_MODE = "pref_theme_mode"
        private const val KEY_ACCENT_COLOR = "pref_accent_color"
        private const val KEY_ROBOT_NAME = "pref_robot_name"
        private const val KEY_HAS_NAMED_ROBOT = "pref_has_named_robot"
        private const val KEY_DEFAULT_METRIC = "pref_default_metric"
        private const val KEY_DEFAULT_SESSION_TYPE = "pref_default_session_type"
    }
}
