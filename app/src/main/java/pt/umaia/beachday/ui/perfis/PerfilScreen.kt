package pt.umaia.beachday.ui.perfis

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.gson.Gson
import java.util.Locale
import kotlin.math.roundToInt
import pt.umaia.beachday.R
import pt.umaia.beachday.data.conta.GestorContas
import pt.umaia.beachday.data.local.PerfilUtilizador
import pt.umaia.beachday.domain.PONTOS_MAXIMOS
import pt.umaia.beachday.domain.TIPO_PRAIA_FLUVIAL
import pt.umaia.beachday.domain.TIPO_PRAIA_MAR
import pt.umaia.beachday.domain.TIPO_PRAIA_TODAS
import pt.umaia.beachday.ui.comum.BotaoPrincipal
import pt.umaia.beachday.ui.comum.BotaoRedondo
import pt.umaia.beachday.ui.comum.BotaoTracejado
import pt.umaia.beachday.ui.comum.CabecalhoTitulo
import pt.umaia.beachday.ui.comum.EcraBeachDay
import pt.umaia.beachday.ui.comum.Etiqueta
import pt.umaia.beachday.ui.comum.PaddingFolha
import pt.umaia.beachday.ui.comum.Segmentado
import pt.umaia.beachday.ui.comum.cortar
import pt.umaia.beachday.ui.comum.descricaoVento
import pt.umaia.beachday.ui.praias.PraiasViewModel
import pt.umaia.beachday.ui.theme.BeachDay
import pt.umaia.beachday.ui.theme.CorAgua
import pt.umaia.beachday.ui.theme.CorChuva
import pt.umaia.beachday.ui.theme.CorEstrela
import pt.umaia.beachday.ui.theme.CorMar
import pt.umaia.beachday.ui.theme.CorTemperatura
import pt.umaia.beachday.ui.theme.CorVento
import pt.umaia.beachday.ui.theme.EstiloNumero
import pt.umaia.beachday.ui.theme.NotaBoa
import pt.umaia.beachday.ui.theme.NotaMedia
import pt.umaia.beachday.ui.theme.SpaceGrotesk

// As condições do perfil "Apanhar sol"
@Composable
private fun etiquetasPredefinido(): List<String> = listOf(
    stringResource(R.string.graus_ou_mais, 25),
    stringResource(R.string.chuva_ate, 15),
    stringResource(R.string.vento_ate, descricaoVento(2).lowercase()),
    stringResource(R.string.ondas_ate, decimal(1.5)),
    stringResource(R.string.agua_desde, 20)
)

private const val TAMANHO_NOME = 30

// Guarda o perfil a ser editado, para não se perder ao mudar de separador ou de tema
private val guardarEdicao = Saver<PerfilUtilizador?, String>(
    save = { perfil -> perfil?.let { Gson().toJson(it) } },
    restore = { Gson().fromJson(it, PerfilUtilizador::class.java) }
)
private val guardarPerfil = Saver<PerfilUtilizador, String>(
    save = { Gson().toJson(it) },
    restore = { Gson().fromJson(it, PerfilUtilizador::class.java) }
)

// Opções do seletor de tipo de praia, pela mesma ordem
private val TIPOS_PRAIA = listOf(TIPO_PRAIA_TODAS, TIPO_PRAIA_MAR, TIPO_PRAIA_FLUVIAL)
private val NOMES_TIPOS_PRAIA = listOf(R.string.tipo_todas, R.string.tipo_mar, R.string.tipo_fluviais)

