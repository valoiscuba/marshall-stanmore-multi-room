package com.example.marshall.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.marshall.Estado
import com.example.marshall.MarshallViewModel
import com.example.marshall.R

@Composable
fun Encabezado(titulo: String, atras: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(atras, Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = Palette.text) }
        Text(titulo, color = Palette.text, fontSize = TextSize.title, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Ajustes(estado: Estado, vm: MarshallViewModel, googleHome: () -> Unit) {
    val a = estado.altavoz
    var editando by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Encabezado("Ajustes", vm::atras)
        Tarjeta("Luces del altavoz") {
            Deslizador("Brillo", a.luz, a.luzMaxima, vm::luz, pasos = false, lectura = "${a.luz * 100 / a.luzMaxima} %")
        }
        Tarjeta(null) {
            Opcion(rememberVectorPainter(Icons.Default.Edit), "Nombre", a.nombre) { editando = true }
            Opcion(
                rememberVectorPainter(Icons.Default.GraphicEq), "Probar el sonido",
                if (estado.probandoSonido) "Sonando…" else "Suena tu demo en el Marshall", vm::probarSonido
            )
            Opcion(painterResource(R.drawable.icono_cast), "Google Home", "Ábrelo para usar Chromecast", googleHome)
            Opcion(rememberVectorPainter(Icons.Default.Wifi), "Cambiar la red WiFi", "Vuelve a configurar el Marshall", vm::configurar)
        }
        Tarjeta("Información") {
            Dato("Dirección IP", a.ip)
            Dato("Versión del altavoz", a.version.substringAfterLast('_'))
        }
    }
    if (editando) {
        var texto by remember { mutableStateOf(a.nombre) }
        AlertDialog(
            onDismissRequest = { editando = false },
            title = { Text("Nombre del altavoz") },
            text = { OutlinedTextField(texto, { texto = it.take(32) }, singleLine = true, shape = RoundedCornerShape(24.dp)) },
            confirmButton = { BotonTexto("Guardar", { vm.nombre(texto); editando = false }) },
            dismissButton = { BotonTexto("Cancelar", { editando = false }) }
        )
    }
}

@Composable
private fun Opcion(icono: Painter, titulo: String, detalle: String, alPulsar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = alPulsar),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(icono, null, Modifier.size(24.dp), tint = Palette.accentText)
        Column {
            Text(titulo, color = Palette.text, fontSize = TextSize.message)
            Text(detalle, color = Palette.textMuted, fontSize = TextSize.body)
        }
    }
}

@Composable
private fun Dato(nombre: String, valor: String) = Row(Modifier.fillMaxWidth()) {
    Text(nombre, color = Palette.textMuted, fontSize = TextSize.body, modifier = Modifier.weight(1f))
    Text(valor, color = Palette.text, fontSize = TextSize.body)
}
