param(
    [int]$TimeoutSec = 600,
    [string]$GameRoot = 'G:\Minecraft\.minecraft',
    [string]$Profile = '26.3-Fabric 0.20.1',
    [string]$JdkHome = '',
    [switch]$UseProfileMods,
    [string]$World = '',
    [switch]$KeepGameDir
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$verDir = Join-Path (Join-Path $GameRoot 'versions') $Profile
$mcJar = Join-Path $verDir "$Profile.jar"
$libRoot = Join-Path $GameRoot 'libraries'
$assets = Join-Path $GameRoot 'assets'

if (-not $JdkHome) {
    $candidate = Get-ChildItem (Join-Path $root 'tools') -Directory -Filter 'jdk-*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $candidate) {
        throw "JDK 25 not found. Put it under tools\jdk-*, or pass -JdkHome <path to a JDK 25>."
    }
    $JdkHome = $candidate.FullName
}

$java = Join-Path (Join-Path $JdkHome 'bin') 'java.exe'
$gameDir = Join-Path $root 'testgame'
$natives = Join-Path $gameDir 'natives'
$logFile = Join-Path $root 'selftest-game.log'
$reportFile = Join-Path $gameDir 'selftest-report.txt'
$mainJar = Get-ChildItem (Join-Path $root 'build\libs') -Filter 'lanpersist-*.jar' | Where-Object { $_.Name -notlike '*selftest*' } | Select-Object -First 1
$testJar = Get-ChildItem (Join-Path $root 'build\libs') -Filter 'lanpersist-selftest-*.jar' | Select-Object -First 1
if (-not $mainJar -or -not $testJar) { throw 'run build.ps1 first' }
if (-not (Test-Path $mcJar)) { throw "Minecraft jar not found: $mcJar" }

# Fresh, isolated game directory: no saves, no account, no other mods. Keeping it lets shader and
# asset caches survive between runs, which matters a lot for big modpacks.
if (-not $KeepGameDir) {
    Remove-Item $gameDir -Recurse -Force -ErrorAction SilentlyContinue
}
New-Item -ItemType Directory -Force -Path (Join-Path $gameDir 'mods') | Out-Null
Copy-Item (Join-Path $verDir "$Profile-natives") $natives -Recurse -Force
if ($UseProfileMods) {
    # Smoke-test against a real modpack: copy every mod it ships, plus the small config folders
    # that its worlds expect, but never its saves.
    Get-ChildItem (Join-Path $verDir 'mods') -Filter *.jar | Where-Object { $_.Name -notlike 'lanpersist*' } |
        ForEach-Object { Copy-Item $_.FullName (Join-Path $gameDir 'mods') }
    foreach ($folder in @('config', 'defaultconfigs', 'datapacks', 'unbound', 'data', 'local')) {
        if (Test-Path (Join-Path $verDir $folder)) {
            Copy-Item (Join-Path $verDir $folder) (Join-Path $gameDir $folder) -Recurse -Force
        }
    }
}
Copy-Item $mainJar.FullName (Join-Path $gameDir 'mods') -Force
Copy-Item $testJar.FullName (Join-Path $gameDir 'mods') -Force

$extraProps = @()
if ($World) {
    # Open a copy of one of the profile's own worlds instead of creating a fresh one.
    Remove-Item (Join-Path $gameDir 'saves\lanpersist-selftest') -Recurse -Force -ErrorAction SilentlyContinue
    New-Item -ItemType Directory -Force -Path (Join-Path $gameDir 'saves') | Out-Null
    Copy-Item (Join-Path $verDir "saves\$World") (Join-Path $gameDir 'saves\lanpersist-selftest') -Recurse -Force
    $extraProps += '-Dlanpersist.selftest.existingWorld=true'
}

