package com.example.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater

object PngHelper {

    data class PngDimensions(val width: Int, val height: Int)

    fun readPngDimensions(bytes: ByteArray): PngDimensions? {
        if (bytes.size < 24) return null
        val signature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        for (i in signature.indices) {
            if (bytes[i] != signature[i]) return null
        }
        val buf = ByteBuffer.wrap(bytes, 16, 8)
        val width = buf.int
        val height = buf.int
        if (width <= 0 || height <= 0) return null
        return PngDimensions(width, height)
    }

    /**
     * Java mods store animated block/item textures as tall vertical PNG strips
     * (e.g. 16x64 paired with .png.mcmeta). Bedrock throws rendering glitches if
     * a tall strip is used on a static item/block without flipbook config, so
     * cropping to the first square frame (width x width) guarantees clean visuals.
     */
    fun normalizeTexturePng(bytes: ByteArray): Pair<ByteArray, Boolean> {
        val dims = readPngDimensions(bytes) ?: return bytes to false
        if (dims.height <= dims.width || dims.height % dims.width != 0) {
            return bytes to false
        }
        return runCatching {
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes to false
            val cropped = Bitmap.createBitmap(decoded, 0, 0, dims.width, dims.width)
            val baos = ByteArrayOutputStream()
            cropped.compress(Bitmap.CompressFormat.PNG, 100, baos)
            decoded.recycle()
            cropped.recycle()
            baos.toByteArray() to true
        }.getOrElse { bytes to false }
    }

    /**
     * Pure-Kotlin 64x64 RGBA PNG encoder (works on both Android and JVM tests).
     */
    fun generatePackIconPng(seedText: String): ByteArray {
        val width = 64
        val height = 64
        val hash = seedText.hashCode()
        val accentR = (60 + ((hash ushr 16) and 0x7F)).coerceIn(40, 240)
        val accentG = (175 + ((hash ushr 8) and 0x3F)).coerceIn(130, 245)
        val accentB = (120 + (hash and 0x5F)).coerceIn(80, 230)

        // Raw scanlines: 1 filter byte (0) + 64 * 4 RGBA bytes per row
        val raw = ByteArray(height * (1 + width * 4))
        var offset = 0
        for (y in 0 until height) {
            raw[offset++] = 0
            for (x in 0 until width) {
                val border = x < 4 || x >= width - 4 || y < 4 || y >= height - 4
                val innerCube = x in 14..49 && y in 14..49
                val leftHalf = x < 32
                val coreGem = x in 24..39 && y in 24..39

                val (r, g, b, a) = when {
                    border -> intArrayOf(18, 28, 38, 255)
                    coreGem -> intArrayOf(46, 229, 157, 255)
                    innerCube && leftHalf -> intArrayOf(245, 158, 11, 255)
                    innerCube -> intArrayOf(accentR, accentG, accentB, 255)
                    else -> intArrayOf(11, 16, 22, 255)
                }
                raw[offset++] = r.toByte()
                raw[offset++] = g.toByte()
                raw[offset++] = b.toByte()
                raw[offset++] = a.toByte()
            }
        }

        val compressed = deflate(raw)
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        val ihdr = ByteBuffer.allocate(13)
            .putInt(width)
            .putInt(height)
            .put(8) // bit depth
            .put(6) // color type RGBA
            .put(0) // compression
            .put(0) // filter
            .put(0) // interlace
            .array()
        writeChunk(out, "IHDR", ihdr)
        writeChunk(out, "IDAT", compressed)
        writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            baos.write(buf, 0, count)
        }
        deflater.end()
        return baos.toByteArray()
    }

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        out.write(ByteBuffer.allocate(4).putInt(data.size).array())
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        out.write(ByteBuffer.allocate(4).putInt(crc.value.toInt()).array())
    }
}
