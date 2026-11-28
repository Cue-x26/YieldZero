package com.yieldzero.prototype.gatea.domain

import android.text.format.DateFormat
import com.yieldzero.design.preview.MainActivity
import com.yieldzero.prototype.notification.NotificationContextHolder
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

actual fun currentTimeMillis(): Long = System.currentTimeMillis()
actual fun generateId(): String = UUID.randomUUID().toString()
actual fun getPlatformName(): String = "Android API ${android.os.Build.VERSION.SDK_INT}"
actual fun isDesktop(): Boolean = false

actual fun isSystem24HourFormat(): Boolean {
    val ctx = MainActivity.appContext ?: NotificationContextHolder.get()
    if (ctx != null) {
        return try {
            DateFormat.is24HourFormat(ctx)
        } catch (_: Throwable) {
            detectLocale24HourFormat()
        }
    }
    return detectLocale24HourFormat()
}

private fun detectLocale24HourFormat(): Boolean {
    return try {
        val locale = Locale.getDefault(Locale.Category.FORMAT)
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
