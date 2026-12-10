package br.senai.tcc.telemetriafv

import androidx.compose.ui.geometry.Offset
import br.senai.tcc.telemetriafv.data.AlertTone
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.ControllerAlert
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.LocalWeather
import br.senai.tcc.telemetriafv.data.ModbusDiagnosticsDecoder
import br.senai.tcc.telemetriafv.data.RepositorySnapshot
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.GeocodeCandidate
import br.senai.tcc.telemetriafv.data.MetNoSnapshot
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.data.WeatherApiCodeMapper
import br.senai.tcc.telemetriafv.data.WeatherCodeMapper
import br.senai.tcc.telemetriafv.data.WeatherCondition
import br.senai.tcc.telemetriafv.data.WeatherConsensus
import br.senai.tcc.telemetriafv.data.WeatherLocationParser
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.BenchSimulatorState
import br.senai.tcc.telemetriafv.ui.SimulatedWeatherPreset
import br.senai.tcc.telemetriafv.ui.components.CABLE_BAT_INNER_RAW
import br.senai.tcc.telemetriafv.ui.components.CABLE_BAT_OUTER_RAW
import br.senai.tcc.telemetriafv.ui.components.CABLE_PV_INNER_RAW
import br.senai.tcc.telemetriafv.ui.components.CABLE_PV_OUTER_RAW
import br.senai.tcc.telemetriafv.ui.components.CableChannelAnimator
import br.senai.tcc.telemetriafv.ui.components.PrecomputedCablePath
import br.senai.tcc.telemetriafv.ui.theme.ThemeMode
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryAnalyticsTest {

    @Test
    fun modbusDecoder_decodesBoostStageAndBatteryLvdCorrectly() {
        // 0x3200 = 0x0003 (LVD), 0x3201 = 0x0008 (D3..D2 = 10b = Boost)
        val (alerts, stage) = ModbusDiagnosticsDecoder.decode(
            batteryStatus = 0x0003,
            chargingStatus = 0x0008,
            dischargingStatus = 0x0000,
            batteryVoltage = 11.0,
            pvVoltage = 28.5,
            externalTemp = 26.0,
            batteryCurrent = 3.2,
            systemVoltage = 12
        )
        assertEquals("Boost (Absorção)", stage)
        assertTrue(alerts.any { it.code == "BAT_LVD" && it.register == "0x3200" })
    }

    @Test
    fun energyAnalytics_calculatesRemainingKwhAndEtaAccurately() {
        val settings = VehicleSettings(
            vehicleName = "Volkswagen Amarok - Prata",
            systemVoltage = 12,
            batteryCapacityAh = 100.0,
            solarKwp = 0.20
        )
        val rem50 = EnergyAnalytics.remainingBatteryKwh(50.0, settings)
        assertNotNull(rem50)
        assertEquals(0.60, rem50!!, 0.001)

        val reading = TelemetryReading(
            online = true,
            pvPower = 100.0,
            batteryPower = 96.0,
            batterySoc = 50.0
        )
        // Restam 600 Wh (50% de 1200 Wh) a 96 W = 6h 15min
        val eta = EnergyAnalytics.estimatedFullChargeText(reading, settings)
        assertEquals("~6h 15min para 100%", eta)
    }

    @Test
    fun environmentalBenefits_matchesSolaxRatios() {
        // 1044.58 kWh -> ~0.82 t CO2, ~13.0 arvores, ~0.42 t carvao
        val impact = EnergyAnalytics.computeEnvironmentalImpact(1044.6)
        assertEquals("t", impact.co2Unit)
        assertEquals(0.82, impact.co2Value, 0.02)
        assertEquals(13.0, impact.treesCount, 0.3)
        assertEquals(0.42, impact.coalValue, 0.02)
    }

    @Test
    fun cableFlow_isTranslucentAndVisibleWhenZeroCurrentOrOffline() {
        val zeroCurrent = AmarokSceneLogic.computeCableFlow(
            online = true,
            powerWatts = 0.0,
            currentAmps = 0.0,
            voltageVolts = 12.8,
            installedSolarWatts = 200.0
        )
        assertFalse(zeroCurrent.hasCurrent)
        assertTrue(zeroCurrent.isTranslucent)
        assertEquals(0, zeroCurrent.targetParticleCount)
        assertEquals(0f, zeroCurrent.baseSpeedPxPerSec, 0.001f)
        // Translucent yet clearly visible (between 0.25 and 0.60 alpha)
        assertTrue(zeroCurrent.conduitAlpha in 0.25f..0.60f)

        val offlineWithNumbers = AmarokSceneLogic.computeCableFlow(
            online = false,
            powerWatts = 150.0,
            currentAmps = 10.5,
            voltageVolts = 14.2,
            installedSolarWatts = 200.0
        )
        assertFalse(offlineWithNumbers.hasCurrent)
        assertTrue(offlineWithNumbers.isTranslucent)
        assertEquals(0, offlineWithNumbers.targetParticleCount)
    }

    @Test
    fun cableFlow_matchesWebsiteSocBarParticleSpeedAndDensityScaling() {
        val lowCharge = AmarokSceneLogic.computeCableFlow(
            online = true,
            powerWatts = 8.0,
            currentAmps = 0.6,
            voltageVolts = 13.2,
            installedSolarWatts = 200.0
        )
        val midCharge = AmarokSceneLogic.computeCableFlow(
            online = true,
            powerWatts = 55.0,
            currentAmps = 4.0,
            voltageVolts = 13.7,
            installedSolarWatts = 200.0
        )
        val highCharge = AmarokSceneLogic.computeCableFlow(
            online = true,
            powerWatts = 175.0,
            currentAmps = 12.2,
            voltageVolts = 14.3,
            installedSolarWatts = 200.0
        )

        assertTrue(lowCharge.hasCurrent && !lowCharge.isTranslucent)
        assertTrue(midCharge.baseSpeedPxPerSec > lowCharge.baseSpeedPxPerSec)
        assertTrue(highCharge.baseSpeedPxPerSec > midCharge.baseSpeedPxPerSec)
        assertTrue(highCharge.targetParticleCount > lowCharge.targetParticleCount)
        assertEquals(28, highCharge.targetParticleCount)
        assertEquals(144f, highCharge.baseSpeedPxPerSec, 0.01f)
    }

    @Test
    fun sceneMetrics_scalesBatteryLevelCloudsAndSolarReflectionCorrectly() {
        val sunnyWeather = LocalWeather(condition = WeatherCondition.CLEAR, cloudCoverPercent = 5)
        val overcastWeather = LocalWeather(condition = WeatherCondition.OVERCAST, cloudCoverPercent = 100)
        val sunnyReading = TelemetryReading(
            online = true,
            pvVoltage = 30.2,
            pvCurrent = 5.7,
            pvPower = 172.0,
            batteryVoltage = 13.6,
            batteryCurrent = 0.0,
            batteryPower = 0.0,
            batterySoc = 64.5
        )
        val sunny = AmarokSceneLogic.computeSceneMetrics(true, sunnyReading, 200.0, sunnyWeather)
        assertEquals(0.645f, sunny.batteryFillFraction, 0.001f)
        assertEquals(0f, sunny.cloudFactor, 0.001f)
        assertTrue(sunny.solarReflectionIntensity > 0.85f)
        // PV has 172W -> active particles; Battery has 0W / 0A -> translucent cable!
        assertFalse(sunny.pvCableFlow.isTranslucent)
        assertTrue(sunny.batteryCableFlow.isTranslucent)

        // Covered garage on a sunny day: 0 W solar reflection, translucent cables, AND 0% clouds (coherent with sunny weather!)
        val coveredOnSunnyDay = sunnyReading.copy(pvPower = 0.0, pvCurrent = 0.0, batterySoc = 105.0)
        val coveredSunnyMetrics = AmarokSceneLogic.computeSceneMetrics(true, coveredOnSunnyDay, 200.0, sunnyWeather)
        assertEquals(1.0f, coveredSunnyMetrics.batteryFillFraction, 0.001f)
        assertEquals(0f, coveredSunnyMetrics.cloudFactor, 0.001f)
        assertEquals(0f, coveredSunnyMetrics.cloudDarkness, 0.001f)
        assertEquals(0f, coveredSunnyMetrics.solarReflectionIntensity, 0.001f)
        assertTrue(coveredSunnyMetrics.pvCableFlow.isTranslucent)

        // Overcast weather: dense dark clouds appear regardless of PV generation
        val cloudy = AmarokSceneLogic.computeSceneMetrics(true, coveredOnSunnyDay, 200.0, overcastWeather)
        assertTrue(cloudy.cloudFactor >= 0.95f)
        assertTrue(cloudy.cloudDarkness >= 0.78f)

        // NaN / negative boundary safety
        val malformed = sunnyReading.copy(pvPower = Double.NaN, batteryCurrent = -3.0, batterySoc = -15.0)
        val safeMetrics = AmarokSceneLogic.computeSceneMetrics(true, malformed, Double.NaN, null)
        assertEquals(0f, safeMetrics.batteryFillFraction, 0.001f)
        assertEquals(0f, safeMetrics.solarReflectionIntensity, 0.001f)
    }

    @Test
    fun componentAttention_mapsErrorsAndWarningsToMatchingComponentTones() {
        // Battery overcharge (error -> AlertTone.ERROR) + Battery undervolt (warn -> overridden by ERROR)
        val batOvercharge = AmarokSceneLogic.mapComponentAttention(
            online = true,
            alerts = listOf(
                ControllerAlert("BAT_UNDERVOLT", "Subtensão na bateria", "warn", "0x3200"),
                ControllerAlert("BAT_OVERVOLT", "Sobrecarga na bateria", "error", "0x3200")
            )
        )
        assertEquals(AlertTone.ERROR, batOvercharge.batteryTone)
        assertEquals(AlertTone.ERROR, batOvercharge.batteryCableTone)
        assertEquals(AlertTone.NONE, batOvercharge.solarTone)
        assertEquals(AlertTone.NONE, batOvercharge.controllerTone)

        // Battery warning only (warn -> AlertTone.WARN on both battery and battery cable)
        val batWarn = AmarokSceneLogic.mapComponentAttention(
            online = true,
            alerts = listOf(ControllerAlert("BAT_UNDERVOLT", "Subtensão na bateria", "warn", "0x3200"))
        )
        assertEquals(AlertTone.WARN, batWarn.batteryTone)
        assertEquals(AlertTone.WARN, batWarn.batteryCableTone)

        // PV error + MPPT controller fault
        val pvAndCtrl = AmarokSceneLogic.mapComponentAttention(
            online = true,
            alerts = listOf(
                ControllerAlert("PV_OVERVOLT", "Sobretensão na entrada FV", "error", "0x3201"),
                ControllerAlert("CIRCUIT_DISEQ", "Desequilíbrio nos circuitos internos", "warn", "0x3201")
            )
        )
        assertEquals(AlertTone.ERROR, pvAndCtrl.solarTone)
        assertEquals(AlertTone.ERROR, pvAndCtrl.pvCableTone)
        assertEquals(AlertTone.WARN, pvAndCtrl.controllerTone)
        assertEquals(AlertTone.NONE, pvAndCtrl.batteryTone)

        // Offline suppresses stale error tones
        val offlineMap = AmarokSceneLogic.mapComponentAttention(
            online = false,
            alerts = listOf(ControllerAlert("BAT_OVERVOLT", "Sobrecarga", "error", "0x3200"))
        )
        assertEquals(AlertTone.NONE, offlineMap.batteryTone)
    }

    @Test
    fun cableAnimator_distributesParticlesWithoutClumpingOnZeroToHighPowerAndFadesOutSmoothly() {
        val path = PrecomputedCablePath(listOf(Offset(0f, 0f), Offset(150f, 0f), Offset(300f, 0f)))
        val animator = CableChannelAnimator(path, seed = 42)

        val idleFlow = AmarokSceneLogic.computeCableFlow(true, 0.0, 0.0, 12.6, 200.0)
        val lowFlow = AmarokSceneLogic.computeCableFlow(true, 10.0, 0.8, 12.8, 200.0)
        val highFlow = AmarokSceneLogic.computeCableFlow(true, 190.0, 13.5, 14.1, 200.0)

        // 0 W -> 190 W: particles must distribute across the entire cable rather than clumping at s <= 0
        animator.step(0.016f, highFlow, countScale = 1.0f)
        assertEquals(highFlow.targetParticleCount, animator.particles.size)
        val inFirstHalf = animator.particles.count { it.s in 0f..(path.totalLength * 0.5f) }
        val inSecondHalf = animator.particles.count { it.s > (path.totalLength * 0.5f) }
        assertTrue("Expected particles in first half, got $inFirstHalf", inFirstHalf >= 6)
        assertTrue("Expected particles in second half, got $inSecondHalf", inSecondHalf >= 6)

        // 190 W -> 0 W: particles must smoothly fade out and clear to 0
        repeat(65) {
            animator.step(0.025f, idleFlow, countScale = 1.0f)
        }
        assertTrue("Particles should fade out completely when current stops", animator.particles.isEmpty())

        // 10 W -> 190 W upscale: newly added particles must also spread along positive s (not all < 0)
        animator.step(0.016f, lowFlow, countScale = 1.0f)
        val lowCount = animator.particles.size
        animator.step(0.016f, highFlow, countScale = 1.0f)
        assertTrue(animator.particles.size > lowCount)
        val negativeCount = animator.particles.count { it.s < 0f }
        assertTrue("Newly upscaled particles must not clump at negative origin, got $negativeCount", negativeCount <= 2)
    }

    @Test
    fun batteryStateTitle_reportsStandbyWhenSolarGeneratesButBatteryHasZeroCurrent() {
        val settings = VehicleSettings(solarKwp = 0.45)
        // Exact scenario of attached Amarok screenshot: Solar = 172 W, Battery = 0 W (99.0% standby)
        val standbyReading = TelemetryReading(
            online = true,
            pvVoltage = 31.0,
            pvCurrent = 5.55,
            pvPower = 172.0,
            batteryVoltage = 13.5,
            batteryCurrent = 0.0,
            batteryPower = 0.0,
            batterySoc = 99.0
        )
        assertEquals("Bateria em espera", EnergyAnalytics.batteryStateTitle(standbyReading))
        assertEquals("Bateria em espera (sem corrente de recarga)", EnergyAnalytics.estimatedFullChargeText(standbyReading, settings))

        // Simulator at 450 Wp (0.45 kWp) reaches 100% clear sky & high reflection without 220 W cap
        val simUi = AppUiState(
            repo = RepositorySnapshot(online = true, settings = settings),
            simulator = BenchSimulatorState(enabled = true, simulatedPvWatts = 420f, simulatedSocPercent = 80f)
        )
        val metrics = AmarokSceneLogic.computeSceneMetrics(true, simUi.activeReading, settings.installedSolarWatts, simUi.activeWeather)
        assertEquals(0f, metrics.cloudFactor, 0.001f)
        assertTrue(metrics.solarReflectionIntensity > 0.90f)
    }

    @Test
    fun weatherMapper_mapsWmoCodesAndPrecipitationBoundariesAccurately() {
        assertEquals(WeatherCondition.CLEAR, WeatherCodeMapper.fromWmoCode(0, precipitationMm = 0.0, cloudCoverPercent = 5))
        assertEquals("Ensolarado", WeatherCondition.CLEAR.displayLabel(isDay = true))
        assertEquals("Céu limpo", WeatherCondition.CLEAR.displayLabel(isDay = false))

        assertEquals(WeatherCondition.PARTLY_CLOUDY, WeatherCodeMapper.fromWmoCode(2, precipitationMm = 0.0, cloudCoverPercent = 55))
        assertEquals(WeatherCondition.OVERCAST, WeatherCodeMapper.fromWmoCode(3, precipitationMm = 0.0, cloudCoverPercent = 100))
        assertEquals("Encoberto", WeatherCondition.OVERCAST.displayLabel(isDay = true))
        // Garoa fantasma de modelo numerico (WMO 51 com 0,03 mm) deve ser rebaixada para nebulosidade real sem chuva!
        assertEquals(WeatherCondition.OVERCAST, WeatherCodeMapper.fromWmoCode(51, precipitationMm = 0.03, cloudCoverPercent = 87))
        assertEquals(WeatherCondition.DRIZZLE, WeatherCodeMapper.fromWmoCode(51, precipitationMm = 0.35, cloudCoverPercent = 95))
        assertEquals(WeatherCondition.RAIN, WeatherCodeMapper.fromWmoCode(3, precipitationMm = 1.2, cloudCoverPercent = 100))
        assertEquals(WeatherCondition.HEAVY_RAIN, WeatherCodeMapper.fromWmoCode(65, precipitationMm = 9.5, cloudCoverPercent = 100))
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherCodeMapper.fromWmoCode(95, precipitationMm = 14.0, cloudCoverPercent = 100))
        assertEquals(WeatherCondition.FOG, WeatherCodeMapper.fromWmoCode(45, precipitationMm = Double.NaN, cloudCoverPercent = -10))
        assertEquals(WeatherCondition.SNOW, WeatherCodeMapper.fromWmoCode(75, precipitationMm = 2.0, cloudCoverPercent = 150))

        // Consenso GFS + MET.no reduz distorção de nuvens (84% + 62% -> 74%) e filtra traço de chuva divergente
        val gfsBase = LocalWeather(
            condition = WeatherCondition.OVERCAST,
            wmoCode = 3,
            temperatureC = 28.8,
            cloudCoverPercent = 84,
            precipitationMm = 0.0,
            humidityPercent = 58,
            windSpeedKmh = 4.3
        )
        val metNo = MetNoSnapshot(
            temperatureC = 27.0,
            cloudCoverPercent = 62,
            precipitationMm = 0.0,
            humidityPercent = 70,
            windSpeedKmh = 5.0,
            symbolCode = "partlycloudy_day"
        )
        val merged = WeatherConsensus.merge(gfsBase, metNo)
        assertEquals(WeatherCondition.PARTLY_CLOUDY, merged.condition)
        assertEquals(74, merged.cloudCoverPercent)
        assertEquals(0.0, merged.precipitationMm, 0.001)
        assertEquals(gfsBase, WeatherConsensus.merge(gfsBase, null))

        // WeatherAPI.com mapper: sol (1000), encoberto (1009), pancada isolada sem chuva ativa (1240 + willItRain=false -> Parc. nublado), chuva real (1189) e trovoada (1276)
        assertEquals(WeatherCondition.CLEAR, WeatherApiCodeMapper.fromConditionCode(1000, 0.0, 5, false))
        assertEquals(WeatherCondition.OVERCAST, WeatherApiCodeMapper.fromConditionCode(1009, 0.0, 90, false))
        assertEquals(WeatherCondition.PARTLY_CLOUDY, WeatherApiCodeMapper.fromConditionCode(1240, 0.5, 64, willItRain = false))
        assertEquals(WeatherCondition.RAIN, WeatherApiCodeMapper.fromConditionCode(1189, 2.4, 95, willItRain = true))
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherApiCodeMapper.fromConditionCode(1276, 8.0, 100, willItRain = true))
    }

    @Test
    fun weatherReactiveScene_reactsStrictlyToWeatherWhileExplainingCoveredSpot() {
        val settings = VehicleSettings()
        assertEquals("Araraquara, SP", settings.vehicleLocationLabel)

        val zeroPvReading = TelemetryReading(
            online = true,
            pvVoltage = 12.2,
            pvCurrent = 0.0,
            pvPower = 0.0,
            batteryVoltage = 12.8,
            batteryCurrent = 0.0,
            batteryPower = 0.0,
            batterySoc = 75.0
        )
        val clearAraraquara = LocalWeather(
            condition = WeatherCondition.CLEAR,
            wmoCode = 0,
            temperatureC = 28.0,
            cloudCoverPercent = 5,
            cityName = "Araraquara",
            regionCode = "SP",
            isDay = true,
            isLiveFetched = true
        )
        assertEquals("Araraquara, SP", clearAraraquara.shortLocationLabel)

        // Outdoor weather is sunny (CLEAR) while Amarok is in a covered spot (0 W):
        // Sky MUST stay clear (0% clouds) to match weather badge, while textual ETA explains covered spot!
        val coveredSunnyMetrics = AmarokSceneLogic.computeSceneMetrics(true, zeroPvReading, 200.0, clearAraraquara)
        assertEquals(0.0f, coveredSunnyMetrics.cloudFactor, 0.001f)
        assertEquals(0.0f, coveredSunnyMetrics.cloudDarkness, 0.001f)
        assertEquals(
            "Sem geração (veículo em local coberto ou sombra)",
            EnergyAnalytics.estimatedFullChargeText(zeroPvReading, settings, clearAraraquara)
        )

        // Partly cloudy -> moderate darkness; Overcast -> darker; Rain -> darker; Thunderstorm -> max darkness (1.0) + rain + thunder
        val partlyWeather = clearAraraquara.copy(condition = WeatherCondition.PARTLY_CLOUDY, cloudCoverPercent = 55)
        val overcastWeather = clearAraraquara.copy(condition = WeatherCondition.OVERCAST, cloudCoverPercent = 100)
        val rainWeather = clearAraraquara.copy(condition = WeatherCondition.RAIN, cloudCoverPercent = 98, precipitationMm = 4.0)
        val stormWeather = clearAraraquara.copy(condition = WeatherCondition.THUNDERSTORM, cloudCoverPercent = 100, precipitationMm = 15.0, windSpeedKmh = 40.0)

        val highPvReading = zeroPvReading.copy(pvPower = 185.0, pvCurrent = 6.1, pvVoltage = 30.3)
        val partlyMetrics = AmarokSceneLogic.computeSceneMetrics(true, highPvReading, 200.0, partlyWeather)
        val overcastMetrics = AmarokSceneLogic.computeSceneMetrics(true, highPvReading, 200.0, overcastWeather)
        val rainMetrics = AmarokSceneLogic.computeSceneMetrics(true, zeroPvReading, 200.0, rainWeather)
        val stormMetrics = AmarokSceneLogic.computeSceneMetrics(false, null, 200.0, stormWeather)

        assertTrue(partlyMetrics.cloudFactor >= 0.50f)
        assertTrue(overcastMetrics.cloudDarkness > partlyMetrics.cloudDarkness)
        assertTrue(rainMetrics.cloudDarkness > overcastMetrics.cloudDarkness)
        assertEquals(1.0f, stormMetrics.cloudDarkness, 0.001f)
        assertTrue(rainMetrics.rainIntensity in 0.5f..0.8f)
        assertEquals(1.0f, stormMetrics.rainIntensity, 0.001f)
        assertTrue(stormMetrics.isThunderstorm)
        assertTrue(stormMetrics.wetSurfaceIntensity > 0.90f)
    }

    @Test
    fun weatherLocationParser_parsesBrazilianCityFormatsAndResolvesAraraquara() {
        assertEquals("Araraquara, SP", LocalWeather().shortLocationLabel)

        val p1 = WeatherLocationParser.parseCityInput("Araraquara, SP")
        assertEquals("Araraquara", p1.cityQuery)
        assertEquals("SP", p1.stateCodeHint)

        val p2 = WeatherLocationParser.parseCityInput("Araraquara - SP")
        assertEquals("Araraquara", p2.cityQuery)
        assertEquals("SP", p2.stateCodeHint)

        val p3 = WeatherLocationParser.parseCityInput("São Carlos/SP")
        assertEquals("São Carlos", p3.cityQuery)
        assertEquals("SP", p3.stateCodeHint)

        val p4 = WeatherLocationParser.parseCityInput("Araraquara SP")
        assertEquals("Araraquara", p4.cityQuery)
        assertEquals("SP", p4.stateCodeHint)

        val pEmpty = WeatherLocationParser.parseCityInput("   ")
        assertEquals("Araraquara", pEmpty.cityQuery)
        assertEquals("SP", pEmpty.stateCodeHint)

        val preset = WeatherLocationParser.lookupKnownPreset(p1)
        assertNotNull(preset)
        assertEquals("Araraquara", preset!!.city)
        assertEquals("SP", preset.region)
        assertEquals(-21.7946, preset.lat, 0.02)
        assertEquals(-48.1756, preset.lon, 0.02)

        val mockCandidates = listOf(
            GeocodeCandidate(name = "Araraquara", admin1 = "Minas Gerais", countryCode = "BR", lat = -19.0, lon = -44.0),
            GeocodeCandidate(name = "Araraquara", admin1 = "São Paulo", countryCode = "BR", lat = -21.7946, lon = -48.1756)
        )
        val best = WeatherLocationParser.selectBestGeocodeCandidate(mockCandidates, "SP")
        assertNotNull(best)
        assertEquals("Araraquara", best!!.city)
        assertEquals("SP", best.region)
        assertEquals(-21.7946, best.lat, 0.001)
    }

    private fun ccw(a: Offset, b: Offset, c: Offset): Float =
        (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun segmentsIntersect(a: Offset, b: Offset, c: Offset, d: Offset): Boolean {
        val d1 = ccw(a, b, c)
        val d2 = ccw(a, b, d)
        val d3 = ccw(c, d, a)
        val d4 = ccw(c, d, b)
        return ((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
    }

    private fun pointToSegmentDist(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 1e-6f) return sqrt((p.x - a.x) * (p.x - a.x) + (p.y - a.y) * (p.y - a.y))
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return sqrt((p.x - projX) * (p.x - projX) + (p.y - projY) * (p.y - projY))
    }

    @Test
    fun twinBatteryCables_areStrictlyParallelAndNeverIntersectOnAnyCurve() {
        val batInner = PrecomputedCablePath(CABLE_BAT_INNER_RAW)
        val batOuter = PrecomputedCablePath(CABLE_BAT_OUTER_RAW)
        val pvInner = PrecomputedCablePath(CABLE_PV_INNER_RAW)
        val pvOuter = PrecomputedCablePath(CABLE_PV_OUTER_RAW)

        // Left terminal (358.5) stays on inner/upper track; right terminal (364.5) stays on outer/lower track
        assertTrue(CABLE_BAT_INNER_RAW.first().x < CABLE_BAT_OUTER_RAW.first().x)
        assertTrue(CABLE_BAT_INNER_RAW.last().y < CABLE_BAT_OUTER_RAW.last().y)

        // 1. Zero segment intersections across ALL smoothed segments of Battery and PV cable pairs!
        for (i in 0 until batInner.points.lastIndex) {
            for (j in 0 until batOuter.points.lastIndex) {
                assertFalse(
                    "Battery cables crossed at inner seg $i and outer seg $j!",
                    segmentsIntersect(batInner.points[i], batInner.points[i + 1], batOuter.points[j], batOuter.points[j + 1])
                )
            }
        }
        for (i in 0 until pvInner.points.lastIndex) {
            for (j in 0 until pvOuter.points.lastIndex) {
                assertFalse(
                    "PV cables crossed at inner seg $i and outer seg $j!",
                    segmentsIntersect(pvInner.points[i], pvInner.points[i + 1], pvOuter.points[j], pvOuter.points[j + 1])
                )
            }
        }

        // 2. Sample 120 points along batInner (including the tight controller exit curve): perpendicular clearance to batOuter is strictly 4.6..7.2 px!
        for (step in 0..120) {
            val s = (step / 120f) * batInner.totalLength
            val (pIn, _) = batInner.sampleAtDistance(s)
            var minDist = Float.MAX_VALUE
            for (j in 0 until batOuter.points.lastIndex) {
                val d = pointToSegmentDist(pIn, batOuter.points[j], batOuter.points[j + 1])
                if (d < minDist) minDist = d
            }
            assertTrue("Battery cables lost parallel spacing at s=$s: minDist=$minDist", minDist in 4.6f..7.2f)
        }
    }

    @Test
    fun simulatorWeatherAndThemeMode_resolveCleanly() {
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("SYSTEM"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey(null))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("invalid"))

        val liveWeather = LocalWeather(condition = WeatherCondition.CLEAR, cityName = "Curitiba", regionCode = "PR")
        val autoState = AppUiState(
            repo = RepositorySnapshot(weather = liveWeather),
            simulator = BenchSimulatorState(enabled = true, simulatedWeather = SimulatedWeatherPreset.AUTO_LIVE)
        )
        assertEquals(WeatherCondition.CLEAR, autoState.activeWeather.condition)

        val stormSimState = autoState.copy(
            simulator = BenchSimulatorState(enabled = true, simulatedWeather = SimulatedWeatherPreset.THUNDERSTORM)
        )
        assertEquals(WeatherCondition.THUNDERSTORM, stormSimState.activeWeather.condition)
        assertEquals("Curitiba, PR", stormSimState.activeWeather.shortLocationLabel)
    }

    @Test
    fun edgeCases_weatherBoundariesNightModeAndCablePathExtremesAreSafe() {
        // Empty / blank city & region fallback defaults to vehicle city (Araraquara, SP)
        val emptyCity = LocalWeather(cityName = "  ", regionCode = "")
        assertEquals("Araraquara, SP", emptyCity.shortLocationLabel)

        // Night + fog + extreme wind clamping
        val nightFog = LocalWeather(
            condition = WeatherCondition.FOG,
            cloudCoverPercent = -40,
            windSpeedKmh = 999.0,
            isDay = false,
            isLiveFetched = true
        )
        val nightMetrics = AmarokSceneLogic.computeSceneMetrics(
            online = false,
            reading = null,
            installedSolarWatts = 0.0,
            weather = nightFog
        )
        assertTrue(nightMetrics.isNight)
        assertTrue(nightMetrics.isFoggy)
        assertEquals(1.0f, nightMetrics.windFactor, 0.001f)
        assertTrue(nightMetrics.cloudFactor in 0.80f..1.0f)
        assertTrue(nightMetrics.cloudDarkness in 0.58f..1.0f)

        // PrecomputedCablePath boundary safety on empty, single-point, and out-of-range distances
        val emptyPath = PrecomputedCablePath(emptyList())
        assertEquals(Offset.Zero, emptyPath.sampleAtDistance(10f).first)

        val singlePt = PrecomputedCablePath(listOf(Offset(42f, 99f)))
        assertEquals(Offset(42f, 99f), singlePt.sampleAtDistance(-5f).first)

        val batOuter = PrecomputedCablePath(CABLE_BAT_OUTER_RAW)
        assertEquals(CABLE_BAT_OUTER_RAW.first(), batOuter.sampleAtDistance(-100f).first)
        assertEquals(CABLE_BAT_OUTER_RAW.last(), batOuter.sampleAtDistance(batOuter.totalLength + 500f).first)
    }
}

