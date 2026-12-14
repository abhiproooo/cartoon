package com.abhiproooo.cartoon.ui

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.util.AttributeSet
import android.view.MotionEvent
import com.abhiproooo.cartoon.engine.CartoonState
import com.abhiproooo.cartoon.engine.NativeEngine
import com.abhiproooo.cartoon.model.BackgroundPreset
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.Tool
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** OpenGL ES canvas: the composited frame is uploaded as a GL texture and drawn as a quad. */
class GLCanvasView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : GLSurfaceView(context, attrs) {

    var state: CartoonState? = null
    var onColorPicked: ((Int) -> Unit)? = null
    var onTextRequested: ((Float, Float) -> Unit)? = null
    private val renderer = CartoonRenderer(this)

    private var scale = 1f
    private var offX = 0f
    private var offY = 0f
    private var lastX = 0f; private var lastY = 0f
    private var downX = 0f; private var downY = 0f
    private var drawing = false; private var panning = false
    private var panStartX = 0f; private var panStartY = 0f

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun refresh() { renderer.dirty = true }

    fun computeTransformPublic() { computeTransform(); refresh() }

    private fun computeTransform() {
        val s = state ?: return
        val base = min(width.toFloat() / s.width, height.toFloat() / s.height)
        scale = base * s.zoom
        offX = (width - s.width * scale) / 2f + s.panX
        offY = (height - s.height * scale) / 2f + s.panY
        renderer.canvasRect = floatArrayOf(offX, offY, offX + s.width * scale, offY + s.height * scale)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeTransform()
    }

