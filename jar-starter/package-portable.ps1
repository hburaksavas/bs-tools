param([switch]$UiTest)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    if ($env:OS -ne 'Windows_NT') { throw 'Bu paket Windows üzerinde oluşturulmalıdır.' }
    $jdkJava = (Get-Command javac.exe -ErrorAction Stop).Source
    $jdkRoot = Split-Path (Split-Path $jdkJava -Parent) -Parent
    $jlinkPath = Join-Path $jdkRoot 'bin/jlink.exe'
    if (-not (Test-Path -LiteralPath $jlinkPath)) { throw 'JDK içinde jlink bulunamadı.' }
    & "$PSScriptRoot/build.ps1" -UiTest:$UiTest -OutputJar build/jar-starter-portable.jar
    $releaseName = 'JarStarter-' + (Get-Date -Format 'yyyyMMdd-HHmmssfff')
    $releaseRoot = Join-Path $PSScriptRoot "build/releases/$releaseName"
    New-Item -ItemType Directory -Path $releaseRoot | Out-Null
    $runtimePath = Join-Path $releaseRoot 'runtime'
    # Keep Java launchers and all available JDK modules for launching arbitrary user JARs.
    & $jlinkPath --module-path (Join-Path $jdkRoot 'jmods') --add-modules ALL-MODULE-PATH --strip-debug --no-header-files --no-man-pages --compress=2 --output $runtimePath
    if ($LASTEXITCODE -ne 0) { throw 'Runtime oluşturulamadı.' }
    Copy-Item -LiteralPath build/jar-starter-portable.jar -Destination (Join-Path $releaseRoot 'jar-starter.jar')
    Copy-Item -LiteralPath apps -Destination (Join-Path $releaseRoot 'apps') -Recurse
    # Explicit CRLF and ASCII for Windows cmd.exe, independent of checkout line endings.
    $launcherText = (Get-Content -LiteralPath start.bat) -join "`r`n"
    [IO.File]::WriteAllText((Join-Path $releaseRoot 'start.bat'), $launcherText + "`r`n", [Text.Encoding]::ASCII)
    $runtimeJava = Join-Path $runtimePath 'bin/java.exe'
    if (-not (Test-Path -LiteralPath (Join-Path $runtimePath 'bin/javaw.exe'))) { throw 'Runtime javaw.exe içermiyor.' }
    & $runtimeJava -cp "build/classes$([IO.Path]::PathSeparator)build/test-classes" com.brsvs.jarstarter.JarSupportTest
    if ($LASTEXITCODE -ne 0) { throw 'Paket runtime testi başarısız.' }
    if ($UiTest) {
        & $runtimeJava -cp "build/classes$([IO.Path]::PathSeparator)build/test-classes" com.brsvs.jarstarter.WorkspaceTest
        if ($LASTEXITCODE -ne 0) { throw 'Paket runtime arayüz testi başarısız.' }
    }
    $zipPath = $releaseRoot + '.zip'
    Compress-Archive -Path "$releaseRoot/*" -DestinationPath $zipPath -CompressionLevel Optimal
    Write-Host "Taşınabilir klasör: $releaseRoot"
    Write-Host "Dağıtım ZIP: $zipPath"
} finally { Pop-Location }
