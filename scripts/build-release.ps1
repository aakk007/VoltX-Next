param(
    [string]$Version = "1.5.37",
    [int]$VersionCode = 2026120606,
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$AndroidHome = $env:ANDROID_HOME,
    [string]$GradleBin = "",
    [string]$Keystore = "",
    [string]$KsAlias = "sesame",
    [string]$KsPass = "",
    [string]$KeyPass = "",
    [switch]$SkipSign
)

$ErrorActionPreference = "Stop"
$repo = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$parent = Split-Path $repo -Parent
Set-Location $repo

function Resolve-Tool {
    param([string]$Explicit, [string[]]$Candidates, [string]$Name)
    if ($Explicit -and (Test-Path $Explicit)) { return (Resolve-Path $Explicit).Path }
    foreach ($candidate in $Candidates) {
        if ($candidate -and (Test-Path $candidate)) { return (Resolve-Path $candidate).Path }
    }
    throw "$Name not found. Pass it explicitly."
}

$jdkCandidates = @()
if ($JavaHome) { $jdkCandidates += $JavaHome }
$jdkCandidates += (Join-Path $repo "tools\jdk-17.0.20.1+1")
$jdkCandidates += (Join-Path $parent "tools\jdk-17.0.20.1+1")
$jdk = Resolve-Tool -Explicit "" -Candidates $jdkCandidates -Name "JDK 17"
$javaExe = Join-Path $jdk "bin\java.exe"
if (-not (Test-Path $javaExe)) { throw "java.exe not found under $jdk" }

$sdkCandidates = @()
if ($AndroidHome) { $sdkCandidates += $AndroidHome }
$sdkCandidates += (Join-Path $repo "tools\android-sdk")
$sdkCandidates += (Join-Path $parent "tools\android-sdk")
$sdk = Resolve-Tool -Explicit "" -Candidates $sdkCandidates -Name "Android SDK"

$gradleCandidates = @()
if ($GradleBin) { $gradleCandidates += $GradleBin }
if ($env:GRADLE_HOME) { $gradleCandidates += (Join-Path $env:GRADLE_HOME "bin\gradle.bat") }
$gradleCandidates += (Join-Path $repo "tools\gradle-9.4.1\bin\gradle.bat")
$gradleCandidates += (Join-Path $parent "tools\gradle-9.4.1\bin\gradle.bat")
$gradleCmd = Get-Command gradle.bat -ErrorAction SilentlyContinue
if ($gradleCmd) { $gradleCandidates += $gradleCmd.Source }
$gradle = Resolve-Tool -Explicit "" -Candidates $gradleCandidates -Name "Gradle"

$buildToolsRoot = Join-Path $sdk "build-tools"
$buildTools = Get-ChildItem $buildToolsRoot -Directory -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -like "37.*" } |
    Sort-Object Name -Descending |
    Select-Object -First 1
if (-not $buildTools) { throw "Android SDK build-tools 37.x not found under $buildToolsRoot" }
$buildToolsDir = $buildTools.FullName

$env:JAVA_HOME = $jdk
$env:ANDROID_HOME = $sdk
$env:PATH = (Join-Path $jdk "bin") + ";" + $env:PATH

Write-Host "Repo      : $repo"
Write-Host "JDK       : $jdk"
Write-Host "Android   : $sdk"
Write-Host "BuildTools: $buildToolsDir"
Write-Host "Gradle    : $gradle"
Write-Host "Version   : $Version ($VersionCode)"
Write-Host ""

& $gradle --no-daemon --console=plain ":app:assembleNormalRelease" "-Pversion=$Version" "-PversionCode=$VersionCode"
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }

$dist = Join-Path $repo "dist"
New-Item -ItemType Directory -Force $dist | Out-Null

$abis = @("arm64-v8a", "armeabi-v7a", "universal")
$outputs = @()

if (-not $SkipSign) {
    if (-not $Keystore) { $Keystore = Join-Path $repo "keystore\sesame-friendcleanup.jks" }
    if (-not (Test-Path $Keystore)) { throw "Keystore not found: $Keystore" }
    if (-not $KsPass) { $KsPass = $env:SESAME_KS_PASS }
    if (-not $KeyPass) { $KeyPass = $env:SESAME_KEY_PASS }
    if (-not $KsPass -or -not $KeyPass) {
        throw "签名密码未提供：请传 -KsPass/-KeyPass，或设置环境变量 SESAME_KS_PASS/SESAME_KEY_PASS（不要把密码写入仓库）"
    }
}

$zipalign = Join-Path $buildToolsDir "zipalign.exe"
$apksigner = Join-Path $buildToolsDir "apksigner.bat"
if (-not $SkipSign) {
    if (-not (Test-Path $zipalign)) { throw "zipalign not found: $zipalign" }
    if (-not (Test-Path $apksigner)) { throw "apksigner not found: $apksigner" }
}

foreach ($abi in $abis) {
    $unsigned = Join-Path $repo ("app\build\outputs\apk\normal\release\Sesame-Lovesky-Normal-" + $abi + "-" + $Version + ".apk")
    if (-not (Test-Path $unsigned)) { throw "Unsigned APK not found: $unsigned" }
    $out = Join-Path $dist ("Sesame-Lovesky-" + $Version + "-" + $abi + ".apk")

    if ($SkipSign) {
        Copy-Item $unsigned $out -Force
        Write-Host "SkipSign: copied $abi to $out"
    } else {
        $aligned = Join-Path $dist ("_aligned-" + $abi + ".apk")
        & $zipalign -f 4 $unsigned $aligned
        if ($LASTEXITCODE -ne 0) { throw "zipalign failed for $abi with exit code $LASTEXITCODE" }

        & $apksigner sign --ks $Keystore --ks-key-alias $KsAlias --ks-pass ("pass:" + $KsPass) --key-pass ("pass:" + $KeyPass) --out $out $aligned 2>&1 | Write-Host
        if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed for $abi with exit code $LASTEXITCODE" }

        Remove-Item $aligned -Force -ErrorAction SilentlyContinue

        & $apksigner verify --verbose $out 2>&1 | Write-Host
        if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed for $abi with exit code $LASTEXITCODE" }
    }

    $hash = (Get-FileHash $out -Algorithm SHA256).Hash
    $size = (Get-Item $out).Length
    $outputs += [pscustomobject]@{ Abi = $abi; Path = $out; Size = $size; SHA256 = $hash }
}

Get-ChildItem $dist -Filter "*.idsig" -ErrorAction SilentlyContinue | Remove-Item -Force -ErrorAction SilentlyContinue

$shaFile = Join-Path $dist ("Sesame-Lovesky-" + $Version + "-SHA256.txt")
$shaLines = $outputs | ForEach-Object { "$($_.SHA256)  $([IO.Path]::GetFileName($_.Path))" }
[IO.File]::WriteAllLines($shaFile, $shaLines, (New-Object System.Text.UTF8Encoding($false)))

Write-Host ""
$outputs | Format-Table Abi, Size, SHA256 -AutoSize | Out-String | Write-Host
Write-Host "SHA256 file: $shaFile"
