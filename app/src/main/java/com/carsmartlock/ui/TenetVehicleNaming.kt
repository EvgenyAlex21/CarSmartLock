package com.carsmartlock.ui

import java.util.Locale

private val TENET_MODEL_CODE_PATTERN = Regex(
    """(?:^|[^A-Z0-9])(T\d{1,2}L?|A8)(?=$|[^A-Z0-9])""",
    RegexOption.IGNORE_CASE
)

fun tenetModelCodeFromGarageDescription(description: String?): String? =
    TENET_MODEL_CODE_PATTERN.find(description.orEmpty())
        ?.groupValues
        ?.getOrNull(1)
        ?.uppercase(Locale.ROOT)

fun tenetDisplayNameFromGarageDescription(description: String?): String =
    tenetModelCodeFromGarageDescription(description)?.let { "TENET $it" } ?: "TENET"
