package com.yieldzero.prototype.gatea.domain

import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
actual fun generateId(): String = UUID.randomUUID().toString()
actual fun getPlatformName(): String = "Linux Desktop (${System.getProperty("os.name")} ${System.getProperty("os.arch")})"
actual fun isDesktop(): Boolean = true

actual fun isSystem24HourFormat(): Boolean {
    return try {
        val envLcTime = System.getenv("LC_TIME")?.takeIf { it.isNotBlank() }
        val locale = if (envLcTime != null && !envLcTime.startsWith("C", ignoreCase = true) && !envLcTime.startsWith("POSIX", ignoreCase = true)) {
            val clean = envLcTime.substringBefore('.').substringBefore('@').replace('_', '-')
            Locale.forLanguageTag(clean).takeIf { it.language.isNotBlank() } ?: Locale.getDefault(Locale.Category.FORMAT)
        } else {
            Locale.getDefault(Locale.Category.FORMAT)
        }
        val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
            null,
            FormatStyle.SHORT,
            IsoChronology.INSTANCE,
            locale
        )
        pattern.contains('H') || pattern.contains('k')
    } catch (_: Throwable) {
        true
    }
}
