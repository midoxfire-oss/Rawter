package com.example.data.network

import android.net.TrafficStats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    DONE,
    ERROR,
}

data class SpeedTestState(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val liveGaugeMbps: Float = 0f,
    val pingMs: Int = 0,
    val jitterMs: Int = 0,
    val downloadMbps: Float = 0f,
    val uploadMbps: Float = 0f,
    val errorMessage: String? = null,
    val measuredAtMs: Long = 0L,
) {
    val isRunning: Boolean
        get() = phase == SpeedTestPhase.PING || phase == SpeedTestPhase.DOWNLOAD || phase == SpeedTestPhase.UPLOAD
}

data class LiveTrafficSample(
    val rxKbps: Long = 0L,
    val txKbps: Long = 0L,
)

class SpeedTestEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    /**
     * Emits real-time device network throughput derived from Android's TrafficStats counters.
     */
    fun observeLiveTraffic(intervalMs: Long = 1000L): Flow<LiveTrafficSample> = flow {
        var prevRx = TrafficStats.getTotalRxBytes()
        var prevTx = TrafficStats.getTotalTxBytes()
        var prevTime = System.currentTimeMillis()
        if (prevRx == TrafficStats.UNSUPPORTED.toLong() || prevTx == TrafficStats.UNSUPPORTED.toLong()) {
            emit(LiveTrafficSample(0L, 0L))
            return@flow
        }
        while (currentCoroutineContext().isActive) {
            delay(intervalMs)
            val nowRx = TrafficStats.getTotalRxBytes()
            val nowTx = TrafficStats.getTotalTxBytes()
            val nowTime = System.currentTimeMillis()
            val dtSec = ((nowTime - prevTime).coerceAtLeast(100L)) / 1000.0
            val dRx = (nowRx - prevRx).coerceAtLeast(0L)
            val dTx = (nowTx - prevTx).coerceAtLeast(0L)
            val rxKbps = ((dRx * 8.0) / 1000.0 / dtSec).toLong()
            val txKbps = ((dTx * 8.0) / 1000.0 / dtSec).toLong()
            emit(LiveTrafficSample(rxKbps = rxKbps, txKbps = txKbps))
            prevRx = nowRx
            prevTx = nowTx
            prevTime = nowTime
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Runs a genuine HTTPS speed test against Cloudflare's public speed measurement endpoints.
     */
    suspend fun runSpeedTest(
        onUpdate: (SpeedTestState) -> Unit,
    ): SpeedTestState = withContext(Dispatchers.IO) {
        var state = SpeedTestState(phase = SpeedTestPhase.PING)
        onUpdate(state)

        try {
            // 1. Ping & Jitter (5 probes)
            val samples = mutableListOf<Long>()
            repeat(5) {
                if (!currentCoroutineContext().isActive) throw CancellationException()
                val startNs = System.nanoTime()
                val req = Request.Builder()
                    .url(PING_URL)
                    .header("Cache-Control", "no-store")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    resp.body?.bytes()
                    if (resp.isSuccessful) {
                        samples.add((System.nanoTime() - startNs) / 1_000_000L)
                    }
                }
            }
            if (samples.isEmpty()) {
                val errState = SpeedTestState(
                    phase = SpeedTestPhase.ERROR,
                    errorMessage = "تعذّر الوصول لخادم قياس السرعة. تأكد من اتصالك بالإنترنت.",
                )
                onUpdate(errState)
                return@withContext errState
            }
            val sortedPing = samples.sorted()
            val medianPing = sortedPing[sortedPing.size / 2].toInt().coerceAtLeast(1)
            val jitter = if (samples.size >= 2) {
                samples.zipWithNext { a, b -> abs(a - b) }.average().toInt()
            } else 0

            state = state.copy(
                phase = SpeedTestPhase.DOWNLOAD,
                pingMs = medianPing,
                jitterMs = jitter,
                liveGaugeMbps = 0f,
            )
            onUpdate(state)

            // 2. Real Download Test (up to 10 MB / max 7.5 seconds)
            val dlReq = Request.Builder()
                .url(DOWNLOAD_URL)
                .header("Cache-Control", "no-store")
                .get()
                .build()
            var finalDlMbps = 0f
            client.newCall(dlReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Download HTTP ${resp.code}")
                val stream = resp.body?.byteStream() ?: throw IOException("Empty download body")
                val buffer = ByteArray(16 * 1024)
                var totalBytes = 0L
                val startNs = System.nanoTime()
                var lastEmitNs = startNs
                val maxDurationNs = 7_500_000_000L

                while (currentCoroutineContext().isActive) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    totalBytes += read
                    val nowNs = System.nanoTime()
                    val elapsedNs = nowNs - startNs
                    if (elapsedNs >= 150_000_000L && nowNs - lastEmitNs >= 120_000_000L) {
                        val mbps = ((totalBytes * 8.0) / (elapsedNs / 1_000_000_000.0) / 1_000_000.0).toFloat()
                        finalDlMbps = mbps
                        state = state.copy(liveGaugeMbps = mbps, downloadMbps = mbps)
                        onUpdate(state)
                        lastEmitNs = nowNs
                    }
                    if (elapsedNs >= maxDurationNs) break
                }
                val elapsedSec = ((System.nanoTime() - startNs).coerceAtLeast(1_000_000L)) / 1_000_000_000.0
                finalDlMbps = ((totalBytes * 8.0) / elapsedSec / 1_000_000.0).toFloat()
            }

            state = state.copy(
                phase = SpeedTestPhase.UPLOAD,
                downloadMbps = finalDlMbps,
                liveGaugeMbps = 0f,
            )
            onUpdate(state)

            // 3. Real Upload Test (2 MB payload streamed with live progress)
            var finalUlMbps = 0f
            val ulTotalBytes = 2L * 1024L * 1024L
            val chunk = ByteArray(16 * 1024)
            val uploadStartNs = System.nanoTime()
            var lastUlEmitNs = uploadStartNs

            val body = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength(): Long = ulTotalBytes
                override fun writeTo(sink: BufferedSink) {
                    var written = 0L
                    while (written < ulTotalBytes) {
                        val toWrite = minOf(chunk.size.toLong(), ulTotalBytes - written).toInt()
                        sink.write(chunk, 0, toWrite)
                        sink.flush()
                        written += toWrite
                        val nowNs = System.nanoTime()
                        val elapsedNs = nowNs - uploadStartNs
                        if (elapsedNs >= 150_000_000L && nowNs - lastUlEmitNs >= 120_000_000L) {
                            val mbps = ((written * 8.0) / (elapsedNs / 1_000_000_000.0) / 1_000_000.0).toFloat()
                            finalUlMbps = mbps
                            onUpdate(state.copy(liveGaugeMbps = mbps, uploadMbps = mbps))
                            lastUlEmitNs = nowNs
                        }
                    }
                }
            }

            val ulReq = Request.Builder()
                .url(UPLOAD_URL)
                .header("Cache-Control", "no-store")
                .post(body)
                .build()
            client.newCall(ulReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    // Preserve real download & ping even if upload endpoint throttles
                    finalUlMbps = finalUlMbps.coerceAtLeast(0f)
                } else {
                    val elapsedSec = ((System.nanoTime() - uploadStartNs).coerceAtLeast(1_000_000L)) / 1_000_000_000.0
                    finalUlMbps = ((ulTotalBytes * 8.0) / elapsedSec / 1_000_000.0).toFloat()
                }
            }

            val done = SpeedTestState(
                phase = SpeedTestPhase.DONE,
                liveGaugeMbps = finalDlMbps,
                pingMs = medianPing,
                jitterMs = jitter,
                downloadMbps = finalDlMbps,
                uploadMbps = finalUlMbps,
                measuredAtMs = System.currentTimeMillis(),
            )
            onUpdate(done)
            done
        } catch (ce: CancellationException) {
            val reset = SpeedTestState(phase = SpeedTestPhase.IDLE)
            onUpdate(reset)
            throw ce
        } catch (ex: Exception) {
            val err = SpeedTestState(
                phase = SpeedTestPhase.ERROR,
                pingMs = state.pingMs,
                downloadMbps = state.downloadMbps,
                errorMessage = "فشل قياس السرعة: ${ex.localizedMessage ?: "تأكد من الاتصال بالإنترنت"}",
            )
            onUpdate(err)
            err
        }
    }

    companion object {
        private const val PING_URL = "https://speed.cloudflare.com/__down?bytes=0"
        private const val DOWNLOAD_URL = "https://speed.cloudflare.com/__down?bytes=10000000"
        private const val UPLOAD_URL = "https://speed.cloudflare.com/__up"
    }
}
