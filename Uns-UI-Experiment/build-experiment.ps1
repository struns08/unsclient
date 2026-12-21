$ErrorActionPreference = 'Stop'
$project = $PSScriptRoot
$java = Get-ChildItem -LiteralPath (Join-Path $project '.tools\jdk') -Directory | Select-Object -First 1
if (-not $java) { throw 'The bundled JDK was not found.' }
$env:JAVA_HOME = $java.FullName
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
Push-Location -LiteralPath $project
try {
    & (Join-Path $project '.tools\gradle-9.6.0\bin\gradle.bat') build --no-daemon --offline
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE." }
} finally {
    Pop-Location
}
