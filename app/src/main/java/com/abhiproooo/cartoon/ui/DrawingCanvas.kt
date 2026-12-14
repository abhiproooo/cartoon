package com.abhiproooo.cartoon.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.abhiproooo.cartoon.engine.CartoonState
import com.abhiproooo.cartoon.engine.NativeEngine
import com.abhiproooo.cartoon.model.BackgroundPreset
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.Tool
import kotlin.math.max
import kotlin.math.min

/** The drawing surface: touch → C++ stroke rasterisation → composite → draw. */
class DrawingCanvas @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : View(context, attrs) {

    var state: CartoonState? = null
    var onColorPicked: ((Int) -> Unit)? = null
    var onTextRequested: ((Float, Float) -> Unit)? = null

    private var bitmap: Bitmap? = null
    private var scale = 1f
    private var offX = 0f
    private var offY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var drawing = false
    private var panning = false
    private var panStartX = 0f
    private var panStartY = 0f

    fun refresh() {
        val s = state ?: return
        bitmap = NativeEngine.render(
            s.width, s.height,
            s.frames.getOrNull(s.currentFrame),
            s.layers,
            onionFrames(s),
            s.onionOpacity,
            s.backgroundArgb(),
            bitmap,
        )
        invalidate()
    }

    private fun onionFrames(s: CartoonState): List<Pair<com.abhiproooo.cartoon.model.Frame, Int>> {
        val out = mutableListOf<Pair<com.abhiproooo.cartoon.model.Frame, Int>>()
        fun add(index: Int, tint: Int) {
            if (index !in s.frames.indices) return
            repeat(if (index < s.currentFrame) s.onionPrevCount else s.onionNextCount) { k ->
                val i = if (index < s.currentFrame) index - k else index + k
                if (i in s.frames.indices && i != s.currentFrame) out.add(s.frames[i] to tint)
            }
        }
        when (s.onionMode) {
            OnionMode.OFF -> Unit
            OnionMode.PREVIOUS -> add(s.currentFrame - 1, s.onionTintPrev)
            OnionMode.NEXT -> add(s.currentFrame + 1, s.onionTintNext)
            OnionMode.BOTH -> {
                add(s.currentFrame - 1, s.onionTintPrev)
                add(s.currentFrame + 1, s.onionTintNext)
            }
        }
        return out
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeTransform()
    }

    private fun computeTransform() {
        val s = state ?: return
        val base = min(width.toFloat() / s.width, height.toFloat() / s.height)
        scale = base * s.zoom
        offX = (width - s.width * scale) / 2f + s.panX
        offY = (height - s.height * scale) / 2f + s.panY
    }

    private fun toCanvas(e: MotionEvent): Pair<Float, Float> {
        val s = state!!
        val x = ((e.x - offX) / scale).coerceIn(0f, s.width.toFloat())
        val y = ((e.y - offY) / scale).coerceIn(0f, s.height.toFloat())
        return x to y
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = state ?: return
        if (scale == 1f && offX == 0f && offY == 0f) computeTransform()

        if (s.background == BackgroundPreset.TRANSPARENT || s.backgroundColor == Color.TRANSPARENT) {
            val p = Paint()
            val cell = 24
            for (yy in 0 until height step cell) {
                for (xx in 0 until width step cell) {
                    p.color = if (((xx / cell) + (yy / cell)) % 2 == 0)
                        Color.rgb(58, 58, 66) else Color.rgb(46, 46, 53)
                    canvas.drawRect(xx.toFloat(), yy.toFloat(), xx + cell.toFloat(), yy + cell.toFloat(), p)
                }
            }
        }

        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(scale, scale)
        bitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }

        // grid guide
        if (s.showGrid) {
            val p = Paint().apply {
                color = Color.argb((s.gridOpacity * 255).toInt(), 120, 120, 160)
                strokeWidth = 1f / scale
            }
            val step = s.width / 8
            for (i in 0..8) {
                canvas.drawLine(i * step.toFloat(), 0f, i * step.toFloat(), s.height.toFloat(), p)
                canvas.drawLine(0f, i * step.toFloat(), s.width.toFloat(), i * step.toFloat(), p)
            }
        }
        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = state ?: return false
        val (x, y) = toCanvas(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                when (s.tool) {
                    Tool.MOVE -> {
                        panning = true
                        panStartX = e.x - s.panX
                        panStartY = e.y - s.panY
                    }
                    Tool.BRUSH, Tool.ERASER, Tool.SMUDGE, Tool.BLUR, Tool.SHAPE -> {
                        s.snapshot()
                        drawing = true
                        lastX = x; lastY = y
                        downX = x; downY = y
                    }
                    Tool.FILL -> {
                        s.snapshot()
                        NativeEngine.nativeFloodFill(handle(s), x.toInt(), y.toInt(), s.color, s.fillStrength, 24)
                        refresh()
                    }
                    Tool.EYEDROPPER -> {
                        val arr = IntArray(s.width * s.height)
                        NativeEngine.nativeGetPixels(handle(s), arr)
                        if (x.toInt() in 0 until s.width && y.toInt() in 0 until s.height)
                            onColorPicked?.invoke(arr[y.toInt() * s.width + x.toInt()])
                    }
                    Tool.TEXT -> onTextRequested?.invoke(x, y)
                    Tool.ZOOM -> {
                        s.zoom = (s.zoom + 0.15f).coerceIn(0.5f, 4f)
                        computeTransform(); refresh()
                    }
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (panning) {
                    s.panX = e.x - panStartX
                    s.panY = e.y - panStartY
                    computeTransform(); invalidate()
                } else if (drawing && s.tool != Tool.SHAPE) {
                    val pts = floatArrayOf(lastX, lastY, x, y)
                    val brush = when (s.tool) {
                        Tool.ERASER -> 5
                        Tool.SMUDGE -> 6
                        Tool.BLUR -> 7
                        else -> s.brush.type.code
                    }
                    NativeEngine.nativeStroke(
                        handle(s), pts, s.color, s.brushSize, brush,
                        s.opacity, s.brush.smudge, s.brush.blur, s.stabilizer,
                    )
                    lastX = x; lastY = y
                    refresh()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (drawing && s.tool == Tool.SHAPE) drawShape(s, downX, downY, x, y)
                drawing = false; panning = false
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    private fun drawShape(s: CartoonState, x0: Float, y0: Float, x1: Float, y1: Float) {
        val pts = ArrayList<Float>()
        val steps = max((kotlin.math.hypot(x1 - x0, y1 - y0) / 2).toInt(), 2)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            // straight line shape tool
            pts.add(x0 + (x1 - x0) * t)
            pts.add(y0 + (y1 - y0) * t)
        }
        NativeEngine.nativeStroke(
            handle(s), pts.toFloatArray(), s.color, s.brushSize,
            s.brush.type.code, s.opacity, s.brush.smudge, s.brush.blur, s.stabilizer,
        )
        refresh()
    }

    private fun handle(s: CartoonState): Long = s.frames[s.currentFrame].handles[s.currentLayer]

    fun commitText(text: String, x: Float, y: Float, size: Float, color: Int) {
        val s = state ?: return
        s.snapshot()
        val arr = IntArray(s.width * s.height)
        NativeEngine.nativeGetPixels(handle(s), arr)
        val bmp = Bitmap.createBitmap(arr, s.width, s.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = size }
        c.drawText(text, x, y, p)
        bmp.getPixels(arr, 0, s.width, 0, 0, s.width, s.height)
        NativeEngine.nativeSetPixels(handle(s), arr)
        refresh()
    }
}