@Composable
fun PerfilScreen(
    onAbrirConta: () -> Unit,
    viewModel: PraiasViewModel,
    modifier: Modifier = Modifier,
    onAEditar: (Boolean) -> Unit = {}
) {
    val perfis by viewModel.perfis.collectAsState()
    val idPerfil by viewModel.idPerfil.collectAsState()

    var aEditar by rememberSaveable(stateSaver = guardarEdicao) { mutableStateOf(null) }
    var aApagar by remember { mutableStateOf<PerfilUtilizador?>(null) }

    // O rascunho é da conta onde foi aberto: se a conta mudar, não pode ser guardado na outra
    val sessao by GestorContas.ativa.collectAsState()
    val conta = sessao?.name.orEmpty()
    var contaEdicao by rememberSaveable { mutableStateOf("") }
    fun editar(perfil: PerfilUtilizador) {
        contaEdicao = conta
        aEditar = perfil
    }
    if (aEditar != null && contaEdicao != conta) aEditar = null

    // Avisa a app quando o editor abre ou fecha (para bloquear o deslizar entre separadores)
    val editando = aEditar != null
    DisposableEffect(editando) {
        onAEditar(editando)
        onDispose { onAEditar(false) }
    }

    val editado = aEditar
    if (editado != null) {
        EditorPerfil(
            inicial = editado,
            onGuardar = {
                // Toques repetidos em "Guardar perfil" só contam uma vez
                if (aEditar != null) {
                    aEditar = null
                    viewModel.guardarPerfil(it)
                }
            },
            onCancelar = { aEditar = null },
            modifier = modifier
        )
        return
    }

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            CabecalhoTitulo(
                titulo = stringResource(R.string.perfis),
                subtitulo = stringResource(R.string.perfis_subtitulo),
                onAbrirConta = onAbrirConta
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(PaddingFolha),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val predefinidoEscolhido = idPerfil == 0 || perfis.none { it.id == idPerfil }

            CartaoPerfil(
                nome = stringResource(R.string.perfil_predefinido),
                subtitulo = if (predefinidoEscolhido) stringResource(R.string.predefinido_em_uso) else stringResource(R.string.predefinido),
                etiquetas = etiquetasPredefinido().map { it to false },
                icone = Icons.Outlined.WbSunny,
                corIcone = CorEstrela,
                escolhido = predefinidoEscolhido,
                onEscolher = { viewModel.escolherPerfil(0) }
            )

            perfis.forEach { perfil ->
                val escolhido = perfil.id == idPerfil
                val icone = iconePerfil(perfil.icone)
                CartaoPerfil(
                    nome = perfil.nome,
                    subtitulo = if (escolhido) stringResource(R.string.criado_por_ti_em_uso) else stringResource(R.string.criado_por_ti),
                    etiquetas = etiquetas(perfil),
                    icone = icone.icone,
                    corIcone = icone.cor,
                    escolhido = escolhido,
                    onEscolher = { viewModel.escolherPerfil(perfil.id) },
                    onEditar = { editar(perfil) },
                    onApagar = { aApagar = perfil }
                )
            }

            BotaoTracejado(
                texto = stringResource(R.string.criar_perfil),
                icone = Icons.Outlined.Add,
                onClick = { editar(PerfilUtilizador(nome = "")) }
            )
        }
    }

    val paraApagar = aApagar
    if (paraApagar != null) {
        AlertDialog(
            onDismissRequest = { aApagar = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.apagar_perfil)) },
            text = { Text(stringResource(R.string.apagar_perfil_pergunta, paraApagar.nome)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.apagarPerfil(paraApagar)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CartaoPerfil(
    nome: String,
    subtitulo: String,
    etiquetas: List<Pair<String, Boolean>>,
    icone: ImageVector,
    corIcone: Color,
    escolhido: Boolean,
    onEscolher: () -> Unit,
    onEditar: (() -> Unit)? = null,
    onApagar: (() -> Unit)? = null
) {
    val cores = BeachDay.cores
    val forma = RoundedCornerShape(22.dp)
    val borda = if (escolhido) {
        Modifier.border(2.dp, Brush.linearGradient(NotaBoa), forma)
    } else {
        Modifier.border(1.dp, cores.linha, forma)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(cores.cartao)
            .then(borda)
            .selectable(selected = escolhido, role = Role.RadioButton, onClick = onEscolher)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (escolhido) Modifier.background(Brush.linearGradient(NotaBoa))
                        else Modifier.background(corIcone.copy(alpha = 0.16f))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icone,
                    contentDescription = null,
                    tint = if (escolhido) Color.White else corIcone,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = nome,
                    style = MaterialTheme.typography.titleMedium,
                    color = cores.texto,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(subtitulo, style = MaterialTheme.typography.bodySmall, color = cores.textoSecundario)
            }
            if (onEditar != null) {
                BotaoRedondo(
                    icone = Icons.Outlined.Edit,
                    descricao = stringResource(R.string.editar_nome, nome),
                    onClick = onEditar,
                    cor = cores.texto,
                    fundo = cores.chip,
                    tamanho = 36.dp
                )
            }
            if (onApagar != null) {
                BotaoRedondo(
                    icone = Icons.Outlined.DeleteOutline,
                    descricao = stringResource(R.string.apagar_nome, nome),
                    onClick = onApagar,
                    cor = cores.texto,
                    fundo = cores.chip,
                    tamanho = 36.dp
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            etiquetas.forEach { (texto, realce) ->
                if (realce) {
                    Etiqueta(texto, fundo = cores.azul.copy(alpha = 0.14f), cor = cores.azul)
                } else {
                    Etiqueta(texto)
                }
            }
        }
    }
}

/** Uma condição do perfil, como aparece no editor. */
private class CondicaoEditor(
    val id: String,
    val nome: String,
    val icone: ImageVector,
    val cor: Color,
    val intervalo: ClosedFloatingPointRange<Float>,
    val passos: Int,
    val valor: Float,
    val texto: String,
    val textoMinimo: String,
    val textoMaximo: String,
    val pontos: Int,
    val mudarValor: (Float) -> Unit,
    val mudarPontos: (Int) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorPerfil(
    inicial: PerfilUtilizador,
    onGuardar: (PerfilUtilizador) -> Unit,
    onCancelar: () -> Unit,
    modifier: Modifier = Modifier
) {
    var perfil by rememberSaveable(stateSaver = guardarPerfil) { mutableStateOf(inicial) }
    var aberta by rememberSaveable { mutableStateOf<String?>("temp") }
    var escolherIcone by remember { mutableStateOf(false) }
    var verAjuda by remember { mutableStateOf(false) }
    val textoAjuda = stringResource(R.string.como_funciona_nota)
    val cores = BeachDay.cores
    val icone = iconePerfil(perfil.icone)

    // O botão "voltar" do telemóvel fecha o editor em vez de sair do separador
    BackHandler(onBack = onCancelar)

    fun pontos(valor: Int) = valor.coerceIn(0, PONTOS_MAXIMOS)

    val condicoes = buildList {
        add(
            CondicaoEditor(
                id = "temp", nome = stringResource(R.string.temperatura_ar), icone = Icons.Outlined.Thermostat, cor = CorTemperatura,
                intervalo = 15f..32f, passos = 16, valor = perfil.temperaturaMinima.toFloat(),
                texto = stringResource(R.string.graus_ou_mais, perfil.temperaturaMinima.roundToInt()),
                textoMinimo = stringResource(R.string.valor_graus, 15), textoMaximo = stringResource(R.string.valor_graus, 32),
                pontos = perfil.pontosTemperatura,
                mudarValor = { perfil = perfil.copy(temperaturaMinima = it.roundToInt().toDouble()) },
                mudarPontos = { perfil = perfil.copy(pontosTemperatura = pontos(it)) }
            )
        )
        add(
            CondicaoEditor(
                id = "chuva", nome = stringResource(R.string.chuva), icone = Icons.Outlined.Umbrella, cor = CorChuva,
                intervalo = 0f..100f, passos = 19, valor = perfil.chuvaMaxima.toFloat(),
                texto = stringResource(R.string.ate_percentagem, perfil.chuvaMaxima.roundToInt()),
                textoMinimo = stringResource(R.string.valor_percentagem, 0), textoMaximo = stringResource(R.string.valor_percentagem, 100),
                pontos = perfil.pontosChuva,
                mudarValor = { perfil = perfil.copy(chuvaMaxima = (it / 5).roundToInt() * 5.0) },
                mudarPontos = { perfil = perfil.copy(pontosChuva = pontos(it)) }
            )
        )
        add(
            CondicaoEditor(
                id = "vento", nome = stringResource(R.string.vento), icone = Icons.Outlined.Air, cor = CorVento,
                intervalo = 1f..4f, passos = 2, valor = perfil.ventoMaximo.toFloat(),
                texto = stringResource(R.string.ate, descricaoVento(perfil.ventoMaximo).lowercase()),
                textoMinimo = descricaoVento(1), textoMaximo = descricaoVento(4),
                pontos = perfil.pontosVento,
                mudarValor = { perfil = perfil.copy(ventoMaximo = it.roundToInt()) },
                mudarPontos = { perfil = perfil.copy(pontosVento = pontos(it)) }
            )
        )
        // O IPMA não tem dados do mar (ondas e água) para as praias fluviais
        if (perfil.tipoPraia != TIPO_PRAIA_FLUVIAL) {
            add(
                CondicaoEditor(
                    id = "mar", nome = stringResource(R.string.altura_ondas), icone = Icons.Outlined.Waves, cor = CorMar,
                    intervalo = 0.5f..5f, passos = 8, valor = perfil.marMaximo.toFloat(),
                    texto = stringResource(R.string.ate_metros, decimal(perfil.marMaximo)),
                    textoMinimo = stringResource(R.string.valor_metros, "0,5"), textoMaximo = stringResource(R.string.valor_metros, "5,0"),
                    pontos = perfil.pontosMar,
                    mudarValor = { perfil = perfil.copy(marMaximo = (it * 2).roundToInt() / 2.0) },
                    mudarPontos = { perfil = perfil.copy(pontosMar = pontos(it)) }
                )
            )
            add(
                CondicaoEditor(
                    id = "agua", nome = stringResource(R.string.temperatura_agua), icone = Icons.Outlined.WaterDrop, cor = CorAgua,
                    intervalo = 10f..24f, passos = 13, valor = perfil.aguaMinima.toFloat(),
                    texto = stringResource(R.string.graus_ou_mais, perfil.aguaMinima.roundToInt()),
                    textoMinimo = stringResource(R.string.valor_graus, 10), textoMaximo = stringResource(R.string.valor_graus, 24),
                    pontos = perfil.pontosAgua,
                    mudarValor = { perfil = perfil.copy(aguaMinima = it.roundToInt().toDouble()) },
                    mudarPontos = { perfil = perfil.copy(pontosAgua = pontos(it)) }
                )
            )
        }
    }

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BotaoRedondo(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cancelar), onCancelar)
                // Só um "?" (como no design), não o ícone com círculo
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(cores.topoChip)
                        .clickable(onClickLabel = textoAjuda, role = Role.Button) { verAjuda = true }
                        .semantics { contentDescription = textoAjuda },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "?",
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = cores.topoTexto,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(Modifier.size(56.dp)) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(icone.cor.copy(alpha = 0.22f))
                            .clickable(onClickLabel = stringResource(R.string.escolher_icone), role = Role.Button) { escolherIcone = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icone.icone,
                            contentDescription = stringResource(R.string.icone_do_perfil, stringResource(icone.nome)),
                            tint = icone.cor,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(cores.topoTexto),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = cores.topo, modifier = Modifier.size(12.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (inicial.id == 0) stringResource(R.string.novo_perfil) else stringResource(R.string.editar_perfil),
                        style = MaterialTheme.typography.bodySmall,
                        color = cores.topoTextoSecundario
                    )
                    val estiloNome = MaterialTheme.typography.headlineSmall.copy(
                        color = cores.topoTexto,
                        fontFamily = SpaceGrotesk,
                        fontWeight = FontWeight.Bold
                    )
                    val corLinha = cores.topoTexto.copy(alpha = 0.3f)
                    BasicTextField(
                        value = perfil.nome,
                        onValueChange = { perfil = perfil.copy(nome = cortar(it, TAMANHO_NOME)) },
                        singleLine = true,
                        textStyle = estiloNome,
                        cursorBrush = SolidColor(cores.topoTexto),
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawLine(
                                    color = corLinha,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                                )
                            }
                            .padding(bottom = 4.dp),
                        decorationBox = { campo ->
                            Box {
                                if (perfil.nome.isEmpty()) {
                                    Text(stringResource(R.string.nome_do_perfil), style = estiloNome.copy(color = cores.topoTextoSecundario))
                                }
                                campo()
                            }
                        }
                    )
                }
            }
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(start = 20.dp, top = 24.dp, end = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Segmentado(
                    opcoes = NOMES_TIPOS_PRAIA.map { stringResource(it) },
                    escolhida = TIPOS_PRAIA.indexOf(perfil.tipoPraia).coerceAtLeast(0),
                    onEscolher = { perfil = perfil.copy(tipoPraia = TIPOS_PRAIA[it]) },
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                condicoes.forEach { condicao ->
                    CartaoCondicao(
                        condicao = condicao,
                        aberta = aberta == condicao.id,
                        onAbrir = { aberta = if (aberta == condicao.id) null else condicao.id }
                    )
                }
            }
            BotaoPrincipal(
                texto = stringResource(R.string.guardar_perfil),
                onClick = { onGuardar(perfil.copy(nome = perfil.nome.trim(), marMinimo = null)) },
                ativo = perfil.nome.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 20.dp)
            )
        }
    }

    if (escolherIcone) {
        JanelaIcones(
            escolhido = perfil.icone,
            onEscolher = {
                perfil = perfil.copy(icone = it)
                escolherIcone = false
            },
            onFechar = { escolherIcone = false }
        )
    }

    if (verAjuda) {
        ModalBottomSheet(
            onDismissRequest = { verAjuda = false },
            containerColor = cores.cartao
        ) {
            AjudaNota()
        }
    }
}

