package com.gian.spechrecognitionprueba.ui.speech

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.gian.spechrecognitionprueba.ui.theme.SpechRecognitionPruebaTheme

@Composable
fun SpeechRecognitionScreen(
    uiState: SpeechRecognitionUiState,
    onHablarClick: () -> Unit,
    onDetenerClick: () -> Unit,
    onLimpiarClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Speech Recognition (Gemini Live API)",
            style = MaterialTheme.typography.titleLarge
        )

        Text(
            text = uiState.estadoMensaje,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Text(
                text = uiState.textoTranscrito.ifBlank { "El texto reconocido aparecerá aquí..." },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onHablarClick,
                enabled = uiState.modeloListo && !uiState.estaConectando && !uiState.estaEscuchando,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = when {
                        uiState.estaConectando -> "Conectando..."
                        uiState.estaEscuchando -> "Escuchando..."
                        else -> "Hablar"
                    }
                )
            }

            OutlinedButton(
                onClick = onDetenerClick,
                enabled = uiState.estaEscuchando || uiState.estaConectando,
                modifier = Modifier.weight(1f)
            ) {
                Text(text = "Detener")
            }
        }

        OutlinedButton(
            onClick = onLimpiarClick,
            enabled = uiState.textoTranscrito.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Limpiar texto")
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Preview(showBackground = true)
@Composable
fun SpeechRecognitionScreenPreview() {
    SpechRecognitionPruebaTheme {
        SpeechRecognitionScreen(
            uiState = SpeechRecognitionUiState(
                modeloListo = true,
                estaEscuchando = false,
                estadoMensaje = "Modelo listo para escuchar",
                textoFinal = "Hola mundo"
            ),
            onHablarClick = {},
            onDetenerClick = {},
            onLimpiarClick = {}
        )
    }
}
