# Только подготовка. На основной системе не запускаются установщики и клиент игры.
param(
    [Parameter(Mandatory)][string]$PreviousSetup,
    [Parameter(Mandatory)][string]$NextSetup
)
$ErrorActionPreference = 'Stop'
$services = (Resolve-Path "$PSScriptRoot/../../..").Path
$work = Join-Path $services ('build/upgrade-check/' + [guid]::NewGuid().ToString('N'))
$inputFolder = Join-Path $work 'input'
New-Item -ItemType Directory -Path $inputFolder | Out-Null
$versions = foreach ($source in @($PreviousSetup,$NextSetup)) {
    $file = Get-Item -LiteralPath $source
    if ($file.Name -notmatch '^Galaxy-Shooter-(\d+\.\d+\.\d+)-Setup\.exe$') { throw $file.Name }
    $Matches[1]
}
if ([version]$versions[0] -ge [version]$versions[1]) { throw 'Expected an upgrade' }
Copy-Item -LiteralPath $PreviousSetup -Destination "$inputFolder/previous.exe"
Copy-Item -LiteralPath $NextSetup -Destination "$inputFolder/next.exe"
Copy-Item -LiteralPath "$PSScriptRoot/RunUpgrade.ps1" -Destination $inputFolder
$versions | Set-Content -Encoding ASCII "$inputFolder/versions.txt"
$cp = "$services/build/installer-input/*"
& javac --release 17 -encoding UTF-8 -cp $cp -d $inputFolder "$PSScriptRoot/UpgradeProbe.java"
if ($LASTEXITCODE) { throw 'UpgradeProbe compilation failed' }
$fixture = New-Item -ItemType Directory -Path "$inputFolder/fixture"
$baseScore = 500
foreach ($name in @('progress','experimental','stable')) {
    $score = $baseScore
    [IO.File]::WriteAllText("$fixture/$name.sav","3|21|$($score-420)|2|3|1|5|HARDCORE|70|2|MOUSE")
    foreach ($mode in @('EASY','NORMAL','HARDCORE')) {
        [IO.File]::WriteAllText("$fixture/$name.sav.$mode.scores","$score`t21`tTestPilot`n")
        $score++
    }
    $baseScore += 100
}
foreach ($channel in @('stable','experimental')) {
    & java '-Dgalaxy.upgradeTest=true' "-Dgalaxy.releaseChannel=$channel" "-Dgalaxy.dataDirectory=$fixture" -cp "$inputFolder;$cp" com.mrtgames.core.save.UpgradeProbe
    if ($LASTEXITCODE) { throw 'Fixture check failed' }
}
$escaped = [Security.SecurityElement]::Escape($inputFolder)
@"
<Configuration>
  <Networking>Disable</Networking>
  <ClipboardRedirection>Disable</ClipboardRedirection>
  <MappedFolders><MappedFolder>
    <HostFolder>$escaped</HostFolder>
    <SandboxFolder>C:\GSProbe</SandboxFolder>
    <ReadOnly>true</ReadOnly>
  </MappedFolder></MappedFolders>
  <LogonCommand><Command>powershell.exe -NoProfile -NoExit -ExecutionPolicy RemoteSigned -File C:\GSProbe\RunUpgrade.ps1</Command></LogonCommand>
</Configuration>
"@ | Set-Content -Encoding UTF8 "$work/Check.wsb"
Write-Output "$work/Check.wsb"
