package com.gian.spechrecognitionprueba.ui.speech

data class SpeechRecognitionUiState(
    val modeloListo: Boolean = false,
    val estaEscuchando: Boolean = false,
    val estadoMensaje: String = "Verificando modelo...",
    val textoFinal: String = "",
    val textoParcial: String = ""
) {
    val textoTranscrito: String
        get() = buildString {
            append(textoFinal)
            if (textoParcial.isNotBlank()) {
                if (isNotEmpty()) append(" ")
                append(textoParcial)
            }
        }
}
