package com.gian.spechrecognitionprueba.ui.speech

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.gian.spechrecognitionprueba.data.speech.MlKitSpeechRecognizerManager
import com.gian.spechrecognitionprueba.data.speech.SpeechRecognizerManager
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SpeechRecognitionViewModel(
    private val speechManager: SpeechRecognizerManager,
) : ViewModel() {

    val uiState: StateFlow<SpeechRecognitionUiState> = speechManager.uiState

    init {
        viewModelScope.launch {
            speechManager.inicializar()
        }
    }

    fun iniciarEscucha() {
        viewModelScope.launch {
            speechManager.hablar()
        }
    }

    fun detenerEscucha() {
        viewModelScope.launch {
            speechManager.detener()
        }
    }

    fun limpiarTexto() = speechManager.limpiarTexto()

    fun onPermisoDenegado() = speechManager.onPermisoDenegado()

    override fun onCleared() = speechManager.liberar()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SpeechRecognitionViewModel(
                    speechManager = MlKitSpeechRecognizerManager(),
                )
            }
        }
    }
}
