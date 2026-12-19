package cl.moises.climawidget.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.core.SceneFactory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Cielo animado dibujado con Canvas (sin OpenGL).
 *
 * Fluidez: todo el movimiento se integra con el tiempo real entre cuadros (frameTimeNanos),
 * así no hay saltos aunque se pierda un cuadro o cambie el viento. Los cambios de escena se
 * interpolan durante [TRANSITION] segundos. En draw() no se asigna memoria: Paint, Path, RectF,
 * shaders y partículas se preparan antes (los shaders solo se rehacen si cambia el tamaño o
 * la escena).
 */
class SkyAnimator(density: Float) {

    private val d = if (density > 0f) density else 1f
    private val sprites = CloudSprites.get()
    private val rng = Rng(20_241_219L)

    // ---------- Escena y transición ----------
    private val from = Look()
    private val to = Look()
    private val cur = Look()
    private val tmp = Look()
    private var hasScene = false
    private var drawnOnce = false   // antes del primer cuadro la escena se aplica sin transición
    private var transP = 1f
    private var transStart = -1L

    // ---------- Tiempo ----------
    private var lastNanos = 0L
    private var clock = 0.0
    private var dt = 0f
    private var staticMode = false
    private var parX = 0.5f
    private var parInit = false

    // ---------- Medidas del cuadro actual ----------
    private var w = 0f
    private var h = 0f
    private var s = 0f            // escala base (≈ ancho en el teléfono)
    private var tall = true
    private var areaF = 1f

    // ---------- Cielo ----------
    private val skyPaintA = Paint(Paint.DITHER_FLAG)
    private val skyPaintB = Paint(Paint.DITHER_FLAG)
    private var skyDirty = true
    private var skyH = -1f

    // ---------- Sol ----------
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val glowWarmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val discPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val discWarmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val flarePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rayPath = Path()
    private val glossOval = RectF()
    private var sunR = -1f

