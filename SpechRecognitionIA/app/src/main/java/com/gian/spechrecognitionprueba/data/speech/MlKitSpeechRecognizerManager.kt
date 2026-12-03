package com.gian.spechrecognitionprueba.data.speech

import com.gian.spechrecognitionprueba.ui.speech.SpeechRecognitionUiState
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

class MlKitSpeechRecognizerManager(
    locale: Locale = Locale.forLanguageTag("es-ES"),
    preferredMode: Int = SpeechRecognizerOptions.Mode.MODE_ADVANCED,
) : SpeechRecognizerManager {

    private val _uiState = MutableStateFlow(SpeechRecognitionUiState())
    override val uiState: StateFlow<SpeechRecognitionUiState> = _uiState.asStateFlow()

    private val speechRecognizer: SpeechRecognizer = SpeechRecognition.getClient(
        speechRecognizerOptions {
            this.locale = locale
            this.preferredMode = preferredMode
        },
    )

    override suspend fun inicializar() {
        when (speechRecognizer.checkStatus()) {
            FeatureStatus.DOWNLOADABLE -> {
                speechRecognizer.download().collect { downloadStatus ->
                    when (downloadStatus) {
                        is DownloadStatus.DownloadStarted -> {
                            _uiState.update { it.copy(estadoMensaje = "Iniciando descarga del modelo...") }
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
                _uiState.update { it.copy(estadoMensaje = "El modelo ya se está descargando...") }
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

    override suspend fun hablar() {
        val (modeloListo, estaEscuchando) = _uiState.value
        if (!modeloListo || estaEscuchando) return

        _uiState.update {
            it.copy(
                estaEscuchando = true,
                estadoMensaje = "Escuchando...",
                textoParcial = "",
            )
        }

        val request = speechRecognizerRequest {
            audioSource = AudioSource.fromMic()
        }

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

    override suspend fun detener() {
        if (!_uiState.value.estaEscuchando) return
        speechRecognizer.stopRecognition()
    }

    override fun limpiarTexto() {
        _uiState.update {
            it.copy(
                textoFinal = "",
                textoParcial = "",
            )
        }
    }

    override fun onPermisoDenegado() {
        _uiState.update {
            it.copy(estadoMensaje = "Se necesita permiso de micrófono para usar el reconocimiento de voz")
        }
    }

    override fun liberar() {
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
}
