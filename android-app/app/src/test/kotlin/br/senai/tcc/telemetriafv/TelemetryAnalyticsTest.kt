package br.senai.tcc.telemetriafv

import br.senai.tcc.telemetriafv.data.AlertTone
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.ControllerAlert
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.ModbusDiagnosticsDecoder
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.VehicleSettings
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

        // Battery warning only (warn -> AlertTone.WARN)
        val batWarn = AmarokSceneLogic.mapComponentAttention(
            online = true,
            alerts = listOf(ControllerAlert("BAT_LOWTEMP", "Temperatura baixa crítica na bateria", "warn", "0x3200"))
        )
        assertEquals(AlertTone.WARN, batWarn.batteryTone)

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
}