@Composable
private fun CartaoCondicao(condicao: CondicaoEditor, aberta: Boolean, onAbrir: () -> Unit) {
    val cores = BeachDay.cores
    val forma = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(cores.cartao)
            .then(if (aberta) Modifier.border(2.dp, cores.destaque, forma) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = if (aberta) stringResource(R.string.fechar) else stringResource(R.string.ajustar), onClick = onAbrir)
                .heightIn(min = 64.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(condicao.cor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(condicao.icone, contentDescription = null, tint = condicao.cor, modifier = Modifier.size(19.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(condicao.nome, style = MaterialTheme.typography.bodySmall, color = cores.textoSecundario)
                Text(
                    text = condicao.texto,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 17.sp),
                    color = cores.texto
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(fundoPontos(condicao.pontos)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = textoPontos(condicao.pontos),
                    style = EstiloNumero.copy(fontSize = 15.sp),
                    color = corPontos(condicao.pontos)
                )
            }
        }

        if (aberta) {
            Column(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column {
                    Slider(
                        value = condicao.valor,
                        onValueChange = condicao.mudarValor,
                        valueRange = condicao.intervalo,
                        steps = condicao.passos,
                        modifier = Modifier.semantics {
                            contentDescription = condicao.nome
                            stateDescription = condicao.texto
                        }
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(condicao.textoMinimo, style = MaterialTheme.typography.labelSmall, color = cores.textoSecundario)
                        Text(condicao.textoMaximo, style = MaterialTheme.typography.labelSmall, color = cores.textoSecundario)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cores.bloco)
                        .padding(start = 14.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.se_nao_cumprir),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cores.textoSecundario,
                        modifier = Modifier.weight(1f)
                    )
                    BotaoPasso(Icons.Outlined.Remove, stringResource(R.string.menos_pontos), condicao.pontos > 0) {
                        condicao.mudarPontos(condicao.pontos - 1)
                    }
                    Text(
                        text = textoPontos(condicao.pontos),
                        style = EstiloNumero.copy(fontSize = 20.sp),
                        color = corPontos(condicao.pontos),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 40.dp)
                    )
                    BotaoPasso(Icons.Outlined.Add, stringResource(R.string.mais_pontos), condicao.pontos < PONTOS_MAXIMOS) {
                        condicao.mudarPontos(condicao.pontos + 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun BotaoPasso(icone: ImageVector, descricao: String, ativo: Boolean, onClick: () -> Unit) {
    val cores = BeachDay.cores

    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cores.cartao)
            .clickable(enabled = ativo, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icone,
            contentDescription = descricao,
            tint = if (ativo) cores.texto else cores.textoSecundario.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp)
        )
    }
}

/** Popup para escolher o ícone do perfil. */
@Composable
private fun JanelaIcones(escolhido: String, onEscolher: (String) -> Unit, onFechar: () -> Unit) {
    val cores = BeachDay.cores

    Dialog(onDismissRequest = onFechar) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(cores.cartao)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.icone_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    color = cores.texto,
                    modifier = Modifier.weight(1f)
                )
                BotaoRedondo(Icons.Outlined.Close, stringResource(R.string.fechar), onFechar, cor = cores.texto, fundo = cores.bloco)
            }
            ICONES_PERFIL.chunked(3).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    linha.forEach { opcao ->
                        val ativo = opcao.id == escolhido
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 72.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(cores.bloco)
                                .then(
                                    if (ativo) Modifier.border(2.dp, cores.destaque, RoundedCornerShape(18.dp))
                                    else Modifier
                                )
                                .selectable(selected = ativo, role = Role.RadioButton) { onEscolher(opcao.id) }
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(opcao.cor.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(opcao.icone, contentDescription = stringResource(opcao.nome), tint = opcao.cor, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Folha "Como funciona a nota": um exemplo de contas e as três regras. */
@Composable
private fun AjudaNota() {
    val cores = BeachDay.cores

    Column(
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(stringResource(R.string.como_funciona_nota), style = MaterialTheme.typography.titleLarge, color = cores.texto)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cores.bloco)
                .padding(start = 14.dp, top = 24.dp, end = 14.dp, bottom = 20.dp),
            verticalAlignment = Alignment.Top
        ) {
            ParteConta("10", stringResource(R.string.ajuda_inicio), cores.texto, Modifier.weight(1f))
            ParteConta("−3", stringResource(R.string.ajuda_chuva), cores.negativo, Modifier.weight(1f))
            ParteConta("−2", stringResource(R.string.ajuda_vento), cores.negativo, Modifier.weight(1f))
            ParteConta("=", "", cores.textoSecundario, Modifier.weight(0.6f))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(NotaMedia)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("5", style = EstiloNumero.copy(fontSize = 26.sp), color = Color.White)
                }
                Text(stringResource(R.string.ajuda_nota), style = MaterialTheme.typography.labelMedium, color = cores.textoSecundario)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RegraPontos("0", stringResource(R.string.ajuda_nao_conta), cores.textoSecundario, cores.bloco, Modifier.weight(1f))
            RegraPontos(stringResource(R.string.ajuda_1_a_9), stringResource(R.string.ajuda_tira_pontos), corPontos(5), cores.bloco, Modifier.weight(1f))
            RegraPontos("−10", stringResource(R.string.ajuda_nota_0), cores.negativo, cores.negativo.copy(alpha = 0.12f), Modifier.weight(1f))
        }
    }
}

@Composable
private fun ParteConta(numero: String, legenda: String, cor: Color, modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
            Text(numero, style = EstiloNumero.copy(fontSize = 28.sp), color = cor)
        }
        Text(legenda, style = MaterialTheme.typography.labelMedium, color = BeachDay.cores.textoSecundario)
    }
}

