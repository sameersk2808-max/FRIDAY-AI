package com.friday.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class FridayWakeWordService : Service() {
    companion object {
        const val ACTION_START = "com.friday.ai.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.friday.ai.action.STOP_WAKE_WORD"
        const val ACTION_HANDOFF = "com.friday.ai.action.HANDOFF_WAKE_WORD"
        @JvmField @Volatile var active = false
        private const val CHANNEL_ID = "friday_wake_word"
        private const val NOTIFICATION_ID = 81
        private const val SAMPLE_RATE = 16000
    }

    private val running = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var retryDelayMs = 1500L
    private val retryRunnable = Runnable { if (getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false) && !handoff && !running.get()) startKeywordLoop() }

    private fun scheduleRecovery() {
        if (!getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false) || handoff) return
        mainHandler.removeCallbacks(retryRunnable)
        mainHandler.postDelayed(retryRunnable, retryDelayMs)
        retryDelayMs = (retryDelayMs * 2).coerceAtMost(30000L)
    }
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var spotter: KeywordSpotter? = null
    @Volatile private var stream: com.k2fsa.sherpa.onnx.OnlineStream? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var handoff = false

    override fun onCreate() {
        super.onCreate()
        active = true
        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        FridayVoice.setState("Wake word ON · listening")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                getSharedPreferences("friday_wake", MODE_PRIVATE).edit().putBoolean("enabled", false).apply()
                running.set(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_HANDOFF -> {
                handoff = true
                running.set(false)
                stopRecorder()
                mainHandler.postDelayed({
                    try {
                        startForegroundService(Intent(this, FridayVoice::class.java).setAction(FridayVoice.LISTEN))
                    } catch (_: Exception) {
                        FridayVoice.setState("Could not start voice listening")
                    }
                    stopSelf()
                }, 350)
                return START_NOT_STICKY
            }
        }

        if (!running.get()) { retryDelayMs = 1500L; mainHandler.removeCallbacks(retryRunnable); startKeywordLoop() }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "FRIDAY wake-word microphone", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun buildNotification(): Notification {
        val stopIntent = PendingIntent.getService(
            this, 81, Intent(this, FridayWakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("FRIDAY wake word is active")
            .setContentText("Microphone is listening on-device for “Hey FRIDAY”. Tap Stop to turn it off.")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
            .build()
    }

    private fun startKeywordLoop() {
        running.set(true)
        worker = thread(name = "FridayWakeWord") {
            var detected = false
            var localSpotter: KeywordSpotter? = null
            var localStream: com.k2fsa.sherpa.onnx.OnlineStream? = null
            try {
                val modelDir = "friday-kws"
                val modelConfig = OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(
                        encoder = "$modelDir/encoder-epoch-13-avg-2-chunk-16-left-64.int8.onnx",
                        decoder = "$modelDir/decoder-epoch-13-avg-2-chunk-16-left-64.onnx",
                        joiner = "$modelDir/joiner-epoch-13-avg-2-chunk-16-left-64.int8.onnx"
                    ),
                    tokens = "$modelDir/tokens.txt",
                    numThreads = 2,
                    provider = "cpu",
                    modelType = "zipformer2",
                    modelingUnit = "cjkchar"
                )
                val config = KeywordSpotterConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = modelConfig,
                    keywordsFile = "$modelDir/keywords.txt",
                    keywordsScore = 1.5f,
                    keywordsThreshold = 0.25f,
                    numTrailingBlanks = 1
                )
                localSpotter = KeywordSpotter(assetManager = assets, config = config)
                spotter = localSpotter
                localStream = localSpotter.createStream()
                stream = localStream

                val minBuffer = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBuffer <= 0) throw IllegalStateException("Unsupported microphone format")
                val audio = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBuffer * 2, SAMPLE_RATE / 5 * 2)
                )
                if (audio.state != AudioRecord.STATE_INITIALIZED) {
                    audio.release()
                    throw IllegalStateException("Microphone could not be initialized")
                }
                recorder = audio
                audio.startRecording()
                FridayVoice.setState("Wake word ready · listening")
                Log.i("FridayWakeWord", "KeywordSpotter initialized; starting 16 kHz microphone stream")
                val buffer = ShortArray(SAMPLE_RATE / 10)
                var chunksSinceLevelLog = 0
                var peakSinceLevelLog = 0f
                var decodeCount = 0
                while (running.get()) {
                    val count = audio.read(buffer, 0, buffer.size)
                    if (count < 0) throw IllegalStateException("AudioRecord read failed: $count")
                    if (count == 0) continue
                    val samples = FloatArray(count) { buffer[it] / 32768.0f }
                    for (sample in samples) peakSinceLevelLog = maxOf(peakSinceLevelLog, kotlin.math.abs(sample))
                    chunksSinceLevelLog++
                    if (chunksSinceLevelLog >= 50) {
                        val levelPercent = (peakSinceLevelLog * 100).toInt().coerceIn(0, 100)
                        Log.i("FridayWakeWord", "Microphone audio active; peak=" + peakSinceLevelLog + "; level=" + levelPercent + "%; KWS decodes=" + decodeCount)
                        val diagnosticState = if (decodeCount == 0) {
                            "Wake mic " + levelPercent + "% · KWS waiting"
                        } else {
                            "Wake KWS active · " + decodeCount + " decodes · mic " + levelPercent + "%"
                        }
                        FridayVoice.setState(diagnosticState)
                        chunksSinceLevelLog = 0
                        peakSinceLevelLog = 0f
                    }
                    localStream.acceptWaveform(samples, sampleRate = SAMPLE_RATE)
                    while (localSpotter.isReady(localStream)) {
                        localSpotter.decode(localStream)
                        decodeCount++
                        val result = localSpotter.getResult(localStream).keyword.trim()
                        if (result.isNotEmpty()) {
                            Log.i("FridayWakeWord", "Keyword candidate detected: " + result)
                            FridayVoice.setState("Hey FRIDAY detected · listening")
                            localSpotter.reset(localStream)
                            detected = true
                            handoff = true
                            running.set(false)
                            break
                        }
                    }
                    if (detected) break
                }
            } catch (e: Exception) {
                Log.e("FridayWakeWord", "Wake-word engine failed", e)
                FridayVoice.setState("Wake-word engine unavailable")
            } finally {
                try { localStream?.release() } catch (_: Exception) {}
                try { localSpotter?.release() } catch (_: Exception) {}
                stream = null
                spotter = null
                stopRecorder()
                if (detected && getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false)) {
                    mainHandler.postDelayed({
                        try {
                            startForegroundService(Intent(this, FridayVoice::class.java).setAction(FridayVoice.LISTEN))
                        } catch (_: Exception) {
                            FridayVoice.setState("Could not start voice listening")
                        }
                        stopSelf()
                    }, 250)
                } else if (!handoff && getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false)) {
                    running.set(false)
                    FridayVoice.setState("Wake word recovering…")
                    scheduleRecovery()
                }
            }
        }
    }

    private fun stopRecorder() {
        val audio = recorder
        recorder = null
        try { if (audio?.recordingState == AudioRecord.RECORDSTATE_RECORDING) audio.stop() } catch (_: Exception) {}
        try { audio?.release() } catch (_: Exception) {}
    }

    override fun onDestroy() {
        running.set(false)
        mainHandler.removeCallbacks(retryRunnable)
        stopRecorder()
        active = false
        if (!handoff && getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false)) {
            FridayVoice.setState("Wake word recovering…")
            mainHandler.postDelayed({
                if (getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false) && !handoff) {
                    try { startForegroundService(Intent(this, FridayWakeWordService::class.java).setAction(ACTION_START)) } catch (_: Exception) { FridayVoice.setState("Open FRIDAY to resume wake word") }
                }
            }, 1500)
        } else if (!getSharedPreferences("friday_wake", MODE_PRIVATE).getBoolean("enabled", false)) {
            FridayVoice.setState("Mic OFF")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
