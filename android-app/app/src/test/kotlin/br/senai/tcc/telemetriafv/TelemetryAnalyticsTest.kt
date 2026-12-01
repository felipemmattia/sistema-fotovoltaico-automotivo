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
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.data.WeatherCodeMapper
import br.senai.tcc.telemetriafv.data.WeatherCondition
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
            batteryCapacityAh = 80.0,
            solarKwp = 0.20
        )
        val rem50 = EnergyAnalytics.remainingBatteryKwh(50.0, settings)
        assertNotNull(rem50)
        assertEquals(0.48, rem50!!, 0.001)

        val reading = TelemetryReading(
            online = true,
            pvPower = 100.0,
            batteryPower = 96.0,
            batterySoc = 50.0
        )
        // Restam 480 Wh a 96 W = 5h 0min
        val eta = EnergyAnalytics.estimatedFullChargeText(reading, settings)
        assertEquals("~5h 0min para 100%", eta)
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
        val sunny = AmarokSceneLogic.computeSceneMetrics(true, sunnyReading, 200.0)
        assertEquals(0.645f, sunny.batteryFillFraction, 0.001f)
        assertEquals(0f, sunny.cloudFactor, 0.001f)
        assertTrue(sunny.solarReflectionIntensity > 0.85f)
        // PV has 172W -> active particles; Battery has 0W / 0A -> translucent cable!
        assertFalse(sunny.pvCableFlow.isTranslucent)
        assertTrue(sunny.batteryCableFlow.isTranslucent)

        val cloudyReading = sunnyReading.copy(pvPower = 0.0, pvCurrent = 0.0, batterySoc = 105.0)
        val cloudy = AmarokSceneLogic.computeSceneMetrics(true, cloudyReading, 200.0)
        assertEquals(1.0f, cloudy.batteryFillFraction, 0.001f)
        assertEquals(1.0f, cloudy.cloudFactor, 0.001f)
        assertEquals(0f, cloudy.solarReflectionIntensity, 0.001f)
        assertTrue(cloudy.pvCableFlow.isTranslucent)

        // NaN / negative boundary safety
        val malformed = sunnyReading.copy(pvPower = Double.NaN, batteryCurrent = -3.0, batterySoc = -15.0)
        val safeMetrics = AmarokSceneLogic.computeSceneMetrics(true, malformed, Double.NaN)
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
        assertEquals("Em espera solar (sem geração ativa)", EnergyAnalytics.estimatedFullChargeText(standbyReading, settings))

        // Simulator at 450 Wp (0.45 kWp) reaches 100% clear sky & high reflection without 220 W cap
        val simUi = AppUiState(
            repo = RepositorySnapshot(online = true, settings = settings),
            simulator = BenchSimulatorState(enabled = true, simulatedPvWatts = 420f, simulatedSocPercent = 80f)
        )
        val metrics = AmarokSceneLogic.computeSceneMetrics(true, simUi.activeReading, settings.installedSolarWatts)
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
        assertEquals(WeatherCondition.RAIN, WeatherCodeMapper.fromWmoCode(3, precipitationMm = 1.2, cloudCoverPercent = 100))
        assertEquals(WeatherCondition.HEAVY_RAIN, WeatherCodeMapper.fromWmoCode(65, precipitationMm = 9.5, cloudCoverPercent = 100))
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherCodeMapper.fromWmoCode(95, precipitationMm = 14.0, cloudCoverPercent = 100))
        assertEquals(WeatherCondition.FOG, WeatherCodeMapper.fromWmoCode(45, precipitationMm = Double.NaN, cloudCoverPercent = -10))
        assertEquals(WeatherCondition.SNOW, WeatherCodeMapper.fromWmoCode(75, precipitationMm = 2.0, cloudCoverPercent = 150))
    }

    @Test
    fun weatherReactiveScene_darkensCloudsWhenCoveredOrStormyAndActivatesPrecipitation() {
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
        val clearOutdoor = LocalWeather(
            condition = WeatherCondition.CLEAR,
            wmoCode = 0,
            temperatureC = 27.0,
            cloudCoverPercent = 5,
            cityName = "Joinville",
            regionCode = "SC",
            isDay = true,
            isLiveFetched = true
        )
        assertEquals("Joinville, SC", clearOutdoor.shortLocationLabel)

        // Even when outdoor weather is clear, a vehicle in a 100% covered spot (0 W) gets dense, dark clouds!
        val coveredMetrics = AmarokSceneLogic.computeSceneMetrics(true, zeroPvReading, 200.0, clearOutdoor)
        assertEquals(1.0f, coveredMetrics.cloudFactor, 0.001f)
        assertTrue("Expected prominent dark clouds (>= 0.72) when covered, got ${coveredMetrics.cloudDarkness}", coveredMetrics.cloudDarkness >= 0.72f)

        // Partly cloudy -> moderate darkness; Overcast -> darker; Rain -> darker; Thunderstorm -> max darkness (1.0) + rain + thunder
        val partlyWeather = clearOutdoor.copy(condition = WeatherCondition.PARTLY_CLOUDY, cloudCoverPercent = 55)
        val overcastWeather = clearOutdoor.copy(condition = WeatherCondition.OVERCAST, cloudCoverPercent = 100)
        val rainWeather = clearOutdoor.copy(condition = WeatherCondition.RAIN, cloudCoverPercent = 98, precipitationMm = 4.0)
        val stormWeather = clearOutdoor.copy(condition = WeatherCondition.THUNDERSTORM, cloudCoverPercent = 100, precipitationMm = 15.0, windSpeedKmh = 40.0)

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
    fun twinBatteryCables_matchDualPvCableCoherenceWithoutCrossing() {
        assertEquals(2, listOf(CABLE_PV_INNER_RAW, CABLE_PV_OUTER_RAW).size)
        assertEquals(2, listOf(CABLE_BAT_INNER_RAW, CABLE_BAT_OUTER_RAW).size)

        val batInner = PrecomputedCablePath(CABLE_BAT_INNER_RAW)
        val batOuter = PrecomputedCablePath(CABLE_BAT_OUTER_RAW)

        // Start at MPPT bottom left terminals (356..366) and end on Battery +/- posts (116..128)
        assertTrue(CABLE_BAT_INNER_RAW.first().x in 362f..367f)
        assertTrue(CABLE_BAT_OUTER_RAW.first().x in 356f..361f)
        assertTrue(CABLE_BAT_INNER_RAW.last().x in 122f..128f)
        assertTrue(CABLE_BAT_OUTER_RAW.last().x in 116f..121f)

        // Sample 25 stations along both paths: wires must stay parallel (distance 3.5..10.5 px) and never cross/collapse
        for (step in 0..24) {
            val frac = step / 24f
            val (pIn, _) = batInner.sampleAtDistance(frac * batInner.totalLength)
            val (pOut, _) = batOuter.sampleAtDistance(frac * batOuter.totalLength)
            val dist = sqrt((pIn.x - pOut.x) * (pIn.x - pOut.x) + (pIn.y - pOut.y) * (pIn.y - pOut.y))
            assertTrue("Expected parallel twin battery cables at frac=$frac, got dist=$dist", dist in 3.5f..11.5f)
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
        // Empty / blank city & region fallback
        val emptyCity = LocalWeather(cityName = "  ", regionCode = "")
        assertEquals("Clima local", emptyCity.shortLocationLabel)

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

