package pt.umaia.beachday.ui.favoritas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pt.umaia.beachday.R
import pt.umaia.beachday.domain.perfilAceitaPraia
import pt.umaia.beachday.ui.comum.Aviso
import pt.umaia.beachday.ui.comum.CabecalhoTitulo
import pt.umaia.beachday.ui.comum.CartaoRanking
import pt.umaia.beachday.ui.comum.EcraBeachDay
import pt.umaia.beachday.ui.comum.PaddingFolha
import pt.umaia.beachday.ui.praias.PraiasViewModel
import pt.umaia.beachday.ui.theme.CorEstrela

@Composable
fun FavoritasScreen(
    onAbrirPraia: (Int) -> Unit,
    onAbrirConta: () -> Unit,
    viewModel: PraiasViewModel,
    modifier: Modifier = Modifier
) {
    val favoritas by viewModel.favoritas.collectAsState()
    val dia by viewModel.dia.collectAsState()
    val aAtualizar by viewModel.aAtualizar.collectAsState()
    val dias by viewModel.dias.collectAsState()
    val perfil by viewModel.perfil.collectAsState()

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            CabecalhoTitulo(
                titulo = stringResource(R.string.favoritas),
                subtitulo = stringResource(R.string.favoritas_subtitulo, viewModel.nomeDia(dia, dias), perfil?.nome ?: stringResource(R.string.perfil_predefinido)),
                onAbrirConta = onAbrirConta
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingFolha,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (favoritas?.isEmpty() == true) {
                item {
                    Aviso(
                        icone = Icons.Outlined.StarBorder,
                        cor = CorEstrela,
                        texto = stringResource(R.string.favoritas_vazio)
                    )
                }
            }

            itemsIndexed(favoritas.orEmpty(), key = { _, item -> item.praia.id }) { indice, item ->
                CartaoRanking(
                    posicao = indice + 1,
                    item = item,
                    foraDoPerfil = !perfilAceitaPraia(perfil, item.praia),
                    aCarregar = aAtualizar,
                    onClick = { onAbrirPraia(item.praia.id) }
                )
            }
        }
    }
}
