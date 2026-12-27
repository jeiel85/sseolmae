package com.jeiel85.sseolmae.view

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import com.jeiel85.sseolmae.core.Place
import com.jeiel85.sseolmae.core.Slope
import kotlin.math.max
import kotlin.math.tan

/** The light of a place: the snow in the sun and in the shade, the haze far away, what the light does to colours, and how thick the haze is. */
class Air(val lit: Color, val shade: Color, val haze: Color, val tint: Color, val thick: Float) {
    fun mix(o: Air, t: Float) = Air(lit.cpy().lerp(o.lit, t), shade.cpy().lerp(o.shade, t), haze.cpy().lerp(o.haze, t), tint.cpy().lerp(o.tint, t), MathUtils.lerp(thick, o.thick, t))
}

/** The slope itself, the eye that looks at it, and what lies flat on it: tracks, shadows, ice. Distances are in metres: x across, z downhill, y up. */
class Ground : Disposable {
    private val hill = ShaderProgram(Gdx.files.internal("shader/hill.vert"), Gdx.files.internal("shader/hill.frag")).also { check(it.isCompiled) { it.log } }
    private val flat = SpriteBatch.createDefaultShader()
    /** For whatever stands on the slope: see assets/shader/stand.frag. */
    val stand = ShaderProgram(flat.vertexShaderSource, Gdx.files.internal("shader/stand.frag").readString()).also { check(it.isCompiled) { it.log } }
    private val skin = Texture(Gdx.files.internal("gfx/skin.webp").let { if (it.exists()) it else Gdx.files.internal("gfx/skin.png") }, true).also { it.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat); it.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear) }
    private val airs = Gdx.files.internal("gfx/haze.txt").readString().trim().lines().map { Color.valueOf(it.trim()) }.let { h -> listOf(
        Air(Color.valueOf("FFFAEF"), Color.valueOf("8FB3D2"), h[0], Color.WHITE.cpy(), .0135f), Air(Color.valueOf("FFE9C9"), Color.valueOf("9AA6BC"), h[1], Color.valueOf("FFF0DC"), .0135f),
        Air(Color.valueOf("EEFCFB"), Color.valueOf("66AFC4"), h[2], Color.valueOf("F0FBFF"), .0150f), Air(Color.valueOf("A9BEDA"), Color.valueOf("26416B"), h[3], Color.valueOf("B4C2DC"), .0165f)) }
    fun air(p: Place) = airs[p.ordinal]

    private val net: Mesh
    private val quads = 700
    private val lying = Mesh(false, quads * 4, quads * 6, VertexAttribute(Usage.Position, 3, ShaderProgram.POSITION_ATTRIBUTE), VertexAttribute.ColorPacked(), VertexAttribute(Usage.TextureCoordinates, 2, ShaderProgram.TEXCOORD_ATTRIBUTE + "0"))
    private val v = FloatArray(quads * 24); private var n = 0
    init {
        val across = 40; val along = 96; val p = FloatArray((across + 1) * (along + 1) * 2); var i = 0
        for (j in 0..along) { val t = j / along.toFloat(); val d = 122f * (.35f * t + .65f * t * t); for (k in 0..across) { val s = k / across.toFloat() * 2 - 1; p[i++] = 27f * (.55f * s + .45f * s * s * s); p[i++] = d } }
        val q = ShortArray(across * along * 6); i = 0
        // (The far rows first: what is near is painted over it.)
        for (j in along - 1 downTo 0) for (k in 0 until across) { val a = j * (across + 1) + k; val b = a + across + 1; for (s in intArrayOf(a, a + 1, b, a + 1, b + 1, b)) q[i++] = s.toShort() }
        net = Mesh(true, p.size / 2, q.size, VertexAttribute(Usage.Generic, 2, "a_at")).also { it.setVertices(p); it.setIndices(q) }
        val o = ShortArray(quads * 6); for (k in 0 until quads) { val a = k * 4; for ((m, d) in intArrayOf(0, 1, 2, 2, 3, 0).withIndex()) o[k * 6 + m] = (a + d).toShort() }; lying.setIndices(o)
    }

    // ---- The eye
    private val cam = PerspectiveCamera(); private val at = Vector3(); private var w = 1f; private var h = 1f; private var span = 1f
    var eyeZ = 0f; private set
    /** How fast the slope falls away with distance. */
    private val bend = .0016f
    fun look(x: Float, y: Float, z: Float, toX: Float, toZ: Float, angle: Float, roll: Float, w: Float, h: Float) {
        this.w = w; this.h = h; eyeZ = z; cam.viewportWidth = w; cam.viewportHeight = h; cam.fieldOfView = angle; cam.near = .5f; cam.far = 200f; cam.position.set(x, y, -z); cam.up.set(0f, 1f, 0f); cam.direction.set(toX - x, -y, -(toZ - z)).nor(); cam.normalizeUp(); cam.rotate(cam.direction, roll); cam.update(); span = h / (2 * tan(angle * MathUtils.degreesToRadians / 2))
    }
    fun high(s: Slope, x: Float, z: Float): Float { val d = max(0f, z - eyeZ); return s.lump(x, z) - bend * d * d }
    /** Where a point is on the screen (x, y), and in z how many units of the screen a metre is there (0: behind the eye). Always the same object: read it at once. */
    fun spot(x: Float, y: Float, z: Float): Vector3 {
        val deep = (x - cam.position.x) * cam.direction.x + (y - cam.position.y) * cam.direction.y + (-z - cam.position.z) * cam.direction.z; if (deep < 1f) return at.set(0f, 0f, 0f)
        at.set(x, y, -z).prj(cam.combined); return at.set((at.x + 1) / 2 * w, (at.y + 1) / 2 * h, span / deep)
    }
    fun haze(z: Float, a: Air) = 1 - kotlin.math.exp(-Math.pow((max(0f, z - eyeZ) * a.thick).toDouble(), 2.4)).toFloat()

    fun draw(s: Slope, a: Air) {
        Gdx.gl.glDisable(GL20.GL_BLEND); hill.bind(); skin.bind(0); hill.setUniformi("u_skin", 0); hill.setUniformMatrix("u_cam", cam.combined); val from = MathUtils.floor(eyeZ) + 3f
        hill.setUniformf("u_from", from); hill.setUniformf("u_eye", eyeZ); hill.setUniformf("u_bend", bend); hill.setUniformf("u_tile", MathUtils.floor(from / 16f) * 16f); hill.setUniformf("u_seed", s.turn, s.wind, s.roll)
        hill.setUniformf("u_lit", a.lit.r, a.lit.g, a.lit.b); hill.setUniformf("u_shade", a.shade.r, a.shade.g, a.shade.b); hill.setUniformf("u_haze", a.haze.r, a.haze.g, a.haze.b); hill.setUniformf("u_thick", a.thick); net.render(hill, GL20.GL_TRIANGLES)
    }

    // ---- What lies on it
    private fun put(s: Slope, x: Float, z: Float, up: Float, c: Float, u: Float, w: Float) { v[n++] = x; v[n++] = high(s, x, z) + up; v[n++] = -z; v[n++] = c; v[n++] = u; v[n++] = w }
    private fun out(z: Float) = n + 24 > v.size || z < eyeZ + 2.5f
    /** Something that lies flat, `rx` by `rz` metres to each side. */
    fun lay(s: Slope, x: Float, z: Float, rx: Float, rz: Float, color: Color, alpha: Float, up: Float = .03f) { if (out(z - rz)) return; val c = Color.toFloatBits(color.r, color.g, color.b, alpha); put(s, x - rx, z - rz, up, c, 0f, 1f); put(s, x + rx, z - rz, up, c, 1f, 1f); put(s, x + rx, z + rz, up, c, 1f, 0f); put(s, x - rx, z + rz, up, c, 0f, 0f) }
    /** A piece of a track, from one point to the next. */
    fun strip(s: Slope, x0: Float, z0: Float, x1: Float, z1: Float, wide: Float, color: Color, alpha: Float) { if (out(z0)) return; val c = Color.toFloatBits(color.r, color.g, color.b, alpha); put(s, x0 - wide, z0, .02f, c, .1f, .5f); put(s, x0 + wide, z0, .02f, c, .9f, .5f); put(s, x1 + wide, z1, .02f, c, .9f, .5f); put(s, x1 - wide, z1, .02f, c, .1f, .5f) }
    /** Paints what was laid down since the last time with this picture. */
    fun paint(p: TextureRegion) { if (n == 0) return; Gdx.gl.glEnable(GL20.GL_BLEND); Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA); flat.bind(); p.texture.bind(0); flat.setUniformi("u_texture", 0); flat.setUniformMatrix("u_projTrans", cam.combined); lying.setVertices(v, 0, n); lying.render(flat, GL20.GL_TRIANGLES, 0, n / 24 * 6); n = 0 }
    override fun dispose() { hill.dispose(); flat.dispose(); stand.dispose(); skin.dispose(); net.dispose(); lying.dispose() }
}
