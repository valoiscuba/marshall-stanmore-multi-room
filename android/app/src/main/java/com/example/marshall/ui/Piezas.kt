package com.example.marshall.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.marshall.R
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun Logo(alto: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.logo_marshall), "Marshall", modifier.height(alto))

@Composable
fun Tarjeta(titulo: String?, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        titulo?.let {
            Text(it, color = Palette.text, fontSize = TextSize.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        }
        contenido()
    }
}

@Composable
fun BotonPrincipal(texto: String, alPulsar: () -> Unit, modifier: Modifier = Modifier, icono: ImageVector? = null, activo: Boolean = true) {
    Button(
        onClick = alPulsar,
        enabled = activo,
        modifier = modifier.heightIn(min = 52.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Palette.primary, contentColor = Palette.onPrimary,
            disabledContainerColor = Palette.border, disabledContentColor = Palette.textSoft
        )
    ) {
        icono?.let { Icon(it, null, Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)) }
        Text(texto, fontSize = TextSize.message, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun BotonTexto(texto: String, alPulsar: () -> Unit, modifier: Modifier = Modifier) =
    TextButton(alPulsar, modifier.heightIn(min = 48.dp)) {
        Text(texto, color = Palette.accentText, fontSize = TextSize.message)
    }

@Composable
fun Deslizador(nombre: String, valor: Int, maximo: Int, cambiar: (Int) -> Unit, pasos: Boolean = true, lectura: String = "$valor") {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(nombre, color = Palette.textSoft, fontSize = TextSize.body, modifier = Modifier.weight(1f))
            Text(lectura, color = Palette.text, fontSize = TextSize.body, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = valor.toFloat(),
            onValueChange = { v -> v.roundToInt().let { if (it != valor) cambiar(it) } },
            valueRange = 0f..maximo.toFloat(),
            steps = if (pasos) maximo - 1 else 0,
            modifier = Modifier.semantics { contentDescription = nombre },
            colors = SliderDefaults.colors(
                thumbColor = Palette.accentText,
                activeTrackColor = Palette.primary,
                inactiveTrackColor = Palette.border,
                activeTickColor = Palette.accentText,
                inactiveTickColor = Palette.textMuted
            )
        )
    }
}

@Composable
fun BoxScope.Aviso(texto: String?, visto: () -> Unit) {
    LaunchedEffect(texto) {
        if (texto != null) {
            delay(5000)
            visto()
        }
    }
    AnimatedVisibility(texto != null, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.navigationBarsPadding().padding(16.dp)) { Alerta(texto.orEmpty()) }
    }
}

@Composable
fun Alerta(texto: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.alertFill).padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Outlined.WarningAmber, null, tint = Palette.alert)
        Text(texto, color = Palette.text, fontSize = TextSize.body)
    }
}
