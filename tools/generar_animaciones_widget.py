"""
Genera la capa animada del widget: AnimatedVectorDrawables que el launcher anima por sí solo
(en el hilo de render, sin cuadros ni cortes) dentro de un ProgressBar indeterminado.
Cada capa se dibuja repetida para que el ciclo empalme sin saltos.
Uso: python3 tools/generar_animaciones_widget.py app/src/main/res
"""
import math
import os
import random
import sys

RES = sys.argv[1]
D = os.path.join(RES, "drawable")
L = os.path.join(RES, "layout")
W, H = 300, 200  # proporción intermedia entre el widget chico (1:1) y el mediano (2:1)
rnd = random.Random(21)


def write(path, text):
    with open(path, "w", encoding="utf-8") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n' + text.strip() + "\n")


def circle(cx, cy, r):
    return f"M{cx - r:.1f},{cy:.1f}a{r:.1f},{r:.1f} 0 1,1 {2 * r:.1f},0a{r:.1f},{r:.1f} 0 1,1 {-2 * r:.1f},0z"


def cloud(x, y, s):
    return (f"M{x + 10 * s:.1f},{y - 12 * s:.1f}h{40 * s:.1f}v{12 * s:.1f}h{-40 * s:.1f}z"
            + circle(x + 12 * s, y - 12 * s, 12 * s) + circle(x + 26 * s, y - 20 * s, 16 * s) + circle(x + 42 * s, y - 13 * s, 12 * s))


def linear(prop, frm, to, ms, extra=""):
    return (f'<objectAnimator android:propertyName="{prop}" android:valueFrom="{frm}" android:valueTo="{to}" '
            f'android:duration="{ms}" android:repeatCount="infinite" android:repeatMode="restart" '
            f'android:interpolator="@android:anim/linear_interpolator" android:valueType="floatType" {extra}/>')


def pingpong(prop, frm, to, ms, delay=0):
    return (f'<objectAnimator android:propertyName="{prop}" android:valueFrom="{frm}" android:valueTo="{to}" '
            f'android:duration="{ms}" android:startOffset="{delay}" android:repeatCount="infinite" android:repeatMode="reverse" '
            f'android:interpolator="@android:anim/accelerate_decelerate_interpolator" android:valueType="floatType"/>')


def avd(name, body, targets):
    t = "\n".join(
        f'    <target android:name="{n}">\n        <aapt:attr name="android:animation">\n            {a}\n        </aapt:attr>\n    </target>'
        for n, a in targets)
    write(os.path.join(D, name + ".xml"), f"""
<animated-vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable">
        <vector android:width="{W}dp" android:height="{H}dp" android:viewportWidth="{W}" android:viewportHeight="{H}">
{body}
        </vector>
    </aapt:attr>
{t}
</animated-vector>""")


def group(name, inner, extra=""):
    return f'            <group android:name="{name}" {extra}>\n{inner}\n            </group>'


def path(d, color="#FFFFFF", alpha=1.0, name=None, stroke=None):
    n = f'android:name="{name}" ' if name else ""
    if stroke:
        return f'                <path {n}android:strokeColor="{color}" android:strokeAlpha="{alpha}" android:strokeWidth="{stroke}" android:strokeLineCap="round" android:pathData="{d}" />'
    return f'                <path {n}android:fillColor="{color}" android:fillAlpha="{alpha}" android:pathData="{d}" />'


# ---------- Nubes: dos capas de parallax que cruzan el widget sin fin ----------
def cloud_layer(n, smin, smax, ymin, ymax):
    ds = []
    for i in range(n):
        x = i * W / n + rnd.uniform(-15, 15)
        y = rnd.uniform(ymin, ymax)
        s = rnd.uniform(smin, smax)
        ds.append(cloud(x, y, s))
        ds.append(cloud(x + W, y, s))  # copia a la derecha: al terminar el ciclo calza exacto
    return "".join(ds)


avd("wg_av_nubes",
    group("lejos", path(cloud_layer(4, 1.0, 1.5, 60, 120), alpha=0.13)) + "\n"
    + group("cerca", path(cloud_layer(3, 1.6, 2.4, 150, 215), alpha=0.20)),
    [("lejos", linear("translateX", 0, -W, 90000)), ("cerca", linear("translateX", 0, -W, 55000))])

avd("wg_av_nubes_densas",
    group("lejos", path(cloud_layer(5, 1.4, 2.0, 50, 120), color="#E8EEF5", alpha=0.18)) + "\n"
    + group("cerca", path(cloud_layer(4, 2.0, 3.0, 140, 230), color="#DDE5EE", alpha=0.24)),
    [("lejos", linear("translateX", 0, -W, 70000)), ("cerca", linear("translateX", 0, -W, 42000))])


# ---------- Lluvia: gotas que caen en dos profundidades ----------
def drops(n, length, slant):
    ds = []
    for _ in range(n):
        x, y = rnd.uniform(-10, W + 10), rnd.uniform(0, H)
        for yy in (y, y - H):  # copia arriba para el empalme
            ds.append(f"M{x:.1f},{yy:.1f}l{-slant:.1f},{length:.1f}")
    return "".join(ds)


def rain(name, n_far, n_near, ms_far, ms_near, alpha_near):
    avd(name,
        group("lejos", path(drops(n_far, 9, 1.5), color="#CFE6FF", alpha=0.35, stroke=1.0)) + "\n"
        + group("cerca", path(drops(n_near, 16, 3), color="#E6F2FF", alpha=alpha_near, stroke=1.6)),
        [("lejos", linear("translateY", 0, H, ms_far)), ("cerca", linear("translateY", 0, H, ms_near))])


