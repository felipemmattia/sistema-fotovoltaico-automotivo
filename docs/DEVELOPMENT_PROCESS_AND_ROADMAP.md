# Processo de Criação, Validação, Melhorias Futuras e Roteiro para a Banca do TCC

Este documento consolida todo o **contexto metodológico, cronológico e estratégico** do projeto **Sistema de Telemetria Fotovoltaica Automotiva** (instalado na **Volkswagen Amarok Prata**, `200 Wp / 12 V / 100 Ah`, em **Araraquara, SP**), estruturado para servir como base direta na redação do documento técnico oficial e na preparação da apresentação para a banca avaliadora do **SENAI**.

---

## 1. Problema, Objetivo Geral e Objetivos Específicos

### 1.1 Problema Identificado
Veículos utilitários, de serviço técnico ou de expedição frequentemente sofrem descarga prematura da bateria automotiva de partida (`12 V`) quando utilizam equipamentos auxiliares com o motor desligado ou permanecem estacionados por longos períodos. Embora a instalação de um módulo fotovoltaico com controladora MPPT resolva a recarga autônoma, controladoras convencionais (como a **Epever XTRA 2210N**) exibem dados apenas em um pequeno visor LCD local dentro da cabine, sem histórico gráfico, sem alertas remotos de falha, sem acesso externo pela internet e sem uma interface intuitiva para diagnóstico rápido.

### 1.2 Objetivo Geral
Projetar, implementar e validar um sistema completo de **telemetria fotovoltaica automotiva em tempo real** — integrando hardware embarcado industrial, servidor 24/7 gratuito com domínio fixo, dashboard web interativo em 3D e aplicativo Android nativo — capaz de monitorar geração solar, estado de carga da bateria (`SOC`), temperatura real e diagnósticos de falha Modbus à distância.

### 1.3 Objetivos Específicos Alcançados
1. Integrar a controladora **Epever XTRA 2210N** a uma placa **Waveshare ESP32-S3-RS485-CAN** via protocolo industrial **RS485 Modbus RTU** (`115200 bps, 8N1`).
2. Calibrar eletronicamente a EEPROM da controladora para o perfil seguro de bateria automotiva selada `12 V / 100 Ah` (sem equalização destrutiva e com proteção de partida `LVD = 11,10 V`).
3. Desenvolver firmware embarcado com Multi-Wi-Fi priorizado, proteção contra dados espúrios (*clamping*), atualização **100% sem fio (OTA porta `3232`)** e descoberta automática de servidor.
4. Implantar infraestrutura **custo zero 24/7** (`https://telemetriafv.duckdns.org`) em um computador cabeado institucional sem exigir privilégios de Administrador nem Docker.
5. Disponibilizar visualização em tempo real tanto na **Web** (com motor 3D WebGL PBR, gráfico histórico e Rede Mesh Cooperativa P2P via WebRTC) quanto em **Aplicativo Android Nativo** (com cena isométrica reativa da Amarok, clima real em Araraquara, tema claro/escuro e diagnóstico completo).

---

## 2. Processo de Criação Passo a Passo (Metodologia Iterativa)

O desenvolvimento seguiu uma abordagem **incremental e iterativa em 6 fases**, validando cada camada em bancada e no veículo real antes de avançar para a seguinte:

```mermaid
flowchart LR
    F1["Fase 1<br/>Hardware &<br/>Calibração MPPT"] --> F2["Fase 2<br/>Firmware ESP32-S3<br/>Multi-Wi-Fi & OTA"]
    F2 --> F3["Fase 3<br/>Backend Node.js<br/>& Servidor 24/7"]
    F3 --> F4["Fase 4<br/>Dashboard Web 3D<br/>& Mesh P2P"]
    F4 --> F5["Fase 5<br/>App Android Nativo<br/>(Amarok + Clima)"]
    F5 --> F6["Fase 6<br/>Refinamento UX,<br/>Testes & Release"]
```

