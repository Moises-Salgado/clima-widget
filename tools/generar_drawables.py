"""Genera los drawables del proyecto ClimaWidget: fondos, capas en movimiento e íconos."""
import os
import random
import sys

RES = sys.argv[1]
D = os.path.join(RES, "drawable")
A = os.path.join(RES, "anim")
os.makedirs(D, exist_ok=True)
os.makedirs(A, exist_ok=True)


def write(path, text):
    with open(path, "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n' + text.strip() + "\n")


# --- Fondos: degradado medio transparente, borde redondeado y un borde claro ---
FONDOS = {
    "fondo_dia": ("#C21E6FD0", "#B34FA9EE", "#8CFFFFFF"),
    "fondo_crepusculo": ("#C25A3A8C", "#B3F08A5D", "#8CFFFFFF"),
    "fondo_noche": ("#CC0B1640", "#BF22356E", "#73FFFFFF"),
    "fondo_gris": ("#C23D5266", "#B37F95A9", "#8CFFFFFF"),
}
for name, (top, bottom, rim) in FONDOS.items():
    write(os.path.join(D, name + ".xml"), f"""
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:angle="270" android:startColor="{top}" android:endColor="{bottom}" />
    <corners android:radius="@dimen/radio_widget" />
    <stroke android:width="1.5dp" android:color="{rim}" />
</shape>""")

write(os.path.join(D, "fondo_app.xml"), """
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:angle="270" android:startColor="#0F2A5C" android:endColor="#2B6FD0" />
</shape>""")
write(os.path.join(D, "tarjeta.xml"), """
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#33FFFFFF" />
    <corners android:radius="16dp" />
    <stroke android:width="1dp" android:color="#59FFFFFF" />
</shape>""")
write(os.path.join(D, "boton.xml"), """
<ripple xmlns:android="http://schemas.android.com/apk/res/android" android:color="#330F2A5C">
    <item>
        <shape android:shape="rectangle">
            <solid android:color="#FFFFFF" />
            <corners android:radius="28dp" />
        </shape>
    </item>
</ripple>""")


# --- Nubes: cada nube es la unión de círculos y un rectángulo, todos en el mismo sentido ---
def circle(cx, cy, r):
    return f"M{cx - r:.1f},{cy:.1f}a{r:.1f},{r:.1f} 0 1,1 {2 * r:.1f},0a{r:.1f},{r:.1f} 0 1,1 {-2 * r:.1f},0z"


def cloud(x, y, s):
    """Una nube con base plana: x, y es la esquina inferior izquierda, s su escala."""
    parts = [
        f"M{x + 10 * s:.1f},{y - 12 * s:.1f}h{40 * s:.1f}v{12 * s:.1f}h{-40 * s:.1f}z",
        circle(x + 12 * s, y - 12 * s, 12 * s),
        circle(x + 26 * s, y - 20 * s, 16 * s),
        circle(x + 42 * s, y - 13 * s, 12 * s),
    ]
    return "".join(parts)


VW, VH = 400, 200
NUBES = [(-40, 80, 2.0, 0.16), (150, 130, 1.5, 0.12), (290, 70, 2.2, 0.14), (60, 205, 2.4, 0.10), (250, 195, 1.8, 0.09)]
FRAMES = 6
for i in range(FRAMES):
    paths = []
    for (x, y, s, a) in NUBES:
        # Cada cuadro corre las nubes un poco a la derecha; al final vuelven a empezar por la izquierda.
        dx = (x + i * 18 * s) % (VW + 120) - 80
        paths.append(f'    <path android:fillColor="#FFFFFF" android:fillAlpha="{a}" android:pathData="{cloud(dx, y, s)}" />')
    write(os.path.join(D, f"nubes_{i + 1}.xml"), f"""
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="400dp" android:height="200dp" android:viewportWidth="{VW}" android:viewportHeight="{VH}">
{chr(10).join(paths)}
</vector>""")

# --- Estrellas que titilan: 3 cuadros con brillos distintos ---
rnd = random.Random(7)
STARS = [(rnd.uniform(10, 390), rnd.uniform(8, 190), rnd.uniform(0.8, 1.8)) for _ in range(38)]
for i in range(3):
    paths = []
    for k, (x, y, r) in enumerate(STARS):
        a = [0.85, 0.35, 0.6][(k + i) % 3]
        paths.append(f'    <path android:fillColor="#FFFFFF" android:fillAlpha="{a}" android:pathData="{circle(x, y, r)}" />')
    write(os.path.join(D, f"estrellas_{i + 1}.xml"), f"""
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="400dp" android:height="200dp" android:viewportWidth="{VW}" android:viewportHeight="{VH}">
{chr(10).join(paths)}
</vector>""")

# --- Animaciones de la capa de nubes: entra desde la izquierda aclarándose, sale hacia la derecha ---
write(os.path.join(A, "entra_nube.xml"), """
<set xmlns:android="http://schemas.android.com/apk/res/android" android:interpolator="@android:anim/linear_interpolator">
    <translate android:duration="2600" android:fromXDelta="-4.5%" android:toXDelta="0%" />
    <alpha android:duration="1300" android:fromAlpha="0.0" android:toAlpha="1.0" />
</set>""")
write(os.path.join(A, "sale_nube.xml"), """
<set xmlns:android="http://schemas.android.com/apk/res/android" android:interpolator="@android:anim/linear_interpolator">
    <translate android:duration="2600" android:fromXDelta="0%" android:toXDelta="4.5%" />
    <alpha android:duration="1300" android:fromAlpha="1.0" android:toAlpha="0.0" />
</set>""")


# --- Íconos del clima (48 x 48) ---
def icon(name, body, size=48):
    write(os.path.join(D, name + ".xml"), f"""
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{size}dp" android:height="{size}dp" android:viewportWidth="48" android:viewportHeight="48">
{body}
</vector>""")


SUN, CLOUD, RAIN, MOON, BOLT = "#FFC94A", "#FFFFFF", "#A9DCFF", "#FFF1C7", "#FFD45C"


def cloud48(dx=0, dy=0, s=1.0, color=CLOUD):
    def p(x, y):
        return x * s + dx, y * s + dy
    bx, by = p(16, 30)
    parts = [f"M{bx:.1f},{by:.1f}h{18 * s:.1f}v{8 * s:.1f}h{-18 * s:.1f}z"]
    for (cx, cy, r) in [(16, 30, 8), (25, 24, 10), (34, 30, 8)]:
        x, y = p(cx, cy)
        parts.append(circle(x, y, r * s))
    return f'    <path android:fillColor="{color}" android:pathData="{"".join(parts)}" />'


def sun48(cx=24, cy=24, r=9):
    rays = []
    import math
    for k in range(8):
        ang = k * math.pi / 4
        x1, y1 = cx + math.cos(ang) * (r + 4), cy + math.sin(ang) * (r + 4)
        x2, y2 = cx + math.cos(ang) * (r + 8), cy + math.sin(ang) * (r + 8)
        rays.append(f"M{x1:.1f},{y1:.1f}L{x2:.1f},{y2:.1f}")
    return (f'    <path android:fillColor="{SUN}" android:pathData="{circle(cx, cy, r)}" />\n'
            f'    <path android:strokeColor="{SUN}" android:strokeWidth="3" android:strokeLineCap="round" android:pathData="{"".join(rays)}" />')


def moon48(cx=24, cy=24, r=14):
    # Media luna: arco exterior grande y arco interior que la recorta.
    return (f'    <path android:fillColor="{MOON}" android:pathData="M{cx + r * 0.25:.1f},{cy - r:.1f}'
            f'A{r},{r} 0 1,0 {cx + r:.1f},{cy + r * 0.35:.1f}'
            f'A{r * 0.8:.1f},{r * 0.8:.1f} 0 0,1 {cx + r * 0.25:.1f},{cy - r:.1f}z" />')


icon("ic_sol", sun48())
icon("ic_luna", moon48())
icon("ic_nube", cloud48(0, -2))
icon("ic_parcial_dia", sun48(31, 17, 7) + "\n" + cloud48(-4, 4, 0.95))
icon("ic_parcial_noche", moon48(30, 17, 10) + "\n" + cloud48(-4, 4, 0.95))
icon("ic_lluvia", cloud48(0, -8) + f'\n    <path android:strokeColor="{RAIN}" android:strokeWidth="3" android:strokeLineCap="round" android:pathData="M17,35L15,42M25,35L23,42M33,35L31,42" />')
icon("ic_nieve", cloud48(0, -8) + "\n" + f'    <path android:fillColor="{CLOUD}" android:pathData="{circle(16, 38, 2.2) + circle(24, 42, 2.2) + circle(32, 38, 2.2)}" />')
icon("ic_tormenta", cloud48(0, -8) + f'\n    <path android:fillColor="{BOLT}" android:pathData="M26,30L19,39h5l-2,7l8,-10h-5l3,-6z" />')
icon("ic_niebla", cloud48(0, -8) + f'\n    <path android:strokeColor="{CLOUD}" android:strokeWidth="3" android:strokeLineCap="round" android:pathData="M10,36H34M15,42H39" />')

# Íconos de interfaz (Material, licencia Apache 2.0)
write(os.path.join(D, "ic_pin.xml"), """
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="20dp" android:height="20dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FFFFFF" android:pathData="M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7zM12,11.5c-1.38,0 -2.5,-1.12 -2.5,-2.5s1.12,-2.5 2.5,-2.5 2.5,1.12 2.5,2.5 -1.12,2.5 -2.5,2.5z" />
</vector>""")
write(os.path.join(D, "ic_actualizar.xml"), """
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="20dp" android:height="20dp" android:viewportWidth="24" android:viewportHeight="24">
    <path android:fillColor="#FFFFFF" android:pathData="M17.65,6.35C16.2,4.9 14.21,4 12,4c-4.42,0 -7.99,3.58 -7.99,8s3.57,8 7.99,8c3.73,0 6.84,-2.55 7.73,-6h-2.08c-0.82,2.33 -3.04,4 -5.65,4 -3.31,0 -6,-2.69 -6,-6s2.69,-6 6,-6c1.66,0 3.14,0.69 4.22,1.78L13,11h7V4l-2.35,2.35z" />
</vector>""")

# Ícono de la app (adaptable): sol con nube sobre azul
write(os.path.join(D, "ic_launcher_foreground.xml"), f"""
<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="48" android:viewportHeight="48">
    <group android:scaleX="0.62" android:scaleY="0.62" android:translateX="9.1" android:translateY="9.1">
{sun48(31, 17, 7)}
{cloud48(-4, 4, 0.95)}
    </group>
</vector>""")
write(os.path.join(D, "ic_launcher_background.xml"), """
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:angle="270" android:startColor="#1E6FD0" android:endColor="#4FA9EE" />
</shape>""")
write(os.path.join(RES, "mipmap-anydpi-v26", "ic_launcher.xml"), """
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>""")
print("ok", len(os.listdir(D)), "drawables")
