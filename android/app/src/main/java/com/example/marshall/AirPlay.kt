package com.example.marshall

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Envía un sonido corto al altavoz por AirPlay (RAOP sin cifrar), sin pasar por Google. Bloquea. */
class AirPlay(private val enlace: Enlace, private val host: String) {

    /** [pcm]: 16 bits, estéreo, 44100 Hz, little endian. */
    fun reproducir(pcm: ByteArray) {
        val puerto = buscarPuerto() ?: throw IOException("El altavoz no ofrece AirPlay")
        val destino = InetAddress.getByName(host)
        val control = DatagramSocket(null).also { enlace.preparar(it); it.bind(null) }
        val tiempo = DatagramSocket(null).also { enlace.preparar(it); it.bind(null) }
        val audio = DatagramSocket(null).also { enlace.preparar(it); it.bind(null) }
        val rtsp = Socket().also { enlace.preparar(it) }
        try {
            rtsp.connect(InetSocketAddress(destino, puerto), 5000)
            rtsp.soTimeout = 8000
            Sesion(rtsp, control, tiempo, audio, destino).reproducir(pcm)
        } finally {
            listOf(rtsp, control, tiempo, audio).forEach { runCatching { it.close() } }
        }
    }

    private class Sesion(
        private val rtsp: Socket,
        private val control: DatagramSocket,
        private val tiempo: DatagramSocket,
        private val audio: DatagramSocket,
        private val destino: InetAddress
    ) {
        private val azar = SecureRandom()
        private val entrada = BufferedInputStream(rtsp.getInputStream())
        private val id = (azar.nextInt() and 0x7fffffff).toString()
        private val local = rtsp.localAddress.hostAddress
        private val url = "rtsp://$local/$id"
        private val cliente = "%016X".format(azar.nextLong())
        private val enviados = ConcurrentHashMap<Int, ByteArray>()
        private var cseq = 0
        private var sesion: String? = null

        fun reproducir(pcm: ByteArray) {
            val sdp = "v=0\r\no=iTunes $id 0 IN IP4 $local\r\ns=iTunes\r\nc=IN IP4 ${destino.hostAddress}\r\n" +
                "t=0 0\r\nm=audio 0 RTP/AVP 96\r\na=rtpmap:96 AppleLossless\r\n" +
                "a=fmtp:96 $MUESTRAS 0 16 40 10 14 2 255 0 0 44100\r\n"
            pedir("ANNOUNCE", "Content-Type: application/sdp", cuerpo = sdp)
            val transporte = pedir(
                "SETUP",
                "Transport: RTP/AVP/UDP;unicast;interleaved=0-1;mode=record;" +
                    "control_port=${control.localPort};timing_port=${tiempo.localPort}"
            ).also { sesion = it["session"] }["transport"].orEmpty()
            val puertoAudio = puerto(transporte, "server_port")
            val puertoControl = puerto(transporte, "control_port")
            thread(isDaemon = true) { responderHora() }
            thread(isDaemon = true) { reenviarPerdidos() }

            var secuencia = azar.nextInt(0x8000)
            var marca = azar.nextInt(0x40000000)
            val firma = azar.nextInt()
            pedir("RECORD", "Range: npt=0-", "RTP-Info: seq=$secuencia;rtptime=$marca")

            // Un poco de silencio al final para que no se corte el último instante.
            val sonido = pcm + ByteArray(MUESTRAS * 4 * 30)
            val paquetes = (sonido.size + MUESTRAS * 4 - 1) / (MUESTRAS * 4)
            val inicio = System.nanoTime()
            for (i in 0 until paquetes) {
                if (i % 125 == 0) sincronizar(marca, i == 0, puertoControl)
                val datos = ByteBuffer.allocate(12 + TAMANO_ALAC)
                    .put(0x80.toByte()).put((if (i == 0) 0xE0 else 0x60).toByte())
                    .putShort(secuencia.toShort()).putInt(marca).putInt(firma)
                    .put(alac(sonido, i * MUESTRAS * 4)).array()
                enviados[secuencia and 0xFFFF] = datos
                audio.send(DatagramPacket(datos, datos.size, destino, puertoAudio))
                secuencia++
                marca += MUESTRAS
                val falta = inicio + (i + 1L) * MUESTRAS * 1_000_000_000L / 44100 - System.nanoTime()
                if (falta > 0) Thread.sleep(falta / 1_000_000, (falta % 1_000_000).toInt())
            }
            Thread.sleep(RETARDO * 1000L / 44100)
            runCatching { pedir("TEARDOWN") }
        }

        private fun sincronizar(marca: Int, primera: Boolean, puerto: Int) {
            val p = ByteBuffer.allocate(20).put((if (primera) 0x90 else 0x80).toByte()).put(0xD4.toByte())
                .putShort(7).putInt(marca - RETARDO).putLong(hora()).putInt(marca).array()
            control.send(DatagramPacket(p, p.size, destino, puerto))
        }

        private fun responderHora() = recibir(tiempo) { p ->
            if (p.length >= 32) {
                val r = ByteBuffer.allocate(32).put(0x80.toByte()).put(0xD3.toByte()).putShort(7).putInt(0)
                    .put(p.data, 24, 8).putLong(hora()).putLong(hora()).array()
                tiempo.send(DatagramPacket(r, r.size, p.socketAddress))
            }
        }

        private fun reenviarPerdidos() = recibir(control) { p ->
            if (p.length >= 8 && p.data[1].toInt() and 0x7F == 0x55) {
                val b = ByteBuffer.wrap(p.data)
                val desde = b.getShort(4).toInt() and 0xFFFF
                repeat(b.getShort(6).toInt() and 0xFFFF) { n ->
                    enviados[(desde + n) and 0xFFFF]?.let { original ->
                        val r = byteArrayOf(0x80.toByte(), 0xD6.toByte(), 0, 1) + original
                        control.send(DatagramPacket(r, r.size, p.socketAddress))
                    }
                }
            }
        }

        private fun recibir(socket: DatagramSocket, alLlegar: (DatagramPacket) -> Unit) {
            try {
                while (true) alLlegar(DatagramPacket(ByteArray(2048), 2048).also(socket::receive))
            } catch (_: IOException) {
                // El socket se cierra al terminar.
            }
        }

        private fun pedir(metodo: String, vararg cabeceras: String, cuerpo: String = ""): Map<String, String> {
            val texto = buildString {
                append("$metodo $url RTSP/1.0\r\nCSeq: ${++cseq}\r\nUser-Agent: iTunes/10.6 (Windows; N;)\r\n")
                append("Client-Instance: $cliente\r\nDACP-ID: $cliente\r\n")
                sesion?.let { append("Session: $it\r\n") }
                cabeceras.forEach { append(it).append("\r\n") }
                if (cuerpo.isNotEmpty()) append("Content-Length: ${cuerpo.toByteArray().size}\r\n")
                append("\r\n").append(cuerpo)
            }
            rtsp.getOutputStream().apply { write(texto.toByteArray()); flush() }
            val estado = linea()
            val respuesta = generateSequence { linea().ifEmpty { null } }
                .associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
            repeat(respuesta["content-length"]?.toIntOrNull() ?: 0) { entrada.read() }
            if (estado.split(" ").getOrNull(1) != "200") throw IOException("AirPlay $metodo: $estado")
            return respuesta
        }

        private fun linea(): String {
            val b = ByteArrayOutputStream()
            while (true) when (val c = entrada.read()) {
                -1 -> throw IOException("AirPlay cerró la conexión")
                '\n'.code -> return b.toString("UTF-8").trimEnd('\r')
                else -> b.write(c)
            }
        }

        private fun puerto(transporte: String, nombre: String) =
            Regex("(?:^|;)$nombre=(\\d+)").find(transporte)?.groupValues?.get(1)?.toInt()
                ?: throw IOException("AirPlay no indicó $nombre")

        private fun hora(): Long {
            val ns = System.nanoTime()
            return ((ns / 1_000_000_000L + 0x83AA7E80L) shl 32) or ((ns % 1_000_000_000L shl 32) / 1_000_000_000L)
        }
    }

