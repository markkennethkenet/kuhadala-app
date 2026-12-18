package ph.kuhadala.app.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MANILA: ZoneId = ZoneId.of("Asia/Manila")
private val TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val DATE_TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
private val FULL = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.US)

/** Formats integer centavos as pesos, e.g. 123450 -> "₱1,234.50". Integer math only. */
fun formatPeso(centavos: Long): String {
    val negative = centavos < 0
    val abs = kotlin.math.abs(centavos)
    val whole = String.format(Locale.US, "%,d", abs / 100)
    val cents = (abs % 100).toString().padStart(2, '0')
    return (if (negative) "-" else "") + "₱$whole.$cents"
}

fun formatPeso(centavos: Int): String = formatPeso(centavos.toLong())

/**
 * Parses a peso amount typed by a user ("85", "85.5", "1,250.00") into centavos.
 * Returns null for anything that is not a positive amount with at most 2 decimals.
 */
fun parsePesoToCentavos(input: String): Int? {
    val cleaned = input.replace(",", "").replace("₱", "").trim()
    if (cleaned.isEmpty() || !cleaned.matches(Regex("""\d{1,6}(\.\d{1,2})?"""))) return null
    val centavos = BigDecimal(cleaned).setScale(2, RoundingMode.UNNECESSARY).movePointRight(2)
    return centavos.intValueExact().takeIf { it > 0 }
}

/** Centavos back to an editable amount string, e.g. 8550 -> "85.50". */
fun centavosToInput(centavos: Int): String = BigDecimal(centavos).movePointLeft(2).setScale(2).toPlainString()

private fun parse(iso: String?): Instant? = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }

/** "3:15 PM" today, otherwise "Dec 18, 3:15 PM". */
fun formatTimestamp(iso: String?): String {
    val instant = parse(iso) ?: return ""
    val local = instant.atZone(MANILA)
    return if (local.toLocalDate() == LocalDate.now(MANILA)) "Today, ${TIME.format(local)}" else DATE_TIME.format(local)
}

fun formatFullTimestamp(iso: String?): String = parse(iso)?.atZone(MANILA)?.let(FULL::format) ?: ""

/** "just now", "5 min ago", "2 h ago", else the date. */
fun formatRelative(iso: String?): String {
    val instant = parse(iso) ?: return ""
    val minutes = (System.currentTimeMillis() - instant.toEpochMilli()) / 60_000
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 24 * 60 -> "${minutes / 60} h ago"
        else -> formatTimestamp(iso)
    }
}

/** Local mobile format used by the backend: 09XXXXXXXXX. */
fun isValidPhMobile(value: String): Boolean {
    var digits = value.replace(Regex("""[\s\-()]"""), "")
    if (digits.startsWith("+63")) digits = "0" + digits.drop(3)
    else if (digits.startsWith("63") && digits.length == 12) digits = "0" + digits.drop(2)
    return digits.matches(Regex("""09\d{9}"""))
}

fun isValidEmail(value: String): Boolean = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""").matches(value.trim())
