$ErrorActionPreference = 'Stop'
$projectRoot = Resolve-Path (Join-Path $PSScriptRoot '../..')
$kotlinSources = @(
    (Join-Path $projectRoot 'app/src/main/java/com/carsmartlock/data/source/starline/StarLinePendingCommandGuard.kt'),
    (Join-Path $PSScriptRoot 'CommandGuardSmoke.kt')
)
$output = Join-Path $env:TEMP 'carsmartlock-starline-command-guard-smoke.jar'
& kotlinc @kotlinSources -include-runtime -d $output
if ($LASTEXITCODE -ne 0) { throw 'Kotlin command-guard smoke compilation failed.' }
& java -jar $output
if ($LASTEXITCODE -ne 0) { throw 'StarLine command-guard smoke test failed.' }