    // ---------- Luna ----------
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val moonDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A2440.toInt() }
    private val craterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6E6A5C.toInt() }
    private val moonPath = Path()
    private val ovalA = RectF()
    private val ovalB = RectF()
    private var moonR = -1f
    private var moonPathR = -1f
    private var moonPathPhase = -1f
    private var moonLitRight = true

    // ---------- Estrellas ----------
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF4F7FF.toInt() }
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val starX = FloatArray(STARS)
    private val starY = FloatArray(STARS)
    private val starSize = FloatArray(STARS)
    private val starBright = FloatArray(STARS)
    private val starSpeed = FloatArray(STARS)
    private val starPhase = FloatArray(STARS)
    private val shootPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private var nextShoot = -1.0
    private var shootAt = -100.0
    private var shootX = 0f
    private var shootY = 0f

    // ---------- Nubes ----------
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var filterTint = 0
    private val dst = RectF()
    private val cloudLayer = IntArray(CLOUDS)
    private val cloudIdx = IntArray(CLOUDS)
    private val cloudBaseX = FloatArray(CLOUDS)
    private val cloudY = FloatArray(CLOUDS)
    private val cloudScale = FloatArray(CLOUDS)
    private val cloudSprite = IntArray(CLOUDS)
    private val layerOffset = DoubleArray(3)
    private val fogOffset = DoubleArray(4)

    // ---------- Lluvia y nieve ----------
    private val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val rx = FloatArray(MAX_DROPS)
    private val ry = FloatArray(MAX_DROPS)
    private val rv = FloatArray(MAX_DROPS)
    private val rEnd = FloatArray(MAX_DROPS)
    private val rainLines = Array(3) { FloatArray(MAX_DROPS * 4) }
    private val layerCount = IntArray(3)

    private val splashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val splX = FloatArray(SPLASHES)
    private val splY = FloatArray(SPLASHES)
    private val splT = DoubleArray(SPLASHES) { -100.0 }
    private var splNext = 0

    private val snowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fx = FloatArray(MAX_FLAKES)
    private val fy = FloatArray(MAX_FLAKES)
    private val fv = FloatArray(MAX_FLAKES)
    private val fFreq = FloatArray(MAX_FLAKES)
    private val fPhase = FloatArray(MAX_FLAKES)
    private val snowPts = Array(3) { FloatArray(MAX_FLAKES * 2) }

    // ---------- Tormenta ----------
    private val boltPath = Path()
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var nextStrike = -1.0
    private var strikeAt = -100.0
    private var strikeBolt = false

    init {
        val r = Rng(3L)
        for (i in 0 until STARS) {
            starX[i] = r.nextFloat()
            starY[i] = r.nextFloat()
            val sparkle = i < SPARKLES
            starSize[i] = if (sparkle) r.range(1.6f, 2.3f) else r.range(0.55f, 1.5f)
            starBright[i] = if (sparkle) 1f else r.range(0.35f, 0.95f)
            starSpeed[i] = r.range(0.7f, 2.6f)
            starPhase[i] = r.range(0f, (2 * PI).toFloat())
        }
        val c = Rng(11L)
        var i = 0
        for (layer in 0..2) {
            val n = LAYER_COUNT[layer]
            for (k in 0 until n) {
                cloudLayer[i] = layer
                cloudIdx[i] = k
                // Secuencia áurea: cualquier subconjunto de los primeros k queda bien repartido.
                cloudBaseX[i] = frac(0.17f + k * 0.618034f + layer * 0.29f)
                val yMin = LAYER_Y_MIN[layer]
                val yMax = LAYER_Y_MAX[layer]
                cloudY[i] = yMin + (yMax - yMin) * frac(0.31f + k * 0.381966f + c.nextFloat() * 0.12f)
                cloudScale[i] = LAYER_SCALE_MIN[layer] + (LAYER_SCALE_MAX[layer] - LAYER_SCALE_MIN[layer]) * c.nextFloat()
                cloudSprite[i] = (i * 5 + layer) % CloudSprites.COUNT
                i++
            }
        }
        resetParticles(77L)
        setScene(SceneFactory.from(null))
    }

    // =====================================================================
    // API pública
    // =====================================================================

    /** Cambia la escena con una transición suave de 1,5 s (inmediata la primera vez). */
    fun setScene(scene: Scene) {
        SkyArt.look(scene, tmp)
        if (!hasScene || !drawnOnce) {
            from.copyFrom(tmp); to.copyFrom(tmp); cur.copyFrom(tmp)
            hasScene = true
            transP = 1f
            skyDirty = true
            return
        }
        if (tmp.near(to)) return
        from.copyFrom(cur)
        to.copyFrom(tmp)
        transP = 0f
        transStart = -1L
        skyDirty = true
    }

    fun draw(canvas: Canvas, width: Int, height: Int, frameTimeNanos: Long, parallax: Float) {
        if (width <= 0 || height <= 0) return
        staticMode = false
        drawnOnce = true
        dt = if (lastNanos == 0L) 0f else ((frameTimeNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
        lastNanos = frameTimeNanos
        clock += dt.toDouble()

        if (transP < 1f) {
            if (transStart < 0L) transStart = frameTimeNanos
            transP = ((frameTimeNanos - transStart) / 1_000_000_000f / TRANSITION).coerceIn(0f, 1f)
            cur.lerp(from, to, SkyArt.smooth(transP))
        }

        val target = parallax.coerceIn(0f, 1f)
        if (!parInit) { parX = target; parInit = true }
        parX += (target - parX) * min(1f, dt * 9f)

        render(canvas, width, height)
    }

    /** Un cuadro representativo, sin tiempo ni transición (lo usa SkyPainter). */
    internal fun drawStatic(canvas: Canvas, width: Int, height: Int, scene: Scene) {
        if (width <= 0 || height <= 0) return
        hasScene = false
        setScene(scene)
        staticMode = true
        dt = 0f
        clock = 42.0
        parX = 0.5f
        resetParticles(1234L)
        render(canvas, width, height)
        staticMode = false
        lastNanos = 0L
    }

    // =====================================================================
    // Cuadro
    // =====================================================================

    private fun render(c: Canvas, width: Int, height: Int) {
        w = width.toFloat()
        h = height.toFloat()
        tall = h >= w
        s = min(w, h * 1.2f)
        areaF = ((w * h) / (s * s * 2f)).coerceIn(0.3f, 1f)
        val shift = -(parX - 0.5f) * w

        drawSky(c)
        if (cur.starAlpha > 0.01f) { drawStars(c, shift * 0.02f); drawShootingStar(c) }
        if (cur.moonAlpha > 0.01f) drawMoon(c, shift * 0.03f)
        if (cur.sunAlpha > 0.01f) drawSun(c, shift * 0.03f)

        updateCloudTint()
        advanceClouds()
        drawCloudLayer(c, 0, shift * 0.05f)
        if (cur.fog > 0.01f) drawFogBands(c, 0, 2, shift * 0.06f)
        drawCloudLayer(c, 1, shift * 0.08f)
        updateLightning()
        drawBolt(c)
        drawCloudLayer(c, 2, shift * 0.12f)

        if (cur.rain > 0.005f) drawRain(c, shift)
        if (cur.snow > 0.005f) drawSnow(c, shift)
        if (!staticMode && cur.rain > 0.05f && tall) drawSplashes(c)
        if (cur.fog > 0.01f) {
            drawFogBands(c, 2, 4, shift * 0.15f)
            fillPaint.color = cur.cloudTint
            fillPaint.alpha = (cur.fog * 0.22f * 255f).toInt()
            c.drawRect(0f, 0f, w, h, fillPaint)
        }
        drawFlash(c)
    }

    // ---------- Cielo: dos degradados en fundido (equivale a interpolar los colores) ----------

    private fun drawSky(c: Canvas) {
        if (skyDirty || skyH != h) {
            skyPaintA.shader = LinearGradient(0f, 0f, 0f, h, from.sky.copyOf(), SKY_STOPS, Shader.TileMode.CLAMP)
            skyPaintB.shader = LinearGradient(0f, 0f, 0f, h, to.sky.copyOf(), SKY_STOPS, Shader.TileMode.CLAMP)
            skyDirty = false
            skyH = h
        }
        if (transP >= 1f) {
            skyPaintB.alpha = 255
            c.drawRect(0f, 0f, w, h, skyPaintB)
        } else {
            skyPaintA.alpha = 255
            c.drawRect(0f, 0f, w, h, skyPaintA)
            skyPaintB.alpha = (SkyArt.smooth(transP) * 255f).toInt()
            c.drawRect(0f, 0f, w, h, skyPaintB)
        }
    }

    // ---------- Estrellas ----------

    private fun drawStars(c: Canvas, dx: Float) {
        val n = (STARS * areaF).toInt()
        val region = if (tall) h * 0.72f else h
        val a = cur.starAlpha
        sparklePaint.strokeWidth = 0.8f * d
        for (i in 0 until n) {
            val tw = if (staticMode) 0.85f else (0.62f + 0.38f * sin(clock * starSpeed[i] + starPhase[i]).toFloat())
            val alpha = a * starBright[i] * tw
            if (alpha < 0.02f) continue
            var x = (starX[i] * w + dx) % w
            if (x < 0f) x += w
            val y = starY[i] * region
            val r = starSize[i] * d * (0.85f + 0.15f * tw)
            starPaint.alpha = (alpha * 255f).toInt()
            c.drawCircle(x, y, r, starPaint)
            if (i < SPARKLES) {
                val len = r * (2.2f + 2.2f * tw)
                sparklePaint.alpha = (alpha * 0.7f * 255f).toInt()
                c.drawLine(x - len, y, x + len, y, sparklePaint)
                c.drawLine(x, y - len, x, y + len, sparklePaint)
            }
        }
    }

    private fun drawShootingStar(c: Canvas) {
        if (staticMode) return
        if (cur.starAlpha < 0.55f) { nextShoot = -1.0; return }
        if (nextShoot < 0.0) nextShoot = clock + 8.0 + rng.nextFloat() * 15.0
        if (clock >= nextShoot) {
            shootAt = clock
            shootX = w * rng.range(0.35f, 0.95f)
            shootY = (if (tall) h * 0.45f else h) * rng.range(0.05f, 0.45f)
            nextShoot = clock + 12.0 + rng.nextFloat() * 20.0
        }
        val age = (clock - shootAt).toFloat()
        if (age < 0f || age > SHOOT_TIME) return
        val q = age / SHOOT_TIME
        val len = s * 0.32f
        val headX = shootX - len * 0.86f * q
        val headY = shootY + len * 0.5f * q
        val fade = sin(PI * q).toFloat() * cur.starAlpha
        val tail = s * 0.12f
        for (k in 0 until 8) {
            val t0 = k / 8f
            val t1 = (k + 1) / 8f
            shootPaint.strokeWidth = d * (2.2f - 1.8f * t0)
            shootPaint.alpha = (fade * (1f - t0) * 255f).toInt()
            c.drawLine(
                headX + tail * 0.86f * t0, headY - tail * 0.5f * t0,
                headX + tail * 0.86f * t1, headY - tail * 0.5f * t1, shootPaint,
            )
        }
    }

    // ---------- Luna con su fase real ----------

    private fun drawMoon(c: Canvas, dx: Float) {
        val r = s * 0.055f
        ensureMoon(r, cur.moonPhase)
        val cx = (if (tall) 0.70f * w else 0.80f * w) + dx
        val bob = if (staticMode) 0f else sin(clock * 0.25).toFloat() * 1.5f * d
        val cy = (if (tall) 0.16f * h else 0.30f * h) + bob
        val a = cur.moonAlpha
        val lit = (1f - cos(2.0 * PI * cur.moonPhase).toFloat()) / 2f

        c.save()
        c.translate(cx, cy)
        haloPaint.alpha = (a * (0.3f + 0.7f * lit) * 255f).toInt()
        c.drawCircle(0f, 0f, r * 4.2f, haloPaint)
        moonDarkPaint.alpha = (a * 0.6f * 255f).toInt()
        c.drawCircle(0f, 0f, r, moonDarkPaint)
        if (!moonLitRight) c.scale(-1f, 1f)
        moonPaint.alpha = (a * 255f).toInt()
        c.drawPath(moonPath, moonPaint)
        c.clipPath(moonPath)
        craterPaint.alpha = (a * 38f).toInt()
        for (k in CRATER_X.indices) c.drawCircle(CRATER_X[k] * r, CRATER_Y[k] * r, CRATER_R[k] * r, craterPaint)
        c.restore()
    }

    private fun ensureMoon(r: Float, phase: Float) {
        if (r != moonR) {
            moonR = r
            haloPaint.shader = RadialGradient(
                0f, 0f, r * 4.2f,
                intArrayOf(0x66D6E4FF, 0x22B4C8F0, 0x00B4C8F0), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP,
            )
            moonPaint.shader = RadialGradient(
                -r * 0.35f, -r * 0.35f, r * 1.6f,
                intArrayOf(0xFFFFFFF8.toInt(), 0xFFF1EEDF.toInt(), 0xFFCFCBBB.toInt()), floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        if (r == moonPathR && abs(phase - moonPathPhase) < 0.001f) return
        moonPathR = r
        moonPathPhase = phase
        // Parte iluminada dibujada "a la derecha"; se refleja si corresponde.
        val k = cos(2.0 * PI * phase).toFloat()
        val rx = max(abs(k) * r, r * 0.01f)
        val gibbous = phase > 0.25f && phase < 0.75f
        moonPath.reset()
        ovalA.set(-r, -r, r, r)
        moonPath.arcTo(ovalA, -90f, 180f, true)
        ovalB.set(-rx, -r, rx, r)
        moonPath.arcTo(ovalB, 90f, if (gibbous) 180f else -180f, false)
        moonPath.close()
        // Hemisferio sur (Chile): la luna creciente se ilumina por la IZQUIERDA y la menguante por la derecha.
        moonLitRight = phase >= 0.5f
    }

    // ---------- Sol ----------

    private fun drawSun(c: Canvas, dx: Float) {
        val p = cur.sunProgress
        val r = s * 0.07f
        ensureSun(r)
        val arc = sin(PI * p).toFloat()
        val cx = w * (0.12f + 0.76f * p) + dx
        val cy = if (tall) h * (0.30f - 0.18f * arc) else h * (0.80f - 0.55f * arc)
        val a = cur.sunAlpha
        val warm = cur.warm

        c.save()
        c.translate(cx, cy)
        val pulse = if (staticMode) 1f else 1f + 0.035f * sin(clock * 0.9).toFloat()
        c.save()
        c.scale(pulse, pulse)
        glowPaint.alpha = (a * (1f - warm) * 255f).toInt()
        glowWarmPaint.alpha = (a * warm * 255f).toInt()
        if (glowPaint.alpha > 0) c.drawCircle(0f, 0f, r * 5.5f, glowPaint)
        if (glowWarmPaint.alpha > 0) c.drawCircle(0f, 0f, r * 5.5f, glowWarmPaint)
        c.restore()

        val disc = a.pow(0.6f)
        c.save()
        c.rotate(((clock * 5.0) % 360.0).toFloat())
        rayPaint.alpha = (a * a * 0.9f * 255f).toInt()
        c.drawPath(rayPath, rayPaint)
        c.restore()
        discPaint.alpha = (disc * (1f - warm) * 255f).toInt()
        discWarmPaint.alpha = (disc * warm * 255f).toInt()
        if (discPaint.alpha > 0) c.drawCircle(0f, 0f, r, discPaint)
        if (discWarmPaint.alpha > 0) c.drawCircle(0f, 0f, r, discWarmPaint)
        glossOval.set(-r * 0.58f, -r * 0.78f, r * 0.22f, -r * 0.22f)
        glossPaint.alpha = (disc * 0.42f * 255f).toInt()
        c.drawOval(glossOval, glossPaint)
        c.restore()

        // Destellos de lente hacia el centro: toque lúdico y brillante.
        if (a > 0.3f) {
            val f = (a - 0.3f) / 0.7f
            val tx = w * 0.5f - cx
            val ty = h * 0.55f - cy
            for (k in FLARE_T.indices) {
                flarePaint.color = FLARE_COLOR[k]
                flarePaint.alpha = (f * FLARE_A[k] * 255f).toInt()
                c.drawCircle(cx + tx * FLARE_T[k], cy + ty * FLARE_T[k], r * FLARE_R[k], flarePaint)
            }
        }
    }

    private fun ensureSun(r: Float) {
        if (r == sunR) return
        sunR = r
        glowPaint.shader = RadialGradient(
            0f, 0f, r * 5.5f,
            intArrayOf(0xD9FFF4C2.toInt(), 0x66FFE08A, 0x00FFD060), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP,
        )
        glowWarmPaint.shader = RadialGradient(
            0f, 0f, r * 5.5f,
            intArrayOf(0xD9FFE0B0.toInt(), 0x80FF9A50.toInt(), 0x00FF7A40), floatArrayOf(0f, 0.3f, 1f), Shader.TileMode.CLAMP,
        )
        rayPaint.shader = RadialGradient(
            0f, 0f, r * 2.8f,
            intArrayOf(0xCCFFF5C8.toInt(), 0x55FFF5C8, 0x00FFF5C8), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        discPaint.shader = RadialGradient(
            -r * 0.3f, -r * 0.3f, r * 1.35f,
            intArrayOf(0xFFFFFFF2.toInt(), 0xFFFFE27A.toInt(), 0xFFFFB830.toInt()), floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        discWarmPaint.shader = RadialGradient(
            -r * 0.3f, -r * 0.3f, r * 1.35f,
            intArrayOf(0xFFFFF0D8.toInt(), 0xFFFFA860.toInt(), 0xFFFF7040.toInt()), floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        rayPath.reset()
        val hw = (3.6 * PI / 180.0)
        for (k in 0 until RAYS) {
            val ang = k * 2.0 * PI / RAYS
            val inner = r * 1.25f
            val outer = r * (if (k % 2 == 0) 2.7f else 2.0f)
            rayPath.moveTo((cos(ang - hw) * inner).toFloat(), (sin(ang - hw) * inner).toFloat())
            rayPath.lineTo((cos(ang) * outer).toFloat(), (sin(ang) * outer).toFloat())
            rayPath.lineTo((cos(ang + hw) * inner).toFloat(), (sin(ang + hw) * inner).toFloat())
            rayPath.close()
        }
    }

    // ---------- Nubes con parallax ----------

    private fun updateCloudTint() {
        val tint = cur.cloudTint
        if (tint != filterTint || cloudPaint.colorFilter == null) {
            // Solo se crea un filtro nuevo cuando el tinte cambia (durante una transición).
            filterTint = tint
            val f = PorterDuffColorFilter(tint, PorterDuff.Mode.MULTIPLY)
            cloudPaint.colorFilter = f
            fogPaint.colorFilter = f
        }
    }

    private fun advanceClouds() {
        if (staticMode) {
            layerOffset[0] = 0.0; layerOffset[1] = 0.0; layerOffset[2] = 0.0
            return
        }
        val base = s * (0.008f + 0.0011f * cur.wind)    // px/s de la capa cercana
        for (layer in 0..2) layerOffset[layer] += (base * LAYER_SPEED[layer] * dt).toDouble()
    }

    private fun coverFor(layer: Int, cover: Float): Float = when (layer) {
        0 -> cover.pow(0.6f)
        1 -> cover
        else -> ((cover - 0.2f) / 0.8f).coerceIn(0f, 1f)
    }

    private fun drawCloudLayer(c: Canvas, layer: Int, shift: Float) {
        val cover = cur.cloudCover
        val n = LAYER_COUNT[layer]
        val visible = coverFor(layer, cover) * n
        if (visible <= 0.01f) return
        val bandH = if (tall) h * (0.42f + 0.2f * cover) else h * 0.95f
        val grow = 1f + 0.35f * cover
        val layerAlpha = LAYER_ALPHA[layer] * cur.cloudAlpha
        for (i in 0 until CLOUDS) {
            if (cloudLayer[i] != layer) continue
            val vis = (visible - cloudIdx[i]).coerceIn(0f, 1f)
            if (vis <= 0.01f) continue
            val bmp: Bitmap = sprites.clouds[cloudSprite[i]]
            val cw = s * 0.62f * cloudScale[i] * grow
            val ch = cw * bmp.height / bmp.width
            val span = (w + cw).toDouble()
            var xd = (cloudBaseX[i] * span + layerOffset[layer] + shift) % span
            if (xd < 0.0) xd += span
            val x = xd.toFloat() - cw
            val y = cloudY[i] * bandH - ch * 0.5f
            dst.set(x, y, x + cw, y + ch)
            cloudPaint.alpha = (vis * layerAlpha * 255f).toInt()
            c.drawBitmap(bmp, null, dst, cloudPaint)
        }
    }

    // ---------- Niebla ----------

    private fun drawFogBands(c: Canvas, startBand: Int, endBand: Int, shift: Float) {
        val bmp = sprites.fog
        val bandW = w * 1.8f
        val bandH = if (tall) h * 0.22f else h * 0.5f
        val windF = 1f + cur.wind / 40f
        for (b in startBand until endBand) {
            if (!staticMode) fogOffset[b] += (FOG_SPEED[b] * s * windF * dt).toDouble()
            val y = (if (tall) FOG_Y_TALL[b] else FOG_Y_WIDE[b]) * h
            var o = ((fogOffset[b] + shift) % bandW).toFloat()
            if (o < 0f) o += bandW
            fogPaint.alpha = (cur.fog * FOG_ALPHA[b] * 255f).toInt()
            dst.set(o - bandW, y - bandH / 2f, o, y + bandH / 2f)
            c.drawBitmap(bmp, null, dst, fogPaint)
            dst.set(o, y - bandH / 2f, o + bandW, y + bandH / 2f)
            c.drawBitmap(bmp, null, dst, fogPaint)
        }
    }

    // ---------- Lluvia ----------

    private fun drawRain(c: Canvas, shift: Float) {
        val active = min(MAX_DROPS, (MAX_DROPS * cur.rain * areaF).toInt())
        if (active <= 0) return
        val dz = cur.drizzle
        val speedMul = SkyArt.lerp(1f, 0.5f, dz)
        val lenMul = SkyArt.lerp(1f, 0.45f, dz)
        val widthMul = SkyArt.lerp(1f, 0.65f, dz)
        val slant = (0.05f + cur.wind / 80f).coerceAtMost(0.6f) * SkyArt.lerp(1f, 0.6f, dz)
        val spawnMin = -slant * h / w - 0.05f
        val splashes = !staticMode && tall
        layerCount[0] = 0; layerCount[1] = 0; layerCount[2] = 0
        for (i in 0 until active) {
            val layer = i % 3
            if (!staticMode) {
                val v = s * RAIN_SPEED[layer] * rv[i] * speedMul * dt   // px recorridos en este cuadro
                ry[i] += v / h
                rx[i] += v * slant / w
                val end = if (layer == 2 && splashes) rEnd[i] else 1.06f
                if (ry[i] > end) {
                    if (layer == 2 && splashes && dz < 0.5f) spawnSplash(rx[i] * w + shift * PAR_RAIN[layer], end * h)
                    ry[i] -= end + rng.nextFloat() * 0.1f
                    rx[i] = rng.range(spawnMin, 1.05f)
                }
            }
            val len = s * RAIN_LEN[layer] * lenMul
            val x = rx[i] * w + shift * PAR_RAIN[layer]
            val y = ry[i] * h
            val k = layerCount[layer] * 4
            val arr = rainLines[layer]
            arr[k] = x - slant * len
            arr[k + 1] = y - len
            arr[k + 2] = x
            arr[k + 3] = y
            layerCount[layer]++
        }
        rainPaint.color = SkyArt.lerpColor(0xFFD9E8FF.toInt(), 0xFF9FB3D4.toInt(), cur.night)
        val alphaMul = SkyArt.lerp(1f, 0.75f, dz)
        for (layer in 0..2) {
            if (layerCount[layer] == 0) continue
            rainPaint.strokeWidth = d * RAIN_W[layer] * widthMul
            rainPaint.alpha = (RAIN_A[layer] * alphaMul * 255f).toInt()
            c.drawLines(rainLines[layer], 0, layerCount[layer] * 4, rainPaint)
        }
    }

    private fun spawnSplash(x: Float, y: Float) {
        splX[splNext] = x
        splY[splNext] = y
        splT[splNext] = clock
        splNext = (splNext + 1) % SPLASHES
    }

    private fun drawSplashes(c: Canvas) {
        splashPaint.color = SkyArt.lerpColor(0xFFE2EEFF.toInt(), 0xFFA9BCDA.toInt(), cur.night)
        splashPaint.strokeWidth = d
        for (i in 0 until SPLASHES) {
            val age = (clock - splT[i]).toFloat()
            if (age < 0f || age > SPLASH_TIME) continue
            val q = age / SPLASH_TIME
            val rw = d * (2f + 9f * q)
            splashPaint.alpha = ((1f - q) * 0.6f * cur.rain.coerceAtMost(1f) * 255f).toInt()
            dst.set(splX[i] - rw, splY[i] - rw * 0.3f, splX[i] + rw, splY[i] + rw * 0.3f)
            c.drawOval(dst, splashPaint)
        }
    }

    // ---------- Nieve ----------

    private fun drawSnow(c: Canvas, shift: Float) {
        val active = min(MAX_FLAKES, (MAX_FLAKES * cur.snow * areaF).toInt())
        if (active <= 0) return
        val drift = cur.wind / 300f
        layerCount[0] = 0; layerCount[1] = 0; layerCount[2] = 0
        for (i in 0 until active) {
            val layer = i % 3
            if (!staticMode) {
                fy[i] += s * SNOW_SPEED[layer] * fv[i] * dt / h
                fx[i] += drift * SNOW_SPEED[layer] * dt * 4f
                if (fy[i] > 1.03f) {
                    fy[i] -= 1.06f
                    fx[i] = rng.nextFloat()
                }
                if (fx[i] > 1.05f) fx[i] -= 1.1f
            }
            val sway = sin(clock * fFreq[i] + fPhase[i]).toFloat() * s * SNOW_SWAY[layer]
            val k = layerCount[layer] * 2
            val arr = snowPts[layer]
            arr[k] = fx[i] * w + sway + shift * PAR_RAIN[layer]
            arr[k + 1] = fy[i] * h
            layerCount[layer]++
        }
        snowPaint.color = SkyArt.lerpColor(Color.WHITE, 0xFFC9D3E6.toInt(), cur.night)
        for (layer in 0..2) {
            if (layerCount[layer] == 0) continue
            snowPaint.strokeWidth = d * SNOW_SIZE[layer]
            snowPaint.alpha = (SNOW_A[layer] * 255f).toInt()
            c.drawPoints(snowPts[layer], 0, layerCount[layer] * 2, snowPaint)
        }
    }

    // ---------- Tormenta ----------

    private fun updateLightning() {
        if (staticMode) return
        if (cur.storm < 0.5f) { nextStrike = -1.0; return }
        if (nextStrike < 0.0) nextStrike = clock + 2.0 + rng.nextFloat() * 5.0
        if (clock >= nextStrike) {
            strikeAt = clock
            strikeBolt = rng.nextFloat() < 0.75f      // a veces solo destello dentro de la nube
            if (strikeBolt) buildBolt(rng)
            nextStrike = clock + 6.0 + rng.nextFloat() * 8.0   // cada 6–14 s
        }
    }

    private fun buildBolt(r: Rng) {
        boltPath.reset()
        var x = w * r.range(0.2f, 0.8f)
        var y = if (tall) h * 0.10f else h * 0.05f
        val endY = if (tall) h * r.range(0.42f, 0.62f) else h * 0.95f
        val steps = 10
        val stepY = (endY - y) / steps
        boltPath.moveTo(x, y)
        var bx = x
        var by = y
        for (k in 1..steps) {
            x += (r.nextFloat() - 0.5f) * s * 0.09f
            y += stepY * r.range(0.7f, 1.3f)
            boltPath.lineTo(x, y)
            if (k == 3) { bx = x; by = y }
        }
        // Rama lateral
        val dir = if (r.nextFloat() < 0.5f) -1f else 1f
        boltPath.moveTo(bx, by)
        for (k in 1..4) {
            bx += dir * s * r.range(0.03f, 0.06f)
            by += stepY * r.range(0.6f, 1.1f)
            boltPath.lineTo(bx, by)
        }
    }

    private fun drawBolt(c: Canvas) {
        if (cur.storm < 0.5f) return
        val alpha: Float
        if (staticMode) {
            buildBolt(Rng(99L))
            alpha = 0.85f
        } else {
            if (!strikeBolt) return
            val age = (clock - strikeAt).toFloat()
            if (age < 0f || age > BOLT_TIME) return
            val flicker = if (age > 0.06f && age < 0.1f) 0.35f else 1f
            alpha = (1f - age / BOLT_TIME) * flicker
        }
        val a = alpha * cur.storm
        boltPaint.color = 0xFFCFDBFF.toInt()
        boltPaint.strokeWidth = d * 11f
        boltPaint.alpha = (a * 0.12f * 255f).toInt()
        c.drawPath(boltPath, boltPaint)
        boltPaint.strokeWidth = d * 5f
        boltPaint.alpha = (a * 0.3f * 255f).toInt()
        c.drawPath(boltPath, boltPaint)
        boltPaint.color = Color.WHITE
        boltPaint.strokeWidth = d * 2f
        boltPaint.alpha = (a * 255f).toInt()
        c.drawPath(boltPath, boltPaint)
    }

    private fun drawFlash(c: Canvas) {
        if (staticMode || cur.storm < 0.5f) return
        val age = (clock - strikeAt).toFloat()
        if (age < 0f || age > FLASH_TIME) return
        val env = when {
            age < 0.05f -> 0.55f
            age < 0.08f -> 0.12f
            else -> 0.42f * (1f - (age - 0.08f) / (FLASH_TIME - 0.08f))
        }
        val a = env * (if (strikeBolt) 1f else 0.6f) * cur.storm
        if (a <= 0f) return
        fillPaint.color = 0xFFE9EEFF.toInt()
        fillPaint.alpha = (a * 255f).toInt()
        c.drawRect(0f, 0f, w, h, fillPaint)
    }

    // ---------- Utilidades ----------

    private fun resetParticles(seed: Long) {
        rng.seed(seed)
        for (i in 0 until MAX_DROPS) {
            rx[i] = rng.range(-0.3f, 1.05f)
            ry[i] = rng.nextFloat()
            rv[i] = rng.range(0.85f, 1.15f)
            rEnd[i] = rng.range(0.82f, 1.0f)
        }
        for (i in 0 until MAX_FLAKES) {
            fx[i] = rng.nextFloat()
            fy[i] = rng.nextFloat()
            fv[i] = rng.range(0.8f, 1.2f)
            fFreq[i] = rng.range(0.6f, 1.4f)
            fPhase[i] = rng.range(0f, (2 * PI).toFloat())
        }
        for (i in 0..2) layerOffset[i] = 0.0
        for (i in 0..3) fogOffset[i] = 0.0
        for (i in 0 until SPLASHES) splT[i] = -100.0
        nextStrike = -1.0
        strikeAt = -100.0
        strikeBolt = false
        nextShoot = -1.0
        shootAt = -100.0
    }

    private fun frac(v: Float): Float = v - floor(v)

    private companion object {
        const val TRANSITION = 1.5f
        const val STARS = 150
        const val SPARKLES = 10
        const val RAYS = 12
        const val CLOUDS = 18
        const val MAX_DROPS = 420
        const val MAX_FLAKES = 240
        const val SPLASHES = 48
        const val SPLASH_TIME = 0.35f
        const val SHOOT_TIME = 0.9f
        const val BOLT_TIME = 0.32f
        const val FLASH_TIME = 0.15f

        val SKY_STOPS = floatArrayOf(0f, 0.55f, 1f)

        val LAYER_COUNT = intArrayOf(7, 6, 5)
        val LAYER_SPEED = floatArrayOf(0.4f, 0.65f, 1f)
        val LAYER_ALPHA = floatArrayOf(0.72f, 0.88f, 1f)
        val LAYER_SCALE_MIN = floatArrayOf(0.45f, 0.70f, 0.95f)
        val LAYER_SCALE_MAX = floatArrayOf(0.65f, 0.92f, 1.25f)
        val LAYER_Y_MIN = floatArrayOf(0.18f, 0.08f, 0.0f)
        val LAYER_Y_MAX = floatArrayOf(0.80f, 0.72f, 0.62f)

        val FOG_SPEED = floatArrayOf(0.010f, -0.014f, 0.018f, -0.022f)
        val FOG_ALPHA = floatArrayOf(0.55f, 0.65f, 0.75f, 0.8f)
        val FOG_Y_TALL = floatArrayOf(0.32f, 0.50f, 0.66f, 0.84f)
        val FOG_Y_WIDE = floatArrayOf(0.25f, 0.45f, 0.65f, 0.85f)

        val RAIN_SPEED = floatArrayOf(1.1f, 1.5f, 2.0f)
        val RAIN_LEN = floatArrayOf(0.03f, 0.045f, 0.065f)
        val RAIN_W = floatArrayOf(1.0f, 1.4f, 2.0f)
        val RAIN_A = floatArrayOf(0.32f, 0.48f, 0.7f)
        val PAR_RAIN = floatArrayOf(0.03f, 0.05f, 0.08f)

        val SNOW_SPEED = floatArrayOf(0.06f, 0.09f, 0.13f)
        val SNOW_SWAY = floatArrayOf(0.010f, 0.018f, 0.026f)
        val SNOW_SIZE = floatArrayOf(2.2f, 3.3f, 4.8f)
        val SNOW_A = floatArrayOf(0.6f, 0.8f, 0.95f)

        val CRATER_X = floatArrayOf(-0.35f, 0.25f, 0.1f, -0.1f, 0.45f)
        val CRATER_Y = floatArrayOf(-0.25f, -0.4f, 0.3f, 0.55f, 0.1f)
        val CRATER_R = floatArrayOf(0.18f, 0.12f, 0.22f, 0.1f, 0.09f)

        val FLARE_T = floatArrayOf(0.35f, 0.55f, 0.85f)
        val FLARE_R = floatArrayOf(0.55f, 0.25f, 0.9f)
        val FLARE_A = floatArrayOf(0.10f, 0.16f, 0.07f)
        val FLARE_COLOR = intArrayOf(0xFFFFF3C4.toInt(), 0xFFBFE3FF.toInt(), 0xFFFFD9A8.toInt())
    }
}
