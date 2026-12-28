package pt.umaia.beachday.ui.praias

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.umaia.beachday.R
import pt.umaia.beachday.data.podeLocalizar
import pt.umaia.beachday.domain.TIPO_PRAIA_MAR
import pt.umaia.beachday.domain.tipoPraiaDoPerfil
import pt.umaia.beachday.ui.comum.AvatarConta
import pt.umaia.beachday.ui.comum.Aviso
import pt.umaia.beachday.ui.comum.BotaoAtualizar
import pt.umaia.beachday.ui.comum.BotaoPrincipal
import pt.umaia.beachday.ui.comum.BotaoRedondo
import pt.umaia.beachday.ui.comum.Cartao
import pt.umaia.beachday.ui.comum.CartaoRanking
import pt.umaia.beachday.ui.comum.EcraBeachDay
import pt.umaia.beachday.ui.comum.PaddingFolha
import pt.umaia.beachday.ui.comum.Segmentado
import pt.umaia.beachday.ui.comum.dataCurta
import pt.umaia.beachday.ui.comum.maiuscula
import pt.umaia.beachday.ui.comum.textoAtualizacao
import pt.umaia.beachday.ui.theme.BeachDay

private val regioes = listOf(
    "Norte", "Centro", "Lisboa e Setúbal",
    "Alentejo", "Algarve", "Madeira", "Açores"
)

// Valores usados no repositório e o texto mostrado no seletor
private val tipos = listOf("Costeiras", "Fluviais", "Todas")
private val nomesTipos = listOf(R.string.tipo_mar, R.string.tipo_fluviais, R.string.tipo_todas)

