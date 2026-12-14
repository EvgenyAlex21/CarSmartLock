package com.carsmartlock.ui

import java.util.Locale

private val TENET_MODEL_CODE_PATTERN = Regex(
    """(?:^|[^A-Z0-9])(T\d{1,2})(?=$|[^A-Z0-9])""",
    RegexOption.IGNORE_CASE
)

/** Extracts a TENET model code supplied by the official garage description, e.g. "T7 1.6T". */
fun tenetModelCodeFromGarageDescription(description: String?): String? =
    TENET_MODEL_CODE_PATTERN.find(description.orEmpty())
        ?.groupValues
        ?.getOrNull(1)
        ?.uppercase(Locale.ROOT)

/** Does not assume T7 when the garage response does not contain a recognizable model code. */
fun tenetDisplayNameFromGarageDescription(description: String?): String =
    tenetModelCodeFromGarageDescription(description)?.let { "TENET $it" } ?: "TENET"
