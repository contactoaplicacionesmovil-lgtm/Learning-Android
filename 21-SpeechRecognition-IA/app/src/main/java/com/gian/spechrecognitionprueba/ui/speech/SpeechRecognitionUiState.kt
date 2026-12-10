package com.gian.spechrecognitionprueba.ui.speech

data class SpeechRecognitionUiState(
    val modeloListo: Boolean = true,
    val estaConectando: Boolean = false,
    val estaEscuchando: Boolean = false,
    val estadoMensaje: String = "Listo para escuchar con Gemini Live",
    val textoFinal: String = "",
    val textoParcial: String = ""
) {
    val textoTranscrito: String
        get() = buildString {
            append(textoFinal)
            val parcial = textoParcial.trimStart()
            if (parcial.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(parcial)
            }
        }
}
