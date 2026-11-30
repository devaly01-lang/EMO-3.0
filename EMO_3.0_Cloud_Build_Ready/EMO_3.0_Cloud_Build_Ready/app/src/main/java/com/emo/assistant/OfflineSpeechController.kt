package com.emo.assistant

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

/** Vosk ASR is entirely local. Wake mode is opt-in and runs only while EMO is foregrounded. */
class OfflineSpeechController(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onWake: () -> Unit,
    private val onError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val listening = AtomicBoolean(false)
    @Volatile private var model: Model? = null
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var closing = false

    @Synchronized
    fun prepareModel(): Boolean {
        if (model != null) return true
        val root = File(context.filesDir, MODEL_DIRECTORY)
        val requiredFiles = listOf(
            File(root, "am/final.mdl"),
            File(root, "conf/mfcc.conf"),
            File(root, "graph/HCLG.fst")
        )
        if (requiredFiles.any { !it.isFile || it.length() == 0L }) {
            root.deleteRecursively()
            root.mkdirs()
            val buffer = ByteArray(64 * 1024)
            try {
                context.assets.open(MODEL_ARCHIVE).use { source ->
                    ZipInputStream(source.buffered()).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            val output = File(context.filesDir, entry.name).canonicalFile
                            val base = context.filesDir.canonicalFile
                            require(output.path.startsWith(base.path + File.separator)) { "Unsafe path in model archive." }
                            if (entry.isDirectory) output.mkdirs() else {
                                output.parentFile?.mkdirs()
                                FileOutputStream(output).use { sink ->
                                    while (true) {
                                        val count = zip.read(buffer)
                                        if (count < 0) break
                                        sink.write(buffer, 0, count)
                                    }
                                }
                            }
                            zip.closeEntry()
                        }
                    }
                }
            } catch (error: Exception) {
                root.deleteRecursively()
                throw IllegalStateException("Could not install the offline English speech model: ${error.message}", error)
            }
        }
        check(requiredFiles.all { it.isFile && it.length() > 0L }) { "The offline speech model is incomplete." }
        model = Model(root.absolutePath)
        return true
    }

    @Synchronized
    fun start(wakeMode: Boolean) {
        if (closing) return
        val previousWorker = worker
        if (previousWorker != null && previousWorker.isAlive) {
            runCatching { previousWorker.join(1_000) }
            if (previousWorker.isAlive) {
                postError("The microphone is still closing. Please try again in a moment.")
                return
            }
        }
        if (!listening.compareAndSet(false, true)) return
        val loadedModel = model
        if (loadedModel == null) {
            listening.set(false)
            postError("The speech model is not ready yet. Please try again.")
            return
        }
        worker = Thread({ recordLoop(loadedModel, wakeMode) }, "EMO-Vosk-Audio").apply { isDaemon = true; start() }
    }

    private fun recordLoop(loadedModel: Model, wakeMode: Boolean) {
        var recognizer: Recognizer? = null
        var audio: AudioRecord? = null
        try {
            val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(minBuffer > 0) { "This device does not support the required 16 kHz microphone format." }
            val bufferBytes = maxOf(minBuffer * 2, SAMPLE_RATE)
            audio = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
            check(audio.state == AudioRecord.STATE_INITIALIZED) { "The microphone could not be initialized." }
            recorder = audio
            recognizer = Recognizer(loadedModel, SAMPLE_RATE.toFloat())
            val samples = ShortArray(bufferBytes / 2)
            var waitingForWake = wakeMode
            audio.startRecording()
            while (listening.get()) {
                val count = audio.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                if (count < 0) error("Microphone input stopped unexpectedly ($count). Please tap MIC to try again.")
                if (count == 0) continue
                val pcm = ByteArray(count * 2)
                for (i in 0 until count) {
                    val sample = samples[i].toInt()
                    pcm[i * 2] = (sample and 0xff).toByte()
                    pcm[i * 2 + 1] = ((sample shr 8) and 0xff).toByte()
                }
                if (recognizer.acceptWaveForm(pcm, pcm.size)) {
                    val text = JSONObject(recognizer.result).optString("text", "").trim()
                    if (text.isNotBlank()) {
                        if (!wakeMode) {
                            postFinal(text)
                            listening.set(false)
                        } else {
                            val normalized = text.lowercase()
                            val wakeIndex = normalized.indexOf("hey emo").takeIf { it >= 0 }
                                ?: normalized.indexOf("hey emu").takeIf { it >= 0 }
                            if (waitingForWake && wakeIndex != null) {
                                val command = text.substring((wakeIndex + 7).coerceAtMost(text.length)).trim(' ', ',', '.', '!', '?')
                                if (command.isNotBlank()) {
                                    postFinal(command)
                                    waitingForWake = true
                                } else {
                                    postWake()
                                    waitingForWake = false
                                }
                            } else if (!waitingForWake) {
                                postFinal(text)
                                waitingForWake = true
                            }
                        }
                    }
                } else if (!wakeMode) {
                    val partial = JSONObject(recognizer.partialResult).optString("partial", "").trim()
                    if (partial.isNotBlank()) postPartial(partial)
                }
            }
        } catch (error: Exception) {
            if (listening.get()) postError(error.message ?: "Speech recognition failed.")
        } finally {
            listening.set(false)
            runCatching { audio?.stop() }
            runCatching { audio?.release() }
            recorder = null
            runCatching { recognizer?.close() }
            worker = null
            if (closing) {
                runCatching { model?.close() }
                model = null
            }
        }
    }

    fun stop() {
        listening.set(false)
        runCatching { recorder?.stop() }
    }

    @Synchronized
    fun close() {
        closing = true
        stop()
        val activeWorker = worker
        if (activeWorker != null && activeWorker !== Thread.currentThread()) {
            runCatching { activeWorker.join(1_500) }
        }
        if (worker == null || worker?.isAlive == false) {
            runCatching { model?.close() }
            model = null
        }
    }

    private fun postPartial(value: String) = mainHandler.post { onPartial(value) }
    private fun postFinal(value: String) = mainHandler.post { onFinal(value) }
    private fun postWake() = mainHandler.post { onWake() }
    private fun postError(value: String) = mainHandler.post { onError(value) }

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val MODEL_DIRECTORY = "vosk-model-small-en-us-0.15"
        private const val MODEL_ARCHIVE = "vosk-model-small-en-us-0.15.zip"
    }
}
