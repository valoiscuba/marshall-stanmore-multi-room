package com.example.marshall.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.marshall.Altavoz
import com.example.marshall.Estado
import com.example.marshall.MarshallViewModel
import com.example.marshall.Pantalla
import com.example.marshall.PasoBluetooth
import com.example.marshall.R

private class Aspecto(val nombre: String, @DrawableRes val icono: Int)

private val aspectos = mapOf(
    "AUXIN" to Aspecto("AUX", R.drawable.fuente_aux),
    "Bluetooth" to Aspecto("Bluetooth", R.drawable.fuente_bt),
    "RCA" to Aspecto("RCA", R.drawable.fuente_rca),
    "Spotify" to Aspecto("Spotify", R.drawable.fuente_spotify),
    "IR" to Aspecto("Radio", R.drawable.fuente_wifi)
)

private val nombresEq = mapOf(
    "My EQ" to "A mi gusto", "Flat" to "Plano", "Movie" to "Cine", "Classic" to "Clásica", "News" to "Voz"
)

fun textoEstado(a: Altavoz): String {
    val fuente = aspectos[a.fuente]?.nombre ?: when (a.fuente) {
        "Google Cast" -> "Chromecast"
        "Airplay" -> "AirPlay"
        else -> null
    }
    return when {
        a.sinConexion -> "Sin conexión"
        a.dormido -> "Dormido"
        a.silenciado -> "Silenciado"
        fuente == null -> "Encendido"
        a.sonando -> "Sonando por $fuente"
        a.reproduccion == 3 -> "$fuente en pausa"
        else -> "Listo en $fuente"
    }
}

@Composable
fun Inicio(estado: Estado, vm: MarshallViewModel, bluetooth: () -> Unit, ajustesBluetooth: () -> Unit) {
    val a = estado.altavoz
    val activo = !a.dormido && !a.sinConexion
    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(0f to Palette.avatar.copy(alpha = 0.55f), 0.42f to Palette.background))
            .verticalScroll(rememberScrollState()).systemBarsPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(28.dp)
            Spacer(Modifier.weight(1f))
            Accion(Icons.Default.PowerSettingsNew, if (a.dormido) "Despertar" else "Dormir") { vm.encender(a.dormido) }
            Accion(Icons.Default.Settings, "Ajustes") { vm.ir(Pantalla.AJUSTES) }
        }
        val brillo by animateFloatAsState(if (activo) 1f else 0.45f, label = "brillo")
        Image(
            painterResource(R.drawable.stanmore), null,
            Modifier.fillMaxWidth().height(224.dp).alpha(brillo), contentScale = ContentScale.Crop
        )
        Text(a.nombre, color = Palette.text, fontSize = TextSize.headline, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOf(a.titulo, a.artista).filter { it.isNotBlank() && activo && a.fuente != "AUXIN" }.joinToString(" · ").ifEmpty { textoEstado(a) },
            color = Palette.textSoft, fontSize = TextSize.message, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (a.sinConexion) {
            Spacer(Modifier.height(16.dp))
            Alerta("No llego al Marshall. Mira que esté enchufado y que el móvil use el mismo WiFi.")
            BotonTexto("Buscar otra vez", vm::buscar)
        } else if (a.dormido) {
            Spacer(Modifier.height(16.dp))
            BotonPrincipal("Despertar", { vm.encender(true) }, icono = Icons.Default.PowerSettingsNew)
        }
        // 1 = pausa, 4 = siguiente, 8 = anterior: solo los botones que la fuente admite.
        if (activo && a.permisos and 0xDL != 0L) Reproduccion(a, vm)

        Spacer(Modifier.height(16.dp))
        Rueda(a.volumen, a.volumenMaximo, activo && !a.silenciado, vm::volumen, Modifier.widthIn(max = 248.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Redondo(Icons.Default.Remove, "Bajar volumen") { vm.volumen(a.volumen - 1) }
            Text("${a.volumen}", color = Palette.text, fontSize = TextSize.headline, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp))
            Redondo(Icons.Default.Add, "Subir volumen") { vm.volumen(a.volumen + 1) }
            Redondo(
                if (a.silenciado) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                if (a.silenciado) "Quitar silencio" else "Silenciar", a.silenciado, vm::silencio
            )
        }

        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MarshallViewModel.ELEGIBLES.forEach { id ->
                val f = a.fuentes.firstOrNull { it.id == id } ?: return@forEach
                BotonFuente(aspectos.getValue(id), a.fuente == id, Modifier.weight(1f)) { vm.fuente(f) }
            }
        }
        if (activo && a.fuente == "Bluetooth") {
            Spacer(Modifier.height(16.dp))
            TarjetaBluetooth(estado.bluetooth, bluetooth, ajustesBluetooth)
        }

        Spacer(Modifier.height(16.dp))
        Tarjeta("Sonido") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                a.ecualizaciones.forEachIndexed { i, n -> Etiqueta(nombresEq[n] ?: n, i == a.ecualizacion) { vm.ecualizacion(i) } }
            }
            Deslizador("Graves", a.graves, 10, vm::graves)
            Deslizador("Agudos", a.agudos, 10, vm::agudos)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TarjetaBluetooth(paso: PasoBluetooth, conectar: () -> Unit, ajustes: () -> Unit) = Tarjeta("Este móvil por Bluetooth") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (paso.trabajando) CircularProgressIndicator(Modifier.size(24.dp), color = Palette.accentText, strokeWidth = 3.dp)
        Text(
            paso.texto.ifEmpty { "Lo emparejo y lo dejo listo para poner música." },
            color = Palette.textSoft, fontSize = TextSize.body, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
    when (paso) {
        PasoBluetooth.NADA -> BotonPrincipal("Conectar este móvil", conectar, Modifier.fillMaxWidth(), Icons.Default.Bluetooth)
        PasoBluetooth.FALLO -> {
            BotonPrincipal("Abrir ajustes de Bluetooth", ajustes, Modifier.fillMaxWidth(), Icons.Default.Bluetooth)
            BotonTexto("Probar otra vez", conectar)
        }
        PasoBluetooth.CONECTADO -> BotonTexto("Volver a conectar", conectar)
        else -> Unit
    }
}

