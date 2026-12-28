param(
    [string]$SourceDir = 'C:\Users\Kayky\Desktop\Dublagens do I8'
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$template = Join-Path $root 'resource-pack-template'
$voiceOut = Join-Path $template 'assets\i8boss\sounds\voice'
$zipOut = Join-Path $root 'build\I8BossFight-ResourcePack.zip'

if (-not (Test-Path -LiteralPath $SourceDir)) {
    throw "Pasta de dublagens nao encontrada: $SourceDir"
}

$files = @(Get-ChildItem -LiteralPath $SourceDir -Filter '*.ogg' -File)
if ($files.Count -eq 0) {
    Write-Host "Nenhum arquivo .ogg encontrado ainda em: $SourceDir"
    Write-Host "Coloque os 25 arquivos .ogg listados em ROTEIRO_DUBLAGEM.md e rode novamente."
    exit 0
}

New-Item -ItemType Directory -Force -Path $voiceOut | Out-Null
Get-ChildItem -LiteralPath $voiceOut -Filter '*.ogg' -File | Remove-Item -Force
foreach ($f in $files) {
    Copy-Item -LiteralPath $f.FullName -Destination (Join-Path $voiceOut $f.Name.ToLowerInvariant()) -Force
}

New-Item -ItemType Directory -Force -Path (Split-Path -Parent $zipOut) | Out-Null
if (Test-Path -LiteralPath $zipOut) { Remove-Item -LiteralPath $zipOut -Force }
Compress-Archive -Path (Join-Path $template '*') -DestinationPath $zipOut -Force
$sha1 = (Get-FileHash -LiteralPath $zipOut -Algorithm SHA1).Hash.ToLowerInvariant()
Write-Host "Resource pack gerado ($($files.Count) audios): $zipOut"
Write-Host "SHA-1: $sha1"