# Classpath exactly as the launcher builds it: the libraries listed in the version JSON plus the game jar.
$json = Get-Content (Join-Path $verDir "$Profile.json") -Raw | ConvertFrom-Json
$jars = New-Object System.Collections.Generic.List[string]
foreach ($lib in $json.libraries) {
    $allowed = $true
    foreach ($rule in @($lib.rules)) {
        if (-not $rule) { continue }
        $matches = $true
        if ($rule.os.name -and $rule.os.name -ne 'windows') { $matches = $false }
        if ($rule.os.arch -and $rule.os.arch -notin @('x86', 'x86_64')) { $matches = $false }
        if ($matches) { $allowed = ($rule.action -eq 'allow') }
    }
    if (-not $allowed) { continue }

    $path = $lib.downloads.artifact.path
    if (-not $path -and $lib.name) {
        # Some libraries (Fabric loader, Mixin) are listed by Maven coordinates only.
        $parts = $lib.name -split ':'
        if ($parts.Count -ge 3) {
            $file = "$($parts[1])-$($parts[2])"
            if ($parts.Count -ge 4) { $file += "-$($parts[3])" }
            $path = "$($parts[0] -replace '\.', '/')/$($parts[1])/$($parts[2])/$file.jar"
        }
    }
    if (-not $path) { continue }
    $full = Join-Path $libRoot ($path -replace '/', '\')
    if (Test-Path $full) { $jars.Add($full) } else { Write-Host "missing library: $full" }
}
$jars.Add($mcJar)

$argFile = Join-Path $root 'java.args'
$lines = @(
    '-Xmx3G'
    '-XX:StackShadowPages=32'
    '--enable-native-access=ALL-UNNAMED'
    '--add-exports'
    'java.base/jdk.internal.misc=ALL-UNNAMED'
    "-Djava.library.path=$($natives -replace '\\', '/')/lwjgl"
    "-Djna.tmpdir=$($natives -replace '\\', '/')/jna"
    "-Dorg.lwjgl.system.SharedLibraryExtractPath=$($natives -replace '\\', '/')/lwjgl"
    "-Dio.netty.native.workdir=$($natives -replace '\\', '/')/netty"
    "-Dlanpersist.selftest=$($gameDir -replace '\\', '/')"
) + $extraProps + @(
    '-cp'
    "`"$((($jars -join ';') -replace '\\', '/'))`""
    'net.fabricmc.loader.impl.launch.knot.KnotClient'
    '--username'
    'TestHost'
    '--version'
    '26.3'
    '--gameDir'
    "`"$($gameDir -replace '\\', '/')`""
    '--assetsDir'
    "`"$($assets -replace '\\', '/')`""
    '--assetIndex'
    "$($json.assetIndex.id)"
    '--accessToken'
    '0'
    '--offlineDeveloperMode'
    '--width'
    '640'
    '--height'
    '360'
)
Set-Content -Path $argFile -Value $lines -Encoding ASCII

Remove-Item $logFile, $reportFile -Force -ErrorAction SilentlyContinue
Write-Host "profile: $Profile, mods in test dir: $((Get-ChildItem (Join-Path $gameDir 'mods') -Filter *.jar).Count), world: $(if ($World) { $World } else { '(fresh)' })"
Write-Host "starting the test client (timeout ${TimeoutSec}s)..."
$process = Start-Process -FilePath $java -ArgumentList "@`"$argFile`"" -RedirectStandardOutput $logFile -RedirectStandardError "$logFile.err" -PassThru -WindowStyle Minimized

try {
    $process | Wait-Process -Timeout $TimeoutSec -ErrorAction Stop
    Write-Host "game exited with code $($process.ExitCode)"
} catch {
    Write-Host "TIMEOUT after ${TimeoutSec}s, killing the game"
    Get-CimInstance Win32_Process -Filter "ParentProcessId = $($process.Id)" -ErrorAction SilentlyContinue | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Stop-Process -Id $process.Id -Force -ErrorAction SilentlyContinue
}

if (Test-Path "$logFile.err") {
    Get-Content "$logFile.err" | Add-Content $logFile
}

Write-Host '--- report ---'
if (Test-Path $reportFile) {
    Get-Content $reportFile
} else {
    Write-Host '(no report written)'
}

Write-Host '--- game log tail ---'
if (Test-Path $logFile) {
    Get-Content $logFile -Tail 30
}
