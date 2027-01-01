param(
    [string]$Sdk = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$Jdk = $env:JAVA_HOME,
    [string]$KeyStore = "$env:USERPROFILE\.android\debug.keystore"
)
$ErrorActionPreference = 'Stop'
function Invoke-BuildStep([string]$Program) {
    & $Program @args
    if ($LASTEXITCODE -ne 0) { throw "$Program failed ($LASTEXITCODE)" }
}
Push-Location $PSScriptRoot
try {
    $bt = "$Sdk\build-tools\35.0.0"
    $android = "$Sdk\platforms\android-34\android.jar"
    $api = "$PSScriptRoot\build\api-82.jar"
    $apk = 'out\QuestLibraryBackoff.apk'
    New-Item -ItemType Directory -Force -Path build,out | Out-Null
    if (!(Test-Path $api)) {
        Invoke-WebRequest -UseBasicParsing 'https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar' -OutFile $api
    }
    if ((Get-FileHash $api).Hash -ne 'F48C635F1C7469FDEC0E00AD2EA0B7A6B2F5B55065784A35B7CA3A84615E8E25') {
        throw 'Unexpected Xposed API jar'
    }
    $work = Join-Path "$PSScriptRoot\build" ([Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path "$work\classes","$work\tests","$work\dex" | Out-Null
    $sources = (Get-ChildItem src -Filter *.java -Recurse).FullName
    Invoke-BuildStep "$Jdk\bin\javac.exe" --release 8 -classpath "$android;$api" -d "$work\classes" @sources
    Invoke-BuildStep "$Jdk\bin\javac.exe" --release 8 -classpath "$work\classes" -d "$work\tests" test\ProviderTest.java
    Invoke-BuildStep "$Jdk\bin\java.exe" -cp "$work\classes;$work\tests" dev.keixr.librarybackoff.ProviderTest
    Invoke-BuildStep "$Jdk\bin\jar.exe" cf "$work\module.jar" -C "$work\classes" .
    Invoke-BuildStep "$Jdk\bin\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 34 --lib $android --classpath $api --output "$work\dex" "$work\module.jar"
    Invoke-BuildStep "$bt\aapt2.exe" compile --dir res -o "$work\res.zip"
    Invoke-BuildStep "$bt\aapt2.exe" link -o "$work\base.apk" --manifest AndroidManifest.xml -I $android -A assets --min-sdk-version 34 --target-sdk-version 34 "$work\res.zip"
    Invoke-BuildStep "$Jdk\bin\jar.exe" uf "$work\base.apk" -C "$work\dex" classes.dex
    Invoke-BuildStep "$bt\zipalign.exe" -f 4 "$work\base.apk" "$work\aligned.apk"
    Invoke-BuildStep "$Jdk\bin\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $KeyStore --ks-pass pass:android --ks-key-alias androiddebugkey --out $apk "$work\aligned.apk"
    Invoke-BuildStep "$Jdk\bin\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $apk
    Get-FileHash $apk
} finally {
    Pop-Location
}