    /** El puerto de AirPlay cambia; se le pregunta directamente al altavoz por mDNS. */
    fun buscarPuerto(): Int? = DatagramSocket(null).use { s ->
        enlace.preparar(s)
        s.bind(null)
        s.soTimeout = 1500
        repeat(3) {
            try {
                val pregunta = Mdns.pregunta("_raop._tcp.local", Mdns.PTR)
                s.send(DatagramPacket(pregunta, pregunta.size, InetAddress.getByName(host), 5353))
                val r = DatagramPacket(ByteArray(9000), 9000).also(s::receive)
                val servicio = Mdns.leer(r.data, r.length)
                servicio.puerto?.let { return it }
                servicio.nombre?.let { nombre ->
                    val otra = Mdns.pregunta(nombre, Mdns.SRV)
                    s.send(DatagramPacket(otra, otra.size, InetAddress.getByName(host), 5353))
                    val r2 = DatagramPacket(ByteArray(9000), 9000).also(s::receive)
                    Mdns.leer(r2.data, r2.length).puerto?.let { return it }
                }
            } catch (_: IOException) {
                // Sin respuesta: se repite.
            }
        }
        null
    }

    companion object {
        const val MUESTRAS = 352
        private const val RETARDO = 88200
        const val TAMANO_ALAC = (23 + MUESTRAS * 32 + 3 + 7) / 8

        /** Un bloque ALAC sin comprimir: cabecera de 23 bits, muestras y marca de fin. */
        fun alac(pcm: ByteArray, desde: Int): ByteArray {
            val salida = ByteArray(TAMANO_ALAC)
            var bit = 0
            fun escribir(valor: Int, bits: Int) {
                for (i in bits - 1 downTo 0) {
                    if (valor shr i and 1 == 1) salida[bit shr 3] = (salida[bit shr 3].toInt() or (0x80 shr (bit and 7))).toByte()
                    bit++
                }
            }
            escribir(1, 3)
            escribir(0, 19)
            escribir(1, 1)
            for (i in 0 until MUESTRAS * 2) {
                val p = desde + i * 2
                val muestra = if (p + 1 < pcm.size) (pcm[p].toInt() and 0xFF) or ((pcm[p + 1].toInt() and 0xFF) shl 8) else 0
                escribir(muestra, 16)
            }
            escribir(7, 3)
            return salida
        }
    }
}

