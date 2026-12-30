# Этот файл предназначен только для гостевой Windows Sandbox.
$ErrorActionPreference = 'Stop'
if ($env:USERNAME -ne 'WDAGUtilityAccount' -or $PSScriptRoot -ne 'C:\GSProbe') {
    throw 'Windows Sandbox only'
}
$versions = Get-Content "$PSScriptRoot/versions.txt"
$work = New-Item -ItemType Directory -Path "$env:TEMP/UpgradeTrial"
$root = Join-Path $env:LOCALAPPDATA 'Upgrade Test'
if (Test-Path -LiteralPath $root) { throw 'Expected an empty sandbox' }
$exe = Join-Path $root 'Galaxy Shooter.exe'
$install = Start-Process "$PSScriptRoot/previous.exe" -ArgumentList "/quiet /norestart INSTALLDIR=`"$root`"" -PassThru -Wait
if ($install.ExitCode -ne 0 -or (Get-Item $exe).VersionInfo.ProductVersion -ne $versions[0]) {
    throw 'Previous installation failed'
}
Copy-Item "$PSScriptRoot/fixture/*" -Destination $root
Copy-Item "$root/app/UpdateInstaller.exe" -Destination $work
$setup = Join-Path $work 'next.exe'
Copy-Item "$PSScriptRoot/next.exe" -Destination $setup
$hash = (Get-FileHash $setup -Algorithm SHA256).Hash
$session = [guid]::NewGuid().ToString('D')
$arguments = "`"$setup`" `"$root`" $($versions[1]) 0 0 $hash $session"
$helper = Start-Process "$work/UpdateInstaller.exe" -ArgumentList $arguments -PassThru
if (!$helper.WaitForExit(180000) -or $helper.ExitCode -ne 0) { throw 'Update helper failed or timed out' }
if ((Get-Item $exe).VersionInfo.ProductVersion -ne $versions[1]) { throw 'Wrong version after upgrade' }
$deadline = (Get-Date).AddSeconds(90)
do {
    Start-Sleep -Seconds 1
    $game = Get-Process -Name 'Galaxy Shooter' -ErrorAction SilentlyContinue |
        Where-Object {
            $_.Path -eq $exe -and $_.MainWindowHandle -ne 0 -and
                $_.MainWindowTitle -like "Galaxy Shooter*$($versions[1])|FPS: *"
        }
} until ($game -or (Get-Date) -ge $deadline)
if (!$game) { throw 'No restarted game window' }
$cfg = Get-Content -LiteralPath "$root/app/Galaxy Shooter.cfg" -Raw
if ($cfg -notmatch '(?m)^java-options=-Dgalaxy\.releaseChannel=(stable|experimental)\s*$') {
    throw 'Missing release channel in launcher configuration'
}
$channel = $Matches[1]
& "$root/runtime/bin/java.exe" '-Dgalaxy.upgradeTest=true' "-Dgalaxy.releaseChannel=$channel" "-Dgalaxy.dataDirectory=$root" -cp "$PSScriptRoot;$root/app/*" com.mrtgames.core.save.UpgradeProbe
if ($LASTEXITCODE) { throw 'Installed profile check failed' }
Write-Host 'Upgrade and restart detected. Confirm wave 21 and scores in the game (Lab 600/601/602, stable 500/501/502).'
