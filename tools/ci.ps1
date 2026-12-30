#requires -Version 5.1
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
<#
.SYNOPSIS
  One-command release gate for TinyASR Android: patch contract tests, JVM tests, host E2E,
  APK build, optional reproducibility check, APK verification and release artifacts.

.DESCRIPTION
  Steps:
    1. tools/test_web_patch.py  - regenerate the web page from upstream and check its contract
    2. tools/run-java-tests.ps1 - JVM unit tests + manifest check
    3. tools/e2e_web_test.py    - Playwright/Chrome end-to-end (skippable with -SkipE2e)
    4. build-apk.ps1           - signed APK (requires TINYASR_KS_PATH/TINYASR_KS_PASS; -SkipBuild to skip)
       with -CheckRepro: build twice and require identical final APK hash
    5. tools/check_apk.py       - signatures, zipalign, permissions, provider, assets, docs, dex
    6. tools/test_release_artifacts.py + tools/release_artifacts.py - SPDX headers in all
       project-owned sources, deterministic source package, release manifest (hashes/sizes),
       and manifest verification (skippable with -SkipReleaseArtifacts)
    Optional after step 5: tools/android_smoke.py - install/start/preflight/diagnostics on
       an Android emulator (enabled by passing -SmokeAvd <avd-name>; needs emulator + adb)

  Version defaults are read from build-apk.ps1 unless -VersionName/-VersionCode are given.
  Exit code 0 and "CI_OK ..." when every enabled step passes.
#>
param(
    [string]$ProjectRoot = (Split-Path -Parent $MyInvocation.MyCommand.Path | Split-Path -Parent),
    [string]$VersionName = '',
    [int]$VersionCode = 0,
    [string]$Sdk = $(if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { 'D:\tools\android-sdk' }),
    [string]$ModelsDir = '',
    [switch]$SkipE2e,
    [switch]$SkipBuild,
    [switch]$SkipApkCheck,
    [switch]$SkipPatchTest,
    [switch]$SkipReleaseArtifacts,
    [string]$UpstreamDir = '',
    [string]$SmokeAvd = '',
    [switch]$CheckRepro,
    [switch]$WithLint
)
$ErrorActionPreference = 'Continue'
$root = (Resolve-Path $ProjectRoot).Path
$buildScript = Join-Path $root 'build-apk.ps1'
$tests = Join-Path $root 'tools/run-java-tests.ps1'
$patchTest = Join-Path $root 'tools/test_web_patch.py'
$e2e = Join-Path $root 'tools/e2e_web_test.py'
$apkCheck = Join-Path $root 'tools/check_apk.py'
$releaseTool = Join-Path $root 'tools/release_artifacts.py'
$releaseTests = Join-Path $root 'tools/test_release_artifacts.py'
$lintScript = Join-Path $root 'tools/android_lint.py'
$lintTests = Join-Path $root 'tools/test_android_lint.py'
$isWindowsHost = ($env:OS -eq 'Windows_NT') -or ($IsWindows -eq $true)
$psHost = if ($isWindowsHost) {
    if (Get-Command pwsh -ErrorAction SilentlyContinue) { 'pwsh' } else { 'powershell.exe' }
} else { 'pwsh' }
$psArgs = @('-NoProfile')
if ($isWindowsHost) { $psArgs += @('-ExecutionPolicy', 'Bypass') }
$py = if ($isWindowsHost) { 'python' } else { 'python3' }
$smokeScript = Join-Path $root 'tools/android_smoke.py'

function Fail([string]$message) {
    Write-Host ''
    Write-Host ("CI_FAILED: " + $message)
    exit 1
}

