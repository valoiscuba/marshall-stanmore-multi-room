# Rojo diablo

**Versión 3** · 31-12-2026 · Estilo propio, siempre oscuro.

Oscuro y cálido: negros con un punto de rojo, nunca azulados. Siempre oscuro; no hay tema claro.

## Colores

### Fondos

| Nombre | Color | Uso |
|---|---|---|
| `chatBackground` | `#100C0D` | Fondo más oscuro: chats, visores y barras del sistema en ellos |
| `background` | `#171213` | Fondo general y pantalla de arranque |
| `bar` | `#241B1D` | Encabezado y pestañas |
| `sheet` | `#1A1415` | Paneles que suben desde abajo |
| `card` | `#211819` | Tarjetas y selectores |
| `menu` | `#2A2022` | Menús y diálogos |
| `input` | `#292123` | Cajas de texto |
| `border` | `#4A3B3E` | Bordes, separadores y controles apagados |

### Globos o bloques de contenido

| Nombre | Color | Uso |
|---|---|---|
| `bubbleIn` | `#2C2628` | Contenido de otros o neutro |
| `bubbleOut` | `#5C1A21` | Contenido propio o destacado |

### Texto

| Nombre | Color | Uso |
|---|---|---|
| `text` | `#F1EDED` | Texto principal y títulos |
| `textSoft` | `#D0C6C7` | Opciones sin elegir, y texto secundario sobre `bubbleOut` |
| `textMuted` | `#B3ABAD` | Horas, etiquetas y ayudas |

Blanco puro solo sobre fotos, sobre `primary` y `avatar`, y para resaltar algo sin leer.

### Acentos y estados

| Nombre | Color | Uso |
|---|---|---|
| `primary` | `#C62B35` | Relleno de botones principales, opción elegida y contadores |
| `onPrimary` | `#FFFFFF` | Icono o texto sobre `primary` |
| `accentText` | `#FF9197` | Acciones de texto, cursor, avance de audio, grabación y cargando |
| `avatar` | `#7A1D26` | Avatar sin foto |
| `alert` | `#FFB27A` | Errores, advertencias y eliminar |
| `alertFill` | `#44291A` | Fondo de un botón de eliminar |
| `bell` | `#FFC94D` | Lo que suena o merece atención especial |
| `onBell` | `#100C0D` | Icono o texto sobre `bell` |

- El rojo es el color de la app, no una señal de error. Los errores y eliminar van en naranja, siempre con icono o texto que lo explique.
- `primary` no se usa como letra ni como línea fina sobre fondo oscuro o sobre `bubbleOut`: no se distingue. Ahí va `accentText`.
- El dorado se reserva para una sola cosa en cada app.
- Sin verdes ni grises azulados.

## Letra

Fuente del sistema, en `sp`.

| Nombre | Tamaño | Uso |
|---|---|---|
| `headline` | 22 | Título de un panel o de una ficha |
| `title` | 18 | Encabezados |
| `input` | 17 | Cajas de texto |
| `message` | 16 | Contenido principal, con línea de 21 |
| `body` | 14 | Listas, botones y explicaciones |
| `label` | 12 | Horas y etiquetas; nada más pequeño |

## Formas y espacios

- Redondeo: 8 dp en etiquetas, 14 en tarjetas y fotos, 17 en globos, 20 arriba en paneles, 24 en cajas de texto. Avatares y botones de acción, círculo.
- Espacios: 4, 8, 12, 16 y 24 dp.
- Zona táctil mínima: 48 × 48 dp.

## Iconos y movimiento

- Iconos vectoriales de un solo color, de unos 24 dp. Sin emojis como iconos.
- Noto Color Emoji solo para los emojis que se escriben, eligen o envían.
- Cambios de color o visibilidad: 150 a 350 ms. Rebotes solo al tocar o cuando llega algo.
- Ninguna animación retrasa escribir, enviar o volver.

## Cambios

- **3** (31-12-2026): Noto Color Emoji solo para los emojis de los mensajes; los iconos vuelven a ser dibujos simples.
- **2** (31-12-2026): descartada; ponía emojis como iconos.
- **1** (30-12-2026): primera versión.

## Propio de esta app

- El dorado (`bell`) es solo para la rueda de volumen, como la del altavoz real.
- Fotos, logotipo e iconos de fuente salen de la app oficial Marshall Multi-Room 1.2.5. Uso personal: no publicar.
