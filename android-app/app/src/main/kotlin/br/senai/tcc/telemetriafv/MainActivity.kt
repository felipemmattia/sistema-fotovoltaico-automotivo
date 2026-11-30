package br.senai.tcc.telemetriafv

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.senai.tcc.telemetriafv.ui.TelemetriaApp
import br.senai.tcc.telemetriafv.ui.theme.TelemetriaFVTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Barra de status transparente com ícones escuros, idêntica às telas do mockup
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                scrim = Color.TRANSPARENT,
                darkScrim = Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                scrim = Color.WHITE,
                darkScrim = Color.WHITE
            )
        )

        setContent {
            TelemetriaFVTheme {
                TelemetriaApp()
            }
        }
    }
}
