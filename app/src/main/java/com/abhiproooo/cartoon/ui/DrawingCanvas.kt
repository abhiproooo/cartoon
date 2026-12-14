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
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.Tool
import kotlin.math.max
import kotlin.math.min

/** The drawing surface: captures touch, asks C++ to rasterise strokes, composites and draws. */
class DrawingCanvas @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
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
    private var drawing = false

    fun refresh() {
        val s = state ?: return
        bitmap = NativeEngine.render(
            s.width, s.height,
            s.frames.getOrNull(s.currentFrame),
            s.layers,
            onionFrames(s),
            s.onionOpacity,
            s.backgroundColor(),
            bitmap,
        )
        invalidate()
    }

    private fun onionFrames(s: CartoonState): List<com.abhiproooo.cartoon.model.Frame> {
        val result = mutableListOf<com.abhiproooo.cartoon.model.Frame>()
        when (s.onionMode) {
            OnionMode.OFF -> Unit
            OnionMode.PREVIOUS -> s.frames.getOrNull(s.currentFrame - 1)?.let { result.add(it) }
            OnionMode.NEXT -> s.frames.getOrNull(s.currentFrame + 1)?.let { result.add(it) }
            OnionMode.BOTH -> {
                s.frames.getOrNull(s.currentFrame - 1)?.let { result.add(it) }
                s.frames.getOrNull(s.currentFrame + 1)?.let { result.add(it) }
            }
        }
        return result
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeTransform(w, h)
    }

    private fun computeTransform(w: Int, h: Int) {
        val s = state ?: return
        scale = min(w.toFloat() / s.width, h.toFloat() / s.height)
        offX = (w - s.width * scale) / 2f
        offY = (h - s.height * scale) / 2f
    }

    private fun toCanvas(e: MotionEvent): Pair<Float, Float> {
        val s = state!!
        val x = ((e.x - offX) / scale).coerceIn(0f, s.width.toFloat())
        val y = ((e.y - offY) / scale).coerceIn(0f, s.height.toFloat())
        return x to y
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = bitmap ?: return
        val s = state ?: return
        if (scale == 1f && offX == 0f && offY == 0f) computeTransform(width, height)

        // checkerboard for transparent backgrounds
        if (s.backgroundStyle == com.abhiproooo.cartoon.model.BackgroundStyle.TRANSPARENT) {
            val p = Paint()
            val cell = 24f
            for (yy in 0 until height step cell.toInt()) {
                for (xx in 0 until width step cell.toInt()) {
                    p.color = if (((xx / cell.toInt()) + (yy / cell.toInt())) % 2 == 0)
                        Color.rgb(60, 60, 68) else Color.rgb(48, 48, 55)
                    canvas.drawRect(xx.toFloat(), yy.toFloat(), xx + cell, yy + cell, p)
                }
            }
        }

        canvas.save()
        canvas.translate(offX, offY)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bmp, 0f, 0f, null)
        canvas.restore()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val s = state ?: return false
        val (x, y) = toCanvas(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                when (s.tool) {
                    Tool.BRUSH, Tool.ERASER, Tool.SMUDGE, Tool.BLUR -> {
                        s.snapshot()
                        drawing = true
                        lastX = x; lastY = y
                    }
                    Tool.FILL -> {
                        s.snapshot()
                        NativeEngine.nativeFloodFill(
                            activeHandle(s), x.toInt(), y.toInt(), s.color,
                            s.opacity, 24,
                        )
                        refresh()
                    }
                    Tool.EYEDROPPER -> {
                        val px = IntArray(1)
                        val h = activeHandle(s)
                        val arr = IntArray(s.width * s.height)
                        NativeEngine.nativeGetPixels(h, arr)
                        if (x.toInt() in 0 until s.width && y.toInt() in 0 until s.height) {
                            px[0] = arr[y.toInt() * s.width + x.toInt()]
                            onColorPicked?.invoke(px[0])
                        }
                    }
                    Tool.TEXT -> onTextRequested?.invoke(x, y)
                    Tool.MOVE, Tool.ZOOM -> Unit
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (drawing) {
                    val pts = floatArrayOf(lastX, lastY, x, y)
                    val brush = when (s.tool) {
                        Tool.ERASER -> 5
                        Tool.SMUDGE -> 6
                        Tool.BLUR -> 7
                        else -> s.brush.type.code
                    }
                    NativeEngine.nativeStroke(
                        activeHandle(s), pts, s.color, s.brushSize,
                        brush, s.opacity, s.brush.smudge, s.brush.blur, s.stabilizer,
                    )
                    lastX = x; lastY = y
                    refresh()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                drawing = false
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    private fun activeHandle(s: CartoonState): Long =
        s.frames[s.currentFrame].handles[s.currentLayer]

    /** Draw text into the active layer through an offscreen bitmap. */
    fun commitText(text: String, x: Float, y: Float, size: Float, color: Int) {
        val s = state ?: return
        s.snapshot()
        val arr = IntArray(s.width * s.height)
        NativeEngine.nativeGetPixels(activeHandle(s), arr)
        val bmp = Bitmap.createBitmap(arr, s.width, s.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
        }
        c.drawText(text, x, y, p)
        bmp.getPixels(arr, 0, s.width, 0, 0, s.width, s.height)
        NativeEngine.nativeSetPixels(activeHandle(s), arr)
        refresh()
    }
}
