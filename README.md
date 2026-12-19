# Clima Aquí

App Android con un widget para la pantalla de inicio: **hora, fecha y clima de la comuna donde estás**, tomada del GPS.

- La comuna sale de tu ubicación (GPS) y se actualiza sola cada 30 minutos, también con la app cerrada.
- Clima de [Open-Meteo](https://open-meteo.com) (gratis, sin clave).
- Fondo medio transparente con borde redondeado, que cambia con la hora (día, amanecer/atardecer, noche) y con el clima (gris si está nublado).
- Capa en movimiento: nubes que pasan, o estrellas que titilan en noches despejadas.
- Toca el widget para abrir la app; toca ↻ para actualizar al tiro.

## Instalar

1. En el teléfono, abre la pestaña **Releases** de este repositorio y descarga `ClimaAqui.apk` de la última versión.
2. Ábrela e instálala (Android pedirá permitir instalar apps de esta fuente).
3. Abre **Clima Aquí** → *Permitir ubicación* → *Permitir ubicación todo el tiempo*.
4. Toca *Poner el widget en el inicio*.

Cada cambio que se sube a `main` compila una APK nueva (pestaña **Actions**) y crea un Release. Se instala encima de la anterior sin perder nada.

## Código

- `Clima.kt` — GPS → comuna (geocodificador de Android) → clima de Open-Meteo.
- `Trabajo.kt` — WorkManager: actualización cada 30 minutos y al tocar ↻.
- `Widget.kt` — dibuja el widget (RemoteViews).
- `MainActivity.kt` — permisos, actualizar y poner el widget.
- `tools/generar_drawables.py` — genera fondos, nubes, estrellas e íconos.
