package com.abhiproooo.cartoon.engine

import android.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.abhiproooo.cartoon.model.AudioTrack
import com.abhiproooo.cartoon.model.BackgroundPreset
import com.abhiproooo.cartoon.model.Brush
import com.abhiproooo.cartoon.model.BrushLibrary
import com.abhiproooo.cartoon.model.BrushType
import com.abhiproooo.cartoon.model.ColorMode
import com.abhiproooo.cartoon.model.ExportFormat
import com.abhiproooo.cartoon.model.Frame
import com.abhiproooo.cartoon.model.LayerInfo
import com.abhiproooo.cartoon.model.OnionMode
import com.abhiproooo.cartoon.model.TextItem
import com.abhiproooo.cartoon.model.Tool

/** All editable project state, observed directly by Compose. */
class CartoonState(width: Int = 720, height: Int = 720) {
    var width by mutableIntStateOf(width)
    var height by mutableIntStateOf(height)
    var projectName by mutableStateOf("My Cartoon")

    val layers = mutableStateListOf<LayerInfo>()
    val frames = mutableStateListOf<Frame>()
    val audioTracks = mutableStateListOf<AudioTrack>()
    val textItems = mutableStateListOf<TextItem>()

    var currentFrame by mutableIntStateOf(0)
    var currentLayer by mutableIntStateOf(0)

    var tool by mutableStateOf(Tool.BRUSH)
    var brush by mutableStateOf<Brush>(BrushLibrary.brushes[0])
    var color by mutableIntStateOf(Color.BLACK)
    var secondaryColor by mutableIntStateOf(Color.WHITE)
    var brushSize by mutableFloatStateOf(brush.size)
    var opacity by mutableFloatStateOf(brush.opacity)
    var stabilizer by mutableFloatStateOf(brush.stabilizer)
    var fillStrength by mutableFloatStateOf(1f)

    var onionMode by mutableStateOf(OnionMode.OFF)
    var onionOpacity by mutableFloatStateOf(0.35f)
    var onionPrevCount by mutableIntStateOf(1)
    var onionNextCount by mutableIntStateOf(1)
    var onionTintPrev by mutableIntStateOf(0xFFFF5555.toInt()) // red-ish ghost
    var onionTintNext by mutableIntStateOf(0xFF5555FF.toInt()) // blue-ish ghost

    var background by mutableStateOf(BackgroundPreset.WHITE)
    var backgroundColor by mutableIntStateOf(-1)
    var colorMode by mutableStateOf(ColorMode.WHEEL)
    var exportFormat by mutableStateOf(ExportFormat.GIF)

