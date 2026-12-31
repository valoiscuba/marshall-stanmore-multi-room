package com.example.marshall.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val INICIO = 135f
private const val RECORRIDO = 270f

/**
 * Rueda de volumen como la del altavoz. Se gira: apoyar el dedo no cambia nada,
 * así un toque sin querer nunca sube el volumen de golpe.
 */
@Composable
fun Rueda(valor: Int, maximo: Int, activa: Boolean, cambiar: (Int) -> Unit, modifier: Modifier = Modifier) {
    val actual by rememberUpdatedState(valor)
    val alCambiar by rememberUpdatedState(cambiar)
    val vibrar = LocalHapticFeedback.current
    val giro by animateFloatAsState(INICIO + RECORRIDO * valor / maximo, label = "giro")

    Canvas(
        modifier
            .aspectRatio(1f)
            .progressSemantics(valor.toFloat(), 0f..maximo.toFloat(), maximo - 1)
            .semantics {
                contentDescription = "Volumen"
                setProgress { alCambiar(it.roundToInt()); true }
            }
            .pointerInput(maximo) {
                var avance = 0f
                detectDragGestures(onDragStart = { avance = actual.toFloat() }) { toque, _ ->
                    toque.consume()
                    val centro = Offset(size.width / 2f, size.height / 2f)
                    var grados = angulo(toque.position - centro) - angulo(toque.previousPosition - centro)
                    if (grados > 180) grados -= 360
                    if (grados < -180) grados += 360
                    avance = (avance + grados / RECORRIDO * maximo).coerceIn(0f, maximo.toFloat())
                    val nuevo = avance.roundToInt()
                    if (nuevo != actual) {
                        vibrar.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        alCambiar(nuevo)
                    }
                }
            }
    ) {
        val radio = min(size.width, size.height) / 2
        marcas(radio, valor, maximo, activa)
        perilla(radio * 0.74f, giro, activa)
    }
}

private fun angulo(p: Offset) = (atan2(p.y, p.x) * 180 / PI).toFloat()

private fun DrawScope.punto(radio: Float, grados: Float): Offset {
    val r = grados * PI / 180
    return Offset(center.x + (radio * cos(r)).toFloat(), center.y + (radio * sin(r)).toFloat())
}

private fun DrawScope.marcas(radio: Float, valor: Int, maximo: Int, activa: Boolean) {
    for (i in 0..maximo) {
        val g = INICIO + RECORRIDO * i / maximo
        val encendida = activa && i <= valor
        drawLine(
            color = if (encendida) Palette.bell else Palette.border,
            start = punto(radio * 0.86f, g),
            end = punto(radio * 0.96f, g),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.perilla(r: Float, giro: Float, activa: Boolean) {
    val metal = if (activa) Metal.dorado else Metal.apagado
    // Sombra bajo la perilla
    drawCircle(
        Brush.radialGradient(
            0.80f to Color.Black.copy(alpha = 0.75f), 1f to Color.Transparent,
            center = center + Offset(0f, r * 0.08f), radius = r * 1.14f
        ),
        radius = r * 1.14f, center = center + Offset(0f, r * 0.08f)
    )
    drawCircle(Brush.verticalGradient(listOf(metal.claro, metal.medio, metal.oscuro), center.y - r, center.y + r), r)
    // Borde estriado: gira con la perilla
    rotate(giro) {
        for (i in 0 until 90) {
            val g = i * 4f
            drawLine(metal.surco, punto(r * 0.87f, g), punto(r * 0.99f, g), 1.6.dp.toPx())
        }
    }
    // Tapa de metal cepillado: el brillo queda quieto, como la luz de la habitación
    val tapa = r * 0.84f
    drawCircle(metal.oscuro, tapa + 1.5.dp.toPx())
    drawCircle(
        Brush.sweepGradient(
            listOf(metal.medio, metal.claro, metal.medio, metal.oscuro, metal.medio, metal.claro, metal.medio, metal.oscuro, metal.medio),
            center
        ),
        tapa
    )
    for (i in 1..9) drawCircle(metal.surco.copy(alpha = 0.16f), tapa * i / 10, style = Stroke(1.dp.toPx()))
    drawCircle(Color.White.copy(alpha = 0.25f), tapa, style = Stroke(1.dp.toPx()))
    drawLine(
        if (activa) Palette.primary else Palette.textMuted,
        punto(tapa * 0.62f, giro), punto(tapa * 0.92f, giro), 5.dp.toPx(), StrokeCap.Round
    )
}

private class Metal(val claro: Color, val medio: Color, val oscuro: Color, val surco: Color) {
    companion object {
        val dorado = Metal(Color(0xFFF6DDAE), Color(0xFFC79A5B), Color(0xFF8A6233), Color(0xFF4A3216))
        val apagado = Metal(Color(0xFF8C8080), Color(0xFF5E5355), Color(0xFF3D3436), Color(0xFF211819))
    }
}
