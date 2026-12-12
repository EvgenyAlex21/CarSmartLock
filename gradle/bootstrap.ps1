param(
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs
)

$ErrorActionPreference = 'Stop'
$GradleVersion = '9.4.1'
$CacheRoot = Join-Path $env:LOCALAPPDATA 'CarSmartLock\gradle-bootstrap'
$DistributionDir = Join-Path $CacheRoot "gradle-$GradleVersion"
$GradleExe = Join-Path $DistributionDir 'bin\gradle.bat'

if (-not (Test-Path $GradleExe)) {
    New-Item -ItemType Directory -Force -Path $CacheRoot | Out-Null
    $Archive = Join-Path $CacheRoot "gradle-$GradleVersion-bin.zip"
    $ArchiveUrl = "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip"
    $ChecksumUrl = "$ArchiveUrl.sha256"

    Write-Host "Downloading Gradle $GradleVersion from the official Gradle distribution service..."
    Invoke-WebRequest -Uri $ArchiveUrl -OutFile $Archive
    $ExpectedHash = (Invoke-WebRequest -Uri $ChecksumUrl).Content.Trim().Split(' ')[0].ToLowerInvariant()
    $ActualHash = (Get-FileHash -Path $Archive -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($ExpectedHash -ne $ActualHash) {
        Remove-Item -Force $Archive -ErrorAction SilentlyContinue
        throw 'Gradle distribution checksum mismatch. The archive was not installed.'
    }

    Expand-Archive -Path $Archive -DestinationPath $CacheRoot -Force
    Remove-Item -Force $Archive
}

& $GradleExe @GradleArgs
exit $LASTEXITCODE
