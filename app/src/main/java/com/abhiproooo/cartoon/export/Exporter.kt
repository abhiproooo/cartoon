package com.abhiproooo.cartoon.export

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/** Exports the animation as PNG frames and as an animated GIF. */
object Exporter {

    fun exportPngFrames(context: Context, frames: List<Bitmap>, uri: Uri): Int {
        val out = context.contentResolver.openOutputStream(uri) ?: return 0
        // Write a single ZIP of PNG frames using java.util.zip is not available in a stream,
        // so we write frames as consecutive PNGs prefixed with their length.
        frames.forEachIndexed { i, bmp ->
            val bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
            val header = "FRAME $i ${bytes.size}\n".toByteArray()
            out.write(header)
            out.write(bytes)
        }
        out.close()
        return frames.size
    }

    fun exportGif(frames: List<Bitmap>, delayCs: Int): ByteArray {
        if (frames.isEmpty()) return ByteArray(0)
        val w = frames[0].width
        val h = frames[0].height
        val bytes = ByteArrayOutputStream()

        bytes.write("GIF89a".toByteArray())
        writeShort(bytes, w)
        writeShort(bytes, h)
        // Global color table flag=1, color resolution=7, sort=0, size=7 (256 entries)
        bytes.write(0xF7)
        bytes.write(0) // background
        bytes.write(0) // pixel aspect ratio
        // Web-safe palette 6x6x6
        val levels = intArrayOf(0, 51, 102, 153, 204, 255)
        for (r in levels) for (g in levels) for (b in levels) {
            bytes.write(r); bytes.write(g); bytes.write(b)
        }
        repeat(256 - 216) { bytes.write(0) }

        // Netscape looping extension
        bytes.write(0x21); bytes.write(0xFF); bytes.write(11)
        bytes.write("NETSCAPE2.0".toByteArray())
        bytes.write(3); bytes.write(1); writeShort(bytes, 0); bytes.write(0)

        for (bmp in frames) {
            // Graphic control extension
            bytes.write(0x21); bytes.write(0xF9); bytes.write(4)
            bytes.write(0x04) // disposal = restore to background
            writeShort(bytes, delayCs)
            bytes.write(0); bytes.write(0)

            // Image descriptor
            bytes.write(0x2C)
            writeShort(bytes, 0); writeShort(bytes, 0)
            writeShort(bytes, w); writeShort(bytes, h)
            bytes.write(0) // no local color table, not interlaced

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
            bytes.write(8) // LZW minimum code size
            val compressed = Lzw().compress(indices, 8)
            var pos = 0
            while (pos < compressed.size) {
                val len = minOf(255, compressed.size - pos)
                bytes.write(len)
                bytes.write(compressed, pos, len)
                pos += len
            }
            bytes.write(0) // block terminator
        }
        bytes.write(0x3B) // trailer
        return bytes.toByteArray()
    }

    private fun writeShort(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xff)
        out.write((v shr 8) and 0xff)
    }

    /** Minimal GIF LZW compressor. */
    private class Lzw {
        private val out = ByteArrayOutputStream()
        private var bitBuf = 0
        private var bitCount = 0

        private fun writeCode(code: Int, size: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += size
            while (bitCount >= 8) {
                out.write(bitBuf and 0xff)
                bitBuf = bitBuf shr 8
                bitCount -= 8
            }
        }

        fun compress(data: ByteArray, minCodeSize: Int): ByteArray {
            val clear = 1 shl minCodeSize
            val end = clear + 1
            var size = minCodeSize + 1
            var next = end + 1
            val dict = HashMap<Int, Int>()

            fun emitClear() {
                dict.clear()
                next = end + 1
                size = minCodeSize + 1
                writeCode(clear, size)
            }
            emitClear()

            var prefix = data[0].toInt() and 0xff
            for (i in 1 until data.size) {
                val c = data[i].toInt() and 0xff
                val key = (prefix shl 8) or c
                val code = dict[key]
                if (code != null) {
                    prefix = code
                } else {
                    writeCode(prefix, size)
                    if (next < 4096) {
                        dict[key] = next
                        if (next >= (1 shl size) && size < 12) size++
                        next++
                    } else {
                        emitClear()
                    }
                    prefix = c
                }
            }
            writeCode(prefix, size)
            writeCode(end, size)
            if (bitCount > 0) out.write(bitBuf and 0xff)
            return out.toByteArray()
        }
    }
}
