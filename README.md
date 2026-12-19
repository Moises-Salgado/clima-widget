# Clima Aquí 2.0

App Android personal: **hora, fecha y clima de la comuna donde estás** (por GPS), con widgets de vidrio y un fondo de pantalla animado con el clima real.

## Qué tiene
- **Fondo de pantalla animado fluido** (30/60 fps): nubes en capas que avanzan con el viento, sol con resplandor, luna en su fase real, estrellas y estrellas fugaces, lluvia, nieve, niebla y relámpagos. Cambia solo según la hora y el clima.
- **Widgets en 3 tamaños** (chico, mediano, grande) que se adaptan al estirarlos: vidrio semitransparente con el cielo del momento, o color sólido, o minimalista.
- **Personalización** con vista previa en vivo: estilo, color, transparencia, esquinas, acento, color de texto, letra, 12/24 h, °C/°F y qué datos mostrar.
- **Pronóstico** por hora y de 7 días, lluvia, viento, humedad, UV, calidad del aire, amanecer/atardecer, fase lunar.
- **Lugares**: GPS o comunas favoritas.
- **Avisos**: lluvia en la próxima hora, UV alto, helada, resumen matinal y sismos cercanos (USGS).

## Instalar
1. En el teléfono abre **Releases** y descarga `ClimaAqui.apk` de la última versión; instálala (se instala encima de la anterior).
2. En la app, pestaña **Ajustes**: da los permisos de ubicación (también «todo el tiempo») y notificaciones, y toca **Usar como fondo de pantalla**.
3. Pestaña **Widget**: elige el aspecto y pon el widget chico, mediano o grande.

Cada cambio en `main` compila una APK nueva (Actions) y crea un Release.

## Cómo se hizo
Equipo de agentes coordinados con el [prompt maestro](docs/PROMPT_MAESTRO.md): datos y avisos (`data/`, `work/`), animación (`wallpaper/`), widgets (`widget/`), app (`ui/`), sobre un contrato compartido (`core/`), más un revisor de calidad.

Datos: [Open-Meteo](https://open-meteo.com) (clima, aire, comunas) y [USGS](https://earthquake.usgs.gov) (sismos).
