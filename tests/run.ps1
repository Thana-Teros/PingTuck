param(
    [ValidateSet('Reporter','Fictives')]
    [string]$Module = 'Reporter',
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Maven = 'mvn.cmd',
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Split-Path $PSScriptRoot -Parent)
if (!$Jdk) { $Jdk = (Get-Item ".android-local\jdk-21*").FullName }
$latest = (Get-Item "build/$Module-*/classes.jar" | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
if (!$latest) { throw "Compilez $Module avec build.ps1 avant les tests." }
$package = 'ch.local.' + $Module.ToLowerInvariant()
$deps = "$PWD\.android-local\deps"
$classes = "$PWD\.android-local\testClasses\$Module"
New-Item -ItemType Directory -Force -Path "$classes\com\android\tools" | Out-Null
if (!$Offline) {
    & $Maven -B -ntp -f tests/pom.xml "-Dmaven.repo.local=$PWD\.android-local\m2" org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies "-DoutputDirectory=$deps"
    if ($LASTEXITCODE -ne 0) { throw "Maven a échoué" }
    foreach ($aar in Get-ChildItem "$deps\*.aar") {
        $folder = Join-Path $classes $aar.BaseName
        New-Item -ItemType Directory -Force $folder | Out-Null
        tar.exe -xf $aar.FullName -C $folder classes.jar
        if ($LASTEXITCODE -ne 0) { throw "Extraction impossible" }
        Copy-Item -Path "$folder\classes.jar" -Destination "$deps\$($aar.BaseName).jar" -Force
    }
}
@"
android_resource_apk=apk/$Module-test.apk
android_merged_manifest=$Module/AndroidManifest.xml
android_merged_resources=$Module/res
android_custom_package=$package
"@ | Set-Content -Encoding ascii "$classes\com\android\tools\test_config.properties"
# Robolectric 4.16 opens the native runtime JAR using an unescaped Windows path.
$deps = (New-Object -ComObject Scripting.FileSystemObject).GetFolder($deps).ShortPath
$cp = "$classes;$latest;$deps\*"
& "$Jdk\bin\javac.exe" -proc:none -encoding UTF-8 -cp $cp -d $classes "tests/${Module}Test.java"
if ($LASTEXITCODE -ne 0) { throw "Compilation des tests impossible" }
& "$Jdk\bin\java.exe" "-Duser.home=$PWD\.android-local\user" "-Drobolectric.dependency.dir=$deps" "-Drobolectric.usePreinstrumentedJars=false" -cp $cp org.junit.runner.JUnitCore "$package.${Module}Test"
if ($LASTEXITCODE -ne 0) { throw "Échec des tests" }
