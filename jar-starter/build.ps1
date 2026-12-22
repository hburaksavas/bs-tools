param([switch]$UiTest, [string]$OutputJar = 'build/jar-starter.jar')
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    New-Item -ItemType Directory -Force build/classes, build/test-classes | Out-Null
    $sources = @(Get-ChildItem src/main/java -Recurse -Filter *.java | ForEach-Object FullName)
    & javac -encoding UTF-8 --release 17 -d build/classes @sources
    if ($LASTEXITCODE -ne 0) { throw 'Derleme başarısız.' }
    if (Test-Path -LiteralPath src/main/resources) { Copy-Item -Path src/main/resources/* -Destination build/classes -Recurse -Force }
    $tests = @(Get-ChildItem src/test/java -Recurse -Filter *.java | ForEach-Object FullName)
    & javac -encoding UTF-8 --release 17 -cp build/classes -d build/test-classes @tests
    if ($LASTEXITCODE -ne 0) { throw 'Test derlemesi başarısız.' }
    & java -cp "build/classes$([IO.Path]::PathSeparator)build/test-classes" com.brsvs.jarstarter.JarSupportTest
    if ($LASTEXITCODE -ne 0) { throw 'Testler başarısız.' }
    & java -cp "build/classes$([IO.Path]::PathSeparator)build/test-classes" com.brsvs.jarstarter.JvmProcessesTest
    if ($LASTEXITCODE -ne 0) { throw 'JVM süreç testi başarısız.' }
    & java -cp "build/classes$([IO.Path]::PathSeparator)build/test-classes" com.brsvs.jarstarter.PackagedAppsTest
    if ($LASTEXITCODE -ne 0) { throw 'Apps tarama testi başarısız.' }
    if ($UiTest) {
        & java -cp "build/classes$([IO.Path]::PathSeparator)build/test-classes" com.brsvs.jarstarter.WorkspaceTest
        if ($LASTEXITCODE -ne 0) { throw 'Arayüz entegrasyon testi başarısız.' }
    }
    & jar --create --file $OutputJar --main-class com.brsvs.jarstarter.Starter -C build/classes .
    if ($LASTEXITCODE -ne 0) { throw 'Paketleme başarısız.' }
    & java -cp build/classes com.brsvs.jarstarter.AppIcon build
    if ($LASTEXITCODE -ne 0) { throw 'İkon oluşturulamadı.' }
    if ($env:OS -eq 'Windows_NT') {
        $launcherJava = (Get-Command javaw.exe -ErrorAction Stop).Source
        $launcherJar = (Resolve-Path -LiteralPath $OutputJar).Path
        $launcherIcon = (Resolve-Path -LiteralPath build/jar-starter.ico).Path
        $shortcutPath = Join-Path $PSScriptRoot 'build/JAR Starter.lnk'
        $shortcutShell = New-Object -ComObject WScript.Shell
        $shortcut = $shortcutShell.CreateShortcut($shortcutPath)
        $shortcut.TargetPath = $launcherJava
        $shortcut.Arguments = '-jar "' + $launcherJar + '"'
        $shortcut.WorkingDirectory = $PSScriptRoot
        $shortcut.IconLocation = $launcherIcon + ',0'
        $shortcut.Description = 'JAR Starter - Java uygulama merkezi'
        $shortcut.Save()
    }
    Write-Host "Hazır: java -jar $OutputJar"
} finally { Pop-Location }