if (-not (Test-Path $buildScript)) { Fail "build-apk.ps1 not found under $root" }
if (-not $VersionName -or $VersionCode -le 0) {
    $bsText = Get-Content -Path $buildScript -Raw -Encoding UTF8
    if (-not $VersionName) {
        if ($bsText -match "\[string\]\`$VersionName\s*=\s*'([^']+)'") { $VersionName = $Matches[1] }
        else { Fail 'cannot read the default VersionName from build-apk.ps1 (pass -VersionName)' }
    }
    if ($VersionCode -le 0) {
        if ($bsText -match "\[int\]\`$VersionCode\s*=\s*(\d+)") { $VersionCode = [int]$Matches[1] }
        else { Fail 'cannot read the default VersionCode from build-apk.ps1 (pass -VersionCode)' }
    }
}
if (-not $ModelsDir) { $ModelsDir = Join-Path (Split-Path -Parent $root) 'tinyasr/models' }
if (-not $UpstreamDir) { $UpstreamDir = Join-Path (Split-Path -Parent $root) 'tinyasr' }
$apkOut = Join-Path $root ("dist/TinyASR-Android-{0}.apk" -f $VersionName)
Write-Host ("[CI] project={0}" -f $root)
Write-Host ("[CI] version={0} ({1})  models={2}" -f $VersionName, $VersionCode, $ModelsDir)
Write-Host ("[CI] upstream source={0}" -f $UpstreamDir)
$e2eState = if ($SkipE2e) { 'skipped' } else { 'pending' }
$reproState = if ($CheckRepro -and -not $SkipBuild) { 'pending' } else { 'skipped' }
$releaseState = if ($SkipReleaseArtifacts) { 'skipped' } else { 'pending' }

# ---------------------------------------------------------------- 1) web patch contract
if ($SkipPatchTest) {
    Write-Host '[CI 1/6] web patch contract: skipped'
} else {
    Write-Host '[CI 1/6] web patch contract (tools/test_web_patch.py)...'
    & $py $patchTest --root $root
    if ($LASTEXITCODE -ne 0) { Fail 'web patch contract tests failed' }
}

# ---------------------------------------------------------------- 2) JVM tests
Write-Host '[CI 2/6] JVM tests + manifest check (tools/run-java-tests.ps1)...'
& $psHost @psArgs -File $tests -ProjectRoot $root
if ($LASTEXITCODE -ne 0) { Fail 'run-java-tests.ps1 failed' }

# ---------------------------------------------------------------- 3) E2E
if (-not $SkipE2e) {
    Write-Host '[CI 3/6] host E2E (Playwright + Chrome)...'
    if (-not (Test-Path (Join-Path $ModelsDir 'en-ru-uk.tzf.gz')) -or
        -not (Test-Path (Join-Path $ModelsDir 'silero_vad.onnx.gz')) -or
        -not (Test-Path (Join-Path $ModelsDir 'tinylid.bin.gz')) -or
        -not (Test-Path (Join-Path $ModelsDir 'tinypar.tpar.gz'))) {
        Fail ("E2E model files missing under {0} (need en-ru-uk.tzf.gz, silero_vad.onnx.gz, tinylid.bin.gz, tinypar.tpar.gz). Pass -ModelsDir or -SkipE2e." -f $ModelsDir)
    }
    & $py $e2e --models $ModelsDir
    if ($LASTEXITCODE -ne 0) { Fail 'e2e_web_test.py failed' }
    $e2eState = 'ok'
} else {
    Write-Host '[CI 3/6] host E2E: skipped (-SkipE2e)'
}

# ---------------------------------------------------------------- 4) build (+ optional reproducibility)
if ($SkipBuild) {
    Write-Host '[CI 4/6] APK build: skipped (-SkipBuild)'
} else {
    if ([string]::IsNullOrWhiteSpace($env:TINYASR_KS_PATH) -or [string]::IsNullOrWhiteSpace($env:TINYASR_KS_PASS)) {
        Fail 'TINYASR_KS_PATH / TINYASR_KS_PASS are not set; cannot build the signed APK'
    }
    Write-Host '[CI 4/6] APK build (build-apk.ps1)...'
    & $psHost @psArgs -File $buildScript -VersionName $VersionName -VersionCode $VersionCode -Sdk $Sdk
    if ($LASTEXITCODE -ne 0) { Fail 'build-apk.ps1 failed' }
    if ($CheckRepro) {
        $stageNames = @('build/app-unsigned.apk', 'build/app-with-dex.apk', 'build/app-aligned.apk',
            'build/dex/classes.dex', ("dist/TinyASR-Android-{0}.apk" -f $VersionName))
        $first = @{}
        foreach ($s in $stageNames) {
            $p = Join-Path $root $s
            if (-not (Test-Path $p)) { Fail ("repro check: missing stage artifact {0}" -f $s) }
            $first[$s] = (Get-FileHash $p -Algorithm SHA256).Hash.ToLower()
        }
        Write-Host ('[CI 4/6] reproducibility: first build sha256={0}' -f $first[("dist/TinyASR-Android-{0}.apk" -f $VersionName)])
        Write-Host '[CI 4/6] reproducibility: building a second time...'
        & $psHost @psArgs -File $buildScript -VersionName $VersionName -VersionCode $VersionCode -Sdk $Sdk
        if ($LASTEXITCODE -ne 0) { Fail 'second build-apk.ps1 failed' }
        $diff = @()
        foreach ($s in $stageNames) {
            $now = (Get-FileHash (Join-Path $root $s) -Algorithm SHA256).Hash.ToLower()
            Write-Host ("  {0}: {1}" -f $s, $(if ($now -eq $first[$s]) { 'identical' } else { 'DIFFERS' }))
            if ($now -ne $first[$s]) { $diff += $s }
        }
        if ($diff.Count -gt 0) { Fail ("build is not reproducible; differing stages: " + ($diff -join ', ')) }
        $reproState = 'identical'
        Write-Host '[CI 4/6] reproducibility: identical across two builds (REPRODUCIBLE_OK)'
    }
}