@Composable
private fun Reproduccion(a: Altavoz, vm: MarshallViewModel) {
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (a.permisos and 8L != 0L) Redondo(Icons.Default.SkipPrevious, "Anterior") { vm.control(4) }
        if (a.permisos and 1L != 0L) {
            Redondo(if (a.sonando) Icons.Default.Pause else Icons.Default.PlayArrow, if (a.sonando) "Pausa" else "Seguir", true) {
                vm.control(if (a.sonando) 2 else 1)
            }
        }
        if (a.permisos and 4L != 0L) Redondo(Icons.Default.SkipNext, "Siguiente") { vm.control(3) }
    }
}

@Composable
private fun Accion(icono: ImageVector, texto: String, alPulsar: () -> Unit) =
    IconButton(alPulsar, Modifier.size(48.dp)) { Icon(icono, texto, tint = Palette.text) }

@Composable
fun Redondo(icono: ImageVector, texto: String, elegido: Boolean = false, alPulsar: () -> Unit) {
    val fondo by animateColorAsState(if (elegido) Palette.primary else Palette.bubbleIn, label = "fondo")
    Box(Modifier.size(52.dp).clip(CircleShape).background(fondo).clickable(role = Role.Button, onClick = alPulsar), Alignment.Center) {
        Icon(icono, texto, tint = Palette.text)
    }
}

@Composable
private fun BotonFuente(f: Aspecto, elegida: Boolean, modifier: Modifier, alPulsar: () -> Unit) {
    val fondo by animateColorAsState(if (elegida) Palette.primary else Palette.card, label = "fondo")
    val tinta = if (elegida) Palette.onPrimary else Palette.textSoft
    Column(
        modifier.height(80.dp).clip(RoundedCornerShape(14.dp)).background(fondo)
            .selectable(elegida, role = Role.RadioButton, onClick = alPulsar),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(painterResource(f.icono), null, Modifier.size(width = 40.dp, height = 26.dp), tint = tinta)
        Spacer(Modifier.height(8.dp))
        Text(f.nombre, color = tinta, fontSize = TextSize.label, maxLines = 1)
    }
}

@Composable
private fun Etiqueta(texto: String, elegida: Boolean, alPulsar: () -> Unit) {
    val fondo by animateColorAsState(if (elegida) Palette.primary else Palette.input, label = "fondo")
    Box(
        Modifier.height(48.dp).clip(CircleShape).background(fondo).selectable(elegida, role = Role.RadioButton, onClick = alPulsar).padding(horizontal = 16.dp),
        Alignment.Center
    ) { Text(texto, color = if (elegida) Color.White else Palette.textSoft, fontSize = TextSize.body) }
}
