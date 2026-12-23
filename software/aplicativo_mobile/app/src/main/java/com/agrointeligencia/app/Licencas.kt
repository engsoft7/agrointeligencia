package com.agrointeligencia.app

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** As licenças das bibliotecas do aplicativo, com o texto inteiro, como elas pedem (assets/licencas.txt). */
const val ARQUIVO_LICENCAS = "licencas.txt"

/** Botão da tela Sobre que abre as licenças. */
@Composable
fun BotaoLicencas() {
    var aberto by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { aberto = true }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(R.string.licencas_abrir))
    }
    if (!aberto) return
    val context = LocalContext.current
    val paragrafos = remember {
        context.assets.open(ARQUIVO_LICENCAS).bufferedReader().use { it.readText() }.split("\n\n")
    }
    AlertDialog(
        onDismissRequest = { aberto = false },
        confirmButton = { TextButton(onClick = { aberto = false }) { Text(stringResource(R.string.licencas_fechar)) } },
        title = { Text(stringResource(R.string.licencas_abrir)) },
        text = {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(paragrafos) {
                    Text(it + "\n", fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
    )
}
