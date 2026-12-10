package com.gian.spechrecognitionprueba.live

sealed interface GeminiLiveEvent {
    data object Conectando : GeminiLiveEvent
    data object Escuchando : GeminiLiveEvent
    data class FragmentoTranscrito(val texto: String) : GeminiLiveEvent
    data object TurnoCompletado : GeminiLiveEvent
    data class SesionFinalizada(val motivo: String) : GeminiLiveEvent
    data class Error(val mensaje: String) : GeminiLiveEvent
}
