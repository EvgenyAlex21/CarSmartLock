package com.carsmartlock.security

                                                                                    
object AppPinPolicy {
    private val commonPins = setOf(
        "123456", "654321", "000000", "111111", "222222", "333333",
        "444444", "555555", "666666", "777777", "888888", "999999",
        "112233", "123123", "121212", "987654"
    )

    fun validationError(value: String): String? {
        if (value.length != 6 || value.any { !it.isDigit() }) {
            return "PIN должен содержать 6 цифр"
        }
        if (value.toSet().size == 1) {
            return "Нельзя использовать шесть одинаковых цифр"
        }

        val digits = value.map { it.digitToInt() }
        val ascending = digits.zipWithNext().all { (a, b) -> (a + 1) % 10 == b }
        val descending = digits.zipWithNext().all { (a, b) -> (a + 9) % 10 == b }
        if (ascending || descending) {
            return "Слишком простая последовательность цифр"
        }
        if (value in commonPins) {
            return "Слишком распространённый PIN-код"
        }
        if (value.take(2).repeat(3) == value || value.take(3).repeat(2) == value) {
            return "Не используй повторяющийся шаблон цифр"
        }
        return null
    }

    fun isValid(value: String): Boolean = validationError(value) == null
}
