import com.carsmartlock.data.source.starline.StarLineObservedActionCatalog

fun main() {
    val actions = StarLineObservedActionCatalog.actions
    check(actions.size == StarLineObservedActionCatalog.SCREENSHOT_ACTION_COUNT)
    check(actions.map { it.title }.distinct().size == actions.size)
    check(actions.count { it.apiAlias != null } == 19)
    check(actions.count { it.apiAlias == null } == 5)
    println("STARLINE_OBSERVED_CATALOG_24_SMOKE_OK")
}
