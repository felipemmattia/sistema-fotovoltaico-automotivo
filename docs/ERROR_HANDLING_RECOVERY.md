# Tratamento de Erros, Diagnóstico Modbus, Resiliência e Soluções de Campo

Este documento consolida todos os mecanismos de tolerância a falhas do sistema, a tabela completa de decodificação dos alarmes da **Epever XTRA 2210N** e o registro técnico dos problemas reais encontrados durante a implantação no veículo e na infraestrutura do SENAI — junto com a solução definitiva adotada para cada um.

---

## 1. Matriz de Resiliência por Camada

| Camada | Falha / Evento | Mecanismo de Proteção e Recuperação Automática |
| :--- | :--- | :--- |
| **Barramento RS485** | Ruído eletromagnético automotivo ou quadro corrompido | Verificação CRC16 Modbus RTU, filtro `filter_out: nan` e *clamping* físico no ESP32-S3 e no backend |
| **Controladora MPPT** | Sobretensão, subtensão, LVD, superaquecimento ou curto de MOSFET | Leitura contínua de `0x3200`, `0x3201` e `0x3202` + alerta visual imediato no cabeçalho do dashboard |
| **Comunicação Serial / Veículo Desligado** | Cabo RS485 solto, perda de Wi-Fi ou bateria desconectada | Timeout de **180 segundos (3 min)** (`offlineDetector.js`) com transição imediata para `Offline` e limpeza de valores para `—` |
| **Rede Wi-Fi do Veículo** | Saída de alcance ou indisponibilidade de uma rede | Lista Multi-Wi-Fi com prioridades (hotspot de contingência em prioridade 100 + redes institucionais) + *Fallback AP* |
| **Túnel HTTPS / Queda de Internet na Sala** | Oscilação da rede ou reinício do PC da sala | Supervisor [`start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) testa `/api/health` a cada 45 s (tolerância de 5 falhas), recria o túnel e atualiza `gh-pages/runtime-config.json`; ESP32-S3 descobre a nova URL em ~15 s via `raw.githubusercontent.com` |
| **Persistência em Disco** | Queda repentina de energia no servidor | Escrita sequencial atômica (*Write-Ahead Log* em `telemetry_history.jsonl`); linhas corrompidas são descartadas com segurança na leitura |
| **Interface Web (Offline / Sinal Fraco)** | Perda temporária de conexão do celular/notebook | Service Worker (`sw.js`) mantém UI em cache; configurações salvam localmente e sincronizam ao reconectar; WebRTC Mesh P2P retransmite pacotes entre espectadores |
| **Aplicativo Android (Clima & Offline)** | Oscilação de túnel, indisponibilidade da WeatherAPI ou ausência de internet | Arquitetura climática em 3 camadas: 1º **WeatherAPI.com** (`BuildConfig.WEATHERAPI_KEY`), 2º fallback gratuito **Open-Meteo `gfs_seamless` + MET.no (Yr.no)** com filtro de garoa fantasma, 3º cache local (`SharedPreferences`) + coordenadas padrão de **Araraquara, SP** + Ponte Uplink Local ESP32-S3 |

---

## 2. Política Estrita de Estado Offline (Zero Dados Falsos ou Obsoletos)

Uma regra crítica de engenharia adotada neste projeto é **jamais apresentar medições antigas como se fossem ao vivo**:
- Se o servidor não receber pacotes do ESP32-S3 por mais de **180 segundos** (ou logo após iniciar antes do primeiro pacote), `GET /api/telemetry/latest` retorna `status.online = false` e `data = null`.
- O frontend ([`dashboard/frontend/js/app.js`](../dashboard/frontend/js/app.js)) limpa imediatamente todas as leituras em tempo real para **`—`**, apaga a coroa solar/partículas da barra de carga e exibe o selo **`Offline`** no cabeçalho, evitando interpretações enganosas durante avaliações técnicas.

---

## 3. Decodificação Completa dos Alarmes Modbus (`validators.js`)

O módulo [`dashboard/backend/validators.js`](../dashboard/backend/validators.js) decodifica em tempo real os três registradores diagnósticos da controladora **Epever XTRA 2210N** (tanto via envio direto HTTPS quanto pelo coletor fallback local `ESP_SENSOR_MAP`):

### 3.1 Registrador `0x3200` — Status da Bateria
- **Bits `D3..D0` (Tensão da Bateria):**
  - `0x00`: Normal
  - `0x01`: **Sobretensão na bateria** (`BAT_OVERVOLT` — erro)
  - `0x02`: **Subtensão na bateria** (`BAT_UNDERVOLT` — aviso)
  - `0x03`: **Desconexão por descarga profunda — LVD** (`BAT_LVD` — erro)
  - `0x04`: **Falha na bateria** (`BAT_FAULT` — erro)
- **Bits `D7..D4` (Temperatura da Bateria — Sensor NTC):**
  - `0x00`: Normal
  - `0x01`: **Superaquecimento na bateria** (`BAT_OVERTEMP` — erro)
  - `0x02`: **Temperatura baixa crítica na bateria** (`BAT_LOWTEMP` — aviso)
- **Bit `D8` (`0x0100`):** **Resistência interna anormal da bateria** (`BAT_INT_RES` — aviso)
- **Bit `D15` (`0x8000`):** **Identificação incorreta da tensão nominal** (`SYS_VOLT_ERR` — erro)

### 3.2 Registrador `0x3201` — Status do Equipamento de Carregamento
- **Bits `D15..D14` (Tensão de Entrada FV):**
  - `0x02`: **Sobretensão na entrada FV (painéis)** (`PV_OVERVOLT` — erro)
  - `0x03`: **Erro de tensão na entrada FV** (`PV_VOLT_ERR` — erro)
- **Bit `D13` (`0x2000`):** **MOSFET de carregamento em curto-circuito** (`CHG_MOSFET_SHORT`)
- **Bit `D12` (`0x1000`):** **MOSFET de carregamento ou anti-reverso aberto** (`CHG_MOSFET_OPEN`)
- **Bit `D11` (`0x0800`):** **MOSFET anti-reverso em curto-circuito** (`ANTIREV_MOSFET_SHORT`)
- **Bit `D10` (`0x0400`):** **Sobrecorrente na entrada FV** (`PV_OVERCURRENT`)
- **Bit `D9` (`0x0200`):** **Sobrecorrente na saída de carga** (`LOAD_OVERCURRENT`)
- **Bit `D8` (`0x0100`):** **Curto-circuito na saída de carga** (`LOAD_SHORT`)
- **Bit `D7` (`0x0080`):** **MOSFET de carga em curto-circuito** (`LOAD_MOSFET_SHORT`)
- **Bit `D6` (`0x0040`):** **Desequilíbrio nos circuitos internos** (`CIRCUIT_DISEQ` — aviso)
- **Bit `D4` (`0x0010`):** **Entrada FV em curto-circuito** (`PV_SHORT`)
- **Bits `D3..D2` (Estágio de Carregamento Ativo):**
  - `00`: Em espera / Sem carregamento (`null`)
  - `01`: **`Flutuação`** (*Float*)
  - `02`: **`Boost (Absorção)`**
  - `03`: **`Equalização`**
- **Bit `D1` (`0x0002`):** **Falha interna na controladora MPPT** (`CTRL_FAULT`)

### 3.3 Registrador `0x3202` — Status do Equipamento de Descarga
- **Bit `D11` (`0x0800`):** **Curto-circuito na saída de descarga** (`DIS_OUT_SHORT`)
- **Bit `D10` (`0x0400`):** **Falha ao interromper descarga** (`DIS_STOP_ERR`)
- **Bit `D8` (`0x0100`):** **Tensão de saída anormal** (`DIS_VOLT_ABNORMAL` — aviso)
- **Bit `D6` (`0x0040`):** **Curto-circuito no barramento de alta tensão** (`HV_SIDE_SHORT`)
- **Bit `D5` (`0x0020`):** **Sobretensão no estágio Boost** (`BOOST_OVERVOLT`)
- **Bit `D4` (`0x0010`):** **Sobrecorrente na saída** (`DIS_OVERCURRENT`)

### 3.4 Verificações Complementares por Limites Físicos
Mesmo se um registrador de status estiver zerado, `validators.js` aplica redundância por limites físicos proporcionais à tensão nominal (`scale = 1` para `12 V`, `scale = 2` para `24 V`):
- Tensão da bateria: `>= 15,5 V` (`BAT_OVERVOLT`), `<= 11,2 V` (`BAT_UNDERVOLT`), `<= 10,6 V` (`BAT_LVD`).
- Tensão FV: `>= 95,0 V` (`PV_OVERVOLT`, próximo ao limite de `100 V` da XTRA 2210N).
- Temperatura NTC: `>= 50,0 °C` (erro crítico) / `>= 44,0 °C` (aviso).
- Corrente de carga: `> 20,0 A` (acima da corrente nominal da XTRA 2210N).

---

## 4. Registro de Engenharia: Problemas Reais Encontrados e Soluções Definitivas

Durante os testes em bancada, instalação na Amarok e migração para o servidor da sala de aula, foram diagnosticados e solucionados os seguintes problemas reais:

1. **Travamento do navegador ao abrir o dashboard:**
   - *Causa raiz:* shader WebGL com função RGSS duplicada em `models3d.js`, loop `requestAnimationFrame` contínuo em 60 fps sem repouso e chamadas `getBoundingClientRect()` em 60 fps dentro de `SocBarAnimator` causando *layout reflow thrashing*.
   - *Solução:* limpeza do shader, restauração do modo de repouso (`activeUntil`) quando os modelos 3D estão estáticos e cache de dimensões fora do loop de animação.
2. **Falha de atualização OTA via interface Web HTTP (porta 80) em ~58%:**
   - *Causa raiz:* o antigo loop síncrono de `http_request.post` com timeout de `10 s` travava a fila TCP do ESP-IDF durante o recebimento do binário OTA pela porta 80.
   - *Solução:* redução do timeout HTTP para `3 s`, ativação do **OTA nativo criptografado do ESPHome na porta `3232`** (via uma única gravação USB-C) — atualizações subsequentes passaram a concluir 100% sem fio em 12–27 segundos.
3. **Atraso de 60–90 s e limite da API do GitHub (60 req/h) na descoberta do túnel:**
   - *Causa raiz:* o frontend consultava `api.github.com` antes de `raw.githubusercontent.com` (sujeito a *rate-limit* sem token) e o ESP32-S3 consultava apenas o GitHub Pages (`telemetriafv.duckdns.org/runtime-config.json`), que leva até 90 s para propagar o CDN após cada reinício do servidor.
   - *Solução:* tanto `app.js` quanto `epever_solar_esp32s3.yaml` passaram a priorizar `raw.githubusercontent.com/.../runtime-config.json?_=<timestamp>` (com fallback no DuckDNS), reduzindo a reconexão pós-reinício para **~15 segundos**.
4. **Bloqueio de `winget` e falta de permissão de Administrador no PC da sala do SENAI:**
   - *Causa raiz:* políticas corporativas do Windows impedem execução do `winget` e instaladores administrativos.
   - *Solução:* atualização do [`scripts/start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) para baixar automaticamente versões portáteis oficiais do **Node.js**, **GitHub CLI (`gh`)** e **`cloudflared`** dentro da pasta do usuário (`scripts/bin/`), rodando 100% sem privilégios administrativos.
