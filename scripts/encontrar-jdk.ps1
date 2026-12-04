# Localiza a pasta bin de um JDK 17+ (JAVA_HOME, PATH, ~/.jdks ou instalações comuns).
function Find-JdkBin {
    $candidatos = @()
    if ($env:JAVA_HOME) { $candidatos += Join-Path $env:JAVA_HOME 'bin' }
    $javac = Get-Command javac -ErrorAction SilentlyContinue
    if ($javac) { $candidatos += Split-Path $javac.Source }
    $candidatos += Get-ChildItem "$env:USERPROFILE\.jdks\*\bin" -Directory -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | ForEach-Object FullName
    $candidatos += Get-ChildItem "$env:ProgramFiles\Java\*\bin", "$env:ProgramFiles\Eclipse Adoptium\*\bin",
        "$env:ProgramFiles\Microsoft\jdk-*\bin", "$env:ProgramFiles\Amazon Corretto\*\bin" -Directory -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | ForEach-Object FullName
    foreach ($c in $candidatos) {
        if (Test-Path (Join-Path $c 'javac.exe')) { return $c }
    }
    throw 'JDK 17+ não encontrado. Instale um JDK ou defina a variável JAVA_HOME.'
}