/** Lo mínimo de mDNS para averiguar un puerto. */
object Mdns {
    const val PTR = 12
    const val SRV = 33

    class Servicio(val nombre: String?, val puerto: Int?)

    fun pregunta(nombre: String, tipo: Int): ByteArray {
        val b = ByteArrayOutputStream()
        b.write(byteArrayOf(0, 1, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        nombre.split(".").forEach { parte -> parte.toByteArray().let { b.write(it.size); b.write(it) } }
        b.write(byteArrayOf(0, 0, tipo.toByte(), 0, 1))
        return b.toByteArray()
    }

    fun leer(datos: ByteArray, largo: Int): Servicio {
        val b = ByteBuffer.wrap(datos, 0, largo)
        var nombre: String? = null
        var puerto: Int? = null
        try {
            val preguntas = b.getShort(4).toInt() and 0xFFFF
            val registros = (6..10 step 2).sumOf { b.getShort(it).toInt() and 0xFFFF }
            b.position(12)
            repeat(preguntas) { leerNombre(b); b.position(b.position() + 4) }
            repeat(registros) {
                val de = leerNombre(b)
                val tipo = b.short.toInt()
                b.position(b.position() + 6)
                val fin = (b.short.toInt() and 0xFFFF) + b.position()
                if (tipo == PTR && de == "_raop._tcp.local") nombre = leerNombre(b)
                if (tipo == SRV && de.endsWith("_raop._tcp.local")) puerto = b.getShort(b.position() + 4).toInt() and 0xFFFF
                b.position(fin)
            }
        } catch (_: RuntimeException) {
            // Respuesta cortada: vale lo leído hasta aquí.
        }
        return Servicio(nombre, puerto)
    }

    private fun leerNombre(b: ByteBuffer): String {
        val partes = mutableListOf<String>()
        var vuelta = -1
        var saltos = 0
        while (true) {
            val n = b.get().toInt() and 0xFF
            if (n == 0) break
            if (n and 0xC0 == 0xC0) {
                val a = (n and 0x3F shl 8) or (b.get().toInt() and 0xFF)
                if (vuelta < 0) vuelta = b.position()
                require(++saltos < 20)
                b.position(a)
            } else {
                partes += String(ByteArray(n).also { b.get(it) }, Charsets.UTF_8)
            }
        }
        if (vuelta >= 0) b.position(vuelta)
        return partes.joinToString(".")
    }
}
