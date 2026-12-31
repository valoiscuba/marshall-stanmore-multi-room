package com.example.marshall.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkWifi1Bar
import androidx.compose.material.icons.filled.NetworkWifi2Bar
import androidx.compose.material.icons.filled.NetworkWifi3Bar
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.marshall.Paso
import com.example.marshall.R
import com.example.marshall.RedWifi

@Composable
fun Buscando() = Box(Modifier.fillMaxSize(), Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Image(painterResource(R.drawable.stanmore_lado), null, Modifier.height(190.dp))
        CircularProgressIndicator(color = Palette.accentText)
        Text("Buscando tu Marshall…", color = Palette.textSoft, fontSize = TextSize.message)
    }
}

/** Fondo con las luces del escenario; el texto va en la parte oscura. */
@Composable
private fun Escenario(contenido: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Color.Black)) {
    Image(painterResource(R.drawable.fondo_luces), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(0.62f to Color.Transparent, 0.8f to Palette.chatBackground))
            .systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, content = contenido
    )
}

@Composable
fun Bienvenida(configurar: () -> Unit, buscar: () -> Unit, probarIp: (String) -> Unit) {
    var pideIp by remember { mutableStateOf(false) }
    Escenario {
        Spacer(Modifier.height(24.dp))
        Logo(56.dp)
        Spacer(Modifier.weight(1f))
        Titulo("No veo tu Marshall en este WiFi")
        Spacer(Modifier.height(8.dp))
        Explicacion("Si es nuevo o lo has reseteado, lo configuramos ahora. Se tarda un par de minutos.")
        Spacer(Modifier.height(24.dp))
        BotonPrincipal("Configurar el WiFi", configurar, Modifier.fillMaxWidth(), Icons.Default.Wifi)
        Row {
            BotonTexto("Buscar otra vez", buscar)
            BotonTexto("Escribir su IP", { pideIp = true })
        }
    }
    if (pideIp) {
        var ip by remember { mutableStateOf("192.168.") }
        AlertDialog(
            onDismissRequest = { pideIp = false },
            title = { Text("IP del Marshall") },
            text = {
                OutlinedTextField(
                    ip, { ip = it.filter { c -> c.isDigit() || c == '.' }.take(15) }, singleLine = true, shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = { BotonTexto("Conectar", { pideIp = false; probarIp(ip) }) },
            dismissButton = { BotonTexto("Cancelar", { pideIp = false }) }
        )
    }
}

@Composable
fun Configurar(
    paso: Paso,
    sonando: Boolean,
    atras: () -> Unit,
    conectar: () -> Unit,
    elegir: (RedWifi) -> Unit,
    enviar: (RedWifi, String) -> Unit,
    reintentar: () -> Unit,
    buscar: () -> Unit,
    terminar: () -> Unit,
    bluetooth: () -> Unit
) = when (paso) {
    Paso.Preparar -> Preparar(atras, conectar)
    Paso.Conectando -> Espera("Conectando con el Marshall…", "Android te enseñará su WiFi. Tócala y acepta.")
    is Paso.ElegirRed -> ElegirRed(paso.redes, atras, elegir)
    is Paso.Contrasena -> Contrasena(paso.red, atras, enviar)
    is Paso.Enviando -> Espera("Enviando los datos…", "El Marshall está recibiendo tu WiFi «${paso.red}».")
    is Paso.Esperando -> Espera("Entrando en «${paso.red}»…", "Puede tardar hasta 2 minutos. Si el móvil no vuelve solo a esa red, conéctalo tú.")
    Paso.Listo -> Listo(sonando, terminar, bluetooth)
    is Paso.Fallo -> Fallo(paso, reintentar, buscar)
}

@Composable
private fun Preparar(atras: () -> Unit, conectar: () -> Unit) = Column(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxWidth().weight(1f)) {
        Image(painterResource(R.drawable.rueda_source), "Rueda SOURCE del altavoz", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.6f), 0.35f to Color.Transparent, 0.75f to Color.Transparent, 1f to Palette.background)))
        Box(Modifier.systemBarsPadding().padding(horizontal = 8.dp)) { Encabezado("Prepara el Marshall", atras) }
    }
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).systemBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Numero(1, "Enchúfalo y espera a que parpadeen todas las luces de SOURCE.")
        Numero(2, "¿No parpadean? Mantén pulsados SINGLE/MULTI y SOURCE 7 segundos. Esto borra sus ajustes.")
        Numero(3, "Acerca el móvil y pulsa Conectar.")
        BotonPrincipal("Conectar", conectar, Modifier.fillMaxWidth(), Icons.Default.Wifi)
    }
}

@Composable
private fun Numero(n: Int, texto: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.size(28.dp).clip(CircleShape).background(Palette.avatar), Alignment.Center) {
        Text("$n", color = Color.White, fontSize = TextSize.body, fontWeight = FontWeight.Bold)
    }
    Text(texto, color = Palette.text, fontSize = TextSize.message, lineHeight = 21.sp, modifier = Modifier.weight(1f))
}

