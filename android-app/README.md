# Aplicativo Android — Telemetria Fotovoltaica Automotiva (TCC SENAI)

Aplicativo Android nativo desenvolvido em **Kotlin + Jetpack Compose (Material 3)** para monitoramento em tempo real, diagnóstico Modbus RTU, análise energética e visualização isométrica interativa do sistema fotovoltaico instalado na **Volkswagen Amarok (Prata)** (`200 Wp` / `12 V` / `100 Ah` / **Epever XTRA 2210N** / **Waveshare ESP32-S3-RS485-CAN**), operando em **Araraquara, SP**.

- **Download do APK pronto:** [GitHub Releases — `v1.0.0` (`TelemetriaFV-v1.0.0.apk`)](https://github.com/felipemmattia/sistema-fotovoltaico-automotivo/releases/tag/v1.0.0)
- **Requisitos mínimos:** Android 8.0 (API 26) ou superior (`compileSdk 36`, `targetSdk 36`, `JDK 21`).
- **Permissões mínimas:** apenas `INTERNET`, `ACCESS_NETWORK_STATE` e `ACCESS_WIFI_STATE` (não exige permissão de GPS do celular, pois o clima é vinculado diretamente à localização do veículo).

---

## 1. Principais Recursos e Telas

1. **Visão Geral (`OverviewScreen.kt`)**:
   - **Cena Isométrica em Corte e Reativa da Volkswagen Amarok Cabine Dupla Prata (`Amarok3DScene.kt` + `amarok_solar_cutaway.png` + `amarok_battery_relief.png`)**:
     - Placa solar fotovoltaica `200 Wp` no teto com **reflexo solar dinâmico e varredura especular** proporcionais à potência instantânea gerada (`pv_power`).
     - Corte translúcido (*cutaway*) exibindo a **Controladora MPPT Epever XTRA 2210N** na cabine e a **Bateria Automotiva 12V 100Ah** no cofre do motor, cujo **nível interno sobe e desce em perspectiva 3D conforme a carga atual (`SOC %`)**, preservando relevo real sobre a carcaça.
     - **Quatro cabos estritamente paralelos (2 Painel → MPPT e 2 MPPT → Bateria):** trilhas internas e externas mantendo afastamento constante (~`6 px`) em todas as retas e curvas sem cruzamento, com partículas luminosas seguindo a curva matemática do `SocBarAnimator` do site (variando quantidade e velocidade conforme a potência de carregamento) e ficando **translúcidos (porém visíveis)** quando não há corrente (`0 A` / `0 W`).
     - **Ambiente climático vinculado à localização do veículo (WeatherAPI.com principal + fallback Open-Meteo `gfs_seamless` / MET.no, padrão `Araraquara, SP`):** altera dinamicamente o ambiente ao redor da Amarok — **Sol**, **Parcialmente nublado**, **Encoberto**, **Neblina**, **Garoa / Chuva / Chuva forte** (gotas diagonais e respingos no solo/capô), **Trovoada** (relâmpagos ramificados, clarão nas nuvens e faróis/lanterna LED acesos) e **Noite** (lua e estrelas) — com pílula climática no canto inferior direito (`LocalWeatherCornerBadge`). O mapeador `WeatherApiCodeMapper` verifica `will_it_rain` e `precip_mm` para evitar chuva falsa em pancadas isoladas não confirmadas.
     - **Coerência total entre nuvens e clima:** as nuvens volumétricas reagem **exclusivamente ao clima meteorológico real** da cidade onde o veículo está (sem exibir nuvens escuras em um dia ensolarado apenas por estar em garagem coberta), enquanto os textos de status e diagnóstico informam claramente `"Sem geração (veículo em local coberto ou sombra)"`.
     - **Cores de atenção por componente:** em caso de erro ou aviso Modbus (`0x3200–0x3202`), o componente afetado (Bateria, Placa Solar, Controladora MPPT e/ou Cabos) assume automaticamente a mesma cor de atenção do alerta exibido no topo (`vermelho` para erro crítico ou `âmbar` para aviso).
     - Cartões flutuantes translúcidos (*Callouts*) com linhas guias para abrir rapidamente as telas **Solar** e **Bateria**.
   - **Tema Claro, Tema Escuro e Animações Fluidas:** alternância instantânea Sol/Lua no cabeçalho e seletor **Claro / Escuro / Sistema** na aba *Conta*, transições direcionais `AnimatedContent` entre telas/abas, resposta tátil elástica (`pressableScale`) e revelação progressiva + *scrubbing* horizontal nos gráficos.
   - **Balanço Energético Diário:** `Gerado hoje`, `Pico solar hoje` e grade `2×2` (`Total gerado pelo painel solar`, `Carga atual na bateria 100Ah`, `Geração solar instantânea` e `Tensão atual da bateria 12V`).
   - **Card de Bateria com Arco Circular `245°`**, `kWh` restantes e **Estimativa de Tempo para Carga Total (ETA até 100%)**.
   - **Gráfico de Energia Multi-Série** (`Solar FV W`, `Carga Bateria W` e `SOC %`) com filtros `24h`, `7d` e `30d` e inspeção por toque/arrasto.
   - **Benefícios Ambientais:** `CO₂ economizado`, `Plantio equivalente` (árvores) e `Carvão equivalente`.

2. **Tela `Solar` (`SolarDetailScreen.kt`)**:
   - Módulos solares 3D reativos sobre piso em perspectiva, horário da última atualização, potência instalada editável (`kWp`) e tabela técnica da controladora **Epever XTRA 2210N** (`Circuito`, `Tensão (V)`, `Corrente (A)`, `Potência (W)`).

3. **Tela `Bateria` (`BatteryDetailScreen.kt`)**:
   - Bateria automotiva 3D reativa ao `SOC %` + termômetro 3D reativo à sonda **NTC** (`0x3110`), `Capacidade nominal`, `Temperatura da bateria`, arco circular `SOC %` e gráfico de **Análise energética**.

4. **Aba `Dispositivo` (`DevicesScreen.kt`)**:
   - Leituras Modbus RTU ao vivo (`0x3100–0x3312`), diagnóstico hexadecimal completo dos registradores de falha (`0x3200`, `0x3201`, `0x3202`), sinal Wi-Fi (`RSSI`), modo de comunicação, status WebSocket `wss://` e **Rede Cooperativa Mesh / Ponte Local**.

5. **Aba `Inteligência` (`IntelligenceScreen.kt`)**:
   - Estimativa para carga total (`100%`), clima no veículo, aproveitamento do painel, eficiência de conversão MPPT (`η %`), compensação térmica da bateria (`-3 mV/°C/2V`), limites operacionais calibrados (`Boost 14,40 V`, `Float 13,60 V`, `LVR 12,20 V`, `UVW 11,80 V`, `LVD 11,10 V`) e **Diagnóstico Operacional Automático** coerente com o clima local.

6. **Aba `Conta` (`AccountSettingsScreen.kt`)**:
   - Seletor de tema (`Claro / Escuro / Sistema`), configuração da **cidade onde o veículo está** (padrão `Araraquara, SP`, aceitando formatos como `"Araraquara, SP"`, `"Araraquara - SP"`, `"Araraquara/SP"` ou `"Araraquara"` via `WeatherLocationParser`, sincronizada com `/api/settings`), parâmetros da bateria/painel *offline-first*, resolução automática do túnel 24/7 (`raw.githubusercontent.com` + `telemetriafv.duckdns.org`), **Ponte Uplink Local ESP32-S3** e **Simulador de Bancada** opcional para demonstrações em sala fechada (clima, geração, SOC e falhas Modbus).

---

## 2. Arquitetura de Código (`android-app/app/src/`)

```text
app/src/
├── main/
│   ├── AndroidManifest.xml
│   ├── kotlin/br/senai/tcc/telemetriafv/
│   │   ├── MainActivity.kt                      # Entry point Edge-to-Edge e adaptação de barras de status/navegação
│   │   ├── data/
│   │   │   ├── TelemetryModels.kt               # Modelos, ModbusDiagnosticsDecoder, EnergyAnalytics, WeatherApiCodeMapper, WeatherConsensus e WeatherLocationParser
│   │   │   ├── AmarokSceneLogic.kt              # Curva de partículas (SocBarAnimator), mapeamento de alertas e clima
│   │   │   └── TelemetryRepository.kt           # Descoberta de túnel, WebSocket WSS, REST, Ponte Local ESP32, WeatherAPI.com e fallback Open-Meteo/MET.no
│   │   └── ui/
│   │       ├── TelemetriaApp.kt                 # Navegação animada entre abas/sub-telas e @Preview de validação visual
│   │       ├── TelemetryViewModel.kt            # StateFlow unificado + Simulador de Bancada
│   │       ├── theme/ (Color.kt, Theme.kt, Type.kt) # Paletas LightSolaxPalette e DarkSolaxPalette
│   │       ├── components/
│   │       │   ├── Amarok3DScene.kt             # Cena isométrica da Amarok, cabos paralelos, nuvens, chuva, raios e bateria 3D
│   │       │   └── SolaXWidgets.kt              # Cards, gráfico interativo, arco SOC, badge climático e barra inferior
│   │       └── screens/                         # Overview, SolarDetail, BatteryDetail, Devices, Intelligence, AccountSettings
│   └── res/drawable-nodpi/
│       ├── amarok_solar_cutaway.png             # Ilustração isométrica em corte da Amarok com recorte alfa limpo
│       └── amarok_battery_relief.png            # Máscara de relevo 3D real aplicada sobre o preenchimento da bateria
└── test/kotlin/br/senai/tcc/telemetriafv/
    └── TelemetryAnalyticsTest.kt                # 15 testes unitários (Modbus, ETA, paralelismo CCW dos cabos, clima e parser)
```

---

## 3. Como Testar e Compilar o APK

1. *(Opcional, recomendado para máxima precisão climática)* Adicione sua chave gratuita da [WeatherAPI.com](https://www.weatherapi.com/) (`100k req/mês`, fora do Git) em `android-app/local.properties`:
   ```properties
   WEATHERAPI_KEY=sua_chave_aqui
   ```
   Sem essa chave, o app compila e opera normalmente usando o fallback automático gratuito (**Open-Meteo `gfs_seamless` + MET.no**).
2. Configure `JAVA_HOME` (JDK 21) e `ANDROID_HOME` (Android SDK) e execute no diretório `android-app/`:

```powershell
# Executar os 15 testes unitários, análise de lint e compilação do APK
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

O instalador `.apk` será gerado em:
- `android-app/app/build/outputs/apk/debug/app-debug.apk`
- Cópia de distribuição local (ignorada pelo Git): `scripts/bin/TelemetriaFV-v1.0.0.apk`
