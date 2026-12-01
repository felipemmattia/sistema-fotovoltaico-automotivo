# Aplicativo Android — Telemetria Fotovoltaica Automotiva (TCC SENAI)

Aplicativo Android nativo desenvolvido em **Kotlin + Jetpack Compose (Material 3)** para monitoramento em tempo real, diagnóstico Modbus RTU e visualização 3D interativa do sistema fotovoltaico instalado na **Volkswagen Amarok (Prata)** (`200 Wp` / `12 V` / `80 Ah` / **Epever XTRA 2210N** / **Waveshare ESP32-S3-RS485-CAN**).

---

## Principais Recursos e Telas

1. **Visão Geral (`OverviewScreen.kt`)**:
   - **Cena Isométrica em Corte e Reativa da Volkswagen Amarok Cabine Dupla Prata (`Amarok3DScene.kt` + `amarok_solar_cutaway.png`)**:
     - Placa solar fotovoltaica `200 Wp` no teto com **efeito dinâmico de reflexo solar e brilho especular** proporcional à potência instantânea gerada (`pv_power`).
     - Corte translúcido (*Cutaway*) revelando a **Controladora MPPT Epever XTRA 2210N** na cabine e a **Bateria Automotiva 12V 80Ah** no cofre do motor, cujo **nível interno sobe/desce em perspectiva 3D conforme a porcentagem de carga atual (`SOC %`)**.
     - **Pares duplos coerentes de cabos reativos** (2 fios do painel para a controladora e 2 fios da controladora para os bornes `+/-` da bateria) com partículas de energia seguindo a mesma curva matemática da barra de carga do site (`SocBarAnimator`), variando velocidade e densidade conforme a velocidade de carregamento, e ficando **translúcidos (porém visíveis)** quando não há corrente passando (`0 A` / `0 W`).
     - **Ambiente do veículo sincronizado com o clima local real (Open-Meteo WMO + Geolocalização IP/GPS)**: altera dinamicamente a atmosfera ao redor da Amarok (chuva com gotas diagonais e ondas no solo/teto, tempestade/trovoada com relâmpagos ramificados e faróis LED acesos, neblina, céu noturno estrelado ou sol aberto) e exibe o **indicador flutuante do clima local no canto inferior direito** (perto da Amarok).
     - **Nuvens volumétricas de alto contraste** que se adensam e **escurecem acentuadamente** tanto em locais totalmente cobertos (`0 W`) quanto em clima 100% nublado, chuvoso ou tempestade.
     - **Cores de atenção por componente**: em caso de erro ou aviso Modbus (`0x3200–0x3202`, como sobrecarga/sobretensão da bateria, subtensão, sobretensão FV ou falha MPPT), o componente correspondente assume a mesma cor de atenção do aviso exibido (`vermelho` para erro ou `âmbar` para alerta).
     - Cartões flutuantes translúcidos (*Callouts*) com linhas guias para abrir as telas **Solar** e **Bateria**.
   - **Tema Claro, Tema Escuro e Animações Fluidas**: suporte integral a **Tema Escuro** (`Claro` / `Escuro` / `Sistema`) com transição suave de paleta, navegação direcional animada entre telas e abas, resposta elástica ao toque em botões/toggles/chips e revelação progressiva + *scrubbing* animado nos gráficos.
   - **Carrossel de Balanço Energético Diário** (`Gerada hoje`, `Pico FV hoje` e grade `2×2` de cartões com ícones pastel).
   - **Card de Estado da Bateria com Arco Circular `245°`**, `kWh` restantes e **Estimativa de Tempo para Carga Total (ETA até 100%)**.
   - **Gráfico de Energia Multi-Série** (`Solar FV W`, `Carga Bateria W` e `SOC %`) com filtros `24h`, `7d` e `30d` e inspeção por toque.
   - **Benefícios Ambientais** (`CO₂ economizado`, `Plantio Equivalente` em Árvores e `Carvão Equivalente`).
2. **Tela `Solar` (`SolarDetailScreen.kt`)**:
   - Modelo 3D reativo de módulos solares sobre piso em perspectiva, horário da última leitura, capacidade fotovoltaica editável (`kWp`) e tabela detalhada da controladora **Epever XTRA 2210N** (`Tensão(V)`, `Atual(A)`, `Poder(W)`).
3. **Tela `Bateria` (`BatteryDetailScreen.kt`)**:
   - Módulo 3D reativo da bateria com símbolo de raio preenchido pelo `SOC %` + termômetro 3D reativo à sonda térmica **NTC** (`0x3110`), arco circular `SOC %` e curva de **Análise energética**.
4. **Aba `Dispositivo` (`DevicesScreen.kt`)**:
   - Todos os 14 registradores Modbus RTU ao vivo (`0x3100–0x3312`), decodificação completa de alarmes e falhas (`0x3200`, `0x3201`, `0x3202`), intensidade Wi-Fi (`RSSI`), WebSocket `wss://` e status da **Rede Cooperativa Mesh / Ponte Uplink Local**.
5. **Aba `Inteligência` (`IntelligenceScreen.kt`)**:
   - Previsão de recarga completa (ETA), eficiência instantânea MPPT (`η %`), compensação térmica NTC (`-3 mV/°C/2V`), patamares de proteção de partida calibrados (`Boost 14,40 V`, `Float 13,60 V`, `LVR 12,20 V`, `UVW 11,80 V`, `LVD 11,10 V`) e diagnóstico operacional automático.
6. **Aba `Conta` (`AccountSettingsScreen.kt`)**:
   - Edição *offline-first* dos parâmetros do veículo com sincronização automática (`POST /api/settings`), resolução dinâmica do túnel 24/7 (`https://telemetriafv.duckdns.org` / `raw.githubusercontent.com`), **Ponte Uplink Local ESP32-S3** e **Simulador 3D de Bancada** opcional para demonstrações em sala fechada.

---

## Como Compilar o APK

```powershell
cd android-app
.\gradlew.bat assembleDebug
```

O instalador `.apk` será gerado em:
`android-app/app/build/outputs/apk/debug/app-debug.apk`

