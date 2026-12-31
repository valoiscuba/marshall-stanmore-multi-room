package com.example.marshall

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlin.coroutines.resume
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Empareja este móvil con el altavoz. Quien llama se ocupa antes de los permisos y de encenderlo. */
@SuppressLint("MissingPermission")
class BluetoothMovil(private val contexto: Context) {
    private val adaptador = contexto.getSystemService(BluetoothManager::class.java)?.adapter

    val encendido get() = adaptador?.isEnabled == true

    fun tienePermisos() = PERMISOS.all { contexto.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    fun emparejado(nombre: String, mac: String) =
        adaptador?.bondedDevices?.firstOrNull { esMarshall(it.name, it.address, nombre, mac) }

    /** Busca hasta 30 s; el altavoz tiene que estar visible. */
    suspend fun encontrar(nombre: String, mac: String): BluetoothDevice? = try {
        withTimeoutOrNull(30_000) {
            avisos(BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_NAME_CHANGED)
                .onStart { adaptador?.cancelDiscovery(); adaptador?.startDiscovery() }
                .first { i -> dispositivo(i)?.let { esMarshall(it.name, it.address, nombre, mac) } == true }
                .let(::dispositivo)
        }
    } finally {
        adaptador?.cancelDiscovery()
    }

    suspend fun emparejar(d: BluetoothDevice): Boolean {
        if (d.bondState == BluetoothDevice.BOND_BONDED) return true
        val fin = withTimeoutOrNull(40_000) {
            avisos(BluetoothDevice.ACTION_BOND_STATE_CHANGED).onStart { d.createBond() }.first { i ->
                dispositivo(i)?.address == d.address &&
                    i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0) != BluetoothDevice.BOND_BONDING
            }
        }
        return fin?.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0) == BluetoothDevice.BOND_BONDED
    }

    /** Espera a que el sonido del móvil esté enlazado con el altavoz. */
    suspend fun esperarSonido(d: BluetoothDevice, ms: Long): Boolean = withTimeoutOrNull(ms) {
        val perfil = perfilSonido() ?: return@withTimeoutOrNull false
        try {
            while (perfil.getConnectionState(d) != BluetoothProfile.STATE_CONNECTED) delay(500)
            true
        } finally {
            adaptador?.closeProfileProxy(BluetoothProfile.A2DP, perfil)
        }
    } ?: false

    private suspend fun perfilSonido(): BluetoothA2dp? = suspendCancellableCoroutine { espera ->
        val pedido = adaptador?.getProfileProxy(contexto, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(perfil: Int, proxy: BluetoothProfile) {
                if (espera.isActive) espera.resume(proxy as BluetoothA2dp)
            }

            override fun onServiceDisconnected(perfil: Int) = Unit
        }, BluetoothProfile.A2DP)
        if (pedido != true && espera.isActive) espera.resume(null)
    }

    private fun avisos(vararg acciones: String) = callbackFlow {
        val receptor = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                trySend(i)
            }
        }
        // El servicio de Bluetooth es otra app: sin EXPORTED sus avisos no llegan.
        ContextCompat.registerReceiver(
            contexto, receptor, IntentFilter().apply { acciones.forEach(::addAction) }, ContextCompat.RECEIVER_EXPORTED
        )
        awaitClose { contexto.unregisterReceiver(receptor) }
    }

    private fun dispositivo(i: Intent) =
        IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)

    companion object {
        val PERMISOS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        /** Por nombre, o por MAC: la de Bluetooth solo cambia al final respecto a la que da el altavoz. */
        fun esMarshall(nombreBt: String?, macBt: String, nombre: String, mac: String): Boolean =
            (mac.length == 17 && macBt.take(14).equals(mac.take(14), ignoreCase = true)) ||
                (!nombreBt.isNullOrBlank() && (nombreBt == nombre || nombreBt.startsWith("Stanmore", ignoreCase = true)))
    }
}
