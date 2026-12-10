package com.mineskin4d.core.texture

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.abs

data class DecodedImage(
  val width: Int,
  val height: Int,
  val argbPixels: IntArray,
  val hasTransparency: Boolean,
) {
  override fun equals(other: Any?): Boolean =
    other is DecodedImage && width == other.width && height == other.height && argbPixels.contentEquals(other.argbPixels)

  override fun hashCode(): Int = (width * 31 + height) * 31 + argbPixels.contentHashCode()
}

/** Pure-JVM RGBA PNG encoder and decoder supporting standard 8-bit PNG images. */
object PngCodec {
  private val PNG_SIGNATURE = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
  )

  fun encodeRgba(width: Int, height: Int, argbPixels: IntArray): ByteArray {
    require(width > 0 && height > 0) { "PNG dimensions must be positive" }
    require(argbPixels.size == width * height) { "Pixel buffer length mismatch" }

    val raw = ByteArray(height * (1 + width * 4))
    var ptr = 0
    for (y in 0 until height) {
      raw[ptr++] = 0 // Filter type None
      val rowOffset = y * width
      for (x in 0 until width) {
        val px = argbPixels[rowOffset + x]
        raw[ptr++] = ((px ushr 16) and 0xFF).toByte() // R
        raw[ptr++] = ((px ushr 8) and 0xFF).toByte()  // G
        raw[ptr++] = (px and 0xFF).toByte()           // B
        raw[ptr++] = ((px ushr 24) and 0xFF).toByte() // A
      }
    }

    val compressed = deflate(raw)
    val out = ByteArrayOutputStream()
    out.write(PNG_SIGNATURE)

    val ihdr = ByteArrayOutputStream()
    DataOutputStream(ihdr).use { dos ->
      dos.writeInt(width)
      dos.writeInt(height)
      dos.writeByte(8) // bit depth
      dos.writeByte(6) // color type RGBA
      dos.writeByte(0) // compression
      dos.writeByte(0) // filter
      dos.writeByte(0) // interlace
    }
    writeChunk(out, "IHDR", ihdr.toByteArray())
    writeChunk(out, "IDAT", compressed)
    writeChunk(out, "IEND", ByteArray(0))
    return out.toByteArray()
  }

  fun decodeRgba(bytes: ByteArray): DecodedImage? {
    if (bytes.size < 33) return null
    for (i in PNG_SIGNATURE.indices) {
      if (bytes[i] != PNG_SIGNATURE[i]) return null
    }
    var pos = 8
    var width = 0
    var height = 0
    var bitDepth = 8
    var colorType = 6
    var palette: IntArray? = null
    var trnsAlpha: ByteArray? = null
    val idatStream = ByteArrayOutputStream()

    while (pos + 12 <= bytes.size) {
      val len = readIntBE(bytes, pos)
      pos += 4
      if (len < 0 || pos + 4 + len + 4 > bytes.size) break
      val type = String(bytes, pos, 4, Charsets.US_ASCII)
      pos += 4
      val dataStart = pos
      pos += len
      pos += 4 // skip CRC

      when (type) {
        "IHDR" -> {
          if (len < 13) return null
          width = readIntBE(bytes, dataStart)
          height = readIntBE(bytes, dataStart + 4)
          bitDepth = bytes[dataStart + 8].toInt() and 0xFF
          colorType = bytes[dataStart + 9].toInt() and 0xFF
          val interlace = bytes[dataStart + 12].toInt() and 0xFF
          if (width <= 0 || height <= 0 || bitDepth != 8 || interlace != 0) return null
        }
        "PLTE" -> {
          val count = len / 3
          palette = IntArray(count) { idx ->
            val r = bytes[dataStart + idx * 3].toInt() and 0xFF
            val g = bytes[dataStart + idx * 3 + 1].toInt() and 0xFF
            val b = bytes[dataStart + idx * 3 + 2].toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
          }
        }
        "tRNS" -> {
          trnsAlpha = bytes.copyOfRange(dataStart, dataStart + len)
        }
        "IDAT" -> idatStream.write(bytes, dataStart, len)
        "IEND" -> break
      }
    }

    if (width <= 0 || height <= 0) return null
    val bpp = when (colorType) {
      0 -> 1 // grayscale
      2 -> 3 // RGB
      3 -> 1 // indexed
      4 -> 2 // grayscale + alpha
      6 -> 4 // RGBA
      else -> return null
    }
    val raw = inflate(idatStream.toByteArray()) ?: return null
    val stride = width * bpp
    if (raw.size < height * (stride + 1)) return null

    val prevRow = ByteArray(stride)
    val currRow = ByteArray(stride)
    val pixels = IntArray(width * height)
    var hasTransparency = false
    var ptr = 0

    for (y in 0 until height) {
      val filter = raw[ptr++].toInt() and 0xFF
      System.arraycopy(raw, ptr, currRow, 0, stride)
      ptr += stride
      unfilterRow(filter, currRow, prevRow, bpp)

      val rowOut = y * width
      for (x in 0 until width) {
        val argb = when (colorType) {
          0 -> {
            val v = currRow[x].toInt() and 0xFF
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
          }
          2 -> {
            val r = currRow[x * 3].toInt() and 0xFF
            val g = currRow[x * 3 + 1].toInt() and 0xFF
            val b = currRow[x * 3 + 2].toInt() and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
          }
          3 -> {
            val idx = currRow[x].toInt() and 0xFF
            val rgb = palette?.getOrNull(idx) ?: 0xFFFF00FF.toInt()
            val alpha = trnsAlpha?.getOrNull(idx)?.toInt()?.and(0xFF) ?: 0xFF
            (alpha shl 24) or (rgb and 0x00FFFFFF)
          }
          4 -> {
            val v = currRow[x * 2].toInt() and 0xFF
            val a = currRow[x * 2 + 1].toInt() and 0xFF
            (a shl 24) or (v shl 16) or (v shl 8) or v
          }
          6 -> {
            val r = currRow[x * 4].toInt() and 0xFF
            val g = currRow[x * 4 + 1].toInt() and 0xFF
            val b = currRow[x * 4 + 2].toInt() and 0xFF
            val a = currRow[x * 4 + 3].toInt() and 0xFF
            (a shl 24) or (r shl 16) or (g shl 8) or b
          }
          else -> 0xFFFFFFFF.toInt()
        }
        if (((argb ushr 24) and 0xFF) < 255) hasTransparency = true
        pixels[rowOut + x] = argb
      }
      System.arraycopy(currRow, 0, prevRow, 0, stride)
    }

    return DecodedImage(width, height, pixels, hasTransparency)
  }

  private fun unfilterRow(filter: Int, curr: ByteArray, prev: ByteArray, bpp: Int) {
    when (filter) {
      0 -> Unit
      1 -> {
        for (i in bpp until curr.size) {
          curr[i] = ((curr[i].toInt() and 0xFF) + (curr[i - bpp].toInt() and 0xFF)).toByte()
        }
      }
      2 -> {
        for (i in curr.indices) {
          curr[i] = ((curr[i].toInt() and 0xFF) + (prev[i].toInt() and 0xFF)).toByte()
        }
      }
      3 -> {
        for (i in curr.indices) {
          val left = if (i >= bpp) curr[i - bpp].toInt() and 0xFF else 0
          val up = prev[i].toInt() and 0xFF
          curr[i] = ((curr[i].toInt() and 0xFF) + ((left + up) ushr 1)).toByte()
        }
      }
      4 -> {
        for (i in curr.indices) {
          val a = if (i >= bpp) curr[i - bpp].toInt() and 0xFF else 0
          val b = prev[i].toInt() and 0xFF
          val c = if (i >= bpp) prev[i - bpp].toInt() and 0xFF else 0
          curr[i] = ((curr[i].toInt() and 0xFF) + paeth(a, b, c)).toByte()
        }
      }
    }
  }

  private fun paeth(a: Int, b: Int, c: Int): Int {
    val p = a + b - c
    val pa = abs(p - a)
    val pb = abs(p - b)
    val pc = abs(p - c)
    return when {
      pa <= pb && pa <= pc -> a
      pb <= pc -> b
      else -> c
    }
  }

  private fun deflate(data: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
    deflater.setInput(data)
    deflater.finish()
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (!deflater.finished()) {
      val count = deflater.deflate(buf)
      if (count > 0) out.write(buf, 0, count)
    }
    deflater.end()
    return out.toByteArray()
  }

  private fun inflate(data: ByteArray): ByteArray? {
    val inflater = Inflater()
    inflater.setInput(data)
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    return try {
      while (!inflater.finished()) {
        val count = inflater.inflate(buf)
        if (count == 0 && inflater.needsInput()) break
        if (count > 0) out.write(buf, 0, count)
      }
      out.toByteArray()
    } catch (_: Exception) {
      null
    } finally {
      inflater.end()
    }
  }

  private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
    val dos = DataOutputStream(out)
    dos.writeInt(data.size)
    val typeBytes = type.toByteArray(Charsets.US_ASCII)
    dos.write(typeBytes)
    dos.write(data)
    val crc = CRC32()
    crc.update(typeBytes)
    crc.update(data)
    dos.writeInt(crc.value.toInt())
  }

  private fun readIntBE(b: ByteArray, offset: Int): Int =
    ((b[offset].toInt() and 0xFF) shl 24) or
      ((b[offset + 1].toInt() and 0xFF) shl 16) or
      ((b[offset + 2].toInt() and 0xFF) shl 8) or
      (b[offset + 3].toInt() and 0xFF)
}
