# Cómo se habla con el altavoz

El Stanmore Multi-Room lleva un módulo Frontier Silicon y se controla con **FSAPI**, una API HTTP dentro de la red local. Lo que sigue se ha comprobado con el firmware 1.3.26.

## Encontrarlo

`GET http://IP/device` devuelve un XML `<netRemote>` cuyo `<webfsapi>` indica la dirección de la API, normalmente `http://IP:8080/fsapi`.

## Operaciones

Todas son `GET` y llevan `pin=1234`, el valor de fábrica.

| Operación | Ejemplo |
|---|---|
| Leer | `/GET/netRemote.sys.audio.volume?pin=1234` |
| Escribir | `/SET/netRemote.sys.audio.volume?pin=1234&value=10` |
| Leer varios | `/GET_MULTIPLE?pin=1234&node=…&node=…` |
| Leer una lista | `/LIST_GET_NEXT/netRemote.sys.caps.validModes/-1?pin=1234&maxItems=50` |

La respuesta trae `<status>`: `FS_OK` si fue bien; `FS_NODE_DOES_NOT_EXIST` o `FS_NODE_BLOCKED` si el dato no existe o no está disponible en ese momento.

## Datos útiles

| Nodo | Valores |
|---|---|
| `sys.power` | 0 dormido, 1 encendido |
| `sys.mode` | Fuente; la lista está en `sys.caps.validModes` |
| `sys.audio.volume` | De 0 a `sys.caps.volumeSteps` − 1 (0 a 32) |
| `sys.audio.mute` | 0 o 1 |
| `sys.audio.eqPreset` | Ecualización; la lista está en `sys.caps.eqPresets` |
| `sys.audio.eqCustom.param0` y `param1` | Graves y agudos, de 0 a 10 |
| `platform.OEM.ledIntensity` | Brillo de las luces |
| `play.status` | 0 parado, 1 cargando, 2 sonando, 3 pausa, 4 recargando, 5 error, 6 detenido |
| `play.control` | 0 parar, 1 seguir, 2 pausa, 3 siguiente, 4 anterior |
| `bluetooth.discoverableState` | 1 visible para emparejar; antes hay que elegir la fuente Bluetooth |

A todos les precede `netRemote.`.

## Alta del WiFi

En modo configuración, el altavoz crea una WiFi abierta cuyo nombre empieza por «Stanmore». El móvil se une a ella y sigue estos pasos:

1. Lee la lista de redes que ve el altavoz.
2. Pide su clave pública RSA, con el formato `exponente:módulo` en hexadecimal.
3. Cifra la contraseña con RSA PKCS#1 v1.5 y la escribe en hexadecimal y mayúsculas.
4. Escribe la interfaz, la región, DHCP, la contraseña cifrada y la red elegida.
5. Confirma los cambios. El altavoz se cambia de red al momento, así que es normal que esa última petición quede sin respuesta.

La región se fija en 3 (Europa), el valor por defecto de la app oficial. Fuera de Europa hay que cambiarla.

El código está en [`Fsapi.kt`](../android/app/src/main/java/com/example/marshall/Fsapi.kt).

## La demo por AirPlay

El altavoz anuncia `_raop._tcp` y acepta audio sin cifrar por UDP. El puerto cambia, así que la app lo pregunta por mDNS. El sonido se envía en bloques ALAC sin comprimir, con sus paquetes de sincronía. El código está en [`AirPlay.kt`](../android/app/src/main/java/com/example/marshall/AirPlay.kt).
