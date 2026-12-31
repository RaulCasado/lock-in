package com.raul.lockin.ui.common

import java.text.Normalizer
import java.util.Locale

private val MARKS = Regex("\\p{M}+")

internal fun normalizeForSearch(value: String) = Normalizer.normalize(value, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

internal fun matchesAppQuery(label: String, query: String): Boolean = normalizeForSearch(label).contains(normalizeForSearch(query.trim()))
