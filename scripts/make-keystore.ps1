<#
.SYNOPSIS
  Generates a permanent Android release signing keystore and android/keystore.properties.

.DESCRIPTION
  Run this ONCE before building your first public release APK.
  Back up android/kuhadala-release.jks and android/keystore.properties somewhere safe
  (Google Drive / USB drive). Never commit them to Git — they are gitignored.

  Usage:  .\scripts\make-keystore.ps1
#>
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$androidDir = Join-Path $root 'android'
$keystorePath = Join-Path $androidDir 'kuhadala-release.jks'
$propsPath = Join-Path $androidDir 'keystore.properties'

if (Test-Path $keystorePath) {
  throw "Keystore already exists at $keystorePath. Do NOT overwrite it or users will not be able to update installed apps."
}

$keytool = Get-Command keytool -ErrorAction SilentlyContinue
if (-not $keytool) {
  $studioJbr = 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe'
  if (Test-Path $studioJbr) { $keytool = $studioJbr }
  else { throw "keytool not found in PATH or Android Studio JBR. Install JDK 17 or Android Studio." }
} else {
  $keytool = $keytool.Source
}

# Generate a strong random password automatically
$bytes = New-Object byte[] 18
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$pw = [Convert]::ToBase64String($bytes) -replace '[^A-Za-z0-9]', ''

Write-Host "Creating Android release keystore at $keystorePath..."
& $keytool -genkeypair -v `
  -keystore $keystorePath `
  -alias kuhadala `
  -keyalg RSA -keysize 2048 -validity 10000 `
  -storepass $pw -keypass $pw `
  -dname "CN=Kuhadala, OU=Mobile, O=Kuhadala, L=Monkayo, ST=Davao de Oro, C=PH"

if ($LASTEXITCODE -ne 0) { throw "keytool failed with exit code $LASTEXITCODE" }

@"
storeFile=kuhadala-release.jks
storePassword=$pw
keyAlias=kuhadala
keyPassword=$pw
"@ | Set-Content -Path $propsPath -Encoding ascii

Write-Host ""
Write-Host "SUCCESS! Release signing is configured." -ForegroundColor Green
Write-Host "  Keystore:   $keystorePath"
Write-Host "  Properties: $propsPath"
Write-Host ""
Write-Host "IMPORTANT: Back up BOTH files to a private USB drive or encrypted cloud folder." -ForegroundColor Yellow
Write-Host "If you lose them, you cannot release updates over installed copies of Kuhadala."
Write-Host ""
Write-Host "Next: set kuhadala.releaseApiBaseUrl=https://your-api.onrender.com/ in android\local.properties"
Write-Host "Then run: cd android; .\gradlew.bat assembleRelease"
