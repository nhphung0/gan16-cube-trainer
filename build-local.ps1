$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if (Test-Path -LiteralPath '.tools/jdk-files') {
        $env:JAVA_HOME = (Get-ChildItem '.tools/jdk-files' -Directory | Select-Object -First 1).FullName
    }
    if (Test-Path -LiteralPath '.tools/sdk') {
        $env:ANDROID_HOME = (Resolve-Path '.tools/sdk').Path
    }
    & .\gradlew.bat assembleDebug testDebugUnitTest
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed' }
} finally {
    Pop-Location
}