### Fase 1 — Integração Elétrica, RS485 e Calibração Automotiva
- **O que foi feito:** montagem do painel solar `200 Wp` no teto da Amarok, conexão à controladora **Epever XTRA 2210N** (topologia negativo comum), instalação da sonda térmica **NTC** junto à bateria `12 V / 100 Ah`, alimentação do **ESP32-S3** pela saída `Load` regulada em `5,0 V` via conversor Buck **LM2596** e confecção do barramento diferencial RS485 (`RJ45 pinos 3/4 = A, 5/6 = B, 7/8 = GND`).
- **Decisão crítica de engenharia:** criou-se o script [`scripts/configure_epever_automotive.ps1`](../scripts/configure_epever_automotive.ps1) para gravar via Modbus os 15 registradores de bateria (`0x9000`–`0x900E`), travar `12 V` (`0x9067 = 1`), zerar o tempo de equalização (`0x906B = 0`, evitando gaseificação da bateria selada) e manter a saída `Load` ligada ao energizar (`0x903D = 0`, `0x906A = 1`).
- **Lição aprendida em campo:** identificou-se que os pinos `+5V` do conector RJ45 da Epever fornecem apenas `50 mA` (insuficientes para picos Wi-Fi do ESP32-S3), consolidando o uso obrigatório do regulador LM2596 e o procedimento de segurança elétrica contra *backfeed* e *loop* de terra durante gravação USB-C ([`HARDWARE_WIRING.md`](HARDWARE_WIRING.md)).

### Fase 2 — Firmware Embarcado ESPHome (ESP-IDF 5.5)
- **O que foi feito:** desenvolvimento do firmware declarativo [`esphome/epever_solar_esp32s3.yaml`](../esphome/epever_solar_esp32s3.yaml) lendo os 14 registradores Modbus RTU (incluindo os 3 registradores de diagnóstico `0x3200`, `0x3201` e `0x3202`), com controle automático de direção RS485 (`GPIO 21`), Multi-Wi-Fi priorizado (hotspot de resgate em prioridade `100` + rede WPA2 validada em prioridade `60`) e **OTA nativo criptografado na porta `3232`**.
- **Evolução crítica:** nos primeiros testes, a atualização OTA via Web HTTP (porta 80) travava em ~58% por contenção da fila TCP com o envio HTTP síncrono, e a descoberta do túnel via GitHub Pages levava 60–90 s devido ao cache CDN. Reduzindo o timeout HTTP para `3 s`, ativando OTA nativo na porta `3232` e consultando `raw.githubusercontent.com/.../runtime-config.json?_=<millis>`, as atualizações passaram a concluir sem fio em 12–27 s e a reconexão pós-reinício caiu para ~15 s.

