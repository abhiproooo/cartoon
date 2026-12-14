package com.abhiproooo.cartoon.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.view.Surface
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Exports the animation in every supported format. */
object Exporter {

    fun exportGif(frames: List<Bitmap>, delayCs: Int): ByteArray {
        if (frames.isEmpty()) return ByteArray(0)
        val w = frames[0].width; val h = frames[0].height
        val bytes = ByteArrayOutputStream()
        bytes.write("GIF89a".toByteArray())
        writeShort(bytes, w); writeShort(bytes, h)
        bytes.write(0xF7); bytes.write(0); bytes.write(0)
        val levels = intArrayOf(0, 51, 102, 153, 204, 255)
        for (r in levels) for (g in levels) for (b in levels) {
            bytes.write(r); bytes.write(g); bytes.write(b)
        }
        repeat(256 - 216) { bytes.write(0) }
        bytes.write(0x21); bytes.write(0xFF); bytes.write(11)
        bytes.write("NETSCAPE2.0".toByteArray())
        bytes.write(3); bytes.write(1); writeShort(bytes, 0); bytes.write(0)

        for (bmp in frames) {
            bytes.write(0x21); bytes.write(0xF9); bytes.write(4)
            bytes.write(0x04); writeShort(bytes, delayCs); bytes.write(0); bytes.write(0)
            bytes.write(0x2C)
            writeShort(bytes, 0); writeShort(bytes, 0)
            writeShort(bytes, w); writeShort(bytes, h)
            bytes.write(0)
            val indices = ByteArray(w * h)
            val buf = IntArray(w * h)
            bmp.getPixels(buf, 0, w, 0, 0, w, h)
            for (i in buf.indices) {
                val r = (buf[i] shr 16) and 0xff
                val g = (buf[i] shr 8) and 0xff
                val b = buf[i] and 0xff
                val ri = ((r + 25) / 51).coerceIn(0, 5)
                val gi = ((g + 25) / 51).coerceIn(0, 5)
                val bi = ((b + 25) / 51).coerceIn(0, 5)
                indices[i] = (ri * 36 + gi * 6 + bi).toByte()
            }
            bytes.write(8)
            val compressed = Lzw().compress(indices, 8)
            var pos = 0
            while (pos < compressed.size) {
                val len = minOf(255, compressed.size - pos)
                bytes.write(len); bytes.write(compressed, pos, len); pos += len
            }
            bytes.write(0)
        }
        bytes.write(0x3B)
        return bytes.toByteArray()
    }

    fun exportPngSequence(frames: List<Bitmap>, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            frames.forEachIndexed { i, bmp ->
                zip.putNextEntry(ZipEntry("frame_${String.format("%04d", i)}.png"))
                bmp.compress(Bitmap.CompressFormat.PNG, 100, zip)
                zip.closeEntry()
            }
        }
    }

    fun exportSpriteSheet(frames: List<Bitmap>, columns: Int): Bitmap {
        if (frames.isEmpty()) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val w = frames[0].width; val h = frames[0].height
        val cols = columns.coerceIn(1, frames.size)
        val rows = (frames.size + cols - 1) / cols
        val sheet = Bitmap.createBitmap(w * cols, h * rows, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        frames.forEachIndexed { i, bmp ->
            c.drawBitmap(bmp, (i % cols) * w.toFloat(), (i / cols) * h.toFloat(), null)
        }
        return sheet
    }

    fun exportMp4(frames: List<Bitmap>, fps: Int, path: String) {
        if (frames.isEmpty()) return
        var w = frames[0].width; var h = frames[0].height
        if (w % 2 != 0) w--
        if (h % 2 != 0) h--
        val mime = MediaFormat.MIMETYPE_VIDEO_AVC
        val codec = MediaCodec.createEncoderByType(mime)
        val format = MediaFormat.createVideoFormat(mime, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, w * h * 3 * fps)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        val muxer = MediaMuxer(path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val info = MediaCodec.BufferInfo()
        var track = -1
        var started = false

        fun drain(end: Boolean) {
            while (true) {
                when (val idx = codec.dequeueOutputBuffer(info, if (end) 10_000L else 0L)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(codec.outputFormat)
                        muxer.start(); started = true
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> if (!end) return
                    else -> {
                        if (idx >= 0) {
                            if (started && info.size > 0) {
                                val buf: ByteBuffer = codec.getOutputBuffer(idx) ?: return
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                muxer.writeSampleData(track, buf, info)
                            }
                            codec.releaseOutputBuffer(idx, false)
                        }
                    }
                }
            }
        }

        val frameInterval = 1_000_000L / fps.coerceAtLeast(1)
        frames.forEachIndexed { i, bmp ->
            val canvas: Canvas? = surface.lockCanvas(null)
            if (canvas != null) {
                canvas.drawBitmap(bmp, 0f, 0f, null)
                surface.unlockCanvasAndPost(canvas)
            }
            info.presentationTimeUs = i * frameInterval
            drain(false)
        }
        codec.signalEndOfInputStream()
        drain(true)
        if (started) { muxer.stop() }
        muxer.release()
        codec.stop(); codec.release(); surface.release()
    }

    private fun writeShort(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xff); out.write((v shr 8) and 0xff)
    }

    private class Lzw {
        private val out = ByteArrayOutputStream()
        private var bitBuf = 0; private var bitCount = 0
        private fun writeCode(code: Int, size: Int) {
            bitBuf = bitBuf or (code shl bitCount); bitCount += size
            while (bitCount >= 8) { out.write(bitBuf and 0xff); bitBuf = bitBuf shr 8; bitCount -= 8 }
        }
        fun compress(data: ByteArray, minCodeSize: Int): ByteArray {
            val clear = 1 shl minCodeSize; val end = clear + 1
            var size = minCodeSize + 1; var next = end + 1
            val dict = HashMap<Int, Int>()
            fun emitClear() { dict.clear(); next = end + 1; size = minCodeSize + 1; writeCode(clear, size) }
            emitClear()
            var prefix = data[0].toInt() and 0xff
            for (i in 1 until data.size) {
                val c = data[i].toInt() and 0xff
                val key = (prefix shl 8) or c
                val code = dict[key]
                if (code != null) prefix = code
                else {
                    writeCode(prefix, size)
                    if (next < 4096) {
                        dict[key] = next
                        if (next >= (1 shl size) && size < 12) size++
                        next++
                    } else emitClear()
                    prefix = c
                }
            }
            writeCode(prefix, size); writeCode(end, size)
            if (bitCount > 0) out.write(bitBuf and 0xff)
            return out.toByteArray()
        }
    }
}
