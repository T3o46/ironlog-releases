param(
    [string]$Repo = "T3o46/ironlog-releases",

    [string]$Notes = "Latest IronLog update",

    [switch]$SkipBump
)

$ErrorActionPreference = "Stop"

$env:JAVA_HOME = "C:\Users\Teo\.jdks\jdk-21.0.13.1+2"
$ghCmd = Get-Command gh -ErrorAction SilentlyContinue
$ghExe = if ($ghCmd) { $ghCmd.Source } else { $null }
if (-not $ghExe) {
    $candidate = "C:\Program Files\GitHub CLI\gh.exe"
    if (Test-Path $candidate) { $ghExe = $candidate }
}
if (-not $ghExe) {
    throw "GitHub CLI (gh) not found. Install it with: winget install GitHub.cli"
}

$gradleFile = Join-Path $PSScriptRoot "app\build.gradle.kts"
$content = Get-Content $gradleFile -Raw

$codeMatch = [regex]::Match($content, 'versionCode\s*=\s*(\d+)')
if (-not $codeMatch.Success) { throw "Could not find versionCode in app\build.gradle.kts" }

$currentCode = [int]$codeMatch.Groups[1].Value
$nextCode = if ($SkipBump) { $currentCode } else { $currentCode + 1 }
$nextName = "1.0.$nextCode"

if (-not $SkipBump) {
    $content = [regex]::Replace($content, 'versionCode\s*=\s*\d+', "versionCode = $nextCode", 1)
    $content = [regex]::Replace($content, 'versionName\s*=\s*"[^"]+"', "versionName = `"$nextName`"", 1)
    [System.IO.File]::WriteAllText($gradleFile, $content, [System.Text.UTF8Encoding]::new($false))
    Write-Output "Bumped version to v$nextName (Build $nextCode)"
}

Write-Output "Building & testing IronLog v$nextName (Build $nextCode)..."
& (Join-Path $PSScriptRoot "gradlew.bat") assembleDebug testDebugUnitTest
if ($LASTEXITCODE -ne 0) {
    throw "Gradle build/tests failed!"
}

$apkSrc = Join-Path $PSScriptRoot "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $apkSrc)) {
    throw "APK not found at $apkSrc"
}

$tag = "v$nextName"
$apkCopy = Join-Path $PSScriptRoot "app\build\outputs\apk\debug\ironlog-v$nextName-b$nextCode.apk"
Copy-Item $apkSrc $apkCopy -Force

if (Test-Path (Join-Path $PSScriptRoot ".git")) {
    Write-Output "Committing & pushing source code to main..."
    git add -A
    if ($LASTEXITCODE -ne 0) { throw "git add failed!" }
    git diff --cached --quiet
    if ($LASTEXITCODE -ne 0) {
        git commit -m "${tag}: $Notes"
        if ($LASTEXITCODE -ne 0) { throw "git commit failed!" }
    }
    git pull --rebase origin main
    if ($LASTEXITCODE -ne 0) { throw "git pull --rebase failed!" }
    git push origin main
    if ($LASTEXITCODE -ne 0) { throw "git push failed!" }
}

Write-Output "Publishing GitHub Release $tag to $Repo..."
& $ghExe release create $tag $apkCopy --repo $Repo --target main --title "IronLog v$nextName (Build $nextCode)" --notes $Notes
if ($LASTEXITCODE -ne 0) {
    throw "gh release create failed!"
}

Write-Output "Published $tag successfully! Open IronLog -> Profile -> Check for Updates."
