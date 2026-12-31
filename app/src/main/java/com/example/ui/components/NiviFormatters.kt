package com.example.ui.components

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object NiviFormatters {
  private val mxnFormatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX")).apply {
    maximumFractionDigits = 0
    minimumFractionDigits = 0
  }

  fun formatCurrency(amount: Double): String {
    val rounded = amount.roundToInt()
    return "$${mxnFormatter.format(rounded)}"
  }

  fun formatCurrencyDecimal(amount: Double): String {
    return "$${"%.2f".format(Locale.US, amount)}"
  }

  fun formatDurationHms(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
      "%02d:%02d:%02d".format(Locale.US, h, m, s)
    } else {
      "%02d:%02d".format(Locale.US, m, s)
    }
  }

  fun formatDurationAlwaysHms(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return "%02d:%02d:%02d".format(Locale.US, h, m, s)
  }

  /**
   * Formatea una cuenta regresiva con signo negativo cuando se excede el tiempo estimado (ej. "-01:15").
   */
  fun formatCountdownSigned(remainingMs: Long): String {
    val isOvertime = remainingMs < 0L
    val absSec = abs(remainingMs) / 1000L
    val m = absSec / 60L
    val s = absSec % 60L
    val formatted = "%02d:%02d".format(Locale.US, m, s)
    return if (isOvertime) "-$formatted" else formatted
  }

  fun formatMinuteOfDay(minuteOfDay: Int): String {
    val clamped = ((minuteOfDay % 1440) + 1440) % 1440
    val h = clamped / 60
    val m = clamped % 60
    return "%02d:%02d".format(Locale.US, h, m)
  }

  fun formatClockTime(ms: Long): String {
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
  }
}
