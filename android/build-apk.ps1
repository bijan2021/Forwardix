param(
    [Parameter(Mandatory=$true)][string]$Jdk,
    [Parameter(Mandatory=$true)][string]$AndroidJar,
    [Parameter(Mandatory=$true)][string]$Aapt2,
    [Parameter(Mandatory=$true)][string]$D8,
    [Parameter(Mandatory=$true)][string]$ApkSig
)
$ErrorActionPreference = 'Stop'
$project = Split-Path $PSScriptRoot -Parent
$work = Join-Path $project ('.build-tools\apk-' + [Guid]::NewGuid().ToString('N'))
$release = Join-Path $project 'release'
$java = Join-Path $Jdk 'bin\java.exe'
$javac = Join-Path $Jdk 'bin\javac.exe'
$keytool = Join-Path $Jdk 'bin\keytool.exe'
$source = Join-Path $PSScriptRoot 'app\src\main'
$classes = Join-Path $work 'classes'
$checks = Join-Path $work 'checks'
$dex = Join-Path $work 'dex'
$generated = Join-Path $work 'generated'
$key = Join-Path $project '.build-tools\forwardix-debug.p12'
$rawApk = Join-Path $work 'forwardix-unsigned.apk'
$signedApk = Join-Path $work 'forwardix-signed.apk'
$apk = Join-Path $release 'Forwardix-0.2.3-preview.apk'
New-Item -ItemType Directory -Force $classes,$checks,$dex,$generated,$release | Out-Null

function Invoke-Checked {
    param([string]$Command, [string[]]$Arguments)
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command exited with code $LASTEXITCODE" }
}

$program = @(Get-ChildItem (Join-Path $source 'java') -Recurse -Filter '*.java' | ForEach-Object FullName)
$deposit = Join-Path $source 'java\ir\forwardix\app\Deposit.java'
Invoke-Checked $javac @('-encoding','UTF-8','-d',$checks,$deposit,(Join-Path $PSScriptRoot 'checks\DepositCheck.java'))
Invoke-Checked $java @('-cp',$checks,'ir.forwardix.app.DepositCheck')

$manifestPath = Join-Path $work 'AndroidManifest.xml'
[xml]$manifest = Get-Content (Join-Path $source 'AndroidManifest.xml') -Raw
$manifest.DocumentElement.SetAttribute('package','ir.forwardix.app')
$manifest.Save($manifestPath)
$resources = Join-Path $work 'res.zip'
Invoke-Checked $Aapt2 @('compile','--dir',(Join-Path $source 'res'),'-o',$resources)
Invoke-Checked $Aapt2 @('link','-I',$AndroidJar,'--manifest',$manifestPath,'--java',$generated,'--min-sdk-version','26',
    '--target-sdk-version','35','--version-code','5','--version-name','0.2.3','-o',$rawApk,$resources)
$resourceSources = @(Get-ChildItem $generated -Recurse -Filter '*.java' | ForEach-Object FullName)
Invoke-Checked $javac (@('-encoding','UTF-8','--release','8','-cp',$AndroidJar,'-d',$classes) + $program + $resourceSources)
$classFiles = @(Get-ChildItem $classes -Recurse -Filter '*.class' | ForEach-Object FullName)
Invoke-Checked $java (@('-cp',$D8,'com.android.tools.r8.D8','--min-api','26','--lib',$AndroidJar,'--output',$dex) + $classFiles)
Invoke-Checked 'python' @((Join-Path $PSScriptRoot 'checks\attach_dex.py'),$rawApk,(Join-Path $dex 'classes.dex'))
if (!(Test-Path $key)) {
    Invoke-Checked $keytool @('-genkeypair','-storetype','PKCS12','-keystore',$key,'-storepass','android',
        '-alias','forwardixdebug','-keyalg','RSA','-keysize','2048','-validity','10000','-dname','CN=Forwardix Debug')
}
Invoke-Checked $javac @('-cp',$ApkSig,'-d',$checks,(Join-Path $PSScriptRoot 'checks\SignApk.java'))
Invoke-Checked $java @('-cp',"$checks;$ApkSig",'SignApk',$key,$rawApk,$signedApk)
Invoke-Checked $Aapt2 @('dump','badging',$signedApk)
Copy-Item -LiteralPath $signedApk -Destination $apk -Force
Get-FileHash -Algorithm SHA256 -LiteralPath $apk