@Composable
fun ListaPraiasScreen(
    onAbrirPraia: (Int) -> Unit,
    onMudarDia: () -> Unit,
    onAbrirConta: () -> Unit,
    viewModel: PraiasViewModel,
    modifier: Modifier = Modifier
) {
    val ranking by viewModel.praias.collectAsState()
    val praias = ranking.orEmpty()
    val semAvisos by viewModel.semAvisos.collectAsState()
    val pesquisa by viewModel.pesquisa.collectAsState()
    val regiao by viewModel.regiao.collectAsState()
    val tipo by viewModel.tipo.collectAsState()
    val temRede by viewModel.temRede.collectAsState()
    val aAtualizar by viewModel.aAtualizar.collectAsState()
    val ultimaAtualizacao by viewModel.ultimaAtualizacao.collectAsState()
    val dia by viewModel.dia.collectAsState()
    val dias by viewModel.dias.collectAsState()
    val perfil by viewModel.perfil.collectAsState()
    val botaoBloqueado by viewModel.botaoBloqueado.collectAsState()
    val erro by viewModel.erroAtualizacao.collectAsState()
    val nomePerfil = perfil?.nome ?: stringResource(R.string.perfil_predefinido)
    val tipoDoPerfil = tipoPraiaDoPerfil(perfil)
    val cores = BeachDay.cores

    val posicao by viewModel.posicao.collectAsState()
    val aLocalizar by viewModel.aLocalizar.collectAsState()
    val erroLocalizacao by viewModel.erroLocalizacao.collectAsState()
    val porDistancia = posicao != null
    val contexto = LocalContext.current
    val pedirLocalizacao = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { autorizada ->
        if (autorizada) viewModel.ordenarPelaDistancia() else viewModel.localizacaoRecusada()
    }

    // Com outros filtros, a lista começa do topo. Ao voltar do detalhe fica onde estava
    val posicaoLista = rememberLazyListState()
    val idPerfil by viewModel.idPerfil.collectAsState()
    val filtros = "$pesquisa|$regiao|$tipo|$dia|$idPerfil|$porDistancia"
    var filtrosVistos by rememberSaveable { mutableStateOf(filtros) }
    LaunchedEffect(filtros) {
        if (filtros != filtrosVistos) {
            filtrosVistos = filtros
            posicaoLista.scrollToItem(0)
        }
    }

    val semDados = ultimaAtualizacao == null && !aAtualizar && (erro != null || !temRede)
    if (semDados) {
        EcraSemDados(
            motivo = if (!temRede) stringResource(R.string.nao_tens_ligacao) else erro.orEmpty(),
            podeTentar = temRede,
            onTentar = { viewModel.atualizar() },
            onMudarDia = onMudarDia,
            modifier = modifier
        )
        return
    }

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BotaoRedondo(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.mudar_dia), onMudarDia)
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                ) {
                    Text(
                        text = "${viewModel.nomeDia(dia, dias).maiuscula()} · ${dataCurta(dia)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cores.topoTextoSecundario
                    )
                    Text(
                        text = stringResource(
                            if (porDistancia) R.string.praias_mais_proximas else R.string.melhores_praias
                        ),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                BotaoAtualizar(
                    aAtualizar = aAtualizar,
                    ativo = temRede && !botaoBloqueado,
                    acabouDeAtualizar = botaoBloqueado,
                    onClick = { viewModel.atualizar() }
                )
                AvatarConta(onClick = onAbrirConta)
            }

            CampoPesquisa(
                valor = pesquisa,
                onMudar = { viewModel.pesquisa.value = it }
            )

            if (tipoDoPerfil == null) {
                Segmentado(
                    opcoes = nomesTipos.map { stringResource(it) },
                    escolhida = tipos.indexOf(tipo).coerceAtLeast(0),
                    onEscolher = { viewModel.tipo.value = tipos[it] }
                )
            }
        }
    ) {
        LazyColumn(
            state = posicaoLista,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingFolha,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!temRede) {
                item {
                    Aviso(
                        icone = Icons.Outlined.CloudOff,
                        cor = cores.textoSecundario,
                        texto = stringResource(R.string.sem_ligacao_lista)
                    )
                }
            } else if (erro != null) {
                item {
                    Aviso(
                        icone = Icons.Outlined.ErrorOutline,
                        cor = cores.negativo,
                        texto = stringResource(R.string.nao_atualizou, textoAtualizacao(ultimaAtualizacao))
                    )
                }
            }

            erroLocalizacao?.let { motivo ->
                item {
                    Aviso(icone = Icons.Outlined.Place, cor = cores.negativo, texto = motivo)
                }
            }

            if (semAvisos) {
                item {
                    Text(
                        text = stringResource(R.string.sem_avisos_ipma),
                        style = MaterialTheme.typography.bodySmall,
                        color = cores.negativo
                    )
                }
            }

            item {
                // Se não couberem lado a lado, o número de praias passa para baixo
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val todas = stringResource(R.string.todas_as_regioes)
                        Seletor(
                            icone = Icons.Outlined.Place,
                            texto = regiao ?: todas,
                            opcoes = listOf<Pair<String?, String>>(null to todas) + regioes.map { it to it },
                            escolhida = regiao,
                            onEscolher = { viewModel.escolherRegiao(it) }
                        )
                        val nota = stringResource(R.string.ordem_nota)
                        val distancia = stringResource(R.string.ordem_distancia)
                        Seletor(
                            icone = Icons.Outlined.SwapVert,
                            texto = when {
                                aLocalizar -> stringResource(R.string.a_localizar)
                                porDistancia -> distancia
                                else -> nota
                            },
                            opcoes = listOf(false to nota, true to distancia),
                            escolhida = porDistancia,
                            onEscolher = { distanciaEscolhida ->
                                when {
                                    !distanciaEscolhida -> viewModel.ordenarPelaNota()
                                    podeLocalizar(contexto) -> viewModel.ordenarPelaDistancia()
                                    else -> pedirLocalizacao.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            }
                        )
                    }
                    Text(
                        text = if (ranking == null) "" else if (praias.size == 1) stringResource(R.string.uma_praia) else stringResource(R.string.numero_praias, praias.size),
                        maxLines = 1,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cores.textoSecundario,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            item {
                Text(
                    text = when {
                        porDistancia ->
                            stringResource(R.string.perfil_distancia, nomePerfil)
                        tipoDoPerfil == TIPO_PRAIA_MAR ->
                            stringResource(R.string.perfil_so_mar, nomePerfil)
                        tipoDoPerfil != null ->
                            stringResource(R.string.perfil_so_fluviais, nomePerfil)
                        tipo == "Costeiras" ->
                            stringResource(R.string.perfil_mesma_nota, nomePerfil)
                        else ->
                            stringResource(R.string.perfil_fluviais_sem_mar, nomePerfil)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cores.textoSecundario,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            if (ranking?.isEmpty() == true) {
                item {
                    Cartao {
                        Text(
                            text = stringResource(R.string.nenhuma_praia),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cores.textoSecundario
                        )
                    }
                }
            }

            itemsIndexed(praias, key = { _, item -> item.praia.id }) { indice, item ->
                CartaoRanking(
                    posicao = indice + 1,
                    item = item,
                    aCarregar = aAtualizar,
                    onClick = { onAbrirPraia(item.praia.id) }
                )
            }
        }
    }
}

@Composable
private fun CampoPesquisa(valor: String, onMudar: (String) -> Unit) {
    val cores = BeachDay.cores

    OutlinedTextField(
        value = valor,
        onValueChange = onMudar,
        placeholder = { Text(stringResource(R.string.pesquisar_praia)) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = if (valor.isNotEmpty()) {
            {
                IconButton(onClick = { onMudar("") }) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.limpar_pesquisa))
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = cores.topoChip,
            unfocusedContainerColor = cores.topoChip,
            focusedBorderColor = Color.Transparent,
            unfocusedBorderColor = Color.Transparent,
            focusedTextColor = cores.topoTexto,
            unfocusedTextColor = cores.topoTexto,
            cursorColor = cores.topoTexto,
            focusedPlaceholderColor = cores.topoTextoSecundario,
            unfocusedPlaceholderColor = cores.topoTextoSecundario,
            focusedLeadingIconColor = cores.topoTextoSecundario,
            unfocusedLeadingIconColor = cores.topoTextoSecundario,
            focusedTrailingIconColor = cores.topoTextoSecundario,
            unfocusedTrailingIconColor = cores.topoTextoSecundario
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Botão que abre uma lista de opções: serve para a região e para a ordem. */
@Composable
private fun <T> Seletor(
    icone: ImageVector,
    texto: String,
    opcoes: List<Pair<T, String>>,
    escolhida: T,
    onEscolher: (T) -> Unit
) {
    var aberto by remember { mutableStateOf(false) }
    val cores = BeachDay.cores
    val forma = RoundedCornerShape(50)

    Box {
        Row(
            modifier = Modifier
                .clip(forma)
                .background(cores.cartao)
                .border(1.dp, cores.linhaForte, forma)
                .clickable(role = Role.DropdownList) { aberto = true }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                icone,
                contentDescription = null,
                tint = cores.textoSecundario,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = texto,
                style = MaterialTheme.typography.labelMedium,
                color = cores.texto,
                maxLines = 1
            )
            Icon(
                Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = cores.texto,
                modifier = Modifier.size(16.dp)
            )
        }

        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            opcoes.forEach { (valor, nome) ->
                DropdownMenuItem(
                    text = { Text(nome) },
                    onClick = {
                        onEscolher(valor)
                        aberto = false
                    },
                    trailingIcon = if (valor == escolhida) {
                        { Icon(Icons.Outlined.Check, contentDescription = null) }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@Composable
private fun EcraSemDados(
    motivo: String,
    podeTentar: Boolean,
    onTentar: () -> Unit,
    onMudarDia: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cores = BeachDay.cores

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BotaoRedondo(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.mudar_dia), onMudarDia)
                Text(stringResource(R.string.melhores_praias), style = MaterialTheme.typography.titleLarge)
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(cores.bloco),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = cores.textoSecundario,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = stringResource(R.string.sem_dados_mostrar),
                style = MaterialTheme.typography.headlineSmall,
                color = cores.texto
            )
            Text(
                text = motivo,
                style = MaterialTheme.typography.bodyMedium,
                color = cores.texto,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.precisa_ligar_ipma),
                style = MaterialTheme.typography.bodySmall,
                color = cores.textoSecundario,
                textAlign = TextAlign.Center
            )
            BotaoPrincipal(
                texto = stringResource(R.string.tentar_outra_vez),
                onClick = onTentar,
                ativo = podeTentar,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
