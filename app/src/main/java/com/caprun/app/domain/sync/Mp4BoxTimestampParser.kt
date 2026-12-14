package com.caprun.app.domain.sync

import com.caprun.app.domain.model.TimestampSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SeekableByteChannel
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

data class Mp4TimestampResult(
    val epochMs: Long,
    val source: TimestampSource,
)

object Mp4BoxTimestampParser {

    // Seconds between 1904-01-01T00:00:00Z (MP4 epoch) and 1970-01-01T00:00:00Z (Unix epoch).
    private const val MP4_EPOCH_OFFSET_SEC = 2_082_844_800L
    private const val MIN_VALID_UNIX_SEC = 946_684_800L // 2000-01-01T00:00:00Z
    private const val MAX_VALID_UNIX_SEC = 4_102_444_800L // 2100-01-01T00:00:00Z
    private const val MAX_METADATA_BOX_BYTES = 16L * 1024L * 1024L
    private const val QUICKTIME_CREATION_KEY = "com.apple.quicktime.creationdate"

    fun parse(channel: SeekableByteChannel): Mp4TimestampResult? {
        val fileSize = runCatching { channel.size() }.getOrElse { return null }
        if (fileSize < 16L) return null

        val moov = findChildBox(channel, 0L, fileSize, "moov") ?: return null
        val moovEnd = moov.dataOffset + moov.dataSize

        // Prefer QuickTime creationdate (preserves timezone offset and recording start time).
        val qtDate = parseQuickTimeCreationDate(channel, moov.dataOffset, moovEnd)
        if (qtDate != null) {
            return Mp4TimestampResult(qtDate, TimestampSource.QUICKTIME_TAG)
        }

        // Fall back to moov/mvhd creation_time.
        val mvhd = findChildBox(channel, moov.dataOffset, moovEnd, "mvhd") ?: return null
        val mvhdEpochMs = parseMvhdCreationTime(channel, mvhd) ?: return null
        return Mp4TimestampResult(mvhdEpochMs, TimestampSource.MP4_MVHD)
    }

    private fun parseQuickTimeCreationDate(
        channel: SeekableByteChannel,
        moovStart: Long,
        moovEnd: Long,
    ): Long? {
        val directMeta = findChildBox(channel, moovStart, moovEnd, "meta")
        val metaBox = directMeta ?: findChildBox(channel, moovStart, moovEnd, "udta")?.let { udta ->
            findChildBox(channel, udta.dataOffset, udta.dataOffset + udta.dataSize, "meta")
        } ?: return null

        if (metaBox.dataSize <= 8L || metaBox.dataSize > MAX_METADATA_BOX_BYTES) return null

        val metaStart = detectMetaChildrenOffset(channel, metaBox)
        val metaEnd = metaBox.dataOffset + metaBox.dataSize

        val keysBox = findChildBox(channel, metaStart, metaEnd, "keys") ?: return null
        val ilstBox = findChildBox(channel, metaStart, metaEnd, "ilst") ?: return null

        val targetKeyIndex = findKeyIndex(channel, keysBox, QUICKTIME_CREATION_KEY) ?: return null
        val rawValue = readIlstStringValue(channel, ilstBox, targetKeyIndex) ?: return null
        return parseFlexibleTimestamp(rawValue)
    }

    private fun detectMetaChildrenOffset(channel: SeekableByteChannel, meta: BoxHeader): Long {
        if (meta.dataSize >= 12L) {
            val probe = readBytes(channel, meta.dataOffset + 4L, 4) ?: return meta.dataOffset
            val typeStr = String(probe, StandardCharsets.ISO_8859_1)
            if (typeStr == "hdlr" || typeStr == "keys" || typeStr == "ilst") {
                return meta.dataOffset
            }
            val probeFull = readBytes(channel, meta.dataOffset + 8L, 4) ?: return meta.dataOffset
            val fullTypeStr = String(probeFull, StandardCharsets.ISO_8859_1)
            if (fullTypeStr == "hdlr" || fullTypeStr == "keys" || fullTypeStr == "ilst") {
                return meta.dataOffset + 4L
            }
        }
        return meta.dataOffset
    }

    private fun findKeyIndex(channel: SeekableByteChannel, keysBox: BoxHeader, targetKey: String): Int? {
        if (keysBox.dataSize < 8L || keysBox.dataSize > 4L * 1024L * 1024L) return null
        val data = readBytes(channel, keysBox.dataOffset, keysBox.dataSize.toInt()) ?: return null
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        buf.position(4) // Skip version + flags.
        val entryCount = buf.int
        if (entryCount <= 0 || entryCount > 4096) return null

        for (i in 1..entryCount) {
            if (buf.remaining() < 8) return null
            val keySize = buf.int
            val keyPayloadLen = keySize - 8
            if (keyPayloadLen < 0 || keyPayloadLen > buf.remaining()) return null
            buf.position(buf.position() + 4) // Skip namespace (e.g. "mdta").
            val keyBytes = ByteArray(keyPayloadLen)
            buf.get(keyBytes)
            val keyName = String(keyBytes, StandardCharsets.UTF_8)
            if (keyName == targetKey) return i
        }
        return null
    }

