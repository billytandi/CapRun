package com.caprun.app.domain.telemetry

import com.caprun.app.domain.model.TelemetryFormat
import com.caprun.app.domain.model.TelemetryPoint
import com.caprun.app.domain.model.TelemetryTrack
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.xml.parsers.SAXParserFactory

class TelemetryParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

object GpxParser {

    fun parse(inputStream: InputStream): TelemetryTrack {
        val rawPoints = mutableListOf<TelemetryPoint>()
        var sportName = "Run"

        val handler = object : DefaultHandler() {
            var inTrkPt = false
            var lat: Double? = null
            var lon: Double? = null
            var ele: Double? = null
            var timeEpochMs: Long? = null
            var hr: Int? = null
            var cad: Int? = null
            var power: Int? = null
            var temp: Double? = null
            var speed: Double? = null
            val textBuf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = normalizedTag(localName, qName)
                textBuf.setLength(0)

                if (tag == "trkpt") {
                    inTrkPt = true
                    lat = attributes?.getValue("lat")?.toDoubleOrNull()
                    lon = attributes?.getValue("lon")?.toDoubleOrNull()
                    ele = null
                    timeEpochMs = null
                    hr = null
                    cad = null
                    power = null
                    temp = null
                    speed = null
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                textBuf.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = normalizedTag(localName, qName)
                val value = textBuf.toString().trim()

                if (tag == "type" && !inTrkPt && value.isNotEmpty()) {
                    sportName = value.replaceFirstChar { it.uppercase() }
                }

                if (inTrkPt && value.isNotEmpty()) {
                    when (tag) {
                        "ele" -> ele = value.toDoubleOrNull()
                        "time" -> timeEpochMs = parseIsoTimestamp(value)
                        "hr", "heartrate" -> hr = value.toDoubleOrNull()?.toInt()
                        "cad", "cadence" -> cad = value.toDoubleOrNull()?.toInt()
                        "power", "watts" -> power = value.toDoubleOrNull()?.toInt()
                        "atemp", "temp" -> temp = value.toDoubleOrNull()
                        "speed" -> speed = value.toDoubleOrNull()
                    }
                }

                if (tag == "trkpt" && inTrkPt) {
                    val epoch = timeEpochMs
                    if (epoch != null) {
                        rawPoints.add(
                            TelemetryPoint(
                                epochMs = epoch,
                                elapsedMs = 0L,
                                lat = lat,
                                lon = lon,
                                elevationMeters = ele,
                                speedMps = speed,
                                heartRateBpm = hr,
                                cadenceSpm = cad,
                                powerWatts = power,
                                temperatureC = temp,
                            )
                        )
                    }
                    inTrkPt = false
                }
                textBuf.setLength(0)
            }

            private fun normalizedTag(localName: String?, qName: String?): String {
                val candidate = if (!localName.isNullOrEmpty()) localName else qName.orEmpty().substringAfter(':')
                return candidate.lowercase()
            }
        }

        try {
            val factory = SAXParserFactory.newInstance().apply {
                isNamespaceAware = true
                // Guard against XML external entity (XXE) expansion on untrusted GPX files.
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            factory.newSAXParser().parse(inputStream, handler)
        } catch (e: TelemetryParseException) {
            throw e
        } catch (e: Exception) {
            throw TelemetryParseException("Could not parse GPX XML: ${e.message ?: "invalid format"}", e)
        }

        if (rawPoints.isEmpty()) {
            throw TelemetryParseException("GPX file contains no track points with valid timestamps.")
        }

        // Garmin TrackPointExtension typically stores running cadence per leg (half SPM).
        val isRunning = sportName.contains("run", ignoreCase = true) ||
            sportName.contains("trail", ignoreCase = true) ||
            sportName.contains("jog", ignoreCase = true)
        val nonNullCadence = rawPoints.mapNotNull { it.cadenceSpm?.takeIf { c -> c > 0 } }
        val shouldDoubleCadence = isRunning && nonNullCadence.isNotEmpty() && nonNullCadence.average() < 115.0

        val normalizedPoints = if (shouldDoubleCadence) {
            rawPoints.map { pt -> pt.copy(cadenceSpm = pt.cadenceSpm?.times(2)) }
        } else {
            rawPoints
        }

        val enriched = MetricCalculator.enrichPoints(normalizedPoints)
        val available = MetricCalculator.detectAvailableMetrics(enriched, hasLaps = false)
        val bounds = MetricCalculator.computeBounds(enriched)
        val detectedMaxHr = enriched.mapNotNull { it.heartRateBpm }.maxOrNull()

        return TelemetryTrack(
            format = TelemetryFormat.GPX,
            sportName = sportName,
            points = enriched,
            laps = emptyList(),
            startEpochMs = enriched.first().epochMs,
            endEpochMs = enriched.last().epochMs,
            totalDistanceMeters = enriched.lastOrNull { it.distanceMeters != null }?.distanceMeters ?: 0.0,
            totalElevationGainMeters = enriched.lastOrNull { it.elevationGainMeters != null }?.elevationGainMeters ?: 0.0,
            detectedMaxHrBpm = detectedMaxHr,
            fileHrZones = null,
            availableMetrics = available,
            metricBounds = bounds,
            hasGpsRoute = enriched.count { it.lat != null && it.lon != null } >= 2,
            cadenceDoubledApplied = shouldDoubleCadence,
        )
    }

    internal fun parseIsoTimestamp(raw: String): Long? {
        val text = raw.trim()
        return runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    }
}
