import com.carsmartlock.security.AppPinPolicy

fun main() {
    val accepted = listOf("482951", "731804", "205974")
    val rejected = listOf("123456", "654321", "000000", "111111", "121212", "123123", "112233", "987654")
    accepted.forEach { check(AppPinPolicy.isValid(it)) { "Unexpectedly rejected $it" } }
    rejected.forEach { check(!AppPinPolicy.isValid(it)) { "Unexpectedly accepted $it" } }
    check(AppPinPolicy.validationError("12345") != null)
    check(AppPinPolicy.validationError("123456") != null)
    println("${accepted.size + rejected.size + 2} PIN policy cases passed")
}
