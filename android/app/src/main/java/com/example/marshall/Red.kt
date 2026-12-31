package com.example.marshall

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.PatternMatcher
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Socket
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class EnlaceWifi(private val red: Network) : Enlace {
    override fun abrir(url: URL) = red.openConnection(url) as HttpURLConnection
    override fun preparar(socket: Socket) = red.bindSocket(socket)
    override fun preparar(socket: DatagramSocket) = red.bindSocket(socket)
}

/** [enSuPropiaWifi]: el altavoz está en modo configuración y el móvil, conectado a la WiFi que él crea. */
class Encontrado(val api: Fsapi, val enlace: Enlace, val enSuPropiaWifi: Boolean)

class RedMovil(contexto: Context) {
    private val cm = contexto.getSystemService(ConnectivityManager::class.java)
    private var peticion: ConnectivityManager.NetworkCallback? = null

    /** El WiFi de verdad, no la VPN que pueda ir por encima. */
    @Suppress("DEPRECATION")
    fun wifi(): Network? = cm.allNetworks.firstOrNull { red ->
        cm.getNetworkCapabilities(red)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        } == true
    }

    suspend fun buscar(ipConocida: String?, red: Network? = wifi()): Encontrado? {
        red ?: return null
        val enlace = EnlaceWifi(red)
        val direccion = cm.getLinkProperties(red)?.linkAddresses?.firstOrNull { it.address is Inet4Address } ?: return null
        val propia = direccion.prefixLength >= 28
        if (ipConocida != null && !propia) {
            probar(enlace, ipConocida, 2500)?.let { return Encontrado(it, enlace, false) }
        }
        val candidatas = vecinas(direccion.address.address, direccion.prefixLength)
        val turnos = Semaphore(48)
        // En cuanto uno responde se cancelan los demás.
        return channelFlow {
            candidatas.forEach { ip -> launch { turnos.withPermit { probar(enlace, ip, 2000) }?.let { send(it) } } }
        }.firstOrNull()?.let { Encontrado(it, enlace, propia) }
    }

    suspend fun probar(ip: String): Encontrado? {
        val enlace = wifi()?.let(::EnlaceWifi) ?: return null
        return probar(enlace, ip, 4000)?.let { Encontrado(it, enlace, false) }
    }

    private suspend fun probar(enlace: Enlace, ip: String, espera: Int) =
        runInterruptible(Dispatchers.IO) { Fsapi.en(enlace, ip, espera) }

    /** Android muestra su propio aviso con las WiFi que empiezan por "Stanmore". */
    suspend fun conectarAlAltavoz(): Network? {
        soltar()
        val filtro = WifiNetworkSpecifier.Builder()
            .setSsidPattern(PatternMatcher("Stanmore", PatternMatcher.PATTERN_PREFIX))
            .build()
        val pedido = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(filtro)
            .build()
        return suspendCancellableCoroutine { espera ->
            val aviso = object : ConnectivityManager.NetworkCallback() {
                override fun onLinkPropertiesChanged(red: Network, datos: android.net.LinkProperties) {
                    if (datos.linkAddresses.any { it.address is Inet4Address } && espera.isActive) espera.resume(red)
                }

                override fun onUnavailable() {
                    if (espera.isActive) espera.resume(null)
                }
            }
            peticion = aviso
            espera.invokeOnCancellation { soltar() }
            cm.requestNetwork(pedido, aviso, 90_000)
        }
    }

    /** Deja la WiFi del altavoz; el móvil vuelve solo a la de casa. */
    fun soltar() {
        peticion?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        peticion = null
    }

    companion object {
        /** Las demás IP de la red, como mucho las 254 del mismo grupo. */
        fun vecinas(ip: ByteArray, prefijo: Int): List<String> {
            val bits = prefijo.coerceIn(24, 30)
            val yo = ip[3].toInt() and 0xFF
            val tamano = 1 shl (32 - bits)
            val inicio = yo - yo % tamano
            val base = ip.take(3).joinToString(".") { (it.toInt() and 0xFF).toString() }
            return (inicio + 1 until inicio + tamano - 1).filter { it != yo }.map { "$base.$it" }
        }
    }
}
