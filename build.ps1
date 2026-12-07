param(
    [switch]$SkipSelfTest,
    [string]$GameRoot = 'G:\Minecraft\.minecraft',
    [string]$ProfileDirName = '26.3-Fabric 0.20.1',
    [string]$JdkHome = ''
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

if (-not $JdkHome) {
    $candidate = Get-ChildItem (Join-Path $root 'tools') -Directory -Filter 'jdk-*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $candidate) {
        throw "JDK 25 not found. Put it under tools\jdk-*, or pass -JdkHome <path to a JDK 25>."
    }
    $JdkHome = $candidate.FullName
}

$jdk = Join-Path $JdkHome 'bin'
$javac = Join-Path $jdk 'javac.exe'
$jar = Join-Path $jdk 'jar.exe'
$profileDir = Join-Path (Join-Path $GameRoot 'versions') $ProfileDirName
$mc = Join-Path $profileDir "$ProfileDirName.jar"
$libs = Join-Path $GameRoot 'libraries'
$version = '1.3.0'

if (-not (Test-Path $javac)) { throw "javac not found at $javac" }
if (-not (Test-Path $mc)) { throw "Minecraft jar not found: $mc (check -GameRoot / -ProfileDirName)" }
if (-not (Test-Path $libs)) { throw "libraries folder not found: $libs" }

# Minecraft references types from its libraries (brigadier, fastutil, ...) in its public signatures,
# so the whole library folder has to be on the compile classpath.
$libJars = Get-ChildItem $libs -Recurse -Filter *.jar | Select-Object -ExpandProperty FullName
$cp = (@($mc) + $libJars) -join ';'

# The Carpet compatibility mixin is only compiled (and shipped) when Carpet can be found locally.
# Any installed profile will do: modpacks keep their mods in their own versions folder.
$carpetJar = Get-ChildItem (Join-Path $GameRoot 'versions') -Directory -ErrorAction SilentlyContinue |
    ForEach-Object { Get-ChildItem (Join-Path $_.FullName 'mods') -Filter 'fabric-carpet-*.jar' -ErrorAction SilentlyContinue } |
    Select-Object -First 1 -ExpandProperty FullName
if (-not $carpetJar) {
    $carpetJar = Get-ChildItem (Join-Path $profileDir 'mods') -Filter 'fabric-carpet-*.jar' -ErrorAction SilentlyContinue |
        Select-Object -First 1 -ExpandProperty FullName
}
Write-Host "carpet on classpath: $([bool]$carpetJar)"

function Invoke-Javac {
    param([string[]]$Sources, [string]$OutDir, [string]$ExtraCp)

    # javac reads its options from an argument file so the long classpath cannot be mangled on the
    # Windows command line. Forward slashes avoid escape processing inside the file.
    $argFile = Join-Path $out 'javac.args'
    $fullCp = if ($ExtraCp) { "$cp;$ExtraCp" } else { $cp }
    $lines = @('-encoding', 'UTF-8', '-proc:none', '-nowarn', '-cp', "`"$(($fullCp -replace '\\', '/'))`"", '-d', "`"$($OutDir -replace '\\', '/')`"")
    $lines += $Sources | ForEach-Object { "`"$($_ -replace '\\', '/')`"" }
    Set-Content -Path $argFile -Value $lines -Encoding ASCII

    & $javac "@$argFile"
    if ($LASTEXITCODE -ne 0) { throw "javac failed for $OutDir" }
}

$out = Join-Path $root 'build'
Remove-Item $out -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path (Join-Path $out 'classes') | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $out 'libs') | Out-Null

Write-Host '== compiling main mod =='
$mainSrc = Get-ChildItem (Join-Path $root 'src\main\java') -Recurse -Filter *.java | Select-Object -ExpandProperty FullName
if (-not $carpetJar) {
    $mainSrc = $mainSrc | Where-Object { $_ -notmatch '[\\/]mixin[\\/]carpet[\\/]' }
}
Invoke-Javac -Sources $mainSrc -OutDir (Join-Path $out 'classes') -ExtraCp $carpetJar

Write-Host '== packaging main mod =='
$stage = Join-Path $out 'resources'
Copy-Item (Join-Path $root 'src\main\resources') $stage -Recurse -Force
if (-not $carpetJar) {
    Remove-Item (Join-Path $stage 'lanpersist.carpet.mixins.json') -Force -ErrorAction SilentlyContinue
}
$mainJar = Join-Path $out "libs\lanpersist-$version.jar"
& $jar --create --file $mainJar --main-class dev.lanpersist.LanPersist -C (Join-Path $out 'classes') . -C $stage .
if ($LASTEXITCODE -ne 0) { throw 'main mod packaging failed' }
Write-Host "built $mainJar ($((Get-Item $mainJar).Length) bytes)"

if (-not $SkipSelfTest) {
    Write-Host '== compiling self-test mod =='
    $stClasses = Join-Path $out 'selftest-classes'
    New-Item -ItemType Directory -Force -Path $stClasses | Out-Null
    $stSrc = Get-ChildItem (Join-Path $root 'src\selftest\java') -Recurse -Filter *.java | Select-Object -ExpandProperty FullName
    Invoke-Javac -Sources $stSrc -OutDir $stClasses -ExtraCp $mainJar
    $stJar = Join-Path $out "libs\lanpersist-selftest-$version.jar"
    & $jar --create --file $stJar -C $stClasses . -C (Join-Path $root 'src\selftest\resources') .
    if ($LASTEXITCODE -ne 0) { throw 'self-test packaging failed' }
    Write-Host "built $stJar ($((Get-Item $stJar).Length) bytes)"
}

Write-Host '== jar contents =='
& $jar --list --file $mainJar
