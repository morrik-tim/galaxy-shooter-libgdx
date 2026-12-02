param(
    [string]$JdkHome = $env:JAVA_HOME
)

$ErrorActionPreference = 'Stop'

$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$versionFile = Join-Path $projectRoot 'assets\com\mrtGames\res\version.txt'
$version = (Get-Content -LiteralPath $versionFile -Raw).Trim()
if ($version -notmatch '^\d+\.\d+\.\d+$') {
    throw "Invalid version in ${versionFile}: $version"
}

if ([string]::IsNullOrWhiteSpace($JdkHome)) {
    $javaCommand = Get-Command java.exe -ErrorAction SilentlyContinue
    if (-not $javaCommand) {
        throw 'Java was not found. Install JDK 17 or set JAVA_HOME.'
    }
    $JdkHome = Split-Path -Parent (Split-Path -Parent $javaCommand.Source)
}

$JdkHome = [System.IO.Path]::GetFullPath($JdkHome)
$javaExe = Join-Path $JdkHome 'bin\java.exe'
$jlinkExe = Join-Path $JdkHome 'bin\jlink.exe'
foreach ($requiredTool in @($javaExe, $jlinkExe)) {
    if (-not (Test-Path -LiteralPath $requiredTool -PathType Leaf)) {
        throw "Required JDK tool was not found: $requiredTool"
    }
}

$jdkReleaseFile = Join-Path $JdkHome 'release'
$jdkRelease = if (Test-Path -LiteralPath $jdkReleaseFile -PathType Leaf) {
    Get-Content -LiteralPath $jdkReleaseFile -Raw
} else {
    ''
}
if ($jdkRelease -notmatch 'JAVA_VERSION="17\.') {
    throw "JDK 17 is required to package the game: $JdkHome"
}

$gradleWrapper = Join-Path $projectRoot 'gradlew.bat'
& $gradleWrapper -p $projectRoot ':lwjgl3:installDist' '--no-daemon'
if ($LASTEXITCODE -ne 0) {
    throw 'Gradle failed to build the desktop distribution.'
}

$installDirectory = Join-Path $projectRoot 'lwjgl3\build\install\lwjgl3'
$installLibDirectory = Join-Path $installDirectory 'lib'
if (-not (Test-Path -LiteralPath $installLibDirectory -PathType Container)) {
    throw "The built game dependencies were not found: $installLibDirectory"
}

$buildDirectory = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot 'build'))
$stagingDirectory = [System.IO.Path]::GetFullPath((Join-Path $buildDirectory 'release-staging'))
$stagingPrefix = $buildDirectory.TrimEnd('\') + '\'
if (-not $stagingDirectory.StartsWith($stagingPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
    throw "Unsafe package staging path: $stagingDirectory"
}

$packageName = "Galaxy-Shooter-$version-Windows-x64"
$packageDirectory = Join-Path $stagingDirectory $packageName
$distributionDirectory = Join-Path $PSScriptRoot 'build\distributions'
$archivePath = Join-Path $distributionDirectory "$packageName.zip"

if (Test-Path -LiteralPath $stagingDirectory) {
    Remove-Item -LiteralPath $stagingDirectory -Recurse -Force
}
New-Item -ItemType Directory -Path $packageDirectory -Force | Out-Null
New-Item -ItemType Directory -Path $distributionDirectory -Force | Out-Null

Copy-Item -Path (Join-Path $installDirectory '*') -Destination $packageDirectory -Recurse -Force

# Keep only native libraries required by Windows x64.
$packageLibDirectory = Join-Path $packageDirectory 'lib'
Get-ChildItem -LiteralPath $packageLibDirectory -File -Filter '*-natives-*' |
    Where-Object {
        $_.Name -notmatch '-natives-windows\.jar$' -and
        $_.Name -notmatch '-natives-desktop\.jar$'
    } |
    Remove-Item -Force

if (-not (Get-ChildItem -LiteralPath $packageLibDirectory -File -Filter '*-natives-windows.jar')) {
    throw 'LWJGL native libraries for Windows x64 were not found in the package.'
}

$runtimeDirectory = Join-Path $packageDirectory 'runtime'
& (Join-Path $JdkHome 'bin\jlink.exe') `
    '--add-modules' 'java.desktop,jdk.unsupported' `
    '--strip-debug' '--no-header-files' '--no-man-pages' '--compress=2' `
    '--output' $runtimeDirectory
if ($LASTEXITCODE -ne 0) {
    throw 'jlink failed to create the bundled Java runtime.'
}

$memoSource = Get-ChildItem -LiteralPath $projectRoot -File -Filter '*JRE.txt' |
    Select-Object -First 1 -ExpandProperty FullName
if (-not $memoSource) {
    throw 'The Russian JRE memo was not found in the project root.'
}
Copy-Item -LiteralPath $memoSource -Destination $packageDirectory

$launcher = @'
@echo off
setlocal
cd /d "%~dp0"
set "JAVA_EXE=%~dp0runtime\bin\java.exe"
if not exist "%JAVA_EXE%" (
  echo Bundled Java was not found. Make sure the archive was fully extracted.
  pause
  exit /b 1
)
"%JAVA_EXE%" -Dfile.encoding=UTF-8 -cp "%~dp0lib\*" com.mrtgames.lwjgl3.Lwjgl3Launcher
if errorlevel 1 pause
endlocal
'@
Set-Content -LiteralPath (Join-Path $packageDirectory 'Start-Galaxy-Shooter.bat') -Value $launcher -Encoding ASCII

if (Test-Path -LiteralPath $archivePath) {
    Remove-Item -LiteralPath $archivePath -Force
}
Compress-Archive -Path $packageDirectory -DestinationPath $archivePath -CompressionLevel Optimal

$archiveHash = (Get-FileHash -LiteralPath $archivePath -Algorithm SHA256).Hash
$archiveSize = [Math]::Round((Get-Item -LiteralPath $archivePath).Length / 1MB, 1)
Write-Output "Package created: $archivePath"
Write-Output "Size: $archiveSize MB"
Write-Output "SHA-256: $archiveHash"