### Fase 3 — Backend Node.js e Servidor Portátil 24/7 sem Admin
- **O que foi feito:** criação do servidor Node.js + Express + WebSocket em [`dashboard/backend/`](../dashboard/backend/) com sanitização dupla e decodificação completa de falhas Modbus ([`validators.js`](../dashboard/backend/validators.js)), persistência imune a corrupção via Write-Ahead Log JSONL ([`database.js`](../dashboard/backend/database.js)), detecção estrita de estado offline em 180 s ([`offlineDetector.js`](../dashboard/backend/offlineDetector.js)) e cadência adaptativa controlada pelo servidor (`1 s` a `10 s` conforme RSSI e presença de usuários).
- **Solução para ambiente institucional restrito:** como o PC cabeado da sala do SENAI bloqueava `winget`, Docker e instaladores administrativos, [`scripts/start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) + [`iniciar_servidor_24_7.bat`](../iniciar_servidor_24_7.bat) foram evoluídos para baixar automaticamente binários portáteis oficiais (**Node.js v22 LTS**, **GitHub CLI** e **`cloudflared`**), validar ativamente `/api/health` na inicialização, publicar o túnel em `gh-pages/runtime-config.json` e registrar inicialização silenciosa no Windows (`Startup`), mantendo o domínio fixo **`https://telemetriafv.duckdns.org`** 100% gratuito.

### Fase 4 — Dashboard Web 3D PBR e Rede Mesh Cooperativa P2P
- **O que foi feito:** criação da interface web responsiva (tema claro/escuro), motor **WebGL PBR (Smith-GGX)** sob medida ([`models3d.js`](../dashboard/frontend/js/models3d.js)) sem bibliotecas pesadas, barra de carga animada com partículas proporcionais à potência (`SocBarAnimator`), estimativa de carga total (ETA), gráficos históricos multi-período ([`charts.js`](../dashboard/frontend/js/charts.js)), Service Worker Offline-First ([`sw.js`](../dashboard/frontend/sw.js)) e rede **WebRTC DataChannel P2P** ([`mesh.js`](../dashboard/frontend/js/mesh.js)) que transforma cada navegador em repetidor multi-salto.

### Fase 5 — Criação do Aplicativo Android Nativo (`android-app/`)
- **Referência visual e arquitetura:** o aplicativo foi projetado em **Kotlin + Jetpack Compose (Material 3)** seguindo estética moderna de gerenciamento solar (paleta azul-gelo/turquesa + **Tema Escuro completo**, removendo propositalmente o botão flutuante de IA da referência por não fazer parte do escopo do TCC) e replicando todas as funções do site somadas às novas telas dedicadas (**Visão Geral**, **Solar**, **Bateria**, **Dispositivo**, **Inteligência** e **Conta**).
- **Iteração 1 → Iteração 2 (Cena da Amarok):** a primeira versão utilizou um modelo 3D procedural desenhado por código; na avaliação visual constatou-se baixa fidelidade estética. Na segunda iteração, adotou-se a **ilustração isométrica em corte da Volkswagen Amarok Prata** (`amarok_solar_cutaway.png`) com máscara de relevo 3D real da bateria (`amarok_battery_relief.png`), reflexo solar dinâmico na placa do teto, nível 3D da bateria subindo conforme o `SOC %`, cores de atenção por componente em falhas Modbus e partículas nos cabos seguindo a curva matemática do `SocBarAnimator` (ficando translúcidos sem corrente).
- **Iteração 3 (Clima Dinâmico, Cabos Duplos, Tema Escuro e Animações):** adicionou-se integração com a API **Open-Meteo (WMO)** para adaptar o cenário da Amarok a chuva, trovoada com raios, neblina, céu noturno e nuvens escuras; implementou-se o segundo fio entre controladora e bateria, Tema Escuro global e animações físicas (*spring*) em botões, abas e gráficos.

### Fase 6 — Refinamento de Precisão, Coerência, Resiliência Pós-Boot e Qualidade para a Banca
Nesta etapa final de validação em uso real (com o veículo em Araraquara e o servidor rodando no PC da sala), sete ajustes críticos elevaram o sistema ao nível de produção:
1. **Paralelismo exato dos cabos da bateria:** correção da inversão de terminais na saída da controladora MPPT (`x = 358,5` na trilha interna/superior e `x = 364,5` na trilha externa/inferior), mantendo afastamento perpendicular constante (`~6 px`) sem cruzamentos, comprovado por teste matemático de interseção de segmentos (CCW).
2. **Remoção da barra branca reta nas curvas:** eliminação do segmento reto `sheenPos` que escapava da fiação nas curvas, preservando apenas o fluxo limpo das partículas luminosas.
3. **Clima vinculado ao veículo em Araraquara, SP:** remoção da geolocalização por IP/GPS do usuário (que apontava o gateway da operadora em Franca e não refletia onde a Amarok está), vinculação do clima às configurações do veículo sincronizadas em `/api/settings` e criação do `WeatherLocationParser` para aceitar formatos brasileiros como `"Araraquara, SP"`, `"Araraquara - SP"` e `"Araraquara/SP"`.
4. **Coerência total entre nuvens e clima:** desacoplamento das nuvens em relação à geração `0 W` — em dia ensolarado com a Amarok estacionada em local coberto, o céu permanece limpo (coerente com `"Ensolarado · 5% nuvens"`) enquanto os cards explicam textualmente `"Sem geração (veículo em local coberto ou sombra)"`.
5. **Revisão terminológica em português:** substituição de rótulos literais ou técnicos demais por termos naturais (`"Tensão atual da bateria 12V"`, `"Corrente (A)"`, `"Potência (W)"`, `"Temperatura da bateria"`, `"CO₂ economizado"`).
6. **Evolução da precisão meteorológica (Open-Meteo → Consenso GFS/MET.no → WeatherAPI.com):** durante testes comparativos em Araraquara contra o Samsung Weather (*The Weather Channel*), constatou-se que Araraquara não possui estação automática do INMET nem METAR de aeroporto operando localmente, fazendo modelos puramente numéricos de grade exibirem distorções (`2–3 °C` abaixo, `98–100%` nuvens e "garoa fantasma" por `0,03 mm` de ruído). Após uma iteração intermediária combinando **Open-Meteo `gfs_seamless` + MET.no (Yr.no)** com filtro `< 0,20 mm/h`, migrou-se o provedor principal para a **WeatherAPI.com** (plano gratuito `100k req/mês`, fusão de estações + radar + satélite, chave protegida via `local.properties` → `BuildConfig.WEATHERAPI_KEY` fora do Git), com `WeatherApiCodeMapper` respeitando `will_it_rain` e mantendo o consenso `GFS + MET.no` como fallback automático sem chave.
7. **Eliminação da condição de corrida no boot do servidor 24/7:** identificado que o `Startup` do Windows podia disparar `Publish-TunnelEndpoint` antes de a rede/DNS estabilizar, congelando o `runtime-config.json` em um túnel expirado. Adicionou-se em [`scripts/start_public_tunnel.ps1`](../scripts/start_public_tunnel.ps1) retentativa automática com *backoff*, timeout de 45 s para o `cloudflared` e auditoria a cada 3 minutos contra o GitHub Raw para autorrecuperação permanente.

---

## 3. Evidências de Testes e Validação

| Categoria | Teste Realizado | Resultado Validado |
| :--- | :--- | :--- |
| **Hardware / Campo (Oficina)** | Veículo em ambiente fechado sob iluminação LED | Painel apresentou tensão de circuito aberto aparente (`12–20 V`) com `0,00 A / 0,00 W`, confirmando leitura precisa e comportamento físico esperado |
| **Hardware / Campo (Pátio Solar)** | Volkswagen Amarok estacionada ao sol em Araraquara, SP | Controladora entrou em estágio **`Boost (Absorção)`** (`~27–31 V` FV, `+2,0 A` a `+3,7 A`, `26–49 W` em sol parcial), elevando a bateria de `12,35 V` para `12,99 V` com registro em tempo real no dashboard |
| **Firmware & Conectividade** | Atualização OTA sem fio (porta `3232`) e reinício do servidor da sala | OTA concluído em `12–27 s` sem cabo USB; reconexão automática do ESP32-S3 ao novo túnel em `~15 s` via `raw.githubusercontent.com` |
| **Política Estrita Offline** | Desconexão do veículo / simulação de perda de sinal (`> 180 s`) | Backend retorna `online: false` e `data: null`; Web e Android limpam leituras para `—` e exibem selo `Offline` |
| **Testes Automatizados Android** | `.\gradlew.bat testDebugUnitTest lintDebug assembleDebug` | **15/15 testes unitários aprovados** (Modbus `0x3200–0x3202`, ETA, benefícios ambientais, paralelismo CCW dos cabos, clima coerente, `WeatherApiCodeMapper`, consenso `GFS + MET.no` com filtro de garoa fantasma e `WeatherLocationParser`), `lintDebug` sem erros e APK `v1.0.0` gerado |
| **Validação Climática em Campo (Araraquara)** | Comparação ao vivo entre Samsung Weather, Open-Meteo, MET.no e WeatherAPI.com | Confirmado que a WeatherAPI.com (`27,6 °C`, sensação `29,4 °C`, `64%` nuvens) alinhou-se ao Samsung Weather (`28 °C / Encoberto`), eliminando distorções de `2–3 °C` e "garoa fantasma" dos modelos puramente numéricos |
| **Validação Visual Android** | Renderização automatizada via `android preview render` (8 cenários) | Validados visualmente: cabos paralelos sem barra branca, dia ensolarado + local coberto sem nuvens escuras, 100% nublado, trovoada, tema escuro e todas as novas labels |

---

## 4. Roadmap de Melhorias Futuras (Visão de Evolução do Produto)

Esta seção apresenta evoluções tecnicamente viáveis que demonstram à banca a escalabilidade da arquitetura construída:

### 4.1 Curto Prazo (Evolução Imediata)
- **Túnel Cloudflare Nomeado (*Named Tunnel*) com Token Fixo:** substituir o Quick Tunnel aleatório (`trycloudflare.com`) por um túnel nomeado vinculado a domínio próprio, eliminando a necessidade de atualizar `runtime-config.json` após reinícios do servidor.
- **Notificações Push e Alertas Proativos (FCM / WhatsApp / Telegram):** enviar alerta imediato ao proprietário caso a bateria atinja subtensão (`UVW 11,80 V`), corte de partida (`LVD 11,10 V`), superaquecimento (`>= 44 °C`) ou falha de MOSFET na controladora.
- **Exportação de Relatórios (CSV / PDF):** botão no dashboard web e no app Android para exportar o histórico de geração, eficiência MPPT e eventos de alarme por período.
- **Widgets Nativos no Android:** widget na tela inicial do smartphone exibindo `SOC %`, potência solar atual e status climático da Amarok sem precisar abrir o aplicativo.

### 4.2 Médio Prazo (Expansão Automotiva e Conectividade)
- **Integração CAN-Bus / OBD-II (já presente no hardware!):** a placa **Waveshare ESP32-S3-RS485-CAN** já possui transceptor CAN embarcado; conectar ao barramento CAN da Amarok permitirá correlacionar a geração solar com estado da ignição, tensão do alternador, RPM e consumo parado (*parasitic draw*).
- **Módulo GPS/GNSS Embarcado no Veículo:** transmitir latitude/longitude reais do veículo no pacote `/api/telemetry`, permitindo rastreamento em mapa e atualização **100% automática do clima** conforme a Amarok se desloca entre cidades, sem necessidade de configuração manual.
- **Conectividade Celular 4G LTE / NB-IoT (ex.: módulo SIM7600 / A7670):** garantir envio contínuo de telemetria em rodovias, zonas rurais ou estacionamentos sem cobertura Wi-Fi.
- **Sensor de Corrente Bidirecional (Shunt Hall / INA226):** complementar a leitura da Epever (que mede a corrente de carga solar) medindo também a corrente real de **descarga** consumida pelos acessórios do veículo e pelo motor de partida.

### 4.3 Longo Prazo (Plataforma Multi-Veículo e Inteligência Preditiva)
- **Gestão de Frotas Multi-Veículo e Autenticação (JWT / OAuth2):** migrar a persistência para banco de séries temporais (**TimescaleDB** ou **InfluxDB**), permitindo monitorar dezenas de veículos simultaneamente com perfis de administrador e motorista.
- **Previsão de Geração Solar 24–72 h:** consumir o parâmetro de irradiância solar prevista (`shortwave_radiation` da API Open-Meteo) para estimar quantos `kWh` o painel de `200 Wp` gerará ao longo do dia seguinte e sugerir janelas ideais de uso de cargas auxiliares.
- **Assinatura de Release e Publicação na Google Play / Android Auto:** gerar APK/AAB assinado com *keystore* de produção e disponibilizar painel simplificado compatível com multimídia **Android Auto**.

---

## 5. Roteiro de Perguntas Frequentes da Banca (Q&A Técnico)

| Possível Pergunta da Banca | Resposta Técnica Objetiva |
| :--- | :--- |
| **Por que utilizar controladora MPPT (Epever XTRA 2210N) em vez de PWM?** | A tecnologia MPPT rastreia continuamente o ponto de máxima potência do painel (`~27–31 V`), convertendo o excedente de tensão em mais corrente para a bateria `12 V` com eficiência `> 99%` de rastreamento — ganhando até **20–30% mais energia** em dias parcialmente nublados ou sob variação térmica urbana, além de oferecer barramento RS485 Modbus RTU completo. |
| **Por que o ESP32-S3 não foi alimentado pelos pinos `+5V` da porta RJ45 da Epever?** | Os pinos `1` e `2` da RJ45 fornecem no máximo `50 mA`, enquanto o ESP32-S3 consome picos de `350–500 mA` durante transmissões Wi-Fi. Alimentá-lo pela saída `Load` com conversor Buck **LM2596** regulado em `5,0 V` garante estabilidade e aproveita o corte protetor `LVD (11,10 V)` da controladora para nunca descarregar a bateria de partida. |
| **Por que a equalização foi desativada (`0 min`) na calibração da bateria?** | A bateria automotiva instalada na Amarok (`12 V / 100 Ah`) é selada/livre de manutenção. Ciclos de equalização aplicam sobretensão proposital (`~14,8–15,5 V`) voltada para baterias estacionárias ventiladas, o que causaria gaseificação e perda de vida útil em uma bateria automotiva selada. |
| **Como o sistema garante que o usuário não veja dados antigos como se fossem atuais?** | O `offlineDetector.js` supervisiona o *heartbeat* dos pacotes com limite estrito de **180 segundos**. Passado esse prazo, o servidor devolve `online: false` e `data: null`, e tanto o site quanto o app Android limpam todos os medidores para `—` e exibem `Offline`. |
| **Por que o servidor roda portátil no PC da sala com Cloudflare Tunnel + DuckDNS em vez de pagar um servidor em nuvem?** | Atende ao requisito de **custo zero** com domínio fixo profissional (`https://telemetriafv.duckdns.org`), contorna o bloqueio de portas/firewall e ausência de privilégios de Administrador nos laboratórios do SENAI, e ainda suporta migração em 1 clique para Docker ou nuvem (`render.yaml`) quando desejado. |
| **Por que o aplicativo Android usa imagem em corte com Canvas 2D em vez de um modelo 3D procedural?** | Na validação prática, o modelo 3D procedural apresentou baixa fidelidade visual. A combinação da ilustração isométrica em corte da Amarok com máscara de relevo 3D real e camadas vetoriais reativas em 60 fps entregou acabamento profissional, baixíssimo consumo de GPU/bateria e clareza imediata para o usuário. |
| **Por que o clima no app Android não usa o GPS/IP do celular?** | Porque o clima relevante para a geração fotovoltaica é o do local onde o **veículo** está estacionado (Araraquara, SP), não o local de quem abre o app remotamente — além de evitar erros comuns de geolocalização por IP CGNAT de operadoras (que apontavam cidades vizinhas como Franca). |
| **Por que o app usa a WeatherAPI.com como provedor principal com fallback para Open-Meteo + MET.no?** | Porque Araraquara não tem estação automática do INMET nem METAR de aeroporto operando localmente; modelos numéricos puros de grade apresentavam distorções (`2–3 °C` a menos, `98–100%` de nuvens e falsas garoas de `0,03 mm`). A WeatherAPI.com (plano gratuito `100k req/mês`, usando `< 5%` com atualização a cada 10 min) aplica fusão de estações, satélite e radar, com a chave protegida fora do Git (`local.properties` → `BuildConfig`) e fallback automático sem chave caso a cota ou serviço oscile. |
