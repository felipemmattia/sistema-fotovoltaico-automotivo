<#
.SYNOPSIS
    Servico 24/7 para manter o Dashboard no ar com dominio fixo DuckDNS (telemetriafv.duckdns.org).
.DESCRIPTION
    1. Inicia o servidor backend Node.js nativamente na porta 3000 (sem depender do Docker Desktop estar aberto).
    2. Atualiza o registro A do DuckDNS (telemetriafv.duckdns.org -> 185.199.108.153).
    3. Inicia e supervisiona o tunel HTTPS Cloudflare em segundo plano, sem poluir o terminal.
    4. Sincroniza automaticamente a URL viva do tunel com a branch gh-pages para acesso mundial imediato.
    5. Registra inicializacao automatica silenciosa no Windows (Startup).
#>

param(
    [int]$LocalPort = 3000,
    [switch]$RegisterStartup = $true,
    [switch]$Background = $false
)

$ErrorActionPreference = "SilentlyContinue"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$projectRoot = Split-Path -Parent $PSScriptRoot
$backendDir = Join-Path $projectRoot "dashboard\backend"
$binDir = Join-Path $PSScriptRoot "bin"
$cloudflaredExe = Join-Path $binDir "cloudflared.exe"
$tunnelLog = Join-Path $binDir "tunnel_live.log"
$supervisorLog = Join-Path $binDir "supervisor.log"
$envDuckFile = Join-Path $projectRoot ".env.duckdns"

if (-not (Test-Path $binDir)) {
    New-Item -ItemType Directory -Path $binDir -Force | Out-Null
}

function Write-SupLog([string]$msg) {
    $ts = (Get-Date).ToString("yyyy-MM-dd HH:mm:ss")
    Add-Content -Path $supervisorLog -Value "[$ts] $msg" -ErrorAction SilentlyContinue
}
Write-SupLog "Supervisor iniciado (PID=$PID, Background=$Background)"

# 0. Garante Node.js e GitHub CLI portateis (funciona sem winget e sem permissao de Administrador!)
function Ensure-PortableNode {
    $cmd = Get-Command node -ErrorAction SilentlyContinue
    if ($cmd -and $cmd.Source) { return $cmd.Source }

    $localNodeDir = Join-Path $binDir "node"
    $localNodeExe = Join-Path $localNodeDir "node.exe"
    if (Test-Path $localNodeExe) {
        $env:PATH = "$localNodeDir;$env:PATH"
        return $localNodeExe
    }

    Write-Host "[SETUP] Node.js nao encontrado. Baixando versao portatil (sem precisar de Admin)..." -ForegroundColor Cyan
    $nodeVer = "v22.23.5"
    $zipPath = Join-Path $binDir "node-portable.zip"
    $extractTmp = Join-Path $binDir "node-tmp"
    Invoke-WebRequest -Uri "https://nodejs.org/dist/$nodeVer/node-$nodeVer-win-x64.zip" -OutFile $zipPath -UseBasicParsing
    if (Test-Path $extractTmp) { Remove-Item $extractTmp -Recurse -Force }
    Expand-Archive -Path $zipPath -DestinationPath $extractTmp -Force
    $innerDir = Get-ChildItem $extractTmp -Directory | Select-Object -First 1
    if ($innerDir) {
        if (Test-Path $localNodeDir) { Remove-Item $localNodeDir -Recurse -Force }
        Move-Item -Path $innerDir.FullName -Destination $localNodeDir
    }
    Remove-Item $zipPath, $extractTmp -Recurse -Force -ErrorAction SilentlyContinue
    $env:PATH = "$localNodeDir;$env:PATH"
    Write-Host "[OK] Node.js portatil instalado em $localNodeDir" -ForegroundColor Green
    return $localNodeExe
}

