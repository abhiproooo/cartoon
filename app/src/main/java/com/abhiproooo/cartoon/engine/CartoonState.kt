package com.abhiproooo.cartoon.engine

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhiproooo.cartoon.model.BackgroundStyle
import com.abhiproooo.cartoon.model.Brush
import com.abhiproooo.cartoon.model.BrushLibrary
import com.abhiproooo.cartoon.model.BrushType
import com.abhiproooo.cartoon.model.Frame
import com.abhiproooo.cartoon.model.LayerInfo
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.Tool

/** All editable project state, observed directly by Compose. */
class CartoonState(
    width: Int = 720,
    height: Int = 720,
) {
    var width by mutableIntStateOf(width)
    var height by mutableIntStateOf(height)
    var projectName by mutableStateOf("My Cartoon")

    val layers = mutableStateListOf<LayerInfo>()
    val frames = mutableStateListOf<Frame>()

    var currentFrame by mutableIntStateOf(0)
    var currentLayer by mutableIntStateOf(0)

    var tool by mutableStateOf(Tool.BRUSH)
    var brush by mutableStateOf<Brush>(BrushLibrary.brushes[0])
    var color by mutableIntStateOf(Color.BLACK)
    var brushSize by mutableFloatStateOf(brush.size)
    var opacity by mutableFloatStateOf(brush.opacity)
    var stabilizer by mutableFloatStateOf(brush.stabilizer)

    var onionMode by mutableStateOf(OnionMode.OFF)
    var onionOpacity by mutableFloatStateOf(0.35f)
    var backgroundStyle by mutableStateOf(BackgroundStyle.WHITE)
    var fps by mutableIntStateOf(12)
    var gridEnabled by mutableStateOf(false)
    var playing by mutableStateOf(false)

    // Undo / redo snapshots of the active layer.
    private val undoStack = ArrayDeque<IntArray>()
    private val redoStack = ArrayDeque<IntArray>()

    init {
        layers.add(LayerInfo(1, "Layer 1"))
        frames.add(Frame(1, MutableList(layers.size) { NativeEngine.nativeCreateLayer(width, height) }))
    }

    private fun activeHandle(index: Int = currentFrame): Long =
        frames[index].handles[currentLayer]

    fun activePixels(): IntArray {
        val arr = IntArray(width * height)
        NativeEngine.nativeGetPixels(activeHandle(), arr)
        return arr
    }

    fun snapshot() {
        undoStack.addLast(activePixels())
        if (undoStack.size > 24) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo() {
        val active = activeHandle()
        if (undoStack.isEmpty()) return
        redoStack.addLast(activePixels())
        NativeEngine.nativeSetPixels(active, undoStack.removeLast())
    }

    fun redo() {
        val active = activeHandle()
        if (redoStack.isEmpty()) return
        undoStack.addLast(activePixels())
        NativeEngine.nativeSetPixels(active, redoStack.removeLast())
    }

    fun setBrush(b: Brush) {
        brush = b
        tool = when (b.type) {
            BrushType.ERASER -> Tool.ERASER
            BrushType.SMUDGE -> Tool.SMUDGE
            BrushType.BLUR -> Tool.BLUR
            else -> Tool.BRUSH
        }
        brushSize = b.size
        opacity = b.opacity
        stabilizer = b.stabilizer
    }

    fun setTool(t: Tool) {
        tool = t
        brush = when (t) {
            Tool.ERASER -> BrushLibrary.brushes[6]
            Tool.SMUDGE -> BrushLibrary.brushes[7]
            Tool.BLUR -> BrushLibrary.brushes[8]
            else -> brush
        }
    }

    // ---------- frames ----------

    fun addFrame(after: Boolean = true) {
        val index = if (after) currentFrame + 1 else currentFrame
        val handles = MutableList(layers.size) { NativeEngine.nativeCreateLayer(width, height) }
        frames.add(index, Frame(System.nanoTime(), handles))
        currentFrame = index
    }

    fun deleteFrame() {
        if (frames.size <= 1) return
        val f = frames.removeAt(currentFrame)
        f.handles.forEach(NativeEngine::nativeDestroyLayer)
        if (currentFrame >= frames.size) currentFrame = frames.size - 1
    }

    fun copyFrame(): IntArray {
        val arr = IntArray(width * height)
        NativeEngine.nativeGetPixels(activeHandle(), arr)
        return arr
    }

    fun pasteFrame(after: Boolean = true, pixels: IntArray? = null) {
        val src = pixels ?: copyFrame()
        addFrame(after)
        NativeEngine.nativeSetPixels(activeHandle(), src)
    }

    fun cloneLastFrame() {
        val last = frames.lastIndex
        val arr = IntArray(width * height)
        NativeEngine.nativeGetPixels(frames[last].handles[currentLayer], arr)
        addFrame(true)
        NativeEngine.nativeSetPixels(activeHandle(), arr)
    }

    fun selectFrame(index: Int) {
        if (index in frames.indices) currentFrame = index
    }

    // ---------- layers ----------

    fun addLayer() {
        val id = (layers.maxOfOrNull { it.id } ?: 0) + 1
        layers.add(LayerInfo(id, "Layer ${layers.size + 1}"))
        frames.forEach { it.handles.add(NativeEngine.nativeCreateLayer(width, height)) }
        currentLayer = layers.lastIndex
    }

    fun deleteLayer(index: Int) {
        if (layers.size <= 1) return
        layers.removeAt(index)
        frames.forEach { NativeEngine.nativeDestroyLayer(it.handles.removeAt(index)) }
        if (currentLayer >= layers.size) currentLayer = layers.size - 1
    }

    fun clearLayer() {
        snapshot()
        NativeEngine.nativeClearLayer(activeHandle())
    }

    fun toggleLayerVisibility(index: Int) {
        val l = layers[index]
        layers[index] = l.copy(visible = !l.visible)
    }

    fun toggleLayerLock(index: Int) {
        val l = layers[index]
        layers[index] = l.copy(locked = !l.locked)
    }

    fun backgroundColor(): Int = when (backgroundStyle) {
        BackgroundStyle.BLACK, BackgroundStyle.TRANSPARENT -> Color.TRANSPARENT
        BackgroundStyle.GRID -> Color.WHITE
        BackgroundStyle.PAPER -> Color.rgb(250, 247, 240)
        BackgroundStyle.WHITE -> Color.WHITE
    }
}
