$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$Out = Join-Path $env:TEMP "novadrive-command-protocol-smoke.jar"
kotlinc `
  (Join-Path $Root "app/src/main/java/com/novadrive/data/source/starline/StarLineCommandProtocol.kt") `
  (Join-Path $Root "app/src/main/java/com/novadrive/data/source/starline/StarLineObservedActionCatalog.kt") `
  (Join-Path $PSScriptRoot "CommandProtocolSmoke.kt") `
  (Join-Path $PSScriptRoot "ObservedCatalogSmoke.kt") `
  -include-runtime -d $Out
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
java -cp $Out CommandProtocolSmokeKt
java -cp $Out ObservedCatalogSmokeKt