@Composable
private fun RegraPontos(valor: String, legenda: String, cor: Color, fundo: Color, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(fundo)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(valor, style = EstiloNumero.copy(fontSize = 18.sp), color = cor)
        Text(legenda, style = MaterialTheme.typography.bodySmall, color = BeachDay.cores.texto, textAlign = TextAlign.Center)
    }
}

private fun textoPontos(pontos: Int): String = if (pontos == 0) "0" else "−$pontos"

@Composable
private fun corPontos(pontos: Int): Color {
    val cores = BeachDay.cores
    return when {
        pontos == 0 -> cores.textoSecundario
        pontos >= 7 -> cores.negativo
        cores.escuro -> NotaMedia[0]
        else -> Color(0xFF9A5B12)
    }
}

@Composable
private fun fundoPontos(pontos: Int): Color {
    val cores = BeachDay.cores
    return when {
        pontos == 0 -> cores.bloco
        pontos >= 7 -> cores.negativo.copy(alpha = 0.14f)
        else -> NotaMedia[0].copy(alpha = 0.18f)
    }
}

@Composable
private fun etiquetas(perfil: PerfilUtilizador): List<Pair<String, Boolean>> = buildList {
    @Composable
    fun marca(texto: String, pontos: Int): Pair<String, Boolean> =
        if (pontos == 0) stringResource(R.string.condicao_nao_conta, texto) to false
        else stringResource(R.string.condicao_pontos, texto, pontos) to (pontos >= PONTOS_MAXIMOS)

    when (perfil.tipoPraia) {
        TIPO_PRAIA_MAR -> add(stringResource(R.string.so_mar) to true)
        TIPO_PRAIA_FLUVIAL -> add(stringResource(R.string.so_fluviais) to true)
    }
    add(marca(stringResource(R.string.graus_ou_mais, perfil.temperaturaMinima.roundToInt()), perfil.pontosTemperatura))
    add(marca(stringResource(R.string.chuva_ate, perfil.chuvaMaxima.roundToInt()), perfil.pontosChuva))
    add(marca(stringResource(R.string.vento_ate, descricaoVento(perfil.ventoMaximo).lowercase()), perfil.pontosVento))
    if (perfil.tipoPraia != TIPO_PRAIA_FLUVIAL) {
        add(marca(stringResource(R.string.ondas_ate, decimal(perfil.marMaximo)), perfil.pontosMar))
        add(marca(stringResource(R.string.agua_desde, perfil.aguaMinima.roundToInt()), perfil.pontosAgua))
    }
}

private fun decimal(valor: Double): String =
    String.format(Locale.forLanguageTag("pt-PT"), "%.1f", valor)
