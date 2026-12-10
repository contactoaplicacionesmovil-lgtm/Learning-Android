package com.gian.spechrecognitionprueba.live

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(PublicPreviewAPI::class)
class GeminiLiveTranscriber {

    private val liveModel: LiveGenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = LIVE_MODEL_NAME,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                inputAudioTranscription = AudioTranscriptionConfig()
            },
            systemInstruction = content {
                text("Eres un transcriptor en tiempo real. Solo escucha al usuario y no hables.")
            },
        )
    }

    @Volatile
    private var sesionActiva: LiveSession? = null

    fun detener() {
        runCatching { sesionActiva?.stopReceiving() }
    }

    fun iniciarTranscripcion(): Flow<GeminiLiveEvent> = channelFlow {
        send(GeminiLiveEvent.Conectando)

        var session: LiveSession? = null
        var audioRecord: AudioRecord? = null
        var envioAudioJob: Job? = null

        try {
            val activeSession = liveModel.connect().also {
                session = it
                sesionActiva = it
            }
            val activeRecorder = crearAudioRecord().also { audioRecord = it }

            send(GeminiLiveEvent.Escuchando)

            coroutineScope {
                envioAudioJob = launch(Dispatchers.IO) {
                    try {
                        enviarAudioAlServidor(activeSession, activeRecorder)
                    } catch (e: Exception) {
                        runCatching { activeSession.stopReceiving() }
                        throw e
                    }
                }

                recibirTranscripciones(activeSession) { evento ->
                    send(evento)
                }
                envioAudioJob.cancel()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SecurityException) {
            send(GeminiLiveEvent.Error("Se necesita permiso de micrófono para escuchar"))
        } catch (e: Exception) {
            Log.e(TAG, "Error en sesión Gemini Live", e)
            send(
                GeminiLiveEvent.Error(
                    "Error de conexión: ${e.localizedMessage ?: "No se pudo conectar"}",
                ),
            )
        } finally {
            if (sesionActiva === session) {
                sesionActiva = null
            }
            cerrarRecursos(envioAudioJob, audioRecord, session)
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun recibirTranscripciones(
        session: LiveSession,
        onEvento: suspend (GeminiLiveEvent) -> Unit,
    ) {
        var finalizadaConEvento = false
        session.receive()
            .takeWhile { message ->
                when (message) {
                    is LiveServerContent -> {
                        val chunk = message.inputTranscription?.text
                        Log.d(
                            TAG,
                            "LiveServerContent: input='${chunk.orEmpty()}', output='${message.outputTranscription?.text.orEmpty()}', turnComplete=${message.turnComplete}, interrupted=${message.interrupted}",
                        )
                        if (!chunk.isNullOrEmpty()) {
                            onEvento(GeminiLiveEvent.FragmentoTranscrito(chunk))
                        }

                        if (message.turnComplete) {
                            onEvento(GeminiLiveEvent.TurnoCompletado)
                        }
                        true
                    }

                    is LiveServerGoAway -> {
                        Log.d(TAG, "LiveServerGoAway: timeLeft=${message.timeLeft}")
                        finalizadaConEvento = true
                        onEvento(
                            GeminiLiveEvent.SesionFinalizada("Sesión finalizada por el servidor"),
                        )
                        false
                    }

                    else -> {
                        Log.d(TAG, "LiveServerMessage recibido: ${message::class.simpleName}")
                        true
                    }
                }
            }
            .collect()

        Log.d(TAG, "Flujo receive() finalizado (isClosed=${session.isClosed()})")
        if (!finalizadaConEvento && session.isClosed() && currentCoroutineContext().isActive) {
            onEvento(GeminiLiveEvent.SesionFinalizada("Conexión cerrada por el servidor"))
        }
    }

    private suspend fun enviarAudioAlServidor(
        session: LiveSession,
        audioRecord: AudioRecord,
    ) {
        val buffer = ByteArray(AUDIO_CHUNK_SIZE_BYTES)
        audioRecord.startRecording()

        var chunksEnviados = 0
        var picoVentana = 0

        while (currentCoroutineContext().isActive) {
            val bytesRead = audioRecord.read(buffer, 0, buffer.size)
            if (bytesRead > 0) {
                picoVentana = maxOf(picoVentana, calcularPicoPcm16(buffer, bytesRead))
                val audioChunk = buffer.copyOf(bytesRead)
                session.sendAudioRealtime(
                    InlineData(audioChunk, AUDIO_MIME_TYPE),
                )
                chunksEnviados++
                if (chunksEnviados % 10 == 0) {
                    Log.d(TAG, "Audio enviado: chunks=$chunksEnviados, peak=$picoVentana")
                    picoVentana = 0
                }
            } else if (bytesRead < 0) {
                throw IllegalStateException("Error leyendo audio del micrófono ($bytesRead)")
            }
        }
    }

    private fun calcularPicoPcm16(buffer: ByteArray, length: Int): Int {
        var maxPeak = 0
        var i = 0
        while (i + 1 < length) {
            val sample = ((buffer[i + 1].toInt() shl 8) or (buffer[i].toInt() and 0xFF)).toShort()
            val absSample = kotlin.math.abs(sample.toInt())
            if (absSample > maxPeak) maxPeak = absSample
            i += 2
        }
        return maxPeak
    }

    @SuppressLint("MissingPermission")
    private fun crearAudioRecord(): AudioRecord {
        val minBufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        require(minBufferSize > 0) {
            "No se pudo determinar el tamaño de buffer de audio ($minBufferSize)"
        }

        val bufferSize = maxOf(minBufferSize * 2, AUDIO_CHUNK_SIZE_BYTES)
        val audioRecord = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE_HZ)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(bufferSize)
            .build()

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            throw IllegalStateException("No se pudo inicializar el micrófono")
        }
        return audioRecord
    }

    private suspend fun cerrarRecursos(
        envioAudioJob: Job?,
        audioRecord: AudioRecord?,
        session: LiveSession?,
    ) = withContext(NonCancellable + Dispatchers.IO) {
        if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
            runCatching { audioRecord.stop() }
        }
        envioAudioJob?.cancelAndJoin()
        runCatching { audioRecord?.release() }
        runCatching { session?.stopReceiving() }
        runCatching { session?.close() }
    }

    private companion object {
        const val TAG = "GeminiLiveTranscriber"
        const val LIVE_MODEL_NAME = "gemini-3.1-flash-live-preview"
        const val SAMPLE_RATE_HZ = 16_000
        const val AUDIO_CHUNK_SIZE_BYTES = 3_200 // ~100 ms de audio PCM 16-bit mono a 16 kHz
        const val AUDIO_MIME_TYPE = "audio/pcm;rate=16000"
    }
}
