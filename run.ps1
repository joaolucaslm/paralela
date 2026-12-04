# Executa o programa (compila antes se necessário). Rode a partir da raiz do projeto:
#   powershell -ExecutionPolicy Bypass -File run.ps1 contar amostras\MobyDick.txt whale
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\scripts\encontrar-jdk.ps1"
if (-not (Test-Path "$PSScriptRoot\out\paralela.jar")) { & "$PSScriptRoot\build.ps1" }
$bin = Find-JdkBin
try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch { }
& "$bin\java.exe" -Xmx3g '-Dstdout.encoding=UTF-8' '-Dstderr.encoding=UTF-8' -jar "$PSScriptRoot\out\paralela.jar" @args
exit $LASTEXITCODE