5. **Redes Wi-Fi WPA3/isoladas ou com *Captive Portal*:**
   - *Causa raiz:* testes práticos no pátio mostraram que a rede WPA2 da sala/oficina fornece internet direta e libera túneis Cloudflare, enquanto outra rede institucional WPA3 conectava sem acesso à internet.
   - *Solução:* remoção das redes sem internet da lista do ESP32-S3 e definição de prioridade `100` para o hotspot pessoal de resgate e `60` para a rede WPA2 institucional validada.
6. **Rompimento mecânico do condutor negativo comum e bloqueador de ignição:**
   - *Causa raiz:* interrupção física do fio negativo em comum derrubou a comunicação e alimentação do módulo; posteriormente, o bloqueador da chave impediu a partida durante os testes na oficina.
   - *Solução:* refeita a conexão firme do negativo comum, validado o barramento com o veículo no pátio e confirmada geração solar real ao vivo.
7. **Site só ficava online após acesso inicial pelo PC da sala após reinício:**
   - *Causa raiz:* o ciclo de sincronização/aquecimento do túnel na inicialização do Windows dependia de uma requisição inicial para disparar a atualização efetiva de roteamento antes que dispositivos externos consultassem `runtime-config.json`.
   - *Solução:* ajuste no supervisor [`scripts/start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) para realizar verificação ativa (*health check* automático) sobre a URL pública recém-criada antes e logo após atualizar `gh-pages/runtime-config.json`, garantindo disponibilidade imediata em qualquer dispositivo externo sem abrir o navegador na sala.
8. **Baixa fidelidade visual do modelo 3D procedural da Amarok no aplicativo Android:**
   - *Causa raiz:* polígonos procedurais desenhados por código em Canvas não atingiam o realismo e acabamento visual esperados para apresentação à banca.
   - *Solução:* substituição pela ilustração isométrica oficial em corte (*cutaway*) da **Volkswagen Amarok Prata** ([`amarok_solar_cutaway.png`](../android-app/app/src/main/res/drawable-nodpi/amarok_solar_cutaway.png)) combinada com máscara de relevo 3D real da bateria ([`amarok_battery_relief.png`](../android-app/app/src/main/res/drawable-nodpi/amarok_battery_relief.png)) e camadas vetoriais reativas em 60 fps.
9. **Cruzamento dos cabos paralelos da bateria na curva da controladora e barra branca escapando nas curvas:**
   - *Causa raiz:* o terminal esquerdo da controladora (`x = 358,5`) descia até a trilha inferior enquanto o direito (`x = 364,5`) dobrava pela trilha superior, causando cruzamento no cotovelo; além disso, o efeito `sheenPos` desenhava um segmento de reta (`drawLine`) de 44 px que cortava para fora nas curvas de 90°.
   - *Solução:* inversão geométrica com afastamento normal constante (`~6 px`) mantendo o terminal esquerdo na trilha interna/superior e o direito na trilha externa/inferior, remoção definitiva do segmento reto `sheenPos` e adição de teste unitário matemático de não-interseção de segmentos (CCW) em [`TelemetryAnalyticsTest.kt`](../android-app/app/src/test/kotlin/br/senai/tcc/telemetriafv/TelemetryAnalyticsTest.kt).
10. **Geolocalização por IP/GPS retornando "Franca" em vez de "Araraquara" e ignorando edição manual:**
    - *Causa raiz:* (a) provedores regionais de internet em Araraquara usam gateway CGNAT roteado via Franca, e usar a localização do celular violava o requisito de exibir o clima **do veículo**; (b) a API de Geocoding da Open-Meteo retorna resultado vazio ao receber sufixo de estado concatenado (ex.: `"Araraquara, SP"`), fazendo o código cair novamente no fallback de IP (`Franca`).
    - *Solução:* remoção completa da geolocalização por IP/GPS do aparelho, vinculação do clima à localização configurada do veículo (**Araraquara, SP** por padrão, sincronizada via `/api/settings`), migração automática que limpa caches antigos (`Franca`) e criação do `WeatherLocationParser` para interpretar formatos como `"Araraquara, SP"`, `"Araraquara - SP"`, `"Araraquara/SP"` e selecionar o município brasileiro correto.
11. **Incoerência visual entre nuvens escuras e clima ensolarado em garagem coberta:**
    - *Causa raiz:* `AmarokSceneLogic` combinava queda de geração (`0 W`) com nebulosidade meteorológica, desenhando nuvens escuras sobre a Amarok mesmo quando o badge abaixo indicava `"Ensolarado · 5% nuvens"`.
    - *Solução:* nuvens passaram a reagir **exclusivamente ao clima meteorológico real**, mantendo o céu limpo em dias ensolarados e informando textualmente nos cards e na aba *Inteligência* que o veículo está sem geração por estar em local coberto ou na sombra.
12. **Site permanecendo offline após ligar o PC da sala pela manhã mesmo com o ESP32-S3 vivo:**
    - *Causa raiz:* na inicialização do Windows (via `shell:startup`), o supervisor [`start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) subia o `node.exe` e o `cloudflared` antes de a interface de rede/DNS estabilizar completamente; a tentativa única de `Publish-TunnelEndpoint` falhava silenciosamente, mas `$publishedUrl` já ficava preenchida, deixando `gh-pages/runtime-config.json` congelado em um túnel antigo de dias anteriores enquanto o ESP32-S3 (`10.193.218.33`) tentava conectar sem sucesso ao endereço expirado.
    - *Solução:* reescrita da publicação em [`scripts/start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) com 4 tentativas imediatas (com *backoff* progressivo), retentativa automática a cada `20 s` enquanto a publicação não for confirmada (`$LASTEXITCODE == 0`), timeout de `45 s` se o `cloudflared` iniciar sem rede e auditoria periódica a cada **3 minutos** contra `raw.githubusercontent.com/.../runtime-config.json` para republicação automática em caso de qualquer dessincronização.
13. **Distorções recorrentes de clima em Araraquara-SP (temperatura 2–3 °C abaixo, `98–100%` nuvens e "garoa fantasma"):**
    - *Causa raiz:* testes ao vivo contra estações oficiais mostraram que Araraquara **não possui estação automática do INMET nem METAR de aeroporto em operação na cidade** (mais próximas: INMET `A711` em São Carlos e METAR `SBRP` em Ribeirão Preto). Consequentemente, modelos numéricos puros de grade — tanto o Open-Meteo `best_match` (que marcava `26,8 °C`, `100% nuvens` e `WMO 51 Garoa` por apenas `0,03 mm` de ruído numérico) quanto a etapa intermediária de consenso `gfs_seamless + MET.no` em dias convectivos (`25 °C / Chovendo / 98%`) — divergiam de referências com fusão de radar/satélite (Samsung Weather marcando `28–30 °C / Encoberto`, sem chuva).
    - *Solução:* integração da **WeatherAPI.com** (plano gratuito `100k req/mês`, consumindo `< 5%` com polling de 10 min) como provedor principal via chave protegida em `android-app/local.properties` → `BuildConfig.WEATHERAPI_KEY` (fora do Git). O novo `WeatherApiCodeMapper` em [`TelemetryModels.kt`](../android-app/app/src/main/kotlin/br/senai/tcc/telemetriafv/data/TelemetryModels.kt) ainda avalia `will_it_rain` e `precip_mm` para evitar chuva falsa em pancadas isoladas, mantendo o consenso gratuito **Open-Meteo `gfs_seamless` + MET.no** (com filtro `< 0,20 mm/h`) como fallback automático sem chave e atualizando o cache com `schema v5`.
