package com.example.marshall

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeNotNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Solo con MARSHALL_IP=192.168.x.x; para que además suene, MARSHALL_SUENA=1. */
class AltavozRealTest {
    private val ip: String? = System.getenv("MARSHALL_IP")

    @Before fun hayAltavoz() = assumeNotNull(ip)

    @Test fun leeElAltavoz() {
        val api = Fsapi.en(EnlaceDirecto, ip!!)!!
        println(api.leerVarios(listOf("sys.info.friendlyName", "sys.mode", "sys.audio.volume", "platform.OEM.ledIntensity")))
        println(api.fuentes().map { it.id })
        println(api.lista("sys.caps.eqPresets").map { it["label"] })
        println("AirPlay en el puerto " + AirPlay(EnlaceDirecto, ip).buscarPuerto())
        assertNotNull(AirPlay(EnlaceDirecto, ip).buscarPuerto())
    }

    @Test fun suenaLaDemoYVuelveALaFuente() {
        assumeTrue(System.getenv("MARSHALL_SUENA") == "1")
        val api = Fsapi.en(EnlaceDirecto, ip!!)!!
        val antes = api.leerVarios(listOf("sys.mode", "sys.audio.volume"))
        val hilo = Thread {
            repeat(8) { Thread.sleep(1000); println(api.leerVarios(listOf("sys.mode", "sys.audio.volume", "play.status"))) }
        }.also { it.start() }
        // Bajito para la prueba; al final se deja como estaba.
        val volumen = antes.getValue("sys.audio.volume").toInt()
        if (volumen > 10) api.poner("sys.audio.volume", 10)
        AirPlay(EnlaceDirecto, ip).reproducir(File("src/main/res/raw/demo.pcm").readBytes())
        hilo.join()
        api.poner("sys.mode", antes.getValue("sys.mode"))
        api.poner("sys.audio.volume", volumen)
        Thread.sleep(1500)
        assertEquals(antes, api.leerVarios(listOf("sys.mode", "sys.audio.volume")))
    }
}
