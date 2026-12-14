package com.caprun.app

import com.caprun.app.domain.model.TimestampSource
import com.caprun.app.domain.sync.Mp4BoxTimestampParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel
import java.nio.charset.StandardCharsets

class Mp4BoxTimestampParserTest {

    @Test
    fun parsesValidMvhdCreationTime() {
        val targetUnixSec = 1_765_670_400L // 2025-12-14T00:00:00Z
        val mp4Sec = targetUnixSec + 2_082_844_800L
        val mvhdPayload = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version 0 + flags
            putInt(mp4Sec.toInt())
            putInt(mp4Sec.toInt())
            putInt(1000)
        }.array()
        val mp4Bytes = box("ftyp", ByteArray(8)) + box("moov", box("mvhd", mvhdPayload))

        val result = Mp4BoxTimestampParser.parse(InMemoryChannel(mp4Bytes))
        assertNotNull(result)
        assertEquals(TimestampSource.MP4_MVHD, result!!.source)
        assertEquals(targetUnixSec * 1000L, result.epochMs)
    }

    @Test
    fun rejectsZeroOrStrippedMvhdTimestamp() {
        val mvhdPayload = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0)
            putInt(0) // stripped creation time
            putInt(0)
            putInt(1000)
        }.array()
        val mp4Bytes = box("moov", box("mvhd", mvhdPayload))
        assertNull(Mp4BoxTimestampParser.parse(InMemoryChannel(mp4Bytes)))
    }

    @Test
    fun prefersQuickTimeCreationDateWithTimezoneOffset() {
        val dateStr = "2026-12-14T06:30:12+07:00"
        val keyBytes = "com.apple.quicktime.creationdate".toByteArray(StandardCharsets.UTF_8)
        val keysPayload = ByteBuffer.allocate(8 + 8 + keyBytes.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version + flags
            putInt(1) // entry count
            putInt(8 + keyBytes.size)
            put("mdta".toByteArray(StandardCharsets.ISO_8859_1))
            put(keyBytes)
        }.array()
        val dataPayload = ByteBuffer.allocate(8 + dateStr.length).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(1) // UTF-8 indicator
            putInt(0) // locale
            put(dateStr.toByteArray(StandardCharsets.UTF_8))
        }.array()
        val keyItemType = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(1).array()
        val ilstPayload = rawBox(keyItemType, box("data", dataPayload))
        val metaFullPayload = ByteArray(4) + box("keys", keysPayload) + box("ilst", ilstPayload)
        val mvhdPayload = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0)
            putInt((1_765_670_400L + 2_082_844_800L).toInt())
            putInt(0)
            putInt(1000)
        }.array()
        val mp4Bytes = box("moov", box("mvhd", mvhdPayload) + box("meta", metaFullPayload))

        val result = Mp4BoxTimestampParser.parse(InMemoryChannel(mp4Bytes))
        assertNotNull(result)
        assertEquals(TimestampSource.QUICKTIME_TAG, result!!.source)
        assertEquals(java.time.OffsetDateTime.parse(dateStr).toInstant().toEpochMilli(), result.epochMs)
    }

    private fun box(type: String, payload: ByteArray): ByteArray {
        return rawBox(type.toByteArray(StandardCharsets.ISO_8859_1), payload)
    }

    private fun rawBox(typeBytes: ByteArray, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(8 + payload.size).array())
        out.write(typeBytes)
        out.write(payload)
        return out.toByteArray()
    }

    private class InMemoryChannel(private val data: ByteArray) : SeekableByteChannel {
        private var pos = 0L
        private var open = true

        override fun read(dst: ByteBuffer): Int {
            if (pos >= data.size) return -1
            val n = minOf(dst.remaining(), (data.size - pos).toInt())
            dst.put(data, pos.toInt(), n)
            pos += n
            return n
        }

        override fun write(src: ByteBuffer): Int = throw UnsupportedOperationException()
        override fun position(): Long = pos
        override fun position(newPosition: Long): SeekableByteChannel { pos = newPosition; return this }
        override fun size(): Long = data.size.toLong()
        override fun truncate(size: Long): SeekableByteChannel = throw UnsupportedOperationException()
        override fun isOpen(): Boolean = open
        override fun close() { open = false }
    }
}
