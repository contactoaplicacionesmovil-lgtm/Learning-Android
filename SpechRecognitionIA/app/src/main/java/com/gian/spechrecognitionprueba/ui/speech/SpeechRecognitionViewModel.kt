package com.gian.spechrecognitionprueba.ui.speech

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.DownloadStatus as FirebaseDownloadStatus
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.InferenceMode
import com.google.firebase.ai.OnDeviceConfig
import com.google.firebase.ai.OnDeviceModelStatus
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerRequest
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

class SpeechRecognitionViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SpeechRecognitionUiState())
    val uiState: StateFlow<SpeechRecognitionUiState> = _uiState.asStateFlow()

    private val speechRecognizer: SpeechRecognizer = SpeechRecognition.getClient(
        speechRecognizerOptions {
            locale = Locale.forLanguageTag("es-ES")
            preferredMode = SpeechRecognizerOptions.Mode.MODE_ADVANCED
        },
    )

    @OptIn(PublicPreviewAPI::class)
    private val generativeModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.1-flash-live-preview",
            onDeviceConfig = OnDeviceConfig(mode = InferenceMode.PREFER_ON_DEVICE),
        )
    }

    init {
        cargarSpeechRecognition()
        viewModelScope.launch {
            prepararModeloFirebaseAI()
            probarIA()
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun prepararModeloFirebaseAI() {

        try {
            val onDeviceExtension = generativeModel.onDeviceExtension ?: run {
                Log.w(TAG_FIREBASE_AI, "On-device extension is unavailable")
                return
            }

            when (onDeviceExtension.checkStatus()) {
                OnDeviceModelStatus.UNAVAILABLE -> {
                    Log.w(TAG_FIREBASE_AI, "On-device model is unavailable")
                }

                OnDeviceModelStatus.DOWNLOADABLE -> {
                    onDeviceExtension.download().collect { downloadStatus ->
                        when (downloadStatus) {
                            is FirebaseDownloadStatus.DownloadStarted ->
                                Log.i(
                                    TAG_FIREBASE_AI,
                                    "Starting download - ${downloadStatus.bytesToDownload} bytes",
                                )

                            is FirebaseDownloadStatus.DownloadInProgress ->
                                Log.i(
                                    TAG_FIREBASE_AI,
                                    "Download in progress: ${downloadStatus.totalBytesDownloaded} bytes downloaded",
                                )

                            is FirebaseDownloadStatus.DownloadCompleted -> {
                                Log.i(TAG_FIREBASE_AI, "On-device model download complete")
                                onDeviceExtension.warmUp()
                            }

                            is FirebaseDownloadStatus.DownloadFailed ->
                                Log.e(
                                    TAG_FIREBASE_AI,
                                    "Download failed",
                                    downloadStatus.exception,
                                )
                        }
                    }
                }

                OnDeviceModelStatus.DOWNLOADING -> {
                    Log.i(TAG_FIREBASE_AI, "On-device model is being downloaded")
                }

                OnDeviceModelStatus.AVAILABLE -> {
                    Log.i(TAG_FIREBASE_AI, "On-device model is available")
                    onDeviceExtension.warmUp()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG_FIREBASE_AI, "Error checking or downloading on-device model", e)
        }

    }

    suspend fun probarIA() {

        try {
            val prompt = "Write a story about a magic backpack."
            val response = generativeModel.generateContent(prompt)
            Log.i(TAG_FIREBASE_AI, response.text.orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG_FIREBASE_AI, "Error en probarIA", e)
        }
    }

    private fun cargarSpeechRecognition() {
        viewModelScope.launch {
            when (speechRecognizer.checkStatus()) {
                FeatureStatus.DOWNLOADABLE -> {
                    speechRecognizer.download().collect { downloadStatus ->
                        when (downloadStatus) {
                            is DownloadStatus.DownloadStarted -> {
                                _uiState.update {
                                    it.copy(estadoMensaje = "Iniciando descarga del modelo...")
                                }
                            }

                            is DownloadStatus.DownloadProgress -> {
                                _uiState.update {
                                    it.copy(
                                        estadoMensaje = "Descargando modelo (${downloadStatus.totalBytesDownloaded} bytes)...",
                                    )
                                }
                            }

                            is DownloadStatus.DownloadCompleted -> {
                                _uiState.update {
                                    it.copy(
                                        modeloListo = true,
                                        estadoMensaje = "Modelo listo para escuchar",
                                    )
                                }
                            }

                            is DownloadStatus.DownloadFailed -> {
                                _uiState.update {
                                    it.copy(
                                        modeloListo = false,
                                        estadoMensaje = mapearError(downloadStatus.e),
                                    )
                                }
                            }
                        }
                    }
                }

                FeatureStatus.AVAILABLE -> {
                    speechRecognizer.warmup()
                    _uiState.update {
                        it.copy(
                            modeloListo = true,
                            estadoMensaje = "Modelo listo para escuchar",
                        )
                    }
                }

                FeatureStatus.DOWNLOADING -> {
                    _uiState.update {
                        it.copy(estadoMensaje = "El modelo ya se está descargando...")
                    }
                }

                FeatureStatus.UNAVAILABLE -> {
                    _uiState.update {
                        it.copy(
                            modeloListo = false,
                            estadoMensaje = "Reconocimiento de voz no disponible en este dispositivo",
                        )
                    }
                }

                else -> {
                    _uiState.update {
                        it.copy(
                            modeloListo = false,
                            estadoMensaje = "Estado desconocido del modelo",
                        )
                    }
                }
            }
        }
    }

    fun iniciarEscucha() {
        val (modeloListo, estaEscuchando) = _uiState.value
        if (!modeloListo || estaEscuchando) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    estaEscuchando = true,
                    estadoMensaje = "Escuchando...",
                    textoParcial = "",
                )
            }

            val request: SpeechRecognizerRequest =
                speechRecognizerRequest { audioSource = AudioSource.fromMic() }

            try {
                speechRecognizer.startRecognition(request).collect { response ->
                    when (response) {
                        is SpeechRecognizerResponse.PartialTextResponse -> {
                            _uiState.update { it.copy(textoParcial = response.text) }
                        }

                        is SpeechRecognizerResponse.FinalTextResponse -> {
                            _uiState.update { state ->
                                val nuevoTextoFinal = when {
                                    response.text.isBlank() -> state.textoFinal
                                    state.textoFinal.isBlank() -> response.text
                                    else -> "${state.textoFinal} ${response.text}"
                                }
                                state.copy(
                                    textoFinal = nuevoTextoFinal,
                                    textoParcial = "",
                                )
                            }
                        }

                        is SpeechRecognizerResponse.AudioLevelResponse -> {
                            // Nivel de volumen del micrófono: response.audioLevel
                        }

                        is SpeechRecognizerResponse.CompletedResponse -> {
                            _uiState.update { it.copy(estadoMensaje = "Escucha finalizada") }
                        }

                        is SpeechRecognizerResponse.ErrorResponse -> {
                            _uiState.update { it.copy(estadoMensaje = mapearError(response.e)) }
                        }
                    }
                }
            } finally {
                _uiState.update { it.copy(estaEscuchando = false) }
            }
        }
    }

    fun detenerEscucha() {
        if (!_uiState.value.estaEscuchando) return

        viewModelScope.launch {
            speechRecognizer.stopRecognition()
        }
    }

    fun limpiarTexto() {
        _uiState.update {
            it.copy(
                textoFinal = "",
                textoParcial = "",
            )
        }
    }

    fun onPermisoDenegado() {
        _uiState.update {
            it.copy(estadoMensaje = "Se necesita permiso de micrófono para usar el reconocimiento de voz")
        }
    }

    override fun onCleared() {
        speechRecognizer.close()
    }

    private fun mapearError(e: GenAiException): String = when (e.errorCode) {
        GenAiException.ErrorCode.NOT_AVAILABLE -> "Función no disponible en este dispositivo."
        GenAiException.ErrorCode.NOT_ENOUGH_DISK_SPACE -> "No hay suficiente espacio de almacenamiento."
        GenAiException.ErrorCode.BUSY -> "El servicio está ocupado. Intenta nuevamente en unos segundos."
        GenAiException.ErrorCode.CANCELLED -> "Reconocimiento cancelado."
        GenAiException.ErrorCode.BACKGROUND_USE_BLOCKED -> "Solo se puede usar con la app en primer plano."
        GenAiException.ErrorCode.AICORE_INCOMPATIBLE -> "AICore no está instalado o requiere actualización."
        GenAiException.ErrorCode.AUDIO_BUFFER_OVERFLOW -> "Error procesando el audio del micrófono."
        else -> "Error (${e.errorCode}): ${e.message.orEmpty()}"
    }

    private companion object {
        const val TAG_FIREBASE_AI = "FIREBASE-AI-LOGIC"
    }
}
