param(
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$WixHome = $env:WIX
)

$ErrorActionPreference = 'Stop'

$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$buildDirectory = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot 'build'))
$buildPrefix = $buildDirectory.TrimEnd('\') + '\'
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
$jpackageExe = Join-Path $JdkHome 'bin\jpackage.exe'
$jlinkExe = Join-Path $JdkHome 'bin\jlink.exe'
$jarExe = Join-Path $JdkHome 'bin\jar.exe'
$jmodExe = Join-Path $JdkHome 'bin\jmod.exe'
foreach ($requiredTool in @($jpackageExe, $jlinkExe, $jarExe, $jmodExe)) {
    if (-not (Test-Path -LiteralPath $requiredTool -PathType Leaf)) {
        throw "Required JDK 17 tool was not found: $requiredTool"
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

function Remove-BuildArtifact {
    param([Parameter(Mandatory = $true)][string]$Path)

    $fullPath = [System.IO.Path]::GetFullPath($Path)
    if (-not $fullPath.StartsWith($buildPrefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw "Refusing to remove a path outside the build directory: $fullPath"
    }
    if (Test-Path -LiteralPath $fullPath) {
        Remove-Item -LiteralPath $fullPath -Recurse -Force
    }
}

function Get-WixBinDirectory {
    param([string]$ConfiguredHome)

    if (-not [string]::IsNullOrWhiteSpace($ConfiguredHome)) {
        foreach ($candidateBin in @($ConfiguredHome, (Join-Path $ConfiguredHome 'bin'))) {
            if ((Test-Path -LiteralPath (Join-Path $candidateBin 'candle.exe') -PathType Leaf) -and
                    (Test-Path -LiteralPath (Join-Path $candidateBin 'light.exe') -PathType Leaf)) {
                return $candidateBin
            }
        }
        throw "WiX Toolset was not found under WIX/WixHome: $ConfiguredHome"
    }

    $knownHomes = @(
        'C:\Program Files (x86)\WiX Toolset v3.14',
        'C:\Program Files\WiX Toolset v3.14',
        'C:\Program Files (x86)\WiX Toolset v3.11',
        'C:\Program Files\WiX Toolset v3.11'
    )
    foreach ($knownHome in $knownHomes) {
        if ((Test-Path -LiteralPath (Join-Path $knownHome 'bin\candle.exe') -PathType Leaf) -and
                (Test-Path -LiteralPath (Join-Path $knownHome 'bin\light.exe') -PathType Leaf)) {
            return Join-Path $knownHome 'bin'
        }
    }

    $toolDirectory = Join-Path $buildDirectory 'tools\wix3141'
    $candle = Get-ChildItem -LiteralPath $toolDirectory -Filter 'candle.exe' -File -Recurse -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if ($candle) {
        return Split-Path -Parent $candle.FullName
    }

    New-Item -ItemType Directory -Path $toolDirectory -Force | Out-Null
    $archivePath = Join-Path $toolDirectory 'wix314-binaries.zip'
    $downloadUrl = 'https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip'
    Write-Output 'Downloading the official portable WiX Toolset 3.14.1 binaries for jpackage...'
    Invoke-WebRequest -Uri $downloadUrl -OutFile $archivePath
    Expand-Archive -LiteralPath $archivePath -DestinationPath $toolDirectory -Force

    $candle = Get-ChildItem -LiteralPath $toolDirectory -Filter 'candle.exe' -File -Recurse |
        Select-Object -First 1
    if (-not $candle) {
        throw "The downloaded WiX archive did not contain candle.exe: $toolDirectory"
    }
    $wixBinDirectory = Split-Path -Parent $candle.FullName
    if (-not (Test-Path -LiteralPath (Join-Path $wixBinDirectory 'light.exe') -PathType Leaf)) {
        throw "The downloaded WiX directory did not contain light.exe: $wixBinDirectory"
    }
    return $wixBinDirectory
}

$gradleWrapper = Join-Path $projectRoot 'gradlew.bat'
& $gradleWrapper -p $projectRoot ':lwjgl3:installDist' '--no-daemon'
if ($LASTEXITCODE -ne 0) {
    throw 'Gradle failed to build the desktop distribution.'
}

$installLibDirectory = Join-Path $PSScriptRoot 'build\install\lwjgl3\lib'
if (-not (Test-Path -LiteralPath $installLibDirectory -PathType Container)) {
    throw "The built game dependencies were not found: $installLibDirectory"
}

$mainJarName = "lwjgl3-$version.jar"
$mainJarPath = Join-Path $installLibDirectory $mainJarName
if (-not (Test-Path -LiteralPath $mainJarPath -PathType Leaf)) {
    throw "The desktop launcher JAR was not found: $mainJarPath"
}
$jarEntries = & $jarExe 'tf' $mainJarPath
if ($LASTEXITCODE -ne 0 -or $jarEntries -notcontains 'com/mrtgames/lwjgl3/Lwjgl3Launcher.class') {
    throw "The launcher class was not found in $mainJarPath"
}

$packageInputDirectory = Join-Path $buildDirectory 'installer-input'
$runtimeDirectory = Join-Path $buildDirectory 'bundled-runtime'
$distributionDirectory = Join-Path $buildDirectory 'distributions'
$jpackageSourceDirectory = Join-Path $buildDirectory 'jpackage-jmod-source'
$jpackageResourceDirectory = Join-Path $buildDirectory 'jpackage-resource'
$iconPath = Join-Path $buildDirectory 'galaxy-shooter.ico'
$jpackageOutputPath = Join-Path $buildDirectory "Galaxy Shooter-$version.msi"
$setupPath = Join-Path $distributionDirectory "Galaxy-Shooter-$version-Setup.exe"

foreach ($artifact in @(
        $packageInputDirectory, $runtimeDirectory, $jpackageSourceDirectory, $jpackageResourceDirectory,
        $iconPath, $jpackageOutputPath, $setupPath)) {
    Remove-BuildArtifact -Path $artifact
}
New-Item -ItemType Directory -Path $packageInputDirectory -Force | Out-Null
New-Item -ItemType Directory -Path $distributionDirectory -Force | Out-Null

Copy-Item -Path (Join-Path $installLibDirectory '*.jar') -Destination $packageInputDirectory -Force

# Вспомогательное окно установки использует системную .NET Framework и переживает замену Java.
$compiler = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
$helper = Join-Path $packageInputDirectory 'UpdateInstaller.exe'
$payloadSource = Join-Path $PSScriptRoot 'windows\MsiPayload.cs'
$wpf = Join-Path (Split-Path $compiler) 'WPF'
$art = Join-Path $projectRoot 'assets\com\mrtGames\res'
$windowsSource = Join-Path $PSScriptRoot 'windows'
$setupName = [IO.Path]::GetFileNameWithoutExtension($setupPath)
$fontResources = Join-Path $buildDirectory "$setupName.g.resources"
$writer = [Resources.ResourceWriter]::new($fontResources)
$fontStream = [IO.File]::OpenRead((Join-Path $art 'fonts\Rajdhani-Bold.ttf'))
try {
    $writer.AddResource('fonts/rajdhani-bold.ttf', $fontStream, $false)
    $writer.Generate()
} finally {
    $writer.Dispose()
    $fontStream.Dispose()
}
$assemblyInfo = Join-Path $buildDirectory 'SetupVersion.cs'
Set-Content -LiteralPath $assemblyInfo -Value ('[assembly:System.Reflection.AssemblyVersion("' + $version + '.0")]') -Encoding ascii
function Get-WindowResources([string]$name) {
    @("/reference:$wpf\PresentationFramework.dll","/reference:$wpf\PresentationCore.dll","/reference:$wpf\WindowsBase.dll",'/reference:System.Xaml.dll',
      "/resource:$fontResources,$name.g.resources","/resource:$windowsSource\Setup.xaml,setup.xaml",
      "/resource:$art\img\ship.png,ship.png","/resource:$art\img\space-flythrough-background.gif,stars.gif",
      "/resource:$art\fonts\OFL.txt,OFL.txt",$assemblyInfo,(Join-Path $windowsSource 'GameWindow.cs'))
}
$helperResources = Get-WindowResources 'UpdateInstaller'
$removeResources = Get-WindowResources 'Uninstall'
& $compiler /nologo /target:winexe /optimize+ /codepage:65001 "/out:$helper" @helperResources (Join-Path $PSScriptRoot 'windows\UpdateInstaller.cs') $payloadSource
if ($LASTEXITCODE -ne 0) { throw 'Failed to build the Windows update helper.' }

# В установщик входят только нативные библиотеки Windows x64 и общая desktop-библиотека LibGDX.
$packageLibDirectory = $packageInputDirectory
Get-ChildItem -LiteralPath $packageLibDirectory -File -Filter '*-natives-*' |
    Where-Object {
        $_.Name -notmatch '-natives-windows\.jar$' -and
        $_.Name -notmatch '-natives-desktop\.jar$'
    } |
    Remove-Item -Force

if (-not (Get-ChildItem -LiteralPath $packageLibDirectory -File -Filter '*-natives-windows.jar')) {
    throw 'LWJGL native libraries for Windows x64 were not found in the package.'
}
if (-not (Get-ChildItem -LiteralPath $packageLibDirectory -File -Filter '*-natives-desktop.jar')) {
    throw 'LibGDX desktop native libraries were not found in the package.'
}

# LWJGL использует Unsafe, а HTTPS-соединению с GitHub нужен провайдер jdk.crypto.ec.
& $jlinkExe `
    '--add-modules' 'java.se,jdk.unsupported,jdk.crypto.ec' `
    '--strip-debug' '--no-header-files' '--no-man-pages' '--compress=2' `
    '--output' $runtimeDirectory
if ($LASTEXITCODE -ne 0) {
    throw 'jlink failed to create the bundled Java runtime.'
}

# Упаковываем логотип игры в формат ICO, который ожидает Windows-установщик.
$logoPath = Join-Path $projectRoot 'assets\com\mrtGames\res\img\logo.png'
if (-not (Test-Path -LiteralPath $logoPath -PathType Leaf)) {
    throw "The game icon source was not found: $logoPath"
}
$pngBytes = [System.IO.File]::ReadAllBytes($logoPath)
if ($pngBytes.Length -lt 24 -or $pngBytes[0] -ne 137 -or $pngBytes[1] -ne 80) {
    throw "The game icon source is not a valid PNG: $logoPath"
}
$iconWidth = ([int]$pngBytes[16] -shl 24) -bor ([int]$pngBytes[17] -shl 16) -bor
    ([int]$pngBytes[18] -shl 8) -bor [int]$pngBytes[19]
$iconHeight = ([int]$pngBytes[20] -shl 24) -bor ([int]$pngBytes[21] -shl 16) -bor
    ([int]$pngBytes[22] -shl 8) -bor [int]$pngBytes[23]
if ($iconWidth -gt 256 -or $iconHeight -gt 256 -or $iconWidth -lt 1 -or $iconHeight -lt 1) {
    throw "The game icon must be between 1 and 256 pixels per side: ${iconWidth}x${iconHeight}"
}
$iconStream = [System.IO.File]::Create($iconPath)
$iconWriter = [System.IO.BinaryWriter]::new($iconStream)
try {
    $iconWriter.Write([UInt16]0)
    $iconWriter.Write([UInt16]1)
    $iconWriter.Write([UInt16]1)
    $iconWriter.Write([byte]$(if ($iconWidth -eq 256) { 0 } else { $iconWidth }))
    $iconWriter.Write([byte]$(if ($iconHeight -eq 256) { 0 } else { $iconHeight }))
    $iconWriter.Write([byte]0)
    $iconWriter.Write([byte]0)
    $iconWriter.Write([UInt16]1)
    $iconWriter.Write([UInt16]32)
    $iconWriter.Write([UInt32]$pngBytes.Length)
    $iconWriter.Write([UInt32]22)
    $iconWriter.Write($pngBytes)
} finally {
    $iconWriter.Dispose()
}

$wixBinDirectory = Get-WixBinDirectory -ConfiguredHome $WixHome
$env:PATH = $wixBinDirectory + [System.IO.Path]::PathSeparator + $env:PATH

# В WiX-шаблоне jpackage равные версии попадают в ветку запрета понижения.
# Настраиваем диапазоны: тот же номер считается переустановкой, версия ниже — апгрейдом,
# а более новая установленная версия по-прежнему защищена от замены старой.
$jpackageModule = Join-Path $JdkHome 'jmods\jdk.jpackage.jmod'
if (-not (Test-Path -LiteralPath $jpackageModule -PathType Leaf)) {
    throw "The jpackage module was not found: $jpackageModule"
}
& $jmodExe 'extract' '--dir' $jpackageSourceDirectory $jpackageModule
if ($LASTEXITCODE -ne 0) {
    throw 'Failed to read the Windows installer template from the JDK.'
}

$sourceResourceDirectory = Join-Path $jpackageSourceDirectory 'classes\jdk\jpackage\internal\resources'
$mainWixTemplate = Join-Path $sourceResourceDirectory 'main.wxs'
$overridesTemplate = Join-Path $sourceResourceDirectory 'overrides.wxi'
foreach ($templatePath in @($mainWixTemplate, $overridesTemplate)) {
    if (-not (Test-Path -LiteralPath $templatePath -PathType Leaf)) {
        throw "The jpackage WiX template was not found: $templatePath"
    }
}
New-Item -ItemType Directory -Path $jpackageResourceDirectory -Force | Out-Null
Copy-Item -LiteralPath $overridesTemplate -Destination $jpackageResourceDirectory -Force
$mainWix = Get-Content -LiteralPath $mainWixTemplate -Raw
$upgradeBoundary = 'IncludeMaximum="$(var.JpUpgradeVersionOnlyDetectUpgrade)" />'
$downgradeBoundary = 'IncludeMinimum="$(var.JpUpgradeVersionOnlyDetectDowngrade)" />'
if (-not $mainWix.Contains($upgradeBoundary) -or -not $mainWix.Contains($downgradeBoundary)) {
    throw 'The jpackage WiX template has an unexpected upgrade rule format.'
}
$mainWix = $mainWix.Replace($upgradeBoundary, 'IncludeMaximum="yes" />')
$mainWix = $mainWix.Replace($downgradeBoundary, 'IncludeMinimum="no" />')
$featureAnchor = '<ComponentGroupRef Id="Shortcuts"/>'
if (-not $mainWix.Contains($featureAnchor)) { throw 'Windows shortcut feature was not found.' }
$links = [xml](Get-Content -LiteralPath (Join-Path $PSScriptRoot 'windows\uninstall-shortcuts.wxi') -Raw)
$uninstaller = Join-Path $buildDirectory 'Uninstall.exe'
& $compiler /nologo /target:winexe /platform:x64 /optimize+ /codepage:65001 "/out:$uninstaller" @removeResources (Join-Path $PSScriptRoot 'windows\Uninstall.cs')
if ($LASTEXITCODE -ne 0) { throw 'Failed to build Uninstall.exe.' }
$links.SelectSingleNode('//*[@Id="GameUninstaller"]').SetAttribute('Source', $uninstaller)
$mainWix = $mainWix.Replace($featureAnchor, $featureAnchor + '<ComponentRef Id="UninstallLinks"/><ComponentRef Id="UninstallProgram"/>')
$mainWix = $mainWix.Replace('</Product>', $links.DocumentElement.InnerXml + '</Product>')
Set-Content -LiteralPath (Join-Path $jpackageResourceDirectory 'main.wxs') -Value $mainWix -Encoding UTF8

$jpackageArguments = @(
    '--type', 'msi',
    '--name', 'Galaxy Shooter',
    '--input', $packageInputDirectory,
    '--main-jar', $mainJarName,
    '--main-class', 'com.mrtgames.lwjgl3.Lwjgl3Launcher',
    '--dest', $buildDirectory,
    '--resource-dir', $jpackageResourceDirectory,
    '--app-version', $version,
    '--vendor', 'MRT Games',
    '--description', 'Arcade space shooter Galaxy Shooter',
    '--icon', $iconPath,
    '--runtime-image', $runtimeDirectory,
    '--java-options', '-Dfile.encoding=UTF-8',
    '--win-dir-chooser',
    '--win-shortcut',
    '--win-menu',
    '--win-menu-group', 'Galaxy Shooter',
    '--win-per-user-install',
    '--win-upgrade-uuid', '08E87823-9E2E-48E1-AF53-6A2F9231C2A1'
)

& $jpackageExe @jpackageArguments
if ($LASTEXITCODE -ne 0) {
    throw 'jpackage failed to create the Windows installer.'
}
if (-not (Test-Path -LiteralPath $jpackageOutputPath -PathType Leaf)) {
    throw "jpackage did not produce the expected installer: $jpackageOutputPath"
}
# Мастер и существующие автообновляторы используют один и тот же вложенный MSI.
$setupArgs = @('/nologo','/target:winexe','/platform:x64','/optimize+','/codepage:65001',
    "/out:$setupPath","/win32icon:$iconPath",$payloadSource,(Join-Path $windowsSource 'Setup.cs'))
$setupResources = Get-WindowResources $setupName
& $compiler @setupArgs @setupResources
if ($LASTEXITCODE -ne 0) { throw 'Failed to build the setup wizard.' }
if (-not ('EmbedMsi' -as [type])) { Add-Type -Path (Join-Path $windowsSource 'EmbedMsi.cs') }
[EmbedMsi]::Add($setupPath, $jpackageOutputPath)

$setupHash = (Get-FileHash -LiteralPath $setupPath -Algorithm SHA256).Hash
$setupSize = [Math]::Round((Get-Item -LiteralPath $setupPath).Length / 1MB, 1)
Write-Output "Windows installer created: $setupPath"
Write-Output "Size: $setupSize MB"
Write-Output "SHA-256: $setupHash"
Write-Output 'The installer includes Java 17, creates a desktop shortcut, and does not open a console window.'
