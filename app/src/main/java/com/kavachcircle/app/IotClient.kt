package com.kavachcircle.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * IoT Blackbox Hardware Bridge for ESP32 / ESP8266 + Arduino Mega + NEO-6M GPS.
 *
 * Expected local HTTP AP endpoints (default http://192.168.4.1 — works completely offline):
 *   GET  /status       -> JSON { device, gps_fix, sats, lat, lng, utc_ms, seal_breached, shock, panic, armed, sd_count, battery }
 *   GET  /logs         -> JSON array or CSV lines from Arduino Mega SD card backup
 *   POST /arm          -> arms tamper seal
 *   POST /disarm       -> disarms tamper seal
 *   POST /buzzer/test  -> triggers test chirp
 *   POST /buzzer/off   -> silences alarm
 *   POST /sync?epoch=X -> pushes phone epoch to compare clock drift
 */
object IotClient {
    private val pool = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile var state: IotTelemetry = IotTelemetry()

    fun poll(c: Context, onDone: (IotTelemetry) -> Unit) {
        val endpoint = BlackboxStore.iotEndpoint(c).trimEnd('/')
        if (BlackboxStore.iotSimulator(c)) {
            val now = System.currentTimeMillis()
            val cur = state
            state = cur.copy(
                connected = true,
                simulated = true,
                endpoint = endpoint,
                hwUtcMs = now - cur.phoneDriftSec * 1000L,
                lat = 28.5442 + (Random.nextDouble() - 0.5) * 0.00012,
                lng = 77.3330 + (Random.nextDouble() - 0.5) * 0.00012,
                lastUpdatedMs = now
            )
            onDone(state)
            return
        }
        pool.execute {
            val updated = try {
                val conn = (URL("$endpoint/status").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3500
                    readTimeout = 3500
                }
                val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val o = JSONObject(txt)
                val now = System.currentTimeMillis()
                val hwUtc = o.optLong("utc_ms", now)
                IotTelemetry(
                    connected = true,
                    simulated = false,
                    deviceName = o.optString("device", "BLACKBOX-NODE-01"),
                    endpoint = endpoint,
                    gpsFix = o.optBoolean("gps_fix", false),
                    satellites = o.optInt("sats", 0),
                    lat = o.optDouble("lat", 0.0),
                    lng = o.optDouble("lng", 0.0),
                    hwUtcMs = hwUtc,
                    phoneDriftSec = ((now - hwUtc) / 1000L).toInt(),
                    sealBreached = o.optBoolean("seal_breached", false),
                    shockDetected = o.optBoolean("shock", false),
                    panicPressed = o.optBoolean("panic", false),
                    armed = o.optBoolean("armed", true),
                    sdLogCount = o.optInt("sd_count", 0),
                    batteryPct = o.optInt("battery", 100),
                    lastUpdatedMs = now
                )
            } catch (_: Exception) {
                state.copy(connected = false, simulated = false, endpoint = endpoint)
            }
            state = updated
            main.post { onDone(updated) }
        }
    }

    fun sendCommand(c: Context, path: String, onDone: (Boolean, String) -> Unit) {
        val endpoint = BlackboxStore.iotEndpoint(c).trimEnd('/')
        if (BlackboxStore.iotSimulator(c)) {
            when {
                path == "/arm" -> state = state.copy(armed = true, sealBreached = false, shockDetected = false, panicPressed = false)
                path == "/disarm" -> state = state.copy(armed = false)
                path == "/buzzer/off" -> state = state.copy(shockDetected = false, panicPressed = false)
                path.startsWith("/sync") -> state = state.copy(phoneDriftSec = 0, hwUtcMs = System.currentTimeMillis())
            }
            onDone(true, "Simulated command $path executed on ${state.deviceName}.")
            return
        }
        pool.execute {
            val res = try {
                val conn = (URL("$endpoint$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 3500
                    readTimeout = 3500
                }
                val code = conn.responseCode
                (code in 200..299) to "HTTP $code from $path"
            } catch (e: Exception) {
                false to (e.message ?: "Hardware unreachable")
            }
            main.post { onDone(res.first, res.second) }
        }
    }

    /** Pulls CSV/JSON log batch from Arduino Mega SD card (or generates synthetic hardware batch in simulator mode). */
    fun pullSdBatch(c: Context, onDone: (Boolean, String, String) -> Unit) {
        val endpoint = BlackboxStore.iotEndpoint(c).trimEnd('/')
        if (BlackboxStore.iotSimulator(c)) {
            val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val csv = buildString {
                append("timestamp,lat,lng,sats,seal,shock\n")
                append("$nowIso,${"%.5f".format(state.lat)},${"%.5f".format(state.lng)},${state.satellites},${if (state.sealBreached) "BREACHED" else "SEALED"},${if (state.shockDetected) "1" else "0"}\n")
            }
            state = state.copy(sdLogCount = state.sdLogCount + 1)
            onDone(true, "iot_sd_pull.csv", csv)
            return
        }
        pool.execute {
            try {
                val conn = (URL("$endpoint/logs").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val txt = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                main.post { onDone(true, "iot_esp32_logs.txt", normalizeLogs(txt)) }
            } catch (e: Exception) {
                main.post { onDone(false, "", e.message ?: "Failed to reach ESP32 /logs") }
            }
        }
    }

    private fun normalizeLogs(raw: String): String {
        val t = raw.trim()
        if (!t.startsWith("[")) return t
        return try {
            val arr = JSONArray(t)
            buildString {
                for (i in 0 until arr.length()) append(arr.get(i).toString()).append("\n")
            }
        } catch (_: Exception) { t }
    }

    /** Records a live/simulated hardware event directly into the active case with SHA-256 chain. */
    fun logEventToCase(
        c: Context,
        fc: ForensicCase,
        title: String,
        detail: String,
        seal: String = "SEALED",
        shock: String = "0",
        panic: String = "0",
        sats: Int = state.satellites,
        lat: Double = state.lat,
        lng: Double = state.lng
    ): EvidenceRecord {
        val prev = fc.records.lastOrNull()?.sha256 ?: "GENESIS"
        val nextNum = fc.records.count { it.source == EvidenceSource.IOT } + 1
        val id = "I-${nextNum.toString().padStart(2, '0')}"
        val utc = System.currentTimeMillis() - state.phoneDriftSec * 1000L
        val rawTime = ForensicsEngine.formatFull(utc, useUtc = true)
        val raw = "NODE=${state.deviceName},UTC=$rawTime,LAT=${"%.5f".format(lat)},LNG=${"%.5f".format(lng)},SATS=$sats,SEAL=$seal,SHOCK=$shock,PANIC=$panic"
        val hash = CryptoUtils.chainHash(prev, id, "iot_live_stream.csv", raw)
        val rec = EvidenceRecord(
            id = id,
            source = EvidenceSource.IOT,
            sourceFile = "iot_live_stream.csv",
            sourceLine = nextNum,
            timestampUtcMs = utc,
            originalTimezone = "UTC",
            rawTimeText = rawTime,
            title = title,
            detail = detail,
            rawPayload = raw,
            sha256 = hash,
            prevHash = prev,
            metadata = mapOf(
                "lat" to "%.5f".format(lat),
                "lng" to "%.5f".format(lng),
                "sats" to sats.toString(),
                "seal" to seal,
                "shock" to shock,
                "panic" to panic
            )
        )
        fc.records.add(rec)
        ForensicsEngine.analyze(fc)
        BlackboxStore.addAudit(c, "IOT_EVENT", "Captured $id ($title) into ${fc.code}.")
        return rec
    }
}
