/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.ngtlib.renderer.model

import com.anatawa12.fixRtm.MS932
import jp.ngt.ngtlib.renderer.model.ModelFormatException
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.lang.ref.SoftReference
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CharsetDecoder
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

object PolygonModelCharsetDetector {
    // allocating huge array makes GC many times so cache them
    // but the buffer will be not necessary after finish loading models,
    // so it should be weak/soft reference.
    private val buffer: ThreadLocal<SoftReference<ByteArray>> = ThreadLocal<SoftReference<ByteArray>>()

    // windows-31j: Shift_JIS with Microsoft Extension. Also known as Microsoft Code Page 932
    private val tryingCharsets = arrayOf(StandardCharsets.UTF_8, MS932)

    private fun getBuffer(): ByteArray? {
        val ref: SoftReference<ByteArray>? = buffer.get()
        var bytes: ByteArray? = if (ref == null) null else ref.get()
        if (bytes == null) {
            // 4 Mi bytes
            buffer.set(SoftReference(ByteArray(1024 * 1024).also { bytes = it }))
        }
        return bytes
    }

    private class Utf8Check {
        val decoder: CharsetDecoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val chars: CharBuffer = CharBuffer.allocate(8192)
    }

    private val utf8Check: ThreadLocal<Utf8Check> = ThreadLocal.withInitial { Utf8Check() }
    private const val REPLACEMENT: Char = 0xFFFD.toChar() // U+FFFD, what String(bytes, charset) puts for malformed input

    /** true when String(buf, 0, len, UTF_8) has no U+FFFD at all and is at least 10 chars long */
    @JvmStatic
    fun isCleanUtf8(buf: ByteArray, len: Int): Boolean {
        val check = utf8Check.get()
        val decoder = check.decoder
        val chars = check.chars
        val bytes = ByteBuffer.wrap(buf, 0, len)
        decoder.reset()
        var count = 0L
        while (true) {
            chars.clear()
            val result = decoder.decode(bytes, chars, true)
            if (result.isError) return false
            chars.flip()
            count += chars.remaining()
            while (chars.hasRemaining()) if (chars.get() == REPLACEMENT) return false
            if (result.isUnderflow) break
        }
        while (true) {
            chars.clear()
            val result = decoder.flush(chars)
            if (result.isError) return false
            chars.flip()
            count += chars.remaining()
            while (chars.hasRemaining()) if (chars.get() == REPLACEMENT) return false
            if (result.isUnderflow) break
        }
        return count >= 10
    }

    // TODO: test
    fun detectCharset(inputStream: InputStream): Pair<Charset, InputStream> =
        detectCharset(inputStream, StandardCharsets.UTF_8)

    fun detectCharset(inputStream: InputStream, default: Charset): Pair<Charset, InputStream> {
        val buf = getBuffer()
        var c = 0
        try {
            // read bytes fully to buf.
            var i: Int
            while (inputStream.read(buf, c, buf!!.size - c).also { i = it } != -1) {
                c += i
                if (c == buf.size) break
            }
        } catch (e: IOException) {
            throw ModelFormatException("On read file for charset detection", e)
        }
        // empty: any charset should return empty string so use default one
        if (c == 0) return Pair(Charset.defaultCharset(), inputStream)
        val returnInputStream: InputStream = SequenceInputStream(ByteArrayInputStream(buf, 0, c), inputStream)
        // port (load-time optimization): the loop below decodes the whole buffer into a String per charset. When the
        // bytes are well-formed UTF-8 without any U+FFFD (the usual case), its first iteration returns UTF-8; that is
        // checked here without building the String. Anything else (malformed bytes anywhere, a literal U+FFFD, fewer
        // than 10 chars: substring below throws) still goes through the original loop.
        if (isCleanUtf8(buf, c)) return Pair(StandardCharsets.UTF_8, returnInputStream)
        for (tryingCharset in tryingCharsets) {
            var s = String(buf, 0, c, tryingCharset)
            // trim last few chars to not make error for last bytes
            s = s.substring(0, s.length - 10)

            // No U+FFFD should mean no decoding error.
            if (s.indexOf('\ufffd') == -1) return Pair(tryingCharset, returnInputStream)
        }
        // no charsets are valid: use UTF8
        return Pair(default, returnInputStream)
    }
}
