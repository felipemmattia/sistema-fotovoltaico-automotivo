package br.senai.tcc.telemetriafv

import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.ModbusDiagnosticsDecoder
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.VehicleSettings
import org.junit.Assert.assertEquals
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
}
