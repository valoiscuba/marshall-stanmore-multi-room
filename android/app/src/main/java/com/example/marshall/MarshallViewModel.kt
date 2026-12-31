package com.example.marshall

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class Pantalla { BUSCANDO, BIENVENIDA, INICIO, AJUSTES, CONFIGURAR }

sealed interface Paso {
    data object Preparar : Paso
    data object Conectando : Paso
    data class ElegirRed(val redes: List<RedWifi>) : Paso
    data class Contrasena(val red: RedWifi, val redes: List<RedWifi>) : Paso
    data class Enviando(val red: String) : Paso
    data class Esperando(val red: String) : Paso
    data object Listo : Paso
    data class Fallo(val mensaje: String, val red: String? = null) : Paso
}

enum class PasoBluetooth(val texto: String) {
    NADA(""),
    PREPARANDO("Poniendo el Marshall visible…"),
    BUSCANDO("Buscándolo con el móvil…"),
    EMPAREJANDO("Acepta el aviso de Android…"),
    ENLAZANDO("Enlazando el sonido…"),
    CONECTADO("Conectado: pon música en el móvil."),
    FALLO("No se pudo enlazar solo. Ábrelo en los ajustes de Bluetooth y toca el Marshall.");

    val trabajando get() = this in PREPARANDO..ENLAZANDO
}

data class Altavoz(
    val nombre: String = "",
    val ip: String = "",
    val mac: String = "",
    val version: String = "",
    val fuentes: List<Fuente> = emptyList(),
    val ecualizaciones: List<String> = emptyList(),
    val volumenMaximo: Int = 32,
    val luzMaxima: Int = 255,
    val encendido: Boolean = true,
    val fuente: String = "",
    val volumen: Int = 0,
    val silenciado: Boolean = false,
    val reproduccion: Int = 0,
    val permisos: Long = 0,
    val titulo: String = "",
    val artista: String = "",
    val ecualizacion: Int = 0,
    val graves: Int = 5,
    val agudos: Int = 5,
    val luz: Int = 0,
    val sinConexion: Boolean = false
) {
    val dormido get() = !encendido || fuente == "Standby"
    val sonando get() = reproduccion == 2
}

data class Estado(
    val pantalla: Pantalla = Pantalla.BUSCANDO,
    val paso: Paso = Paso.Preparar,
    val altavoz: Altavoz = Altavoz(),
    val probandoSonido: Boolean = false,
    val bluetooth: PasoBluetooth = PasoBluetooth.NADA,
    val aviso: String? = null
)

