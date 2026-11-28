package com.yieldzero.prototype.model

import androidx.compose.runtime.compositionLocalOf
import com.yieldzero.prototype.gatea.domain.isSystem24HourFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TimeFormatPreference(val storageValue: String) {
    H12("12H"),
    H24("24H");

    companion object {
        fun fromStorage(raw: String?): TimeFormatPreference? {
            return when (raw?.trim()?.uppercase()) {
                "12H", "12" -> H12
                "24H", "24" -> H24
                else -> null
            }
        }
    }
}

data class AppSettingsState(
    val savedTimeFormat: TimeFormatPreference? = null,
    val systemIs24Hour: Boolean = true,
    val firstDayOfWeek: Int = DEFAULT_FIRST_DAY_OF_WEEK
) {
    val is24Hour: Boolean
        get() = savedTimeFormat?.let { it == TimeFormatPreference.H24 } ?: systemIs24Hour

    companion object {
        const val PREF_TIME_FORMAT = "pref_time_format"
        const val PREF_FIRST_DAY_OF_WEEK = "pref_first_day_of_week"
        const val DEFAULT_FIRST_DAY_OF_WEEK = 1 // Monday (ISO-8601)

        fun defaultForCurrentLocale(): AppSettingsState = AppSettingsState(
            savedTimeFormat = null,
            systemIs24Hour = isSystem24HourFormat(),
            firstDayOfWeek = DEFAULT_FIRST_DAY_OF_WEEK
        )
    }
}

/**
 * Fallback observable preferences holder for headless previews/tests running without DatabaseService.
 */
object FallbackAppSettingsStore {
    private val _state = MutableStateFlow(AppSettingsState.defaultForCurrentLocale())
    val state: StateFlow<AppSettingsState> = _state.asStateFlow()

    fun setTimeFormat(format: TimeFormatPreference) {
        _state.value = _state.value.copy(savedTimeFormat = format)
    }

    fun setFirstDayOfWeek(dayOfWeek: Int) {
        val clamped = if (dayOfWeek in 1..7) dayOfWeek else AppSettingsState.DEFAULT_FIRST_DAY_OF_WEEK
        _state.value = _state.value.copy(firstDayOfWeek = clamped)
    }

    fun refreshSystemLocaleDefault() {
        _state.value = _state.value.copy(systemIs24Hour = isSystem24HourFormat())
    }
}

val LocalAppSettings = compositionLocalOf { AppSettingsState.defaultForCurrentLocale() }
