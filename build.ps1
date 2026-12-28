$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$server = 'E:\LLSMP\LagLegal\server'
$javac = 'C:\Program Files\Java\jdk-25.0.4\bin\javac.exe'
$jarTool = 'C:\Program Files\Java\jdk-25.0.4\bin\jar.exe'

if (-not (Test-Path $javac)) { $javac = 'C:\Users\Kayky\Desktop\jdk-25.0.4_windows-x64_bin\jdk-25.0.4\bin\javac.exe' }
if (-not (Test-Path $jarTool)) { $jarTool = 'C:\Users\Kayky\Desktop\jdk-25.0.4_windows-x64_bin\jdk-25.0.4\bin\jar.exe' }

$libs = @(Get-ChildItem -LiteralPath "$server\libraries" -Recurse -Filter '*.jar' |
        Where-Object { Test-Path -LiteralPath $_.FullName } |
        ForEach-Object { $_.FullName.Replace('\', '/') })
$api = "$server\libraries\io\papermc\paper\paper-api\26.3.build.278-stable\paper-api-26.3.build.278-stable.jar".Replace('\', '/')
$serverJar = "$server\versions\26.3\paper-26.3.jar".Replace('\', '/')
$annotations = (Join-Path $root 'dev-libs\annotations-26.0.2.jar').Replace('\', '/')
$cp = ($libs + $api + $serverJar + $annotations) -join ';'

$classes = (Join-Path $root 'build\classes').Replace('\', '/')
$buildDir = Join-Path $root 'build'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
if (Test-Path $classes) { Get-ChildItem $classes -Recurse -File | Remove-Item -Force }

$sources = @(Get-ChildItem -LiteralPath "$root\src\main\java" -Recurse -Filter '*.java' | ForEach-Object { $_.FullName.Replace('\', '/') })
$argFile = Join-Path $buildDir 'javac.args'
$quotedSources = $sources | ForEach-Object { '"' + $_ + '"' }
$argLines = @(
    '-encoding', 'UTF-8',
    '--release', '21',
    '-cp', "`"$cp`"",
    '-d', "`"$classes`"",
    '-nowarn'
) + $quotedSources
[System.IO.File]::WriteAllLines($argFile, $argLines, (New-Object System.Text.UTF8Encoding($false)))

& $javac "@$argFile"
if ($LASTEXITCODE -ne 0) { throw "javac falhou com codigo $LASTEXITCODE" }

Get-ChildItem -LiteralPath "$root\src\main\resources" -File | ForEach-Object {
    Copy-Item -LiteralPath $_.FullName -Destination $classes -Force
}
$outJar = Join-Path $buildDir 'I8Haunt-1.2.0.jar'
if (Test-Path $outJar) { Remove-Item -LiteralPath $outJar -Force }
Push-Location $classes
try {
    & $jarTool cf $outJar .
    if ($LASTEXITCODE -ne 0) { throw "jar falhou com codigo $LASTEXITCODE" }
} finally { Pop-Location }

"BUILD OK: $outJar"