class MarshallViewModel(app: Application) : AndroidViewModel(app) {
    private val red = RedMovil(app)
    val bluetooth = BluetoothMovil(app)
    private var emparejando: Job? = null
    private val datos = app.getSharedPreferences("marshall", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(Estado())
    val estado = _estado.asStateFlow()

    private var actual: Encontrado? = null
    private val turno = Mutex()
    private var tarea: Job? = null

    // Último valor que el usuario movió y aún no se ha enviado, por nodo.
    private val pendientes = LinkedHashMap<String, Any>()
    private var enviando: Job? = null
    private var ultimoToque = 0L

    init {
        buscar()
    }

    fun buscar() = iniciar {
        _estado.update { it.copy(pantalla = Pantalla.BUSCANDO) }
        val hallado = red.buscar(datos.getString("ip", null))
        when {
            hallado == null -> _estado.update { it.copy(pantalla = Pantalla.BIENVENIDA) }
            hallado.enSuPropiaWifi -> mostrarRedes(hallado)
            else -> entrar(hallado)
        }
    }

    fun probarIp(ip: String) = iniciar {
        _estado.update { it.copy(pantalla = Pantalla.BUSCANDO) }
        val hallado = red.probar(ip.trim())
        if (hallado != null) entrar(hallado)
        else _estado.update { it.copy(pantalla = Pantalla.BIENVENIDA, aviso = "En esa IP no responde ningún Marshall.") }
    }

    private suspend fun entrar(hallado: Encontrado) {
        try {
            cargar(hallado)
            _estado.update { it.copy(pantalla = Pantalla.INICIO) }
        } catch (_: IOException) {
            _estado.update { it.copy(pantalla = Pantalla.BIENVENIDA, aviso = "Encontré el Marshall, pero dejó de responder.") }
        }
    }

    private suspend fun cargar(hallado: Encontrado) {
        actual = hallado
        val a = io(hallado) { api ->
            val fijos = api.leerVarios(FIJOS)
            Altavoz(
                nombre = fijos["sys.info.friendlyName"].orEmpty(),
                ip = api.host,
                mac = fijos["sys.info.radioId"].orEmpty(),
                version = fijos["sys.info.version"].orEmpty(),
                volumenMaximo = ((fijos["sys.caps.volumeSteps"]?.toIntOrNull() ?: 33) - 1).coerceAtLeast(1),
                luzMaxima = (fijos["platform.OEM.ledIntensitySteps"]?.toIntOrNull() ?: 255).coerceAtLeast(1),
                fuentes = api.fuentes(),
                ecualizaciones = runCatching { api.lista("sys.caps.eqPresets").map { it["label"].orEmpty() } }.getOrDefault(emptyList())
            ).con(api.leerVarios(VIVOS))
        }
        datos.edit().putString("ip", a.ip).apply()
        _estado.update { it.copy(altavoz = a) }
    }

    /** Se llama solo mientras la app está a la vista. */
    suspend fun mantenerAlDia() {
        var fallos = 0
        while (true) {
            delay(2000)
            val hallado = actual ?: continue
            if (_estado.value.pantalla !in setOf(Pantalla.INICIO, Pantalla.AJUSTES)) continue
            val desde = System.currentTimeMillis()
            try {
                val leido = io(hallado) { it.leerVarios(VIVOS) }
                fallos = 0
                // Si se está moviendo algo, lo leído ya es viejo.
                if (ultimoToque < desde - 1500 && pendientes.isEmpty() && actual === hallado) {
                    _estado.update { it.copy(altavoz = it.altavoz.con(leido).copy(sinConexion = false)) }
                }
            } catch (_: IOException) {
                if (++fallos >= 2) _estado.update { it.copy(altavoz = it.altavoz.copy(sinConexion = true)) }
                // Quizá cambió de IP o de red el móvil.
                if (fallos % 5 == 0) red.buscar(datos.getString("ip", null))?.takeIf { !it.enSuPropiaWifi }?.let { actual = it }
            }
        }
    }

    // ---- Controles ----

    fun volumen(v: Int) {
        val nuevo = v.coerceIn(0, _estado.value.altavoz.volumenMaximo)
        cambiar("sys.audio.volume", nuevo) { it.copy(volumen = nuevo) }
    }

    fun silencio() {
        val nuevo = !_estado.value.altavoz.silenciado
        cambiar("sys.audio.mute", if (nuevo) 1 else 0) { it.copy(silenciado = nuevo) }
    }

    fun fuente(f: Fuente) = cambiar("sys.mode", f.clave) { it.copy(fuente = f.id) }

    fun ecualizacion(i: Int) = cambiar("sys.audio.eqPreset", i) { it.copy(ecualizacion = i) }

    fun graves(v: Int) = tono("sys.audio.eqCustom.param0", v) { it.copy(graves = v, ecualizacion = 0) }

    fun agudos(v: Int) = tono("sys.audio.eqCustom.param1", v) { it.copy(agudos = v, ecualizacion = 0) }

    private fun tono(nodo: String, v: Int, pintar: (Altavoz) -> Altavoz) {
        if (_estado.value.altavoz.ecualizacion != 0) cambiar("sys.audio.eqPreset", 0) { it.copy(ecualizacion = 0) }
        cambiar(nodo, v, pintar)
    }

    fun luz(v: Int) = cambiar("platform.OEM.ledIntensity", v) { it.copy(luz = v) }

    fun nombre(n: String) {
        val limpio = n.trim().take(32)
        if (limpio.isNotEmpty()) cambiar("sys.info.friendlyName", limpio) { it.copy(nombre = limpio) }
    }

    /** 1 seguir, 2 pausa, 3 siguiente, 4 anterior. */
    fun control(orden: Int) = cambiar("play.control", orden) {
        if (orden <= 2) it.copy(reproduccion = if (orden == 1) 2 else 3) else it
    }

    fun encender(si: Boolean) {
        val antes = datos.getString("fuente", null)
        cambiar("sys.power", if (si) 1 else 0) { it.copy(encendido = si, fuente = if (si) antes ?: "AUXIN" else it.fuente) }
        if (si) _estado.value.altavoz.fuentes.firstOrNull { it.id == (antes ?: "AUXIN") }?.let(::fuente)
    }

    private fun cambiar(nodo: String, valor: Any, pintar: (Altavoz) -> Altavoz) {
        ultimoToque = System.currentTimeMillis()
        _estado.update { it.copy(altavoz = pintar(it.altavoz)) }
        pendientes[nodo] = valor
        if (enviando?.isActive == true) return
        enviando = viewModelScope.launch {
            while (pendientes.isNotEmpty()) {
                val (n, v) = pendientes.entries.first().toPair()
                pendientes.remove(n)
                val hallado = actual ?: return@launch
                try {
                    io(hallado) { it.poner(n, v) }
                    if (n == "sys.power" && v == 1) delay(2000)
                } catch (e: FsapiError) {
                    avisar("El Marshall no aceptó el cambio.")
                } catch (_: IOException) {
                    pendientes.clear()
                    avisar("No llega al Marshall. ¿Está encendido y en tu WiFi?")
                }
                ultimoToque = System.currentTimeMillis()
            }
        }
    }

    /** Todo de una vez: fuente, visibilidad, búsqueda, emparejamiento y enlace. */
    fun conectarBluetooth() {
        if (emparejando?.isActive == true) return
        emparejando = viewModelScope.launch {
            val hallado = actual ?: return@launch
            val a = _estado.value.altavoz
            val fuente = a.fuentes.firstOrNull { it.id == "Bluetooth" } ?: return@launch
            try {
                pasoBt(PasoBluetooth.PREPARANDO)
                io(hallado) { if (it.leer("sys.mode") != fuente.clave) it.poner("sys.mode", fuente.clave) }
                ultimoToque = System.currentTimeMillis()
                _estado.update { it.copy(altavoz = it.altavoz.copy(fuente = fuente.id)) }
                delay(2000)
                var movil = bluetooth.emparejado(a.nombre, a.mac)
                if (movil == null) {
                    io(hallado) { it.poner("bluetooth.discoverableState", 1) }
                    pasoBt(PasoBluetooth.BUSCANDO)
                    movil = bluetooth.encontrar(a.nombre, a.mac)
                    if (movil == null) return@launch pasoBt(PasoBluetooth.FALLO)
                    pasoBt(PasoBluetooth.EMPAREJANDO)
                    if (!bluetooth.emparejar(movil)) return@launch pasoBt(PasoBluetooth.FALLO)
                }
                pasoBt(PasoBluetooth.ENLAZANDO)
                pasoBt(if (bluetooth.esperarSonido(movil, 20_000)) PasoBluetooth.CONECTADO else PasoBluetooth.FALLO)
            } catch (_: IOException) {
                pasoBt(PasoBluetooth.NADA)
                avisar("No llega al Marshall. ¿Está encendido y en tu WiFi?")
            }
        }
    }

    private fun pasoBt(p: PasoBluetooth) = _estado.update { it.copy(bluetooth = p) }

    fun faltaPermisoBluetooth() = avisar("Sin ese permiso no puedo emparejar el móvil. Actívalo en los ajustes de la app.")

    fun probarSonido() {
        if (_estado.value.probandoSonido) return
        viewModelScope.launch {
            val volver = _estado.value.altavoz.let { a -> a.fuentes.firstOrNull { it.id == a.fuente } }
            sonarDemo(volver)
        }
    }

    private suspend fun sonarDemo(despues: Fuente?) {
        val hallado = actual ?: return
        _estado.update { it.copy(probandoSonido = true) }
        try {
            withContext(Dispatchers.IO) {
                val pcm = getApplication<Application>().resources.openRawResource(R.raw.demo).use { it.readBytes() }
                AirPlay(hallado.enlace, hallado.api.host).reproducir(pcm)
            }
        } catch (_: IOException) {
            avisar("No pude hacer sonar la demo, pero el Marshall está conectado.")
        } finally {
            _estado.update { it.copy(probandoSonido = false) }
        }
        if (despues != null && despues.id in ELEGIBLES) fuente(despues)
    }

    // ---- Configuración del WiFi ----

    fun configurar() {
        tarea?.cancel()
        _estado.update { it.copy(pantalla = Pantalla.CONFIGURAR, paso = Paso.Preparar) }
    }

    fun conectarAlAltavoz() = iniciar {
        paso(Paso.Conectando)
        val propia = red.conectarAlAltavoz()
        val hallado = propia?.let { buscarConPaciencia(it) }
        if (hallado == null) {
            red.soltar()
            paso(Paso.Fallo("No pude conectar con la WiFi del Marshall. Comprueba que parpadean todas las luces de SOURCE."))
        } else {
            mostrarRedes(hallado)
        }
    }

    private suspend fun buscarConPaciencia(propia: android.net.Network): Encontrado? {
        repeat(4) {
            red.buscar(null, propia)?.let { return it }
            delay(1500)
        }
        return null
    }

    private suspend fun mostrarRedes(hallado: Encontrado) {
        actual = hallado
        _estado.update { it.copy(pantalla = Pantalla.CONFIGURAR) }
        try {
            paso(Paso.ElegirRed(io(hallado) { it.redes() }))
        } catch (_: IOException) {
            paso(Paso.Fallo("El Marshall no me dio la lista de redes."))
        }
    }

    fun elegirRed(r: RedWifi) {
        val redes = (_estado.value.paso as? Paso.ElegirRed)?.redes ?: return
        if (r.privada) paso(Paso.Contrasena(r, redes)) else enviar(r, "")
    }

    fun volverARedes() {
        (_estado.value.paso as? Paso.Contrasena)?.let { paso(Paso.ElegirRed(it.redes)) }
    }

    fun enviar(r: RedWifi, contrasena: String) = iniciar {
        val hallado = actual ?: return@iniciar
        paso(Paso.Enviando(r.nombre))
        try {
            io(hallado) { it.conectarA(r, contrasena) }
        } catch (_: IOException) {
            red.soltar()
            paso(Paso.Fallo("El Marshall no recibió bien los datos. No se cambió tu WiFi; prueba otra vez.", r.nombre))
            return@iniciar
        }
        red.soltar()
        paso(Paso.Esperando(r.nombre))
        val limite = System.currentTimeMillis() + 120_000
        while (System.currentTimeMillis() < limite) {
            delay(4000)
            val enCasa = red.buscar(null)?.takeIf { !it.enSuPropiaWifi } ?: continue
            try {
                cargar(enCasa)
            } catch (_: IOException) {
                continue
            }
            paso(Paso.Listo)
            sonarDemo(_estado.value.altavoz.fuentes.firstOrNull { it.id == "AUXIN" })
            return@iniciar
        }
        paso(
            Paso.Fallo(
                "El Marshall no apareció. Si las luces de SOURCE vuelven a parpadear, la contraseña no era correcta. " +
                    "Si no parpadean, comprueba que el móvil esté en «${r.nombre}» y busca otra vez.",
                r.nombre
            )
        )
    }

    // ---- Navegación ----

    fun ir(p: Pantalla) = _estado.update { it.copy(pantalla = p) }

    fun atras() {
        val e = _estado.value
        when {
            e.pantalla == Pantalla.AJUSTES -> ir(Pantalla.INICIO)
            e.pantalla == Pantalla.CONFIGURAR && e.paso is Paso.Contrasena -> volverARedes()
            e.pantalla == Pantalla.CONFIGURAR -> {
                red.soltar()
                buscar()
            }
        }
    }

    fun avisoVisto() = _estado.update { it.copy(aviso = null) }

    private fun avisar(texto: String) = _estado.update { it.copy(aviso = texto) }

    private fun paso(p: Paso) = _estado.update { it.copy(paso = p) }

    private fun iniciar(bloque: suspend () -> Unit) {
        tarea?.cancel()
        tarea = viewModelScope.launch { bloque() }
    }

    private suspend fun <T> io(hallado: Encontrado, bloque: (Fsapi) -> T): T =
        turno.withLock { withContext(Dispatchers.IO) { bloque(hallado.api) } }

    private fun Altavoz.con(v: Map<String, String>): Altavoz {
        val id = v["sys.mode"]?.let { clave -> fuentes.firstOrNull { it.clave == clave }?.id ?: "" } ?: fuente
        if (id in ELEGIBLES && datos.getString("fuente", null) != id) datos.edit().putString("fuente", id).apply()
        return copy(
            encendido = v["sys.power"] != "0",
            fuente = id,
            volumen = v["sys.audio.volume"]?.toIntOrNull() ?: volumen,
            silenciado = v["sys.audio.mute"] == "1",
            reproduccion = v["play.status"]?.toIntOrNull() ?: 0,
            permisos = v["play.caps"]?.toLongOrNull() ?: 0,
            titulo = v["play.info.name"].orEmpty(),
            artista = v["play.info.artist"].orEmpty(),
            ecualizacion = v["sys.audio.eqPreset"]?.toIntOrNull() ?: ecualizacion,
            graves = v["sys.audio.eqCustom.param0"]?.toIntOrNull() ?: graves,
            agudos = v["sys.audio.eqCustom.param1"]?.toIntOrNull() ?: agudos,
            luz = v["platform.OEM.ledIntensity"]?.toIntOrNull() ?: luz
        )
    }

    override fun onCleared() = red.soltar()

    companion object {
        /** Fuentes que se pueden elegir, en el orden en que se muestran. */
        val ELEGIBLES = listOf("AUXIN", "Bluetooth", "RCA", "Spotify", "IR")

        private val FIJOS = listOf(
            "sys.info.friendlyName", "sys.info.version", "sys.caps.volumeSteps", "platform.OEM.ledIntensitySteps",
            "sys.info.radioId"
        )
        private val VIVOS = listOf(
            "sys.power", "sys.mode", "sys.audio.volume", "sys.audio.mute", "play.status", "play.caps",
            "play.info.name", "play.info.artist", "sys.audio.eqPreset", "sys.audio.eqCustom.param0",
            "sys.audio.eqCustom.param1", "platform.OEM.ledIntensity"
        )
    }
}
