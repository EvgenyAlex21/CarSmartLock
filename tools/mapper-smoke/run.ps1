$ErrorActionPreference = 'Stop'
$projectRoot = Resolve-Path (Join-Path $PSScriptRoot '../..')
$kotlinSources = @(
    (Join-Path $PSScriptRoot 'stubs/org/json/Json.kt'),
    (Join-Path $projectRoot 'app/src/main/java/com/carsmartlock/data/model/VehicleModels.kt'),
    (Join-Path $projectRoot 'app/src/main/java/com/carsmartlock/data/source/VehicleConnector.kt'),
    (Join-Path $projectRoot 'app/src/main/java/com/carsmartlock/data/source/starline/StarLineConnector.kt'),
    (Join-Path $projectRoot 'app/src/main/java/com/carsmartlock/data/source/starline/StarLinePayloadMapper.kt'),
    (Join-Path $projectRoot 'app/src/main/java/com/carsmartlock/data/history/VehicleHistoryEvent.kt'),
    (Join-Path $PSScriptRoot 'StarLineMapperSmoke.kt')
)
$output = Join-Path $env:TEMP 'carsmartlock-starline-mapper-history-smoke.jar'
& kotlinc @kotlinSources -include-runtime -d $output
if ($LASTEXITCODE -ne 0) { throw 'Kotlin mapper/history smoke compilation failed.' }
& java -jar $output
if ($LASTEXITCODE -ne 0) { throw 'StarLine mapper/history smoke test failed.' }