# ---------------------------------------------------------------- 5) APK check
if ($SkipApkCheck) {
    Write-Host '[CI 5/6] APK verification: skipped (-SkipApkCheck)'
} else {
    if (-not (Test-Path $apkOut)) { Fail ("APK not found for verification: " + $apkOut) }
    Write-Host '[CI 5/6] APK verification (tools/check_apk.py)...'
    & $py $apkCheck --apk $apkOut --root $root --sdk $Sdk --version-name $VersionName --version-code $VersionCode
    if ($LASTEXITCODE -ne 0) { Fail 'check_apk.py failed' }
    $fi = Get-Item $apkOut
    $fh = (Get-FileHash $apkOut -Algorithm SHA256).Hash.ToLower()
    Write-Host ''
}

# ---------------------------------------------------------------- optional Android lint
if ($WithLint) {
    Write-Host '[CI lint] Android Lint wrapper self-tests (tools/test_android_lint.py)...'
    & $py $lintTests --root $root
    if ($LASTEXITCODE -ne 0) { Fail 'test_android_lint.py failed' }
    Write-Host '[CI lint] Android Lint (tools/android_lint.py)...'
    & $py $lintScript --root $root --sdk $Sdk --report-dir (Join-Path $root 'build/lint')
    if ($LASTEXITCODE -ne 0) { Fail 'android_lint.py failed' }
} else {
    Write-Host '[CI lint] skipped (pass -WithLint to enable)'
}

# ---------------------------------------------------------------- optional emulator smoke
if ($SmokeAvd) {
    Write-Host ('[CI smoke] Android emulator smoke on AVD {0} (tools/android_smoke.py)...' -f $SmokeAvd)
    & $py $smokeScript --apk $apkOut --avd $SmokeAvd --sdk $Sdk
    if ($LASTEXITCODE -ne 0) { Fail 'android_smoke.py failed' }
} else {
    Write-Host '[CI smoke] skipped (pass -SmokeAvd <avd-name> to enable)'
}

# ---------------------------------------------------------------- 6) release artifacts
if ($SkipReleaseArtifacts) {
    Write-Host '[CI 6/6] release artifacts: skipped (-SkipReleaseArtifacts)'
} else {
    Write-Host '[CI 6/6] release artifacts: SPDX headers + source package + release manifest...'
    & $py $releaseTests
    if ($LASTEXITCODE -ne 0) { Fail 'test_release_artifacts.py failed' }
    & $py $releaseTool --root $root --upstream $UpstreamDir --version-name $VersionName --version-code $VersionCode
    if ($LASTEXITCODE -ne 0) { Fail 'release_artifacts.py failed' }
    $releaseState = 'ok'
}

if (-not $SkipApkCheck) {
    $fi = Get-Item $apkOut
    $fh = (Get-FileHash $apkOut -Algorithm SHA256).Hash.ToLower()
    Write-Host ''
    Write-Host ("CI_OK version={0} ({1}) apk={2} size={3} sha256={4} e2e={5} repro={6} release={7}" -f $VersionName, $VersionCode, $apkOut, $fi.Length, $fh, $e2eState, $reproState, $releaseState)
} else {
    Write-Host ("CI_OK version={0} ({1}) apk_check=skipped e2e={2} repro={3} release={4}" -f $VersionName, $VersionCode, $e2eState, $reproState, $releaseState)
}
exit 0
