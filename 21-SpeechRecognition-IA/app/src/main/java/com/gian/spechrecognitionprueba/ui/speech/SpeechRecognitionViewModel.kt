package com.gian.spechrecognitionprueba.ui.speech

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gian.spechrecognitionprueba.SpeechRecognitionApp
import com.gian.spechrecognitionprueba.live.GeminiLiveEvent
import com.gian.spechrecognitionprueba.live.GeminiLiveTranscriber
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SpeechRecognitionViewModel(
    private val transcriber: GeminiLiveTranscriber,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SpeechRecognitionUiState())
    val uiState: StateFlow<SpeechRecognitionUiState> = _uiState.asStateFlow()

    private var transcripcionJob: Job? = null

    fun iniciarEscucha() {
        val state = _uiState.value
        if (state.estaConectando || state.estaEscuchando) return

        transcripcionJob = viewModelScope.launch {
            try {
                transcriber.iniciarTranscripcion().collect(::procesarEventoLive)
            } finally {
                confirmarTextoParcial()
                actualizarEstado(
                    estaConectando = false,
                    estaEscuchando = false,
                )
                transcripcionJob = null
            }
        }
    }

    fun detenerEscucha() {
        val state = _uiState.value
        if (!state.estaEscuchando && !state.estaConectando) return

        transcriber.detener()
        transcripcionJob?.cancel()
        transcripcionJob = null

        confirmarTextoParcial()
        actualizarEstado(
            estaConectando = false,
            estaEscuchando = false,
            estadoMensaje = "Escucha finalizada",
        )
    }

    fun limpiarTexto() {
        actualizarEstado(
            textoFinal = "",
            textoParcial = "",
        )
    }

    fun onPermisoDenegado() {
        actualizarEstado(
            estadoMensaje = "Se necesita permiso de micrófono para usar el reconocimiento de voz",
        )
    }

    private fun procesarEventoLive(evento: GeminiLiveEvent) {
        when (evento) {
            GeminiLiveEvent.Conectando -> actualizarEstado(
                estaConectando = true,
                estaEscuchando = false,
                estadoMensaje = "Conectando con Gemini Live...",
            )

            GeminiLiveEvent.Escuchando -> actualizarEstado(
                estaConectando = false,
                estaEscuchando = true,
                estadoMensaje = "Escuchando...",
            )

            is GeminiLiveEvent.FragmentoTranscrito -> {
                _uiState.update { state ->
                    state.copy(textoParcial = state.textoParcial + evento.texto)
                }
            }

            GeminiLiveEvent.TurnoCompletado -> confirmarTextoParcial()

            is GeminiLiveEvent.SesionFinalizada -> {
                confirmarTextoParcial()
                actualizarEstado(
                    estaConectando = false,
                    estaEscuchando = false,
                    estadoMensaje = evento.motivo,
                )
            }

            is GeminiLiveEvent.Error -> {
                confirmarTextoParcial()
                actualizarEstado(
                    estaConectando = false,
                    estaEscuchando = false,
                    estadoMensaje = evento.mensaje,
                )
            }
        }
    }

    private fun actualizarEstado(
        estaConectando: Boolean? = null,
        estaEscuchando: Boolean? = null,
        estadoMensaje: String? = null,
        textoFinal: String? = null,
        textoParcial: String? = null,
    ) {
        _uiState.update { state ->
            state.copy(
                estaConectando = estaConectando ?: state.estaConectando,
                estaEscuchando = estaEscuchando ?: state.estaEscuchando,
                estadoMensaje = estadoMensaje ?: state.estadoMensaje,
                textoFinal = textoFinal ?: state.textoFinal,
                textoParcial = textoParcial ?: state.textoParcial,
            )
        }
    }

    private fun confirmarTextoParcial() {
        _uiState.update { state ->
            val textoConfirmado = sequenceOf(state.textoFinal, state.textoParcial.trim())
                .filter(String::isNotBlank)
                .joinToString(separator = "\n")

            state.copy(
                textoFinal = textoConfirmado,
                textoParcial = "",
            )
        }
    }

    override fun onCleared() {
        transcriber.detener()
        transcripcionJob?.cancel()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SpeechRecognitionApp
                SpeechRecognitionViewModel(transcriber = app.geminiLiveTranscriber)
            }
        }
    }
}
