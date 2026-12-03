package com.gian.spechrecognitionprueba

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gian.spechrecognitionprueba.ui.speech.SpeechRecognitionScreen
import com.gian.spechrecognitionprueba.ui.speech.SpeechRecognitionViewModel
import com.gian.spechrecognitionprueba.ui.theme.SpechRecognitionPruebaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SpeechRecognitionViewModel by viewModels {
        SpeechRecognitionViewModel.Factory
    }

    private val requestMicPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.iniciarEscucha()
        } else {
            viewModel.onPermisoDenegado()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SpechRecognitionPruebaTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SpeechRecognitionScreen(
                        uiState = uiState,
                        onHablarClick = ::solicitarPermisoParaHablar,
                        onDetenerClick = viewModel::detenerEscucha,
                        onLimpiarClick = viewModel::limpiarTexto,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    private fun solicitarPermisoParaHablar() {
        if (!viewModel.uiState.value.modeloListo) return

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.iniciarEscucha()
        } else {
            requestMicPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
