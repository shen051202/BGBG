$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$cache = [System.IO.Path]::GetFullPath("$PSScriptRoot\..\.build")
$jdk = if ($env:BGBG_JDK) { $env:BGBG_JDK } else { "$cache\jdk-17.0.21.1+2" }
$bt = if ($env:BGBG_TOOLS) { $env:BGBG_TOOLS } else { "$cache\android-16" }
$android = if ($env:BGBG_ANDROID_JAR) { $env:BGBG_ANDROID_JAR } else { "$cache\android-36\android.jar" }
$dist = [System.IO.Path]::GetFullPath("$PSScriptRoot\..\dist")
$out = "$cache\out-$([System.Guid]::NewGuid().ToString('N').Substring(0,8))"
$apk = "$dist\BGBG-0.6.0-beta.5.apk"
$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"
$env:ANDROID_USER_HOME = "$cache\android-home"
function Invoke-CheckedTool {
    $app,$params = $args
    & $app @params
    if ($LASTEXITCODE -ne 0) { throw "Failed: $app ($LASTEXITCODE)" }
}
New-Item -ItemType Directory -Path "$out\classes","$out\tests","$out\gen","$out\dex",$dist,"$cache\private" -Force | Out-Null
Invoke-CheckedTool javac.exe --release 8 -encoding UTF-8 -d "$out\tests" src\mo\bgbg\Parser.java src\mo\bgbg\Shipment.java src\mo\bgbg\Cainiao.java src\mo\bgbg\Trace.java src\mo\bgbg\Pull.java src\mo\bgbg\UpdateCheck.java tests\ParserTest.java tests\CainiaoTest.java tests\TransitTest.java tests\UpdateTest.java tests\PickupReviewTest.java
Invoke-CheckedTool java.exe -cp "$out\tests" mo.bgbg.ParserTest
Invoke-CheckedTool java.exe -cp "$out\tests" mo.bgbg.CainiaoTest
Invoke-CheckedTool java.exe -cp "$out\tests" mo.bgbg.TransitTest
Invoke-CheckedTool java.exe -cp "$out\tests" mo.bgbg.UpdateTest
Invoke-CheckedTool java.exe -cp "$out\tests" mo.bgbg.PickupReviewTest
Invoke-CheckedTool "$bt\aapt2.exe" compile --dir res -o "$out\res.zip"
Invoke-CheckedTool "$bt\aapt2.exe" link --manifest AndroidManifest.xml -I $android --java "$out\gen" -A assets -o "$out\base.apk" "$out\res.zip"
$javaFiles = (Get-ChildItem -LiteralPath "$out\gen","src" -Filter *.java -Recurse).FullName
Invoke-CheckedTool javac.exe '-J-Duser.language=en' -source 8 -target 8 -encoding UTF-8 -bootclasspath $android -classpath "$bt\core-lambda-stubs.jar" '-g:none' -d "$out\classes" @javaFiles
Invoke-CheckedTool jar.exe cf "$out\app.jar" -C "$out\classes" .
Invoke-CheckedTool java.exe -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --lib $android --min-api 26 --release --output "$out\dex" "$out\app.jar"
Invoke-CheckedTool jar.exe uf "$out\base.apk" -C "$out\dex" classes.dex
Invoke-CheckedTool "$bt\zipalign.exe" -p -f 4 "$out\base.apk" "$out\aligned.apk"
$ks = "$cache\private\bgbg.p12"
$pwdFile = "$cache\private\bgbg.password"
if (!(Test-Path -LiteralPath $ks)) {
    $bytes = New-Object byte[] 28
    $rng=[System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    [System.IO.File]::WriteAllText($pwdFile,[Convert]::ToBase64String($bytes))
    Invoke-CheckedTool keytool.exe -genkeypair -alias bgbg -keyalg RSA -keysize 3072 -validity 10000 -storetype PKCS12 -keystore $ks '-storepass:file' $pwdFile -dname "CN=BGBG"
}
Invoke-CheckedTool java.exe -jar "$bt\lib\apksigner.jar" sign --ks $ks --ks-pass "file:$pwdFile" --v4-signing-enabled false --out "$out\signed.apk" "$out\aligned.apk"
Invoke-CheckedTool java.exe -jar "$bt\lib\apksigner.jar" verify --verbose "$out\signed.apk"
Invoke-CheckedTool "$bt\zipalign.exe" -c 4 "$out\signed.apk"
Copy-Item -LiteralPath "$out\signed.apk" -Destination $apk -Force
$hash=(Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash
[System.IO.File]::WriteAllText("$apk.sha256","$hash  $([IO.Path]::GetFileName($apk))")
Write-Output "$apk  $hash"
