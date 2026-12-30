param([string]$GradleHome = $env:GRADLE_HOME, [switch]$Offline)
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
if ($GradleHome) {
    $gradle = Join-Path $GradleHome 'bin\gradle.bat'
    if (!(Test-Path $gradle)) { throw 'Gradle 9.3.1 installation not found.' }
} else {
    $gradle = Get-Command gradle.bat -ErrorAction Stop | Select-Object -ExpandProperty Source
}
$version = & $gradle --version | Out-String
if ($LASTEXITCODE -ne 0 -or $version -notmatch 'Gradle 9\.3\.1\b') { throw 'Use Gradle 9.3.1.' }
$arguments = @(':app:compileDebugKotlin', ':app:testDebugUnitTest', ':app:lintDebug', '--no-daemon', '--stacktrace')
if ($Offline) { $arguments += '--offline' }
& $gradle @arguments
exit $LASTEXITCODE
