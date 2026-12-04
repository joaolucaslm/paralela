# Compila o projeto e gera out/paralela.jar
#   powershell -ExecutionPolicy Bypass -File build.ps1
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\scripts\encontrar-jdk.ps1"
$bin = Find-JdkBin
Write-Host "Usando JDK: $bin"

Push-Location $PSScriptRoot
try {
    if (Test-Path out) { Remove-Item out -Recurse -Force }
    New-Item -ItemType Directory out\classes | Out-Null

    # lista de fontes num arquivo de argumentos (barras normais e aspas: seguro com espaços no caminho)
    Get-ChildItem src -Recurse -Filter *.java |
        ForEach-Object { '"' + ($_.FullName -replace '\\', '/') + '"' } |
        Set-Content out\fontes.txt -Encoding ascii

    & "$bin\javac.exe" -encoding UTF-8 --release 17 -Xlint:deprecation,unchecked `
        -d out\classes -cp lib\jocl-2.0.4.jar '@out\fontes.txt'
    if ($LASTEXITCODE -ne 0) { throw 'Falha na compilação.' }

    # kernel OpenCL vai junto no classpath
    $raiz = (Resolve-Path src).Path
    Get-ChildItem src -Recurse -Filter *.cl | ForEach-Object {
        $destino = Join-Path out\classes $_.FullName.Substring($raiz.Length + 1)
        New-Item -ItemType Directory -Force (Split-Path $destino) | Out-Null
        Copy-Item $_.FullName $destino
    }

    Set-Content out\MANIFEST.MF 'Class-Path: ../lib/jocl-2.0.4.jar' -Encoding ascii
    & "$bin\jar.exe" --create --file out\paralela.jar --manifest out\MANIFEST.MF --main-class paralela.Main -C out\classes .
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao gerar o jar.' }
    Write-Host 'OK: out\paralela.jar'
} finally {
    Pop-Location
}
