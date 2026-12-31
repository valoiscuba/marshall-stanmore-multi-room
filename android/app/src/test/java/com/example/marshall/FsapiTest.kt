package com.example.marshall

import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import javax.crypto.Cipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FsapiTest {
    private class Falso(val responder: (String) -> String?) : Enlace {
        val pedidas = mutableListOf<String>()
        override fun abrir(url: URL): HttpURLConnection = object : HttpURLConnection(url) {
            override fun connect() = Unit
            override fun disconnect() = Unit
            override fun usingProxy() = false
            override fun getResponseCode() = 200
            override fun getInputStream() = run {
                pedidas += url.toString()
                (responder(url.toString()) ?: throw java.io.IOException("cortado")).byteInputStream()
            }
        }
        override fun preparar(socket: Socket) = Unit
        override fun preparar(socket: DatagramSocket) = Unit
    }

    private fun ok(v: String = "") = "<fsapiResponse><status>FS_OK</status><value><u8>$v</u8></value></fsapiResponse>"

    @Test fun reconoceSoloAlAltavoz() {
        val si = Falso { "<netRemote><webfsapi>http://10.0.0.9:8080/fsapi</webfsapi></netRemote>" }
        assertEquals("10.0.0.9", Fsapi.en(si, "10.0.0.9")?.host)
        assertNull(Fsapi.en(Falso { "<html><p>router</html>" }, "10.0.0.1"))
        assertNull(Fsapi.en(Falso { null }, "10.0.0.2"))
    }

    @Test fun leeVariosEIgnoraLosQueNoExisten() {
        val f = Falso {
            """<fsapiGetMultipleResponse><fsapiResponse>
<node>netRemote.sys.audio.volume</node><status>FS_OK</status><value><u8>22</u8></value></fsapiResponse>
<fsapiResponse><node>netRemote.no.existe</node><status>FS_NODE_DOES_NOT_EXIST</status></fsapiResponse></fsapiGetMultipleResponse>"""
        }
        assertEquals(mapOf("sys.audio.volume" to "22"), Fsapi(f, "h", "http://h/fsapi").leerVarios(listOf("sys.audio.volume", "no.existe")))
    }

    @Test fun ordenaRedesPorSenal() {
        val f = Falso {
            "<fsapiResponse><status>FS_OK</status>" + listOf("0" to ("A" to 10), "7" to ("Casa ñ" to 50), "9" to ("Casa ñ" to 5)).joinToString("") { (k, r) ->
                val hex = r.first.toByteArray().joinToString("") { "%02x".format(it) }
                """<item key="$k"><field name="ssid"><array>$hex</array></field><field name="privacy"><u8>1</u8></field><field name="rssi"><u8>${r.second}</u8></field></item>"""
            } + "<listend/></fsapiResponse>"
        }
        assertEquals(listOf("Casa ñ" to "7", "A" to "0"), Fsapi(f, "h", "http://h/fsapi").redes().map { it.nombre to it.clave })
    }

    @Test fun altaCompletaConContrasenaCifrada() {
        val par = KeyPairGenerator.getInstance("RSA").apply { initialize(1024) }.generateKeyPair()
        val pub = par.public as RSAPublicKey
        val f = Falso { u ->
            when {
                "rsa.status" in u -> ok("1")
                "publicKey" in u -> ok("010001:" + pub.modulus.toString(16))
                "commitChanges" in u -> null
                else -> ok()
            }
        }
        val secreta = "cláve &de\"prueba$ +1"
        Fsapi(f, "h", "http://h/fsapi").conectarA(RedWifi("7", "Casa", 50, true), secreta) {}
        val puestas = f.pedidas.filter { "/SET/" in it }.map { it.substringAfter("netRemote.").substringBefore("?") to URLDecoder.decode(it.substringAfter("value="), "UTF-8") }
        assertEquals(
            listOf("sys.net.wlan.interfaceEnable", "sys.net.keepConnected", "sys.net.wlan.region", "sys.net.ipConfig.dhcp",
                "sys.net.wlan.setPassphrase", "sys.net.wlan.selectAP", "sys.net.commitChanges"), puestas.map { it.first })
        assertEquals("7", puestas[5].second)
        val claro = Cipher.getInstance("RSA/ECB/PKCS1Padding").run {
            init(Cipher.DECRYPT_MODE, par.private)
            String(doFinal(puestas[4].second.chunked(2).map { it.toInt(16).toByte() }.toByteArray()))
        }
        assertEquals(secreta, claro)
        assertFalse(f.pedidas.any { "prueba" in it })
    }

    @Test(expected = FsapiError::class) fun avisaSiElAltavozRechaza() {
        Fsapi(Falso { "<fsapiResponse><status>FS_FAIL</status></fsapiResponse>" }, "h", "http://h/fsapi").poner("sys.mode", 0)
    }

    @Test fun vecinasDeLaRed() {
        val v = RedMovil.vecinas(byteArrayOf(192.toByte(), 168.toByte(), 255.toByte(), 251.toByte()), 29)
        assertEquals(listOf(249, 250, 252, 253, 254).map { "192.168.255.$it" }, v)
        assertEquals(253, RedMovil.vecinas(byteArrayOf(192.toByte(), 168.toByte(), 18, 37), 24).size)
    }

    @Test fun reconoceElMarshallPorBluetooth() {
        val mac = "00:11:22:33:44:5d"
        assertTrue(BluetoothMovil.esMarshall(null, "00:11:22:33:44:5E", "Salón", mac))
        assertTrue(BluetoothMovil.esMarshall("Stanmore Multi-Room", "11:22:33:44:55:66", "Salón", mac))
        assertFalse(BluetoothMovil.esMarshall("Mi reloj", "11:22:33:44:55:66", "Salón", mac))
        assertFalse(BluetoothMovil.esMarshall("", "11:22:33:44:55:66", "", ""))
    }

    @Test fun bloqueAlac() {
        val b = AirPlay.alac(byteArrayOf(0x34, 0x12, 0x78, 0x56), 0)
        assertEquals(AirPlay.TAMANO_ALAC, b.size)
        // Quita los 23 bits de cabecera y comprueba las dos primeras muestras.
        val n = java.math.BigInteger(1, b.copyOf(8)).shiftRight(64 - 23 - 32).toInt()
        assertEquals(0x12345678, n)
        assertEquals(0x20, b[0].toInt() and 0xFF)
    }
}