    private fun toCanvas(e: MotionEvent): Pair<Float, Float> {
        val s = state!!
        return (((e.x - offX) / scale).coerceIn(0f, s.width.toFloat()) to
                ((e.y - offY) / scale).coerceIn(0f, s.height.toFloat()))
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = state ?: return false
        val (x, y) = toCanvas(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                when (s.tool) {
                    Tool.MOVE -> { panning = true; panStartX = e.x - s.panX; panStartY = e.y - s.panY }
                    Tool.BRUSH, Tool.ERASER, Tool.SMUDGE, Tool.BLUR, Tool.SHAPE -> {
                        s.snapshot(); drawing = true; lastX = x; lastY = y; downX = x; downY = y
                    }
                    Tool.FILL -> {
                        s.snapshot()
                        NativeEngine.nativeFloodFill(h(s), x.toInt(), y.toInt(), s.color, s.fillStrength, 24)
                        refresh()
                    }
                    Tool.EYEDROPPER -> {
                        val arr = IntArray(s.width * s.height)
                        NativeEngine.nativeGetPixels(h(s), arr)
                        if (x.toInt() in 0 until s.width && y.toInt() in 0 until s.height)
                            onColorPicked?.invoke(arr[y.toInt() * s.width + x.toInt()])
                    }
                    Tool.TEXT -> onTextRequested?.invoke(x, y)
                    Tool.ZOOM -> { s.zoom = (s.zoom + 0.15f).coerceIn(0.5f, 4f); computeTransform(); refresh() }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (panning) {
                    s.panX = e.x - panStartX; s.panY = e.y - panStartY
                    computeTransform(); refresh()
                } else if (drawing && s.tool != Tool.SHAPE) {
                    val pts = floatArrayOf(lastX, lastY, x, y)
                    val b = when (s.tool) { Tool.ERASER -> 5; Tool.SMUDGE -> 6; Tool.BLUR -> 7; else -> s.brush.type.code }
                    NativeEngine.nativeStroke(h(s), pts, s.color, s.brushSize, b, s.opacity, s.brush.smudge, s.brush.blur, s.stabilizer)
                    lastX = x; lastY = y; refresh()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (drawing && s.tool == Tool.SHAPE) {
                    val n = max(hypot(x - downX, y - downY).toInt() / 2, 2)
                    val pts = ArrayList<Float>()
                    for (i in 0..n) { val t = i.toFloat()/n; pts.add(downX+(x-downX)*t); pts.add(downY+(y-downY)*t) }
                    NativeEngine.nativeStroke(h(s), pts.toFloatArray(), s.color, s.brushSize,
                        s.brush.type.code, s.opacity, s.brush.smudge, s.brush.blur, s.stabilizer)
                }
                drawing = false; panning = false; refresh()
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    private fun h(s: CartoonState): Long = s.frames[s.currentFrame].handles[s.currentLayer]

    /** Import a picture into the active layer, fitted to the canvas. */
    fun importBitmap(source: Bitmap) {
        val s = state ?: return
        s.snapshot()
        val fitted = Bitmap.createScaledBitmap(source, s.width, s.height, true)
        val px = IntArray(s.width * s.height)
        fitted.getPixels(px, 0, s.width, 0, 0, s.width, s.height)
        NativeEngine.nativeSetPixels(h(s), px)
        refresh()
    }

    fun commitText(text: String, x: Float, y: Float, size: Float, color: Int) {
        val s = state ?: return
        s.snapshot()
        val arr = IntArray(s.width * s.height)
        NativeEngine.nativeGetPixels(h(s), arr)
        val bmp = Bitmap.createBitmap(arr, s.width, s.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = size }
        c.drawText(text, x, y, p)
        bmp.getPixels(arr, 0, s.width, 0, 0, s.width, s.height)
        NativeEngine.nativeSetPixels(h(s), arr)
        refresh()
    }

    /** OpenGL renderer drawing the composited frame plus a paper/checker background. */
    private class CartoonRenderer(private val view: GLCanvasView) : Renderer {
        @Volatile var dirty = true
        @Volatile var canvasRect = floatArrayOf(0f, 0f, 1f, 1f)
        private var program = 0
        private var texture = 0
        private var posHandle = 0
        private var texHandle = 0
        private var texUniform = 0
        private var rectUniform = 0
        private var modeUniform = 0
        private val quad = floatArrayOf(
            -1f, -1f, 0f, 0f, 1f, -1f, 1f, 0f, -1f, 1f, 0f, 1f,
            -1f, 1f, 0f, 1f, 1f, -1f, 1f, 0f, 1f, 1f, 1f, 1f,
        )
        private val vbo = ByteBuffer.allocateDirect(quad.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(quad); position(0)
        }

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0.17f, 0.17f, 0.18f, 1f)
            program = buildProgram(VERTEX, FRAGMENT)
            posHandle = GLES20.glGetAttribLocation(program, "aPos")
            texHandle = GLES20.glGetAttribLocation(program, "aTex")
            texUniform = GLES20.glGetUniformLocation(program, "uTex")
            rectUniform = GLES20.glGetUniformLocation(program, "uRect")
            modeUniform = GLES20.glGetUniformLocation(program, "uTransparent")
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            texture = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            GLES20.glViewport(0, 0, w, h)
            view.computeTransform()
            dirty = true
        }

        override fun onDrawFrame(gl: GL10?) {
            val s = view.state
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            if (s == null) return
            if (dirty) {
                val bmp = NativeEngine.render(
                    s.width, s.height, s.frames.getOrNull(s.currentFrame), s.layers,
                    onion(s), s.onionOpacity, android.graphics.Color.TRANSPARENT, null,
                )
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
                GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, s.width, s.height, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, texBuffer(bmp))
                bmp.recycle()
                dirty = false
            }
            GLES20.glUseProgram(program)
            vbo.position(0)
            GLES20.glVertexAttribPointer(posHandle, 2, GLES20.GL_FLOAT, false, 16, vbo)
            GLES20.glEnableVertexAttribArray(posHandle)
            vbo.position(2)
            GLES20.glVertexAttribPointer(texHandle, 2, GLES20.GL_FLOAT, false, 16, vbo)
            GLES20.glEnableVertexAttribArray(texHandle)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            GLES20.glUniform1i(texUniform, 0)
            val rectBuf = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder()).asFloatBuffer()
            rectBuf.put(rect(canvasRect, view.width, view.height)); rectBuf.position(0)
            GLES20.glUniform4fv(rectUniform, 1, rectBuf)
            GLES20.glUniform1i(modeUniform, if (s.background == BackgroundPreset.TRANSPARENT) 1 else 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        }

        private fun onion(s: CartoonState): List<Pair<com.abhiproooo.cartoon.model.Frame, Int>> {
            val out = mutableListOf<Pair<com.abhiproooo.cartoon.model.Frame, Int>>()
            fun add(i: Int, tint: Int) {
                if (i !in s.frames.indices) return
                repeat(if (i < s.currentFrame) s.onionPrevCount else s.onionNextCount) { k ->
                    val idx = if (i < s.currentFrame) i - k else i + k
                    if (idx in s.frames.indices && idx != s.currentFrame) out.add(s.frames[idx] to tint)
                }
            }
            when (s.onionMode) {
                OnionMode.OFF -> Unit
                OnionMode.PREVIOUS -> add(s.currentFrame - 1, s.onionTintPrev)
                OnionMode.NEXT -> add(s.currentFrame + 1, s.onionTintNext)
                OnionMode.BOTH -> { add(s.currentFrame - 1, s.onionTintPrev); add(s.currentFrame + 1, s.onionTintNext) }
            }
            return out
        }

        private fun texBuffer(bmp: Bitmap): ByteBuffer {
            val buf = ByteBuffer.allocateDirect(bmp.width * bmp.height * 4).order(ByteOrder.nativeOrder())
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            for (p in px) {
                buf.put(((p shr 16) and 0xff).toByte())
                buf.put(((p shr 8) and 0xff).toByte())
                buf.put((p and 0xff).toByte())
                buf.put(((p shr 24) and 0xff).toByte())
            }
            buf.position(0)
            return buf
        }

        private fun rect(r: FloatArray, w: Int, h: Int): FloatArray = floatArrayOf(
            r[0] * 2f / w - 1f, 1f - r[3] * 2f / h,
            (r[2] - r[0]) * 2f / w, (r[3] - r[1]) * 2f / h,
        )

        private fun compile(type: Int, src: String): Int {
            val sh = GLES20.glCreateShader(type)
            GLES20.glShaderSource(sh, src); GLES20.glCompileShader(sh)
            return sh
        }
        private fun buildProgram(v: String, f: String): Int {
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, v))
            GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, f))
            GLES20.glLinkProgram(p)
            return p
        }

        companion object {
            val VERTEX = """
                attribute vec2 aPos; attribute vec2 aTex; varying vec2 vTex;
                uniform vec4 uRect;
                void main(){ vTex = aTex; gl_Position = vec4(aPos.x*uRect.z+uRect.x, aPos.y*uRect.w+uRect.y, 0.0, 1.0); }
            """.trimIndent()
            val FRAGMENT = """
                precision mediump float; varying vec2 vTex;
                uniform sampler2D uTex; uniform int uTransparent;
                void main(){
                  vec4 c = texture2D(uTex, vTex);
                  if(uTransparent == 1 && c.a < 0.99){
                    float cell = mod(floor(vTex.x*24.0)+floor(vTex.y*24.0),2.0);
                    vec3 chk = mix(vec3(0.28),vec3(0.36),cell);
                    gl_FragColor = vec4(mix(chk,c.rgb,c.a),1.0);
                  } else {
                    float n = fract(sin(dot(vTex*vec2(311.7,127.1),vec2(12.9898,78.233)))*43758.5453);
                    vec3 paper = vec3(0.985,0.976,0.955)+(n-0.5)*0.018;
                    gl_FragColor = vec4(mix(paper,c.rgb,c.a),1.0);
                  }
                }
            """.trimIndent()
        }
    }
}
