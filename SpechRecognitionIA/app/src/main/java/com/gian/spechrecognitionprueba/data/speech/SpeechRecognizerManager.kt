package com.gian.spechrecognitionprueba.data.speech

import com.gian.spechrecognitionprueba.ui.speech.SpeechRecognitionUiState
import kotlinx.coroutines.flow.StateFlow

interface SpeechRecognizerManager {
    val uiState: StateFlow<SpeechRecognitionUiState>
    suspend fun inicializar()
    suspend fun hablar()
    suspend fun detener()
    fun limpiarTexto()
    fun onPermisoDenegado()
    fun liberar()
}
