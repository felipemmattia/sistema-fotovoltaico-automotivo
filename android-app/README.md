# Aplicativo Android — Telemetria Fotovoltaica Automotiva (TCC SENAI)

Aplicativo Android nativo desenvolvido em **Kotlin + Jetpack Compose (Material 3)** para monitoramento em tempo real, diagnóstico Modbus RTU e visualização 3D interativa do sistema fotovoltaico instalado na **Volkswagen Amarok (Prata)** (`200 Wp` / `12 V` / `80 Ah` / **Epever XTRA 2210N** / **Waveshare ESP32-S3-RS485-CAN**).

---

## Principais Recursos e Telas

1. **Visão Geral (`OverviewScreen.kt`)**:
   - **Cena 3D Interativa e Reativa da Volkswagen Amarok Cabine Dupla Prata (`Amarok3DScene.kt`)**:
     - Placa solar fotovoltaica `200 Wp` instalada no teto da cabine.
     - Capô dianteiro em corte translúcido (*Cutaway*) revelando a **Controladora MPPT Epever XTRA 2210N** e a **Bateria Automotiva 12V 80Ah** no cofre do motor.
     - **Fiação 3D roteada por baixo da placa solar → coluna A → controladora → bornes da bateria**, com pulsos luminosos ciano/turquesa correndo pelos cabos proporcionalmente à potência solar gerada (`pv_power`).
     - **Nuvens 3D cinzas volumétricas** que aparecem e se adensam gradativamente acima do veículo conforme a potência de geração dos painéis diminui.
     - Rotação 3D interativa ao arrastar o dedo na tela + botão circular para centralizar a câmera.
     - Cartões flutuantes translúcidos (*Callouts*) clicáveis para abrir as telas **Solar** e **Bateria**.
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
