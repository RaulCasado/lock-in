package com.raul.lockin.core.data.export

// Spreadsheet apps evaluate cells starting with these characters as formulas.
private val FORMULA_PREFIXES = setOf('=', '+', '-', '@')

fun escapeCsv(value: String): String {
    val safe = if (value.firstOrNull() in FORMULA_PREFIXES) "'$value" else value
    val requiresQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (requiresQuotes) "\"${safe.replace("\"", "\"\"")}\"" else safe
}
