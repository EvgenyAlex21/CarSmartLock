from pathlib import Path

root = Path(__file__).resolve().parents[2]
main_path = root / "app/src/main/java/com/carsmartlock/MainActivity.kt"
build_path = root / "app/build.gradle.kts"
main = main_path.read_text(encoding="utf-8")
build = build_path.read_text(encoding="utf-8")

assert "import androidx.compose.foundation.clickable" in main
metric_start = main.index("private fun MetricCard(")
metric_end = main.index("@Composable", metric_start + 10)
metric = main[metric_start:metric_end]
assert "Modifier.clickable(onClick = onClick)" in metric

screen_start = main.index("private fun StarLineControlScreen(")
screen_end = main.index("private fun ReadinessLine(", screen_start)
screen = main[screen_start:screen_end]
assert "if (showTimedStartDialog)" in screen
assert screen.index("if (showTimedStartDialog)") < screen.rfind("\n}")
assert "AlertDialog(" in screen
assert build.count('versionCode = 46') == 1
assert build.count('versionName = "0.9.15"') == 1
print("OK: clickable import and MetricCard modifier")
print("OK: timed-start dialog stays inside StarLineControlScreen")
print("OK: release version 0.9.15 / code 46")
print("CARSMARTLOCK_0_9_15_COMPILEFIX_SMOKE_OK")