function Ensure-PortableGh {
    $candidates = @(
        (Join-Path $binDir "gh\bin\gh.exe"),
        (Join-Path $binDir "bin\gh.exe")
    )
    foreach ($c in $candidates) {
        if (Test-Path $c) { return $c }
    }
    $cmd = Get-Command gh -ErrorAction SilentlyContinue
    if ($cmd -and $cmd.Source) { return $cmd.Source }

    Write-Host "[SETUP] GitHub CLI (gh) nao encontrado. Baixando versao portatil..." -ForegroundColor Cyan
    $ghVer = "2.106.0"
    $zipPath = Join-Path $binDir "gh-portable.zip"
    $ghDir = Join-Path $binDir "gh"
    Invoke-WebRequest -Uri "https://github.com/cli/cli/releases/download/v$ghVer/gh_${ghVer}_windows_amd64.zip" -OutFile $zipPath -UseBasicParsing
    if (Test-Path $ghDir) { Remove-Item $ghDir -Recurse -Force }
    Expand-Archive -Path $zipPath -DestinationPath $ghDir -Force
    Remove-Item $zipPath -Force -ErrorAction SilentlyContinue
    $ghExeFound = Join-Path $ghDir "bin\gh.exe"
    Write-Host "[OK] GitHub CLI portatil pronto em $ghExeFound" -ForegroundColor Green
    return $ghExeFound
}

$script:NodeExe = Ensure-PortableNode
$script:GhExe = Ensure-PortableGh

# Verifica login no GitHub CLI SOMENTE em execucao interativa e se o arquivo hosts.yml ainda nao existir.
# Em modo Background (shell:startup oculto), NUNCA bloqueia esperando Enter caso a rede ainda esteja subindo no boot!
$ghHostsFile = Join-Path $env:APPDATA "GitHub CLI\hosts.yml"
if ((-not $Background) -and (-not (Test-Path $ghHostsFile))) {
    try {
        & $script:GhExe auth status 2>$null | Out-Null
        if ($LASTEXITCODE -ne 0) {
            Write-Host ""
            Write-Host "[ACAO NECESSARIA] Faca login no GitHub UMA UNICA VEZ para publicar o tunel automaticamente:" -ForegroundColor Yellow
            & $script:GhExe auth login --hostname github.com --git-protocol https --web
        }
    } catch {}
}

# 1. Registra PID atual do supervisor
$pidFile = Join-Path $binDir "supervisor.pid"
if (Test-Path $pidFile) {
    $oldPid = Get-Content $pidFile -ErrorAction SilentlyContinue
    if ($oldPid -and ($oldPid -ne "$PID")) {
        Stop-Process -Id ([int]$oldPid) -Force -ErrorAction SilentlyContinue
    }
}
Set-Content -Path $pidFile -Value "$PID" -Force

