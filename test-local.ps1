$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$java = "$env:ProgramFiles\Android\Android Studio\jbr\bin"
if (!(Test-Path "$java\javac.exe")) { $java = "$env:JAVA_HOME\bin" }
New-Item -ItemType Directory -Path 'build\tests' -Force | Out-Null
& "$java\javac.exe" --release 17 -encoding UTF-8 -d build\tests app\src\main\java\cn\daynote\daily\Entry.java tests\EntryTest.java
if ($LASTEXITCODE) { throw 'Test compilation failed' }
& "$java\java.exe" -cp build\tests cn.daynote.daily.EntryTest
if ($LASTEXITCODE) { throw 'Test failure' }
