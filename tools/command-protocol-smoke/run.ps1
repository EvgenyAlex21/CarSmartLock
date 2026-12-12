$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$Out = Join-Path $env:TEMP "carsmartlock-command-protocol-smoke.jar"
kotlinc `
  (Join-Path $Root "app/src/main/java/com/carsmartlock/data/source/starline/StarLineCommandProtocol.kt") `
  (Join-Path $Root "app/src/main/java/com/carsmartlock/data/source/starline/StarLineObservedActionCatalog.kt") `
  (Join-Path $PSScriptRoot "CommandProtocolSmoke.kt") `
  (Join-Path $PSScriptRoot "ObservedCatalogSmoke.kt") `
  -include-runtime -d $Out
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
java -cp $Out CommandProtocolSmokeKt
java -cp $Out ObservedCatalogSmokeKt
