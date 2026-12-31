package com.example.marshall

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.bluetooth.BluetoothAdapter
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.marshall.ui.Ajustes
import com.example.marshall.ui.AppTheme
import com.example.marshall.ui.Aviso
import com.example.marshall.ui.Bienvenida
import com.example.marshall.ui.Buscando
import com.example.marshall.ui.Configurar
import com.example.marshall.ui.Inicio
import com.example.marshall.ui.Palette

class MainActivity : ComponentActivity() {
    private val vm: MarshallViewModel by viewModels()

    private val encenderBluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.bluetooth.encendido) vm.conectarBluetooth()
    }
    private val pedirPermisos: ActivityResultLauncher<Array<String>> = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (vm.bluetooth.tienePermisos()) conectarBluetooth() else vm.faltaPermisoBluetooth()
    }

    /** Pide solo lo que falte: permiso, luego encender el Bluetooth, y a emparejar. */
    private fun conectarBluetooth(): Unit = when {
        !vm.bluetooth.tienePermisos() -> pedirPermisos.launch(BluetoothMovil.PERMISOS)
        !vm.bluetooth.encendido -> encenderBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        else -> vm.conectarBluetooth()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val estado by vm.estado.collectAsStateWithLifecycle()
                val dueno = LocalLifecycleOwner.current
                LaunchedEffect(dueno) {
                    dueno.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.mantenerAlDia() }
                }
                BackHandler(estado.pantalla == Pantalla.AJUSTES || estado.pantalla == Pantalla.CONFIGURAR) { vm.atras() }
                Box(Modifier.fillMaxSize().background(Palette.background)) {
                    Crossfade(estado.pantalla, animationSpec = tween(250), label = "pantalla") { pantalla ->
                        when (pantalla) {
                            Pantalla.BUSCANDO -> Buscando()
                            Pantalla.BIENVENIDA -> Bienvenida(vm::configurar, vm::buscar, vm::probarIp)
                            Pantalla.INICIO -> Inicio(estado, vm, ::conectarBluetooth) { abrir(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                            Pantalla.AJUSTES -> Ajustes(estado, vm, ::abrirGoogleHome)
                            Pantalla.CONFIGURAR -> Configurar(
                                paso = estado.paso,
                                sonando = estado.probandoSonido,
                                atras = vm::atras,
                                conectar = vm::conectarAlAltavoz,
                                elegir = vm::elegirRed,
                                enviar = vm::enviar,
                                reintentar = vm::configurar,
                                buscar = vm::buscar,
                                terminar = { vm.ir(Pantalla.INICIO) },
                                bluetooth = { vm.ir(Pantalla.INICIO); conectarBluetooth() }
                            )
                        }
                    }
                    Aviso(estado.aviso, vm::avisoVisto)
                }
            }
        }
    }

    private fun abrirGoogleHome() {
        val paquete = "com.google.android.apps.chromecast.app"
        abrir(
            packageManager.getLaunchIntentForPackage(paquete)
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$paquete"))
        )
    }

    private fun abrir(destino: Intent) {
        try {
            startActivity(destino)
        } catch (_: ActivityNotFoundException) {
            // Este móvil no tiene quien lo abra.
        }
    }
}
