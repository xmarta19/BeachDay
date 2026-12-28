package pt.umaia.beachday.ui.historico

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import pt.umaia.beachday.R
import pt.umaia.beachday.domain.VisitaComPraia
import pt.umaia.beachday.ui.comum.Aviso
import pt.umaia.beachday.ui.comum.BotaoRedondo
import pt.umaia.beachday.ui.comum.CabecalhoTitulo
import pt.umaia.beachday.ui.comum.Cartao
import pt.umaia.beachday.ui.comum.EcraBeachDay
import pt.umaia.beachday.ui.comum.PaddingFolha
import pt.umaia.beachday.ui.praias.PraiasViewModel
import pt.umaia.beachday.ui.theme.BeachDay
import pt.umaia.beachday.ui.theme.CorEstrela
import pt.umaia.beachday.ui.theme.EstiloNumero

@Composable
fun HistoricoScreen(
    onAbrirConta: () -> Unit,
    viewModel: PraiasViewModel,
    modifier: Modifier = Modifier
) {
    val lista by viewModel.visitas.collectAsState()
    val visitas = lista.orEmpty()
    var aApagar by remember { mutableStateOf<VisitaComPraia?>(null) }
    val formato = SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("pt-PT"))
    val cores = BeachDay.cores

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            CabecalhoTitulo(
                titulo = stringResource(R.string.historico),
                subtitulo = when (visitas.size) {
                    0 -> stringResource(R.string.historico_nenhuma)
                    1 -> stringResource(R.string.historico_uma)
                    else -> stringResource(R.string.historico_varias, visitas.size)
                },
                onAbrirConta = onAbrirConta
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingFolha,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (lista?.isEmpty() == true) {
                item {
                    Aviso(
                        icone = Icons.Outlined.History,
                        cor = cores.textoSecundario,
                        texto = stringResource(R.string.historico_vazio)
                    )
                }
            }

            items(visitas, key = { it.id }) { visita ->
                Cartao(preenchimento = PaddingValues(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(CorEstrela.copy(alpha = 0.16f)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = null,
                                tint = CorEstrela,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${visita.nota}/5",
                                style = EstiloNumero.copy(fontSize = 14.sp),
                                color = cores.texto
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = visita.nomePraia,
                                style = MaterialTheme.typography.titleMedium,
                                color = cores.texto,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formato.format(Date(visita.data)).replace(".", ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = cores.textoSecundario
                            )
                            visita.comentario?.let {
                                // Tocar no comentário mostra-o inteiro
                                var inteiro by rememberSaveable { mutableStateOf(false) }
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cores.texto,
                                    maxLines = if (inteiro) Int.MAX_VALUE else 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(
                                        onClickLabel = if (inteiro) stringResource(R.string.mostrar_menos) else stringResource(R.string.mostrar_tudo)
                                    ) { inteiro = !inteiro }
                                )
                            }
                        }

                        Box {
                            BotaoRedondo(
                                icone = Icons.Outlined.DeleteOutline,
                                descricao = stringResource(R.string.apagar_visita_a, visita.nomePraia),
                                onClick = { aApagar = visita },
                                cor = cores.textoSecundario,
                                fundo = cores.chip,
                                tamanho = 36.dp
                            )
                        }
                    }
                }
            }
        }
    }

    aApagar?.let { visita ->
        AlertDialog(
            onDismissRequest = { aApagar = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.apagar_visita)) },
            text = { Text(stringResource(R.string.apagar_visita_pergunta, visita.nomePraia)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.apagarVisita(visita.id)
                        aApagar = null
                    }
                ) {
                    Text(stringResource(R.string.apagar))
                }
            },
            dismissButton = {
                TextButton(onClick = { aApagar = null }) {
                    Text(stringResource(R.string.cancelar))
                }
            }
        )
    }
}
