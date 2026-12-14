package com.abhiproooo.cartoon.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.abhiproooo.cartoon.model.Frame
import com.abhiproooo.cartoon.model.LayerInfo

/** Thin wrapper around the C++ raster engine (the heavy lifting). */
object NativeEngine {

    init { System.loadLibrary("cartoon") }

    external fun nativeCreateLayer(w: Int, h: Int): Long
    external fun nativeDestroyLayer(handle: Long)
    external fun nativeClearLayer(handle: Long)
    external fun nativeStroke(
        handle: Long, points: FloatArray, color: Int, size: Float,
        brush: Int, opacity: Float, smudge: Float, blur: Float, stabilizer: Float,
    )
    external fun nativeFloodFill(handle: Long, x: Int, y: Int, color: Int, strength: Float, tolerance: Int)
    external fun nativeGetPixels(handle: Long, out: IntArray)
    external fun nativeSetPixels(handle: Long, pixels: IntArray)
    external fun nativeTint(handle: Long, color: Int, amount: Float)
    external fun nativeComposite(handles: LongArray, opacities: FloatArray, out: IntArray, bgColor: Int)
    external fun nativeWidth(handle: Long): Int
    external fun nativeHeight(handle: Long): Int
    external fun nativeMergeDown(dst: Long, src: Long, opacity: Float)
    external fun nativeGlow(handle: Long, color: Int, size: Float, hardness: Float, alpha: Float)
    external fun nativePixelate(handle: Long, size: Float)
    external fun nativeScaled(handle: Long, w: Int, h: Int): Long
    external fun nativeFlip(handle: Long, horizontal: Boolean)

    /** Composite frames into a bitmap. Onion frames are tinted ghosts underneath. */
    fun render(
        width: Int, height: Int,
        current: Frame?,
        layers: List<LayerInfo>,
        onion: List<Pair<Frame, Int>>, // frame + tint colour
        onionOpacity: Float,
        bgColor: Int,
        recycled: Bitmap?,
    ): Bitmap {
        val out = IntArray(width * height)
        val handles = ArrayList<Long>()
        val ops = ArrayList<Float>()
        val temp = ArrayList<Long>()

        for ((frame, tint) in onion) {
            for (i in layers.indices) {
                if (!layers[i].visible) continue
                val h = nativeCreateLayer(width, height)
                val px = IntArray(width * height)
                nativeGetPixels(frame.handles[i], px)
                nativeSetPixels(h, px)
                nativeTint(h, tint, 0.4f)
                temp.add(h)
                handles.add(h)
                ops.add(onionOpacity * layers[i].opacity)
            }
        }

        if (current != null) {
            for (i in layers.indices) {
                if (!layers[i].visible) continue
                handles.add(current.handles[i])
                ops.add(layers[i].opacity)
            }
        }

        if (handles.isNotEmpty()) {
            nativeComposite(handles.toLongArray(), ops.toFloatArray(), out, bgColor)
        } else {
            java.util.Arrays.fill(out, bgColor)
        }

        temp.forEach(::nativeDestroyLayer)

        val bitmap = if (recycled != null && recycled.width == width && recycled.height == height &&
            !recycled.isRecycled
        ) recycled else Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(out, 0, width, 0, 0, width, height)
        return bitmap
    }

    /** Flat PNG bitmap of one frame (for export / thumbnails). */
    fun frameBitmap(width: Int, height: Int, frame: Frame, layers: List<LayerInfo>, bg: Int): Bitmap =
        render(width, height, frame, layers, emptyList(), 0f, bg, null)
}
