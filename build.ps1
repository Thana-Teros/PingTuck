param(
    [ValidateSet("Reporter","Fictives","Sonde")]
    [string[]]$Modules = @("Reporter"),
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$Jdk = $env:JAVA_HOME
)
$ErrorActionPreference = "Stop"
Set-Location -LiteralPath $PSScriptRoot
if (!$Sdk) {
    $Sdk = "$PSScriptRoot\.android-local"
}
if (!$Jdk) {
    $Jdk = (Get-Item ".android-local\jdk-21*").FullName
}
$tools = "$Sdk\build-tools\36.0.0"
$android = "$Sdk\platforms\android-36\android.jar"
if (!(Test-Path $android)) {
    $android = "$Sdk\android-36\android.jar"
    $tools = "$Sdk\android-16"
}
function Invoke-BuildStep {
    param([string]$Program, [string[]]$Arguments)
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Échec de $Program ($LASTEXITCODE)" }
}

New-Item -ItemType Directory -Force -Path build,apk | Out-Null
$key = "$PSScriptRoot\build\test.jks"
if (!(Test-Path $key)) {
    Invoke-BuildStep "$Jdk\bin\keytool.exe" @(
        "-genkeypair","-keystore",$key,"-alias","test","-storepass","android","-keypass","android",
        "-keyalg","RSA","-keysize","3072","-validity","3650","-dname","CN=Test local"
    )
}
foreach ($module in $Modules) {
    $out = "$PSScriptRoot\build\$module-$([guid]::NewGuid().ToString('N').Substring(0,8))"
    New-Item -ItemType Directory -Path "$out\classes","$out\gen" | Out-Null
    Invoke-BuildStep "$tools\aapt2.exe" @("compile","--dir","$module\res","-o","$out\res.zip")
    Invoke-BuildStep "$tools\aapt2.exe" @(
        "link","--manifest","$module\AndroidManifest.xml","-I",$android,
        "--java","$out\gen","-o","$out\base.apk","$out\res.zip"
    )
    $sources = @(Get-ChildItem "$module\src","$out\gen" -Recurse -Filter *.java | ForEach-Object FullName)
    Invoke-BuildStep "$Jdk\bin\javac.exe" (@(
        "-encoding","UTF-8","--release","8","-Xlint:-options","-classpath",$android,"-d","$out\classes"
    ) + $sources)
    Invoke-BuildStep "$Jdk\bin\jar.exe" @("cf","$out\classes.jar","-C","$out\classes",".")
    Invoke-BuildStep "$Jdk\bin\java.exe" @(
        "-cp","$tools\lib\d8.jar","com.android.tools.r8.D8","--min-api","34",
        "--lib",$android,"--output",$out,"$out\classes.jar"
    )
    Invoke-BuildStep "$Jdk\bin\jar.exe" @("uf","$out\base.apk","-C",$out,"classes.dex")
    Invoke-BuildStep "$tools\zipalign.exe" @("-f","4","$out\base.apk","$out\aligned.apk")
    $apkPath = "$PSScriptRoot\apk\$module-test.apk"
    $signer = "$tools\lib\apksigner.jar"
    Invoke-BuildStep "$Jdk\bin\java.exe" @(
        "-jar",$signer,"sign","--ks",$key,"--ks-pass","pass:android","--v4-signing-enabled","false",
        "--out",$apkPath,"$out\aligned.apk"
    )
    Invoke-BuildStep "$Jdk\bin\java.exe" @("-jar",$signer,"verify","--verbose",$apkPath)
    Get-FileHash -LiteralPath $apkPath | Format-List Hash,Path
}