rain("wg_av_lluvia", 34, 22, 1500, 900, 0.55)
rain("wg_av_lluvia_fuerte", 60, 42, 1100, 620, 0.7)


# ---------- Nieve: copos que caen y se mecen ----------
def flakes(n, rmin, rmax):
    ds = []
    for _ in range(n):
        x, y, r = rnd.uniform(0, W), rnd.uniform(0, H), rnd.uniform(rmin, rmax)
        ds.append(circle(x, y, r) + circle(x, y - H, r))
    return "".join(ds)


avd("wg_av_nieve",
    group("vaiven", group("lejos", path(flakes(30, 0.9, 1.6), alpha=0.6)) + "\n" + group("cerca", path(flakes(18, 1.8, 2.8), alpha=0.85))),
    [("lejos", linear("translateY", 0, H, 14000)), ("cerca", linear("translateY", 0, H, 8000)),
     ("vaiven", pingpong("translateX", -5, 5, 2600))])


# ---------- Sol: haces de luz que giran suave y un brillo que respira ----------
rays = []
for k in range(7):
    a0 = math.radians(-10 + k * 16)
    a1 = a0 + math.radians(6)
    r = 520
    rays.append(f"M0,0L{r * math.cos(a0):.1f},{r * math.sin(a0):.1f}L{r * math.cos(a1):.1f},{r * math.sin(a1):.1f}z")
avd("wg_av_sol",
    group("haces", path("".join(rays), color="#FFF3C4", alpha=0.10), 'android:pivotX="0" android:pivotY="0"') + "\n"
    + path(circle(0, 0, 70), color="#FFE9A0", alpha=0.10, name="brillo"),
    [("haces", pingpong("rotation", -6, 8, 9000)), ("brillo", pingpong("fillAlpha", 0.06, 0.2, 3200))])


# ---------- Estrellas que titilan a distintos ritmos ----------
star_groups = []
targets = []
for g, (ms, delay) in enumerate([(1700, 0), (2500, 600), (3300, 1200)]):
    pts = "".join(circle(rnd.uniform(5, W - 5), rnd.uniform(5, H * 0.75), rnd.uniform(0.7, 1.5)) for _ in range(12))
    star_groups.append(path(pts, alpha=0.8, name=f"titila{g}"))
    targets.append((f"titila{g}", pingpong("fillAlpha", 0.15, 0.95, ms, delay)))
avd("wg_av_estrellas", "\n".join(star_groups), targets)


# ---------- Niebla: bandas lechosas que se deslizan ----------
def bands(n, hmin, hmax, ymin, ymax):
    ds = []
    for i in range(n):
        x, y, w, h = i * W / n, rnd.uniform(ymin, ymax), rnd.uniform(140, 220), rnd.uniform(hmin, hmax)
        for xx in (x, x + W):
            ds.append(f"M{xx + h / 2:.1f},{y:.1f}h{w - h:.1f}a{h / 2:.1f},{h / 2:.1f} 0 0,1 0,{h:.1f}h{-(w - h):.1f}a{h / 2:.1f},{h / 2:.1f} 0 0,1 0,{-h:.1f}z")
    return "".join(ds)


avd("wg_av_niebla",
    group("lejos", path(bands(3, 18, 30, 40, 110), color="#F2F5F8", alpha=0.12)) + "\n"
    + group("cerca", path(bands(3, 24, 40, 110, 190), color="#F2F5F8", alpha=0.16)),
    [("lejos", linear("translateX", 0, -W, 60000)), ("cerca", linear("translateX", 0, -W, 38000))])

# ---------- Relámpago: destello y rayo cada ~7 s ----------
def flash(value):
    kfs = [(0, 0), (0.80, 0), (0.81, value), (0.83, 0), (0.85, value * 0.7), (0.88, 0), (1, 0)]
    return ('<objectAnimator android:duration="7000" android:repeatCount="infinite">'
            '<propertyValuesHolder android:propertyName="fillAlpha" android:valueType="floatType">'
            + "".join(f'<keyframe android:fraction="{f}" android:value="{v:.2f}" />' for f, v in kfs)
            + "</propertyValuesHolder></objectAnimator>")


avd("wg_av_rayo",
    path(f"M0,0h{W}v{H}h-{W}z", color="#FFFFFF", alpha=0, name="destello") + "\n"
    + path("M205,0L180,70L196,70L170,150L220,55L202,55L222,0z", color="#FFF6C8", alpha=0, name="rayo"),
    [("destello", flash(0.35)), ("rayo", flash(0.95))])

# ---------- La capa que se incluye en cada widget ----------
CAPAS = ["nubes", "nubes_densas", "niebla", "lluvia", "lluvia_fuerte", "nieve", "sol", "estrellas", "rayo"]
bars = "\n".join(f"""    <ProgressBar
        android:id="@+id/wg_an_{c}"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:indeterminate="true"
        android:indeterminateOnly="true"
        android:indeterminateDrawable="@drawable/wg_av_{c}"
        android:minWidth="0dp"
        android:minHeight="0dp"
        android:maxWidth="4000dp"
        android:maxHeight="4000dp"
        android:importantForAccessibility="no"
        android:visibility="gone" />""" for c in CAPAS)
write(os.path.join(L, "wg_capa_animada.xml"), f"""
<!-- Capa en movimiento del widget: cada ProgressBar indeterminado anima su AnimatedVectorDrawable sin fin. -->
<FrameLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/wg_capa_animada"
    android:layout_width="match_parent"
    android:layout_height="match_parent">
{bars}
</FrameLayout>""")
print("ok:", ", ".join(CAPAS))
