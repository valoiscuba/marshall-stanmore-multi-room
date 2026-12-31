package com.example.marshall

import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.spec.RSAPublicKeySpec
import javax.crypto.Cipher
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** Por dónde se habla con el altavoz: en el móvil, siempre por el WiFi aunque haya una VPN. */
interface Enlace {
    fun abrir(url: URL): HttpURLConnection
    fun preparar(socket: Socket)
    fun preparar(socket: DatagramSocket)
}

object EnlaceDirecto : Enlace {
    override fun abrir(url: URL) = url.openConnection() as HttpURLConnection
    override fun preparar(socket: Socket) = Unit
    override fun preparar(socket: DatagramSocket) = Unit
}

class FsapiError(val nodo: String, val estado: String) : IOException("$nodo: $estado")

data class Fuente(val clave: String, val id: String)

data class RedWifi(val clave: String, val nombre: String, val senal: Int, val privada: Boolean)

/** API local del altavoz, la misma que usaba la app oficial. Todas las llamadas bloquean. */
class Fsapi(private val enlace: Enlace, val host: String, private val base: String) {

    fun leer(nodo: String): String =
        valor(pedir("GET", nodo)) ?: ""

    /** Lee varios nodos de una vez; los que este modelo no tenga no aparecen. */
    fun leerVarios(nodos: List<String>): Map<String, String> {
        val consulta = nodos.joinToString("") { "&node=$PREFIJO$it" }
        val raiz = xml(descargar(enlace, "$base/GET_MULTIPLE?pin=$PIN$consulta"))
        return raiz.hijos("fsapiResponse")
            .filter { it.texto("status") == "FS_OK" }
            .mapNotNull { r -> valor(r)?.let { (r.texto("node") ?: "").removePrefix(PREFIJO) to it } }
            .toMap()
    }

    fun poner(nodo: String, valor: Any) {
        pedir("SET", nodo, "&value=" + URLEncoder.encode(valor.toString(), "UTF-8"))
    }

    fun lista(nodo: String): List<Map<String, String>> =
        pedir("LIST_GET_NEXT", "$nodo/-1", "&maxItems=50").hijos("item").map { item ->
            item.hijos("field").associate { it.getAttribute("name").lowercase() to it.textContent.trim() } +
                ("key" to item.getAttribute("key"))
        }

    fun fuentes(): List<Fuente> = lista("sys.caps.validModes").map { Fuente(it.getValue("key"), it["id"].orEmpty()) }

    fun redes(): List<RedWifi> = lista("sys.net.wlan.scanList")
        .map {
            RedWifi(
                clave = it.getValue("key"),
                nombre = String(deHex(it["ssid"].orEmpty()), Charsets.UTF_8),
                senal = it["rssi"]?.toIntOrNull() ?: 0,
                privada = it["privacy"] == "1"
            )
        }
        .filter { it.nombre.isNotBlank() }
        .sortedByDescending { it.senal }
        .distinctBy { it.nombre }

    /** Mismos pasos y orden que la app oficial 1.2.5. */
    fun conectarA(red: RedWifi, contrasena: String, esperar: (Long) -> Unit = Thread::sleep) {
        var intentos = 0
        while (leer("sys.rsa.status") != "1") {
            if (++intentos > 60) throw FsapiError("sys.rsa.status", "SIN_CLAVE")
            esperar(1000)
        }
        val cifrada = cifrar(leer("sys.rsa.publicKey"), contrasena)
        listOf(
            "sys.net.wlan.interfaceEnable" to 1,
            "sys.net.keepConnected" to 1,
            "sys.net.wlan.region" to REGION_EUROPA,
            "sys.net.ipConfig.dhcp" to 1,
            "sys.net.wlan.setPassphrase" to cifrada,
            "sys.net.wlan.selectAP" to red.clave
        ).forEach { (nodo, v) ->
            poner(nodo, v)
            esperar(500)
        }
        esperar(1000)
        try {
            poner("sys.net.commitChanges", 1)
        } catch (e: FsapiError) {
            throw e
        } catch (_: IOException) {
            // Al aplicar apaga su WiFi: es normal que no llegue la respuesta.
        }
    }

    private fun pedir(op: String, nodo: String, extra: String = ""): Element {
        val raiz = xml(descargar(enlace, "$base/$op/$PREFIJO$nodo?pin=$PIN$extra"))
        val estado = raiz.texto("status")
        if (estado != "FS_OK") throw FsapiError(nodo, estado ?: "SIN_ESTADO")
        return raiz
    }

    companion object {
        private const val PREFIJO = "netRemote."
        private const val PIN = "1234"
        private const val REGION_EUROPA = 3

        /** Devuelve el altavoz si en [host] hay uno; si no, null. */
        fun en(enlace: Enlace, host: String, espera: Int = 2500): Fsapi? = try {
            val raiz = xml(descargar(enlace, "http://$host/device", espera))
            raiz.texto("webfsapi")?.takeIf { raiz.tagName == "netRemote" }
                ?.let { Fsapi(enlace, host, it.trim().trimEnd('/')) }
        } catch (_: IOException) {
            null
        }

        /** RSA; la clave llega como "exponente:módulo" en hexadecimal. */
        fun cifrar(clavePublica: String, texto: String): String {
            val (e, n) = clavePublica.split(":").map { it.toBigInteger(16) }
            val clave = KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(n, e))
            val cifrador = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cifrador.init(Cipher.ENCRYPT_MODE, clave)
            return cifrador.doFinal(texto.toByteArray()).joinToString("") { "%02X".format(it) }
        }

        private fun descargar(enlace: Enlace, url: String, espera: Int = 6000): ByteArray {
            val c = enlace.abrir(URL(url))
            c.connectTimeout = espera
            c.readTimeout = espera
            c.useCaches = false
            try {
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                return c.inputStream.use { it.readBytes() }
            } finally {
                c.disconnect()
            }
        }

        private fun xml(datos: ByteArray): Element = try {
            DocumentBuilderFactory.newInstance().newDocumentBuilder().apply { setErrorHandler(null) }
                .parse(ByteArrayInputStream(datos)).documentElement
        } catch (e: org.xml.sax.SAXException) {
            throw IOException("Respuesta no válida", e)
        }

        private fun deHex(s: String) = s.chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()

        private fun valor(e: Element) = e.texto("value")

        private fun Element.hijos(nombre: String): List<Element> =
            (0 until childNodes.length).mapNotNull { childNodes.item(it) as? Element }.filter { it.tagName == nombre }

        private fun Element.texto(nombre: String) = hijos(nombre).firstOrNull()?.textContent?.trim()
    }
}
