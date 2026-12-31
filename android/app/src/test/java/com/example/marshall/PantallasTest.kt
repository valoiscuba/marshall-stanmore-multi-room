package com.example.marshall

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.marshall.ui.Ajustes
import com.example.marshall.ui.AppTheme
import com.example.marshall.ui.Bienvenida
import com.example.marshall.ui.Buscando
import com.example.marshall.ui.Configurar
import com.example.marshall.ui.Inicio
import com.example.marshall.ui.Palette
import com.example.marshall.ui.Rueda
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pinta cada pantalla en build/capturas y comprueba lo que se toca. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h960dp-420dpi")
class PantallasTest {
    @get:Rule val pantalla = createAndroidComposeRule<ComponentActivity>()

    private val redes = listOf(RedWifi("1", "Mi casa", 49, true), RedWifi("2", "Mi casa 5G", 30, true), RedWifi("3", "Vecino", 4, true))
    private val altavoz = Altavoz(
        nombre = "Marshall del salón", ip = "192.168.1.50", version = "ns-mmi-FS5332-0000-0008_1.3.26-41",
        fuentes = listOf("AUXIN", "Bluetooth", "IR", "RCA", "Spotify").mapIndexed { i, s -> Fuente("$i", s) },
        ecualizaciones = listOf("My EQ", "Normal", "Flat", "Jazz", "Rock", "Movie", "Classic", "Pop", "News"),
        fuente = "AUXIN", volumen = 14, reproduccion = 2, luz = 52
    )

    private fun pintar(nombre: String, contenido: @Composable () -> Unit) {
        pantalla.mainClock.autoAdvance = false
        pantalla.setContent { AppTheme { Box(Modifier.fillMaxSize().background(Palette.background)) { contenido() } } }
        pantalla.mainClock.advanceTimeBy(1500)
        guardar(nombre)
        pantalla.mainClock.autoAdvance = true
    }

    private fun guardar(nombre: String) {
        val f = File("build/capturas/$nombre.png").apply { parentFile!!.mkdirs() }
        val vista = pantalla.activity.window.decorView
        val foto = Bitmap.createBitmap(vista.width, vista.height, Bitmap.Config.ARGB_8888)
        pantalla.runOnUiThread { vista.draw(Canvas(foto)) }
        f.outputStream().use { foto.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f.length() > 10_000)
    }

    private fun vm() = MarshallViewModel(ApplicationProvider.getApplicationContext<Application>())

    private fun configurar(nombre: String, paso: Paso) =
        pintar(nombre) { Configurar(paso, true, {}, {}, {}, { _, _ -> }, {}, {}, {}, {}) }

    @Test fun buscando() = pintar("1-buscando") { Buscando() }
    @Test fun bienvenida() = pintar("2-bienvenida") { Bienvenida({}, {}, {}) }
    @Test fun preparar() = configurar("3-preparar", Paso.Preparar)
    @Test fun elegir() = configurar("4-elegir", Paso.ElegirRed(redes))
    @Test fun esperando() = configurar("6-esperando", Paso.Esperando("Mi casa"))
    @Test fun listo() = configurar("7-listo", Paso.Listo)
    @Test fun fallo() = configurar("8-fallo", Paso.Fallo("El Marshall no apareció. Si las luces de SOURCE vuelven a parpadear, la contraseña no era correcta."))
    @Test fun ajustes() = vm().let { v -> pintar("a-ajustes") { Ajustes(Estado(altavoz = altavoz), v) {} } }
    @Test fun dormido() = vm().let { v -> pintar("b-dormido") { Inicio(Estado(altavoz = altavoz.copy(encendido = false)), v, {}, {}) } }

    @Test fun bluetooth() {
        val v = vm()
        var pulsado = false
        pintar("c-bluetooth") { Inicio(Estado(altavoz = altavoz.copy(fuente = "Bluetooth", reproduccion = 0)), v, { pulsado = true }, {}) }
        pantalla.onNodeWithText("Conectar este móvil").performScrollTo()
        pantalla.waitForIdle()
        guardar("c-bluetooth")
        pantalla.onNodeWithText("Conectar este móvil").performClick()
        assertTrue(pulsado)
    }

    @Test fun inicio() {
        val v = vm()
        pintar("9-inicio") { Inicio(Estado(altavoz = altavoz), v, {}, {}) }
        pantalla.onNodeWithText("Agudos").performScrollTo()
        pantalla.waitForIdle()
        guardar("9-inicio-abajo")
    }

    @Test fun contrasenaCortaNoSeEnvia() {
        var enviada: String? = null
        pintar("5-contrasena") { Configurar(Paso.Contrasena(redes[0], redes), false, {}, {}, {}, { _, c -> enviada = c }, {}, {}, {}, {}) }
        val boton = pantalla.onNodeWithText("Conectar el Marshall")
        boton.assertIsNotEnabled()
        pantalla.onNodeWithText("Contraseña de tu WiFi").performTextInput("12345678")
        boton.assertIsEnabled()
        boton.performScrollTo().performClick()
        assertEquals("12345678", enviada)
    }

    @Test fun tocarLaRuedaNoCambiaYGirarlaSi() {
        val valores = mutableListOf<Int>()
        pantalla.setContent { AppTheme { Rueda(10, 32, true, { valores += it }) } }
        val rueda = pantalla.onNodeWithContentDescription("Volumen")
        rueda.performTouchInput { click(Offset(width * 0.9f, height * 0.5f)) }
        assertTrue(valores.isEmpty())
        rueda.performTouchInput {
            down(Offset(width * 0.5f, height * 0.1f))
            for (i in 1..10) moveTo(Offset(width * (0.5f + 0.03f * i), height * (0.1f + 0.012f * i)))
            up()
        }
        assertTrue(valores.isNotEmpty() && valores.last() in 11..18)
    }
}