# 2. Configura atalho de inicializacao silenciosa no Windows (sem abrir janela CMD ao ligar o PC)
if ($RegisterStartup) {
    try {
        $startupFolder = [Environment]::GetFolderPath("Startup")
        $scriptPath = Join-Path $PSScriptRoot "start_public_tunnel.ps1"
        $lnkPath = Join-Path $startupFolder "TelemetriaFV_Servidor_24_7.lnk"
        $wsh = New-Object -ComObject WScript.Shell
        $shortcut = $wsh.CreateShortcut($lnkPath)
        $shortcut.TargetPath = "powershell.exe"
        $shortcut.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$scriptPath`" -Background"
        $shortcut.WorkingDirectory = $projectRoot
        $shortcut.WindowStyle = 7
        $shortcut.Description = "Inicia automaticamente em segundo plano o Servidor e Tunel 24/7 do Sistema Fotovoltaico Automotivo"
        $shortcut.Save()
    } catch {}
}

# 3. Funcao que garante que o servidor Backend (porta 3000) esta rodando (nativo via Node.js ou Docker)
function Ensure-BackendRunning {
    try {
        $hc = Invoke-RestMethod -Uri "http://localhost:$LocalPort/api/health" -TimeoutSec 2 -ErrorAction Stop
        if ($hc -and $hc.status -eq "UP") {
            return $true
        }
    } catch {}

    Write-Host "[SERVIDOR] Iniciando servidor backend local na porta $LocalPort..." -ForegroundColor Cyan

    # Instala dependencias caso ainda nao existam (ex.: primeiro uso no computador da sala de aula)
    $nodeModules = Join-Path $backendDir "node_modules"
    if (-not (Test-Path $nodeModules)) {
        Push-Location $backendDir
        npm install --production --silent 2>$null | Out-Null
        Pop-Location
    }

    $env:PORT = "$LocalPort"
    $env:NODE_ENV = "production"
    $nodeExe = $script:NodeExe
    if (-not $nodeExe) { $nodeExe = "node" }
    Start-Process -FilePath $nodeExe -ArgumentList "server.js" -WorkingDirectory $backendDir -WindowStyle Hidden | Out-Null

    # Aguarda ate 8 segundos para o servidor responder na porta 3000
    for ($i = 0; $i -lt 16; $i++) {
        Start-Sleep -Milliseconds 500
        try {
            $hc = Invoke-RestMethod -Uri "http://localhost:$LocalPort/api/health" -TimeoutSec 2 -ErrorAction Stop
            if ($hc -and $hc.status -eq "UP") {
                Write-Host "[OK] Servidor Backend ativo em http://localhost:$LocalPort" -ForegroundColor Green
                return $true
            }
        } catch {}
    }

    Write-Host "[AVISO] O servidor na porta $LocalPort ainda esta inicializando..." -ForegroundColor Yellow
    return $false
}

# 4. Atualiza DuckDNS (aponta telemetriafv.duckdns.org para o gateway 185.199.108.153)
$duckDomain = "telemetriafv"
$duckToken = $env:DUCKDNS_TOKEN
if (Test-Path $envDuckFile) {
    Get-Content $envDuckFile | ForEach-Object {
        if ($_ -match "^DUCKDNS_DOMAIN=(.+)$") { $duckDomain = $Matches[1].Trim() }
        if ($_ -match "^DUCKDNS_TOKEN=(.+)$")  { $duckToken  = $Matches[1].Trim() }
    }
}
if ($duckToken) {
    try {
        $resp = Invoke-RestMethod -Uri "https://www.duckdns.org/update?domains=$duckDomain&token=$duckToken&ip=185.199.108.153" -TimeoutSec 10 -ErrorAction Stop
        Write-Host "[OK] Dominio DuckDNS verificado: https://$duckDomain.duckdns.org ($resp)" -ForegroundColor Green
    } catch {}
}

# 5. Baixa cloudflared caso nao exista no computador
if (-not (Test-Path $cloudflaredExe)) {
    Write-Host "[TUNNEL] Baixando cliente oficial Cloudflare Tunnel (cloudflared)..." -ForegroundColor Cyan
    $downloadUrl = "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-amd64.exe"
    Invoke-WebRequest -Uri $downloadUrl -OutFile $cloudflaredExe -UseBasicParsing
}

function Publish-TunnelEndpoint([string]$tunnelUrl) {
    $cfgPath = Join-Path $projectRoot "dashboard\frontend\runtime-config.json"
    $jsonObj = [ordered]@{
        domain     = "$duckDomain.duckdns.org"
        tunnel_url = $tunnelUrl
        updated_at = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
    }
    $jsonContent = $jsonObj | ConvertTo-Json -Depth 3
    Set-Content -Path $cfgPath -Value $jsonContent -Encoding UTF8

    $ghExe = $script:GhExe
    if (-not $ghExe) { $ghExe = "gh" }

    for ($attempt = 1; $attempt -le 4; $attempt++) {
        try {
            $b64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($jsonContent))
            $existing = & $ghExe api "repos/felipemmattia/sistema-fotovoltaico-automotivo/contents/runtime-config.json?ref=gh-pages" 2>$null | ConvertFrom-Json
            if ($existing -and $existing.sha) {
                & $ghExe api --method PUT "repos/felipemmattia/sistema-fotovoltaico-automotivo/contents/runtime-config.json" `
                    -f message="chore: update live classroom tunnel endpoint" `
                    -f content="$b64" `
                    -f sha="$($existing.sha)" `
                    -f branch="gh-pages" 2>$null | Out-Null
                if ($LASTEXITCODE -eq 0) {
                    Write-Host "[OK] https://$duckDomain.duckdns.org conectado ao tunel $tunnelUrl" -ForegroundColor Green
                    Write-SupLog "PUBLICADO_OK: $tunnelUrl"
                    return $true
                }
            }
        } catch {}
        Start-Sleep -Seconds (5 * $attempt)
    }
    Write-Host "[AVISO] Falha temporaria ao publicar no GitHub; nova tentativa automatica em breve." -ForegroundColor Yellow
    Write-SupLog "PUBLICACAO_FALHOU_TEMP: $tunnelUrl"
    return $false
}

function Test-GitHubPointsToTunnel([string]$expectedUrl) {
    try {
        $ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
        $raw = Invoke-RestMethod -Uri "https://raw.githubusercontent.com/felipemmattia/sistema-fotovoltaico-automotivo/gh-pages/runtime-config.json?_=$ts" -TimeoutSec 8 -ErrorAction Stop
        return ($raw -and $raw.tunnel_url -eq $expectedUrl)
    } catch {
        return $true
    }
}

Ensure-BackendRunning | Out-Null

Write-Host "=====================================================================" -ForegroundColor Cyan
Write-Host " SERVIDOR 24/7 ATIVO - SISTEMA FOTOVOLTAICO AUTOMOTIVO" -ForegroundColor Cyan
Write-Host " Endereco Oficial: https://$duckDomain.duckdns.org" -ForegroundColor Green
Write-Host " Painel Local:     http://localhost:$LocalPort" -ForegroundColor Yellow
Write-Host "=====================================================================" -ForegroundColor Cyan

# 6. Loop de supervisao 24/7 silencioso e resiliente
while ($true) {
    Ensure-BackendRunning | Out-Null

    Get-Process -Name "cloudflared" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 1
    if (Test-Path $tunnelLog) { Remove-Item $tunnelLog -Force -ErrorAction SilentlyContinue }

    $proc = Start-Process -FilePath $cloudflaredExe `
        -ArgumentList "tunnel --url http://localhost:$LocalPort --no-autoupdate --logfile `"$tunnelLog`"" `
        -WindowStyle Hidden -PassThru

    $publishedUrl = $null
    $isSyncedToGitHub = $false
    $failCount = 0
    $tunnelStartedAt = [DateTime]::UtcNow
    $lastHealthCheck = [DateTime]::UtcNow
    $lastGitHubSyncCheck = [DateTime]::UtcNow

    while ($proc -and (-not $proc.HasExited)) {
        if ((-not $publishedUrl) -and (Test-Path $tunnelLog)) {
            $logText = Get-Content $tunnelLog -Raw -ErrorAction SilentlyContinue
            if ($logText -match "(https://[a-zA-Z0-9-]+\.trycloudflare\.com)") {
                $publishedUrl = $Matches[1]
                Write-Host "[OK] Tunel ativo estabelecido: $publishedUrl" -ForegroundColor Cyan
                $isSyncedToGitHub = Publish-TunnelEndpoint -tunnelUrl $publishedUrl
                $lastHealthCheck = [DateTime]::UtcNow
                $lastGitHubSyncCheck = [DateTime]::UtcNow
            } elseif (([DateTime]::UtcNow - $tunnelStartedAt).TotalSeconds -ge 45) {
                Write-Host "[24/7] Sem URL do tunel apos 45s (rede inicializando). Reiniciando cloudflared..." -ForegroundColor Yellow
                Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
                break
            }
        } elseif ($publishedUrl -and (-not $isSyncedToGitHub) -and (([DateTime]::UtcNow - $lastGitHubSyncCheck).TotalSeconds -ge 20)) {
            $lastGitHubSyncCheck = [DateTime]::UtcNow
            $isSyncedToGitHub = Publish-TunnelEndpoint -tunnelUrl $publishedUrl
        } elseif ($publishedUrl -and (([DateTime]::UtcNow - $lastHealthCheck).TotalSeconds -ge 45)) {
            $lastHealthCheck = [DateTime]::UtcNow
            # Garante primeiro que o backend local esta ativo antes de testar o tunel externo
            Ensure-BackendRunning | Out-Null
            try {
                $hc = Invoke-RestMethod -Uri "$publishedUrl/api/health" -TimeoutSec 12 -ErrorAction Stop
                if ($hc -and $hc.status -eq "UP") {
                    $failCount = 0
                } else {
                    $failCount++
                }
            } catch {
                $failCount++
            }
            if ($failCount -ge 5) {
                Write-Host "[24/7] Reconectando tunel apos mudanca de rede ou suspensao..." -ForegroundColor Yellow
                Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
                break
            }
            # A cada 3 minutos, verifica se o GitHub gh-pages ainda aponta para este tunel (evita ficar dessincronizado apos boot/oscilacao)
            if (([DateTime]::UtcNow - $lastGitHubSyncCheck).TotalSeconds -ge 180) {
                $lastGitHubSyncCheck = [DateTime]::UtcNow
                if (-not (Test-GitHubPointsToTunnel -expectedUrl $publishedUrl)) {
                    Write-Host "[24/7] runtime-config.json dessincronizado no GitHub. Republicando tunel atual..." -ForegroundColor Yellow
                    $isSyncedToGitHub = Publish-TunnelEndpoint -tunnelUrl $publishedUrl
                }
            }
        }
        Start-Sleep -Seconds 3
    }

    Start-Sleep -Seconds 5
}
