param([switch]$PrepararSomente)

# Carrega apenas a configuração local deste projeto; a chave continua no ambiente ou no IntelliJ.
$ErrorActionPreference = 'Stop'
$projeto = Split-Path -Parent $PSScriptRoot
$arquivo = Join-Path $projeto '.env.ingestao.local'
if (!(Test-Path -LiteralPath $arquivo)) { throw 'Configure .env.ingestao.local conforme o README.' }
foreach ($linha in Get-Content -LiteralPath $arquivo) {
    if ($linha -match '^([A-Z][A-Z0-9_]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
if (!$PrepararSomente -and !$env:OPENAI_API_KEY) {
    $workspace = Join-Path $projeto '.idea/workspace.xml'
    if (Test-Path -LiteralPath $workspace) {
        [xml]$configuracoes = Get-Content -LiteralPath $workspace -Raw
        $chave = $configuracoes.SelectSingleNode("//env[@name='OPENAI_API_KEY' and @value!='']")
        if ($chave) { $env:OPENAI_API_KEY = $chave.GetAttribute('value') }
    }
    if (!$env:OPENAI_API_KEY) { throw 'OPENAI_API_KEY não está configurada no ambiente nem no IntelliJ.' }
}
if ($PrepararSomente) { $env:SPRING_AI_MODEL_EMBEDDING = 'none' }
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
$jar = Join-Path $projeto 'target/baseia-java-0.0.1-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jar)) { throw 'Execute .\mvnw.cmd package antes de iniciar.' }
# Propriedades JVM encaminham apenas HTTPS ao proxy local; chamadas HTTP ao Qdrant permanecem diretas.
$opcoes = @()
if ($env:BASEIA_HTTP_PROXY_ENABLED -eq 'true') {
    $opcoes += "-Dhttps.proxyHost=$env:BASEIA_HTTP_PROXY_HOST"
    $opcoes += "-Dhttps.proxyPort=$env:BASEIA_HTTP_PROXY_PORT"
    $opcoes += '-Dhttp.nonProxyHosts=localhost|127.*|[::1]'
}
Set-Location -LiteralPath $projeto
& $java @opcoes '-jar' $jar
exit $LASTEXITCODE
