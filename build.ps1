$ErrorActionPreference = "Stop"

$Root = $PSScriptRoot
$Sdk = if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) {
    $env:ANDROID_HOME
} elseif ($env:ANDROID_SDK_ROOT -and (Test-Path $env:ANDROID_SDK_ROOT)) {
    $env:ANDROID_SDK_ROOT
} else {
    "$env:LOCALAPPDATA\Android\Sdk"
}

if (-not (Test-Path $Sdk)) {
    throw "Android SDK not found. Set ANDROID_HOME or install Android SDK at $env:LOCALAPPDATA\Android\Sdk"
}

$BuildToolsDir = Get-ChildItem -Directory "$Sdk\build-tools" | Sort-Object Name -Descending | Select-Object -First 1
if (-not $BuildToolsDir) { throw "No Android build-tools found in $Sdk\build-tools" }
$BuildTools = $BuildToolsDir.FullName

$PlatformDir = Get-ChildItem -Directory "$Sdk\platforms" -Filter "android-*" | Sort-Object Name -Descending | Select-Object -First 1
if (-not $PlatformDir) { throw "No Android platform jar found in $Sdk\platforms" }
$AndroidJar = Join-Path $PlatformDir.FullName "android.jar"

$BuildDir = "$Root\build"
$DistDir = "$Root\dist"
New-Item -ItemType Directory -Force -Path "$BuildDir\gen", "$BuildDir\obj", "$BuildDir\dex", "$BuildDir\res_compiled", $DistDir | Out-Null

Write-Host "Using build-tools: $($BuildToolsDir.Name), platform: $($PlatformDir.Name)"
Write-Host "1. Compiling resources with aapt2..."
& "$BuildTools\aapt2.exe" compile --dir "$Root\res" -o "$BuildDir\res_compiled\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "2. Linking APK & generating R.java..."
& "$BuildTools\aapt2.exe" link `
    -o "$BuildDir\unsigned.apk" `
    -I $AndroidJar `
    --manifest "$Root\AndroidManifest.xml" `
    --java "$BuildDir\gen" `
    "$BuildDir\res_compiled\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "3. Compiling Java sources..."
$JavaFiles = @(Get-ChildItem -Recurse -Filter *.java "$Root\src", "$BuildDir\gen" | ForEach-Object { $_.FullName })
& javac --release 11 -encoding UTF-8 -classpath $AndroidJar -d "$BuildDir\obj" $JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "4. Dexing with d8..."
$ClassFiles = @(Get-ChildItem -Recurse -Filter *.class "$BuildDir\obj" | ForEach-Object { $_.FullName })
& "$BuildTools\d8.bat" --lib $AndroidJar --min-api 26 --output "$BuildDir\dex" $ClassFiles
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "5. Adding classes.dex and native libs to APK..."
Copy-Item "$BuildDir\dex\classes.dex" "$BuildDir\classes.dex" -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$BuildDir\unsigned.apk", 'Update')
$entry = $zip.GetEntry("classes.dex")
if ($entry) { $entry.Delete() }
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$BuildDir\classes.dex", "classes.dex") | Out-Null

$LibDir = "$Root\lib\arm64-v8a"
if (Test-Path $LibDir) {
    Get-ChildItem -File $LibDir | ForEach-Object {
        $rel = "lib/arm64-v8a/$($_.Name)"
        $old = $zip.GetEntry($rel)
        if ($old) { $old.Delete() }
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $_.FullName, $rel, [System.IO.Compression.CompressionLevel]::NoCompression) | Out-Null
    }
}
$zip.Dispose()

Write-Host "6. Aligning & signing APK..."
& "$BuildTools\zipalign.exe" -f 4 "$BuildDir\unsigned.apk" "$BuildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$Keystore = "$env:USERPROFILE\.android\pocket-agy-release.keystore"
if (-not (Test-Path $Keystore)) {
    New-Item -ItemType Directory -Force -Path "$env:USERPROFILE\.android" | Out-Null
    & keytool -genkeypair -v -keystore $Keystore -storepass pocketagy -alias pocketagy -keypass pocketagy -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Pocket AGY,O=Pocket AGY,C=US"
}

[xml]$manifest = Get-Content "$Root\AndroidManifest.xml"
$VersionName = $manifest.manifest.versionName
if (-not $VersionName) { $VersionName = "1.0.0" }
$OutApk = "$DistDir\pocket-agy-v$VersionName-arm64.apk"
& "$BuildTools\apksigner.bat" sign --ks $Keystore --ks-pass pass:pocketagy --key-pass pass:pocketagy --out $OutApk "$BuildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

Write-Host "Built successfully: $OutApk"
