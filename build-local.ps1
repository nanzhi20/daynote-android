param([string]$Sdk = "$env:USERPROFILE\AppData\Local\Android\Sdk")
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$bt = Join-Path $Sdk 'build-tools\36.0.0'
$platform = Get-ChildItem "$Sdk\platforms\android-37*\android.jar" | Select-Object -First 1
if (!$platform -or !(Test-Path "$bt\aapt2.exe")) { throw 'Need Android SDK Platform 37 and Build Tools 36.0.0' }
$android = $platform.FullName
$jdk = "$env:ProgramFiles\Android\Android Studio\jbr\bin"
if (!(Test-Path "$jdk\javac.exe")) { $jdk = "$env:JAVA_HOME\bin" }
$java = "$jdk\java.exe"
function Invoke-BuildStep([string]$exe) {
    & $exe @args
    if ($LASTEXITCODE -ne 0) { throw "$exe failed with exit code $LASTEXITCODE" }
}
$work = Join-Path $PSScriptRoot 'build\offline'
if (Test-Path "$work\classes") { Remove-Item -LiteralPath "$work\classes" -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$work\classes","$work\gen",'.local' | Out-Null
$src = 'app\src\main'
$manifest = Get-Content "$src\AndroidManifest.xml" -Encoding UTF8 -Raw
$manifest = $manifest.Replace('<manifest ', '<manifest package="cn.daynote.daily" ')
[IO.File]::WriteAllText("$work\AndroidManifest.xml",$manifest)
Invoke-BuildStep "$bt\aapt2.exe" compile --dir "$src\res" -o "$work\res.zip"
$gradle = Get-Content 'app\build.gradle' -Raw
$code = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$version = [regex]::Match($gradle, "versionName\s*=\s*'([^']+)'").Groups[1].Value
if (!$code -or !$version) { throw 'Missing app version in app/build.gradle' }
Invoke-BuildStep "$bt\aapt2.exe" link -o "$work\raw.apk" -I $android --manifest "$work\AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 37 --version-code $code --version-name $version --java "$work\gen" "$work\res.zip"
$sources = @((Get-ChildItem "$src\java","$work\gen" -Filter *.java -Recurse).FullName)
Invoke-BuildStep "$jdk\javac.exe" -encoding UTF-8 --release 17 -classpath $android -d "$work\classes" @sources
Invoke-BuildStep "$jdk\jar.exe" cf "$work\app.jar" -C "$work\classes" .
Invoke-BuildStep $java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 26 --lib $android --output $work "$work\app.jar"
Invoke-BuildStep "$jdk\jar.exe" uf "$work\raw.apk" -C $work classes.dex
Invoke-BuildStep "$bt\zipalign.exe" -f -p 4 "$work\raw.apk" "$work\aligned.apk"
$key = "$PSScriptRoot\.local\debug.keystore"
if (!(Test-Path $key)) {
    Invoke-BuildStep "$jdk\keytool.exe" -genkeypair -keystore $key -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=Android,C=US'
}
$apk = "$PSScriptRoot\build\Daynote-debug.apk"
Invoke-BuildStep $java -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-pass pass:android --out $apk "$work\aligned.apk"
Invoke-BuildStep $java -jar "$bt\lib\apksigner.jar" verify --verbose $apk
Write-Output "Built $apk"
