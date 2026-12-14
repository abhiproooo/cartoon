package com.abhiproooo.cartoon.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.abhiproooo.cartoon.model.Frame
import com.abhiproooo.cartoon.model.LayerInfo

/** Thin wrapper around the C++ raster engine (the heavy lifting). */
object NativeEngine {

    init {
        System.loadLibrary("cartoon")
    }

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
    external fun nativeComposite(
        handles: LongArray, opacities: FloatArray, out: IntArray, bgColor: Int,
    )
    external fun nativeWidth(handle: Long): Int
    external fun nativeHeight(handle: Long): Int

    /** Composite the given frames/layers into a bitmap for display. */
    fun render(
        width: Int,
        height: Int,
        current: Frame?,
        layers: List<LayerInfo>,
        onion: List<Frame>,
        onionOpacity: Float,
        bgColor: Int,
        recycled: Bitmap?,
    ): Bitmap {
        val out = IntArray(width * height)
        val handles = ArrayList<Long>()
        val ops = ArrayList<Float>()
        val temp = ArrayList<Long>()

        // Onion-skin frames underneath, tinted so they read as "ghost" frames.
        for (frame in onion) {
            for (i in layers.indices) {
                val layer = layers[i]
                if (!layer.visible) continue
                val h = nativeCreateLayer(width, height)
                nativeSetPixels(h, IntArray(width * height).also { nativeGetPixels(frame.handles[i], it) })
                nativeTint(h, Color.MAGENTA, 0.35f)
                temp.add(h)
                handles.add(h)
                ops.add(onionOpacity * layer.opacity)
            }
        }

        // Current frame on top.
        if (current != null) {
            for (i in layers.indices) {
                val layer = layers[i]
                if (!layer.visible) continue
                handles.add(current.handles[i])
                ops.add(layer.opacity)
            }
        }

        if (handles.isNotEmpty()) {
            nativeComposite(
                handles.toLongArray(),
                ops.toFloatArray(),
                out,
                bgColor,
            )
        } else {
            java.util.Arrays.fill(out, bgColor)
        }

        for (h in temp) nativeDestroyLayer(h)

        val bitmap = if (recycled != null && recycled.width == width && recycled.height == height &&
            !recycled.isRecycled
        ) recycled else Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(out, 0, width, 0, 0, width, height)
        return bitmap
    }
}
