param(
    [Parameter(Mandatory = $true)]
    [string]$Version,

    [string]$Notes = "",

    [switch]$LocalBuild,

    [switch]$Prerelease
)

$ErrorActionPreference = "Stop"

$cleanVersion = $Version.Trim().TrimStart('v', 'V')
if ($cleanVersion -notmatch '^\d+\.\d+\.\d+(-[A-Za-z0-9.-]+)?$') {
    throw "Invalid version '$Version'. Use semantic version format like 1.0.1 or v1.0.1."
}
$tagName = "v$cleanVersion"

$repoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $repoRoot
try {
    if (-not $env:JAVA_HOME) {
        $jbr = "C:\Program Files\Android\Android Studio\jbr"
        if (Test-Path $jbr) { $env:JAVA_HOME = $jbr }
    }
    if (-not $env:ANDROID_HOME) {
        $sdk = Join-Path $env:LOCALAPPDATA "Android\Sdk"
        if (Test-Path $sdk) { $env:ANDROID_HOME = $sdk }
    }
    if ($env:JAVA_HOME) {
        $env:Path = "$($env:JAVA_HOME)\bin;$env:Path"
    }

    Write-Host "Running unit tests before releasing $tagName..." -ForegroundColor Cyan
    & .\gradlew.bat testDebugUnitTest --no-daemon
    if ($LASTEXITCODE -ne 0) { throw "Unit tests failed." }

    if ($LocalBuild) {
        if (Test-Path ".\.env.signing") {
            Get-Content ".\.env.signing" | ForEach-Object {
                if ($_ -match '^\s*([^#=]+?)\s*=\s*(.+?)\s*$') {
                    [Environment]::SetEnvironmentVariable($matches[1], $matches[2], "Process")
                }
            }
        }
        if (-not $env:KEYSTORE_PATH) {
            $env:KEYSTORE_PATH = Join-Path $repoRoot "my-upload-key.jks"
        } elseif (-not [System.IO.Path]::IsPathRooted($env:KEYSTORE_PATH)) {
            $env:KEYSTORE_PATH = Join-Path $repoRoot $env:KEYSTORE_PATH
        }
        if (-not (Test-Path $env:KEYSTORE_PATH)) { throw "Keystore not found at $env:KEYSTORE_PATH" }
        if (-not $env:STORE_PASSWORD -or -not $env:KEY_PASSWORD) {
            throw "STORE_PASSWORD and KEY_PASSWORD must be set in environment or .env.signing"
        }

        $env:APP_VERSION_NAME = $cleanVersion
        Write-Host "Building signed release APK for $tagName..." -ForegroundColor Cyan
        & .\gradlew.bat assembleRelease --no-daemon "-PAPP_VERSION_NAME=$cleanVersion"
        if ($LASTEXITCODE -ne 0) { throw "Release build failed." }

        $apk = Get-ChildItem "app\build\outputs\apk\release" -Filter "*.apk" | Select-Object -First 1
        if (-not $apk) { throw "Release APK not found." }

        $distDir = Join-Path $repoRoot "dist"
        New-Item -ItemType Directory -Force -Path $distDir | Out-Null
        $outApk = Join-Path $distDir "KiranaFlow-$tagName-release.apk"
        Copy-Item $apk.FullName $outApk -Force

        $hash = (Get-FileHash $outApk -Algorithm SHA256).Hash.ToLowerInvariant()
        $outSha = "$outApk.sha256"
        "$hash  $(Split-Path -Leaf $outApk)" | Set-Content -Path $outSha -Encoding ASCII

        $repoSlug = (gh repo view --json nameWithOwner --jq ".nameWithOwner").Trim()
        if (-not $repoSlug) { throw "Could not determine GitHub repository from gh CLI." }

        $existing = gh release view $tagName -R $repoSlug 2>$null
        if ($LASTEXITCODE -eq 0) {
            Write-Host "Uploading updated APK assets to existing release $tagName..." -ForegroundColor Cyan
            gh release upload $tagName $outApk $outSha -R $repoSlug --clobber
        } else {
            Write-Host "Creating GitHub Release $tagName..." -ForegroundColor Cyan
            $argsList = @("release", "create", $tagName, $outApk, $outSha, "-R", $repoSlug, "--title", "KiranaFlow $tagName")
            if ($Notes) {
                $argsList += @("--notes", $Notes)
            } else {
                $argsList += "--generate-notes"
            }
            if ($Prerelease -or $cleanVersion.Contains("-")) {
                $argsList += "--prerelease"
            }
            & gh @argsList
        }
        if ($LASTEXITCODE -ne 0) { throw "Failed to publish GitHub Release." }
        Write-Host "Published $tagName cleanly to GitHub Releases." -ForegroundColor Green
    } else {
        $dirty = git status --porcelain
        if ($dirty) {
            throw "Working tree has uncommitted changes. Commit and push to main first, or pass -LocalBuild."
        }
        git tag $tagName
        if ($LASTEXITCODE -ne 0) { throw "Failed to create tag $tagName." }
        git push origin $tagName
        if ($LASTEXITCODE -ne 0) { throw "Failed to push tag $tagName." }
        Write-Host "Pushed tag $tagName. GitHub Actions will build, sign, and publish the release automatically." -ForegroundColor Green
    }
} finally {
    Pop-Location
}
