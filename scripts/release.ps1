param(
    [Parameter(Mandatory = $true)]
    [string]$VersionTag,
    [string]$Notes = "Release $VersionTag"
)

$ErrorActionPreference = "Stop"

Write-Host "Building Still $VersionTag..."
& .\gradlew.bat testDebugUnitTest assembleRelease
if ($LASTEXITCODE -ne 0) {
    throw "Gradle build/tests failed with exit code $LASTEXITCODE"
}

$outDir = "release-output"
if (Test-Path $outDir) { Remove-Item -Recurse -Force $outDir }
New-Item -ItemType Directory -Path $outDir | Out-Null

$apkSrc = "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apkSrc)) {
    throw "Release APK not found at $apkSrc"
}

$apkName = "still-$VersionTag.apk"
$apkDst = Join-Path $outDir $apkName
Copy-Item $apkSrc $apkDst

$hash = (Get-FileHash -Path $apkDst -Algorithm SHA256).Hash.ToLower()
"$hash  $apkName" | Set-Content -Path (Join-Path $outDir "checksums.txt") -Encoding ASCII

Write-Host "Artifact ready: $apkDst"
Write-Host "SHA-256: $hash"

if (Get-Command gh -ErrorAction SilentlyContinue) {
    Write-Host "Publishing to GitHub Releases via gh CLI..."
    gh release create $VersionTag $apkDst (Join-Path $outDir "checksums.txt") --title "Still $VersionTag" --notes $Notes
    if ($LASTEXITCODE -ne 0) {
        throw "gh release create failed with exit code $LASTEXITCODE"
    }
    Write-Host "Published Still $VersionTag!"
} else {
    Write-Host "gh CLI not found. Upload $apkDst and $outDir\checksums.txt to GitHub Releases tag $VersionTag."
}
