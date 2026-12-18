# Sinyal Tarayıcı — derle, GitHub'a sürüm yayınla (tabletler otomatik görür)
$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-17.0.21.103-hotspot"
$env:ANDROID_HOME = "C:\Users\B95\AppData\Local\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

Set-Location $PSScriptRoot

$gradleFile = Get-Content "app\build.gradle.kts" -Raw
if ($gradleFile -notmatch 'versionCode\s*=\s*(\d+)') { throw "versionCode bulunamadı" }
$versionCode = [int]$Matches[1]
if ($gradleFile -notmatch 'versionName\s*=\s*"([^"]+)"') { throw "versionName bulunamadı" }
$versionName = $Matches[1]
$tag = "v$versionName"

Write-Host "Building $tag (versionCode=$versionCode)..."
& "$env:TEMP\gradle-8.2\bin\gradle.bat" assembleDebug --no-daemon
if ($LASTEXITCODE -ne 0) { throw "Build failed" }

$apkBuilt = "app\build\outputs\apk\debug\app-debug.apk"
$apkOut = "Sinyal-Tarayici-v$versionName.apk"
Copy-Item $apkBuilt $apkOut -Force
Copy-Item $apkBuilt "Sinyal-Tarayici.apk" -Force

# Eski sürüm APK'larını PC'den sil — sadece güncel kalsın
Get-ChildItem -File -Filter "Sinyal-Tarayici-v*.apk" | Where-Object {
    $_.Name -ne $apkOut
} | ForEach-Object {
    Write-Host "Eski APK siliniyor: $($_.Name)"
    Remove-Item $_.FullName -Force
}
Get-ChildItem -File -Filter "MEB-*.apk" -ErrorAction SilentlyContinue | ForEach-Object {
    Write-Host "Eski APK siliniyor: $($_.Name)"
    Remove-Item $_.FullName -Force
}

$apkUrl = "https://github.com/erdogankarabicak-pixel/sinyal-tarayici/releases/download/$tag/Sinyal-Tarayici.apk"
$json = @"
{
  "versionCode": $versionCode,
  "versionName": "$versionName",
  "apkUrl": "$apkUrl",
  "message": "Sinyal Tarayıcı $versionName"
}
"@
Set-Content -Path "updates\version.json" -Value $json -Encoding UTF8

git add -A
git status
git commit -m "release: $tag"
git push origin main

gh release delete $tag -y 2>$null
gh release create $tag "Sinyal-Tarayici.apk#Sinyal-Tarayici.apk" --title "Sinyal Tarayıcı $versionName" --notes "Otomatik güncelleme sürümü $versionName"

Write-Host ""
Write-Host "Yayınlandı. PC'de kalan APK: $apkOut + Sinyal-Tarayici.apk"
Write-Host "Tabletler internet varken uygulamayı açınca güncellemeyi görecek."