    private fun readIlstStringValue(channel: SeekableByteChannel, ilstBox: BoxHeader, targetKeyIndex: Int): String? {
        var pos = ilstBox.dataOffset
        val end = ilstBox.dataOffset + ilstBox.dataSize
        var guard = 0
        while (pos + 8L <= end && guard < 4096) {
            guard++
            val child = readBoxHeader(channel, pos, end) ?: return null
            if (child.rawTypeInt == targetKeyIndex) {
                val dataBox = findChildBox(channel, child.dataOffset, child.dataOffset + child.dataSize, "data")
                    ?: return null
                if (dataBox.dataSize <= 8L || dataBox.dataSize > 2048L) return null
                val bytes = readBytes(channel, dataBox.dataOffset + 8L, (dataBox.dataSize - 8L).toInt())
                    ?: return null
                return String(bytes, StandardCharsets.UTF_8).trim()
            }
            val next = child.dataOffset + child.dataSize
            if (next <= pos) return null
            pos = next
        }
        return null
    }

    private fun parseMvhdCreationTime(channel: SeekableByteChannel, mvhd: BoxHeader): Long? {
        if (mvhd.dataSize < 12L) return null
        val bytes = readBytes(channel, mvhd.dataOffset, 12) ?: return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val version = buf.get().toInt() and 0xFF
        buf.position(4) // Skip flags.
        val mp4Sec = if (version == 1) {
            if (mvhd.dataSize < 12L) return null
            buf.long
        } else {
            buf.int.toLong() and 0xFFFF_FFFFL
        }
        if (mp4Sec == 0L) return null
        val unixSec = mp4Sec - MP4_EPOCH_OFFSET_SEC
        if (unixSec !in MIN_VALID_UNIX_SEC..MAX_VALID_UNIX_SEC) return null
        return unixSec * 1000L
    }

    internal fun parseFlexibleTimestamp(raw: String): Long? {
        val text = raw.trim()
        if (text.isEmpty()) return null

        val parsers = listOf<(String) -> Long>(
            { Instant.parse(it).toEpochMilli() },
            { OffsetDateTime.parse(it, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli() },
            {
                val normalized = normalizeCompactIso(it)
                OffsetDateTime.parse(normalized, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli()
            },
            {
                val normalized = normalizeCompactIso(it)
                Instant.parse(normalized).toEpochMilli()
            },
            {
                LocalDateTime.parse(it, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    .toInstant(ZoneOffset.UTC).toEpochMilli()
            },
            {
                LocalDateTime.parse(it, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                    .toInstant(ZoneOffset.UTC).toEpochMilli()
            },
        )

        for (parser in parsers) {
            val epochMs = try {
                parser(text)
            } catch (_: DateTimeParseException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            if (epochMs != null && (epochMs / 1000L) in MIN_VALID_UNIX_SEC..MAX_VALID_UNIX_SEC) {
                return epochMs
            }
        }
        return null
    }

    // Converts formats like "20261214T063012.000Z" or "2026-12-14T06:30:12+0700" into ISO-8601.
    private fun normalizeCompactIso(raw: String): String {
        var s = raw.trim()
        if (Regex("^\\d{8}T\\d{6}.*").matches(s)) {
            s = buildString {
                append(s.substring(0, 4)).append('-')
                append(s.substring(4, 6)).append('-')
                append(s.substring(6, 8)).append('T')
                append(s.substring(9, 11)).append(':')
                append(s.substring(11, 13)).append(':')
                append(s.substring(13, 15))
                if (s.length > 15) append(s.substring(15))
            }
        }
        if (Regex(".*[+-]\\d{4}$").matches(s)) {
            s = s.substring(0, s.length - 2) + ":" + s.substring(s.length - 2)
        }
        return s
    }

    private data class BoxHeader(
        val type: String,
        val rawTypeInt: Int,
        val dataOffset: Long,
        val dataSize: Long,
    )

    private fun findChildBox(
        channel: SeekableByteChannel,
        startOffset: Long,
        endOffset: Long,
        targetType: String,
    ): BoxHeader? {
        var pos = startOffset
        var guard = 0
        while (pos + 8L <= endOffset && guard < 10_000) {
            guard++
            val box = readBoxHeader(channel, pos, endOffset) ?: return null
            if (box.type == targetType) return box
            val next = box.dataOffset + box.dataSize
            if (next <= pos) return null
            pos = next
        }
        return null
    }

    private fun readBoxHeader(channel: SeekableByteChannel, pos: Long, limitEnd: Long): BoxHeader? {
        val header = readBytes(channel, pos, 8) ?: return null
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val size32 = buf.int.toLong() and 0xFFFF_FFFFL
        val typeInt = buf.int
        val typeBytes = ByteArray(4)
        ByteBuffer.wrap(typeBytes).order(ByteOrder.BIG_ENDIAN).putInt(typeInt)
        val typeStr = String(typeBytes, StandardCharsets.ISO_8859_1)

        val (headerLen, totalSize) = when (size32) {
            0L -> 8L to (limitEnd - pos)
            1L -> {
                val largeBytes = readBytes(channel, pos + 8L, 8) ?: return null
                val large = ByteBuffer.wrap(largeBytes).order(ByteOrder.BIG_ENDIAN).long
                if (large < 16L) return null
                16L to large
            }
            else -> {
                if (size32 < 8L) return null
                8L to size32
            }
        }

        val dataOffset = pos + headerLen
        val dataSize = (totalSize - headerLen).coerceAtMost((limitEnd - dataOffset).coerceAtLeast(0L))
        return BoxHeader(typeStr, typeInt, dataOffset, dataSize)
    }

    private fun readBytes(channel: SeekableByteChannel, offset: Long, length: Int): ByteArray? {
        if (length < 0) return null
        return runCatching {
            channel.position(offset)
            val buf = ByteBuffer.allocate(length)
            while (buf.hasRemaining()) {
                val read = channel.read(buf)
                if (read <= 0) return@runCatching null
            }
            buf.array()
        }.getOrNull()
    }
}
