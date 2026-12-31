# Marshall Stanmore Multi-Room: app y herramientas

App Android no oficial para configurar y controlar por WiFi un altavoz **Marshall Stanmore Multi-Room**, cuya app oficial ya no se distribuye. Funciona dentro de tu red: sin cuentas, sin nube y sin anuncios.

| Inicio | Preparar | Conectado | Bluetooth |
|---|---|---|---|
| ![Inicio](docs/inicio.png) | ![Preparar](docs/preparar.png) | ![Conectado](docs/listo.png) | ![Bluetooth](docs/bluetooth.png) |

## Qué hace

- Conecta el altavoz a tu WiFi desde cero, con la contraseña cifrada.
- Lo encuentra solo en la red, o escribiendo su IP.
- Volumen, silencio, fuente (AUX, Bluetooth, RCA, Spotify, radio), ecualizador, graves, agudos y brillo de las luces.
- Pone el altavoz visible por Bluetooth y empareja el móvil.
- Lo despierta cuando se duerme.
- Hace sonar una demo en el propio altavoz, por AirPlay.

## Qué está probado

| Parte | Estado |
|---|---|
| Lectura y control por WiFi | Probado con un Stanmore Multi-Room real, firmware 1.3.26 |
| Demo por AirPlay | Probada: el altavoz la acepta y vuelve a su fuente |
| Alta del WiFi con `conectar_wifi.py` | Probada con el altavoz real |
| Alta del WiFi desde la app | Solo con un altavoz simulado en las pruebas |
| Emparejamiento Bluetooth desde la app | El altavoz se pone visible; falta confirmar el proceso completo |
| Otros modelos Multi-Room (Acton, Woburn) | Sin probar; la app solo busca WiFi de alta que empiecen por «Stanmore» |

No sirve para el Stanmore II ni el III: usan otro sistema.

## Compilar la app

Hace falta JDK 17 y el SDK de Android 36. El móvil necesita Android 10 o posterior.

1. Crea `android/local.properties` con la ruta de tu SDK:

   ```properties
   sdk.dir=/ruta/al/Android/sdk
   # Opcional: carpeta donde dejar una copia de la APK
   # apk.destino=/ruta/a/una/carpeta
   ```

2. Compila:

   ```bash
   cd android && ./gradlew assembleRelease
   ```

La APK queda en `android/app/build/outputs/apk/release/`. Va firmada con la clave de depuración de tu equipo, suficiente para uso propio.

### Usar tu propio sonido

La demo es un archivo PCM de 16 bits, estéreo, a 44100 Hz. El tuyo va en una carpeta que git ignora y sustituye al incluido en la versión final:

```bash
ffmpeg -i mi_sonido.mp3 -f s16le -ac 2 -ar 44100 android/app/src/release/res/raw/demo.pcm
```

## Pruebas

```bash
cd android && ./gradlew testDebugUnitTest
```

Las pruebas pintan además cada pantalla en `android/app/build/capturas`. Con `MARSHALL_IP=<IP>` se añade una lectura del altavoz real. Con `MARSHALL_SUENA=1` también suena la demo, a volumen 10 como máximo, y luego se restauran la fuente y el volumen.

## Configurar el altavoz

1. Enchúfalo y espera a que parpadeen todas las luces de SOURCE.
2. Si no parpadean, mantén pulsados SINGLE/MULTI y SOURCE durante 7 segundos. Esto borra sus ajustes.
3. En la app, pulsa **Configurar el WiFi**, acepta la red del altavoz, elige tu WiFi y escribe la contraseña.

## Herramientas de Python

No necesitan instalar nada más que Python 3.

| Orden | Qué hace |
|---|---|
| `python3 marshall.py buscar` | Encuentra el altavoz en la red |
| `python3 marshall.py estado IP` | Enseña su estado |
| `python3 marshall.py aux IP` | Activa la entrada AUX |
| `python3 marshall.py vigilar IP` | Anota los cambios en `marshall.log`, sin tocar nada |
| `python3 marshall.py mantener IP` | Mueve un punto el volumen cada 5 minutos |
| `python3 conectar_wifi.py` | Da de alta el WiFi usando un móvil por USB con `adb` |

`marshall.log` guarda la actividad de tu altavoz y puede contener su IP. Git lo ignora.

## Si algo falla

- **No lo encuentra:** el móvil y el altavoz deben estar en el mismo WiFi, y no en una red de invitados. Prueba a escribir su IP.
- **El AUX se queda callado:** el altavoz se duerme tras 20 minutos sin sonido. También se observaron cortes con el altavoz sin configurar, que no se repitieron en las primeras pruebas después de conectarlo al WiFi; la causa no está confirmada.
- **No aparece en Google Home:** conecta el móvil al mismo WiFi y acepta allí las condiciones de Google.

## Privacidad

La app habla solo con el altavoz, dentro de tu red. Guarda en el móvil la última IP del altavoz y no guarda la contraseña del WiFi. El control del altavoz va por HTTP sin cifrar y con un PIN de fábrica, como en la app oficial: cualquiera conectado a tu WiFi podría manejarlo.

## Más detalles

- [Cómo se habla con el altavoz](docs/PROTOCOLO.md)
- [Guía de diseño](android/design-system/marshall/MASTER.md)

## Créditos

- **Idea, altavoz, paciencia y pruebas en vivo:** el dueño del Marshall.
- **El otro 99 %:** Claude, de Anthropic, que escribió el código, las pruebas y esta documentación con [Claude Code](https://claude.com/claude-code). El porcentaje es una broma del dueño, aunque no va muy desencaminado.

Gracias a quienes publicaron lo que nos sirvió de ayuda:

- [rabbit-aaron/marshall-stanmore-2](https://github.com/rabbit-aaron/marshall-stanmore-2): control del Stanmore II por Bluetooth. Fue el punto de partida, aunque ese modelo usa otro sistema.
- [flammy/fsapi](https://github.com/flammy/fsapi) y [fsapi-tools](https://matrixeditor.github.io/fsapi-tools/), de MatrixEditor: documentación de la API de Frontier Silicon.
- App oficial Marshall Multi-Room 1.2.5: los pasos del alta y las imágenes.
- [Manual y ayuda de Marshall](https://www.marshall.com/us/en/support/speakers/support-for-stanmore-multi-room): reseteo, modos y emparejamiento.

## Marcas e imágenes

Proyecto personal, sin relación con Marshall ni con Zound Industries. El nombre, el logotipo, las fotos y los iconos de las fuentes son de sus dueños y salen de la app oficial. No se concede ningún permiso sobre ellos: sustitúyelos antes de redistribuir la app.