@Composable
private fun Espera(titulo: String, detalle: String) = Escenario {
    Spacer(Modifier.weight(1f))
    CircularProgressIndicator(color = Palette.accentText)
    Spacer(Modifier.height(24.dp))
    Titulo(titulo)
    Spacer(Modifier.height(8.dp))
    Explicacion(detalle)
    Spacer(Modifier.height(48.dp))
}

@Composable
private fun ElegirRed(redes: List<RedWifi>, atras: () -> Unit, elegir: (RedWifi) -> Unit) = Column(
    Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Encabezado("Elige tu WiFi", atras)
    Text(
        "Estas son las redes que ve el Marshall. Elige la misma que usa tu móvil.",
        color = Palette.textSoft, fontSize = TextSize.message, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
    )
    redes.forEach { r ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(14.dp)).background(Palette.card)
                .clickable(role = Role.Button) { elegir(r) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val (icono, fuerza) = when {
                r.senal >= 45 -> Icons.Default.SignalWifi4Bar to "Señal buena"
                r.senal >= 25 -> Icons.Default.NetworkWifi3Bar to "Señal normal"
                r.senal >= 10 -> Icons.Default.NetworkWifi2Bar to "Señal débil"
                else -> Icons.Default.NetworkWifi1Bar to "Señal muy débil"
            }
            Icon(icono, fuerza, tint = Palette.accentText)
            Column(Modifier.weight(1f)) {
                Text(r.nombre, color = Palette.text, fontSize = TextSize.message)
                Text(fuerza, color = Palette.textMuted, fontSize = TextSize.label)
            }
            if (r.privada) Icon(Icons.Default.Lock, "Con contraseña", Modifier.size(18.dp), tint = Palette.textMuted)
        }
    }
    if (redes.isEmpty()) Alerta("El Marshall no ve ninguna red. Acércalo al router y vuelve a empezar.")
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun Contrasena(red: RedWifi, atras: () -> Unit, enviar: (RedWifi, String) -> Unit) {
    // A propósito sin rememberSaveable: la contraseña no se guarda en ningún sitio.
    var texto by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val valida = texto.toByteArray().size in 8..63
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Encabezado("Contraseña", atras)
        Image(painterResource(R.drawable.stanmore_lado), null, Modifier.height(150.dp))
        Titulo(red.nombre)
        OutlinedTextField(
            texto, { texto = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp),
            label = { Text("Contraseña de tu WiFi") },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (valida) enviar(red, texto) }),
            trailingIcon = {
                IconButton({ visible = !visible }) {
                    Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (visible) "Ocultar" else "Mostrar", tint = Palette.textSoft)
                }
            }
        )
        Text("Va cifrada directa al Marshall. La app no la guarda.", color = Palette.textMuted, fontSize = TextSize.body)
        BotonPrincipal("Conectar el Marshall", { enviar(red, texto) }, Modifier.fillMaxWidth(), activo = valida)
    }
}

@Composable
private fun Listo(sonando: Boolean, terminar: () -> Unit, bluetooth: () -> Unit) = Column(
    Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Palette.avatar, Palette.background), radius = 1100f)).systemBarsPadding().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Spacer(Modifier.height(24.dp))
    Logo(56.dp)
    Spacer(Modifier.weight(1f))
    Image(painterResource(R.drawable.stanmore), null, Modifier.fillMaxWidth().height(230.dp), contentScale = ContentScale.Crop)
    Spacer(Modifier.height(16.dp))
    Titulo("¡Conectado!")
    Spacer(Modifier.height(8.dp))
    Explicacion(if (sonando) "Escucha: tu demo está sonando en el Marshall." else "Tu Marshall ya está en tu WiFi.")
    Spacer(Modifier.weight(1f))
    BotonPrincipal("Empezar", terminar, Modifier.fillMaxWidth(), activo = !sonando)
    if (!sonando) BotonTexto("Conectar también el Bluetooth", bluetooth)
}

@Composable
private fun Fallo(paso: Paso.Fallo, reintentar: () -> Unit, buscar: () -> Unit) = Escenario {
    Spacer(Modifier.weight(1f))
    Titulo("No se ha conectado")
    Spacer(Modifier.height(16.dp))
    Alerta(paso.mensaje)
    Spacer(Modifier.height(24.dp))
    BotonPrincipal("Empezar otra vez", reintentar, Modifier.fillMaxWidth())
    BotonTexto("Buscar en mi WiFi", buscar)
}

@Composable
private fun Titulo(texto: String) = Text(
    texto, color = Palette.text, fontSize = TextSize.headline, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
    modifier = Modifier.semantics { heading() }
)

@Composable
private fun Explicacion(texto: String) =
    Text(texto, color = Palette.textSoft, fontSize = TextSize.message, lineHeight = 21.sp, textAlign = TextAlign.Center)