    var fps by mutableIntStateOf(12)
    var playing by mutableStateOf(false)
    var showGrid by mutableStateOf(false)
    var gridOpacity by mutableFloatStateOf(0.35f)
    var showFrameHandles by mutableStateOf(true)
    var zoom by mutableFloatStateOf(1f)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)

    private val undoStack = ArrayDeque<IntArray>()
    private val redoStack = ArrayDeque<IntArray>()

    init {
        layers.add(LayerInfo(1, "Layer 1"))
        frames.add(Frame(1, MutableList(layers.size) { NativeEngine.nativeCreateLayer(width, height) }))
    }

    private fun handle(frame: Int = currentFrame, layer: Int = currentLayer): Long =
        frames[frame].handles[layer]

    fun activePixels(): IntArray {
        val a = IntArray(width * height)
        NativeEngine.nativeGetPixels(handle(), a)
        return a
    }

    fun pixelsOf(frame: Int, layer: Int): IntArray {
        val a = IntArray(width * height)
        NativeEngine.nativeGetPixels(handle(frame, layer), a)
        return a
    }

    fun snapshot() {
        undoStack.addLast(activePixels())
        if (undoStack.size > 24) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(activePixels())
        NativeEngine.nativeSetPixels(handle(), undoStack.removeLast())
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(activePixels())
        NativeEngine.nativeSetPixels(handle(), redoStack.removeLast())
    }

    fun chooseBrush(b: Brush) {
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

    fun chooseTool(t: Tool) {
        tool = t
        brush = when (t) {
            Tool.ERASER -> BrushLibrary.brushes[6]
            Tool.SMUDGE -> BrushLibrary.brushes[8]
            Tool.BLUR -> BrushLibrary.brushes[9]
            else -> brush
        }
    }

    // ---------- frames ----------

    fun addFrame(after: Boolean = true) {
        val index = if (after) currentFrame + 1 else currentFrame
        frames.add(index, Frame(System.nanoTime(), MutableList(layers.size) {
            NativeEngine.nativeCreateLayer(width, height)
        }))
        currentFrame = index
    }

    fun deleteFrame() {
        if (frames.size <= 1) return
        frames.removeAt(currentFrame).handles.forEach(NativeEngine::nativeDestroyLayer)
        if (currentFrame >= frames.size) currentFrame = frames.size - 1
    }

    fun copyFrame(): IntArray = activePixels()

    fun pasteFrame(after: Boolean = true, pixels: IntArray? = null) {
        val src = pixels ?: copyFrame()
        addFrame(after)
        NativeEngine.nativeSetPixels(handle(), src)
    }

    fun pasteIntoFrame(pixels: IntArray) = NativeEngine.nativeSetPixels(handle(), pixels)

    fun cloneLastFrame() {
        val src = pixelsOf(frames.lastIndex, currentLayer)
        addFrame(true)
        NativeEngine.nativeSetPixels(handle(), src)
    }

    fun selectFrame(i: Int) { if (i in frames.indices) currentFrame = i }

    fun setFrameHold(i: Int, hold: Int) {
        if (i in frames.indices) frames[i] = frames[i].copy(hold = hold.coerceIn(1, 60))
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
        NativeEngine.nativeClearLayer(handle())
    }

    fun toggleVisibility(i: Int) { layers[i] = layers[i].copy(visible = !layers[i].visible) }
    fun toggleLock(i: Int) { layers[i] = layers[i].copy(locked = !layers[i].locked) }
    fun setLayerOpacity(i: Int, v: Float) { layers[i] = layers[i].copy(opacity = v) }

    fun mergeDown() {
        if (currentLayer <= 0) return
        snapshot()
        NativeEngine.nativeMergeDown(handle(currentFrame, currentLayer - 1), handle(), 1f)
        deleteLayer(currentLayer)
        currentLayer--
    }

    fun applyGlow(color: Int, size: Float, hardness: Float) {
        snapshot()
        NativeEngine.nativeGlow(handle(), color, size, hardness, 0.8f)
    }

    fun applyPixelate(size: Float) {
        snapshot()
        NativeEngine.nativePixelate(handle(), size)
    }

    fun flipCurrent(horizontal: Boolean) {
        snapshot()
        NativeEngine.nativeFlip(handle(), horizontal)
    }

    fun scaleCanvas(nw: Int, nh: Int) {
        if (nw < 16 || nh < 16 || nw > 4096 || nh > 4096) return
        frames.forEach { frame ->
            frame.handles.indices.forEach { i ->
                val scaled = NativeEngine.nativeScaled(frame.handles[i], nw, nh)
                NativeEngine.nativeDestroyLayer(frame.handles[i])
                frame.handles[i] = scaled
            }
        }
        width = nw; height = nh
    }

    fun backgroundArgb(): Int =
        if (backgroundColor != -1) backgroundColor else background.color()

    // ---------- text & audio ----------

    fun addText(text: String, x: Float, y: Float, size: Float, color: Int) {
        textItems.add(TextItem(System.nanoTime(), text, x, y, size, color))
    }

    fun removeText(id: Long) { textItems.removeAll { it.id == id } }

    fun addAudio(name: String, start: Int, duration: Int, path: String? = null) {
        audioTracks.add(AudioTrack(System.nanoTime(), name, start, duration, path = path))
    }

    fun removeAudio(id: Long) { audioTracks.removeAll { it.id == id } }
}
