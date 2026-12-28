package pt.umaia.beachday.ui.praias

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.MotionEvent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import java.io.File
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import pt.umaia.beachday.R
import pt.umaia.beachday.data.local.Praia
import pt.umaia.beachday.data.remote.AvisoIpma
import pt.umaia.beachday.domain.Condicao
import pt.umaia.beachday.domain.DiaPrevisao
import pt.umaia.beachday.domain.TIPO_PRAIA_MAR
import pt.umaia.beachday.domain.avisoAtivoEm
import pt.umaia.beachday.domain.avisoServe
import pt.umaia.beachday.domain.perfilAceitaPraia
import pt.umaia.beachday.domain.tipoPraiaDoPerfil
import pt.umaia.beachday.ui.comum.AnelNota
import pt.umaia.beachday.ui.comum.AvatarConta
import pt.umaia.beachday.ui.comum.Aviso
import pt.umaia.beachday.ui.comum.BotaoPrincipal
import pt.umaia.beachday.ui.comum.BotaoRedondo
import pt.umaia.beachday.ui.comum.Cartao
import pt.umaia.beachday.ui.comum.EcraBeachDay
import pt.umaia.beachday.ui.comum.Etiqueta
import pt.umaia.beachday.ui.comum.PaddingFolha
import pt.umaia.beachday.ui.comum.Segmentado
import pt.umaia.beachday.ui.comum.cortar
import pt.umaia.beachday.ui.comum.descricaoVento
import pt.umaia.beachday.ui.comum.diaSemanaCurto
import pt.umaia.beachday.ui.comum.maiuscula
import pt.umaia.beachday.ui.comum.numero
import pt.umaia.beachday.ui.theme.BeachDay
import pt.umaia.beachday.ui.theme.CorAgua
import pt.umaia.beachday.ui.theme.CorChuva
import pt.umaia.beachday.ui.theme.CorEstrela
import pt.umaia.beachday.ui.theme.CorMar
import pt.umaia.beachday.ui.theme.CorTemperatura
import pt.umaia.beachday.ui.theme.CorVento
import pt.umaia.beachday.ui.theme.EstiloNumero
import pt.umaia.beachday.ui.theme.coresNota
import pt.umaia.beachday.ui.theme.textoNota

@Composable
fun DetalhePraiaScreen(
    idPraia: Int,
    viewModel: PraiasViewModel,
    onVoltar: () -> Unit,
    onAbrirConta: () -> Unit,
    modifier: Modifier = Modifier
) {
    val praia by remember(idPraia) { viewModel.praia(idPraia) }
        .collectAsState(initial = null)

    val atual = praia
    if (atual == null) {
        EcraBeachDay(
            modifier = modifier,
            cabecalho = { BotaoRedondo(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.voltar), onVoltar) }
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    } else {
        DetalhePraia(atual, viewModel, onVoltar, onAbrirConta, modifier)
    }
}

@Composable
private fun DetalhePraia(
    praia: Praia,
    viewModel: PraiasViewModel,
    onVoltar: () -> Unit,
    onAbrirConta: () -> Unit,
    modifier: Modifier
) {
    val avisos by viewModel.avisos.collectAsState()
    val perfil by viewModel.perfil.collectAsState()
    val diaGeral by viewModel.dia.collectAsState()
    val dias by viewModel.dias.collectAsState()
    val temRede by viewModel.temRede.collectAsState()
    val semAvisos by viewModel.semAvisos.collectAsState()
    val cores = BeachDay.cores

    var diaTocado by rememberSaveable(praia.id) { mutableStateOf(diaGeral) }
    // Se entretanto mudou o dia, o que estava escolhido pode já ter passado
    val diaEscolhido = if (diaTocado in dias) diaTocado else dias.first()
    var aRegistar by rememberSaveable { mutableStateOf(false) }
    var aCarregar by remember(praia.id) { mutableStateOf(true) }
    var erro by remember(praia.id) { mutableStateOf<String?>(null) }

    val previsao by remember(praia, perfil, dias) { viewModel.previsao(praia, perfil) }
        .collectAsState(initial = emptyList())

    LaunchedEffect(praia.idLocalTempo, praia.idLocalMar, temRede) {
        aCarregar = true
        erro = viewModel.carregarPrevisao(praia)
        aCarregar = false
    }

    val diaAtual = previsao.find { it.dia == diaEscolhido }
    val nota = diaAtual?.nota
    val nomePerfil = perfil?.nome ?: stringResource(R.string.perfil_predefinido)
    val fluvial = praia.tipo == "fluvial"
    val naoAplicavel = !perfilAceitaPraia(perfil, praia)

    EcraBeachDay(
        modifier = modifier,
        cabecalho = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BotaoRedondo(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.voltar), onVoltar)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotaoRedondo(Icons.Outlined.Add, stringResource(R.string.registar_visita), { aRegistar = true })
                    BotaoRedondo(
                        icone = if (praia.favorita) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                        descricao = if (praia.favorita) stringResource(R.string.remover_favorita) else stringResource(R.string.adicionar_favorita),
                        onClick = { viewModel.definirFavorita(praia.id, !praia.favorita) },
                        cor = if (praia.favorita) CorEstrela else LocalContentColor.current
                    )
                    AvatarConta(onClick = onAbrirConta)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                AnelNota(nota)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = praia.nome,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${praia.regiao} · ${stringResource(if (fluvial) R.string.fluvial else R.string.costeira)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cores.topoTextoSecundario
                    )
                    val corNota = coresNota(nota).first()
                    Etiqueta(
                        texto = if (naoAplicavel) stringResource(R.string.fora_do_perfil) else textoNota(nota),
                        fundo = corNota.copy(alpha = 0.18f),
                        cor = corNota
                    )
                }
            }

            Segmentado(
                opcoes = dias.mapIndexed { indice, dia ->
                    val rotulo = when (indice) {
                        0 -> stringResource(R.string.hoje_maiuscula)
                        1 -> stringResource(R.string.amanha_maiuscula)
                        else -> diaSemanaCurto(dia).maiuscula()
                    }
                    val notaDia = previsao.find { it.dia == dia }?.nota
                    "$rotulo · ${notaDia ?: "—"}"
                },
                escolhida = dias.indexOf(diaEscolhido),
                onEscolher = { diaTocado = dias[it] }
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(PaddingFolha),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            avisos
                .filter { avisoServe(it, praia) && avisoAtivoEm(it, diaEscolhido) }
                .forEach { aviso -> CartaoAviso(aviso) }

            if (semAvisos) {
                Text(
                    text = stringResource(R.string.sem_avisos_ipma),
                    style = MaterialTheme.typography.bodySmall,
                    color = cores.negativo
                )
            }

            LinhaPerfil(nomePerfil, previsao, diaAtual)

            when {
                naoAplicavel -> Aviso(
                    icone = Icons.Outlined.Waves,
                    cor = cores.textoSecundario,
                    texto = if (tipoPraiaDoPerfil(perfil) == TIPO_PRAIA_MAR)
                        stringResource(R.string.perfil_e_so_mar, nomePerfil)
                    else
                        stringResource(R.string.perfil_e_so_fluvial, nomePerfil)
                )

                diaAtual == null -> Aviso(
                    icone = Icons.Outlined.WarningAmber,
                    cor = cores.textoSecundario,
                    texto = when {
                        !temRede -> stringResource(R.string.sem_ligacao_nem_dados)
                        aCarregar -> stringResource(R.string.a_carregar_previsao)
                        erro != null -> stringResource(R.string.erro_tenta_mais_tarde, erro.orEmpty())
                        else -> stringResource(R.string.sem_dados_dia)
                    }
                )

                else -> {
                    if (!temRede) {
                        Text(
                            text = stringResource(R.string.sem_ligacao_detalhe),
                            style = MaterialTheme.typography.bodySmall,
                            color = cores.textoSecundario
                        )
                    } else if (erro != null) {
                        Text(
                            text = stringResource(R.string.nao_atualizou_detalhe),
                            style = MaterialTheme.typography.bodySmall,
                            color = cores.negativo
                        )
                    }
                    CartaoCondicoes(diaAtual, fluvial)
                }
            }

            CartaoMapa(praia)

            Text(
                text = stringResource(R.string.origem_dados, praia.nomeLocalTempo ?: stringResource(R.string.a_associar), praia.nomeLocalMar ?: stringResource(R.string.nao_aplicavel)),
                style = MaterialTheme.typography.bodySmall,
                color = cores.textoSecundario,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (aRegistar) {
        DialogoVisita(
            nomePraia = praia.nome,
            onCancelar = { aRegistar = false },
            onGuardar = { notaVisita, comentario ->
                // Toques repetidos em "Guardar" só contam uma vez
                if (aRegistar) {
                    aRegistar = false
                    viewModel.registarVisita(praia.id, notaVisita, comentario)
                }
            }
        )
    }
}

@Composable
private fun LinhaPerfil(nomePerfil: String, previsao: List<DiaPrevisao>, diaAtual: DiaPrevisao?) {
    val cores = BeachDay.cores
    val notas = previsao.mapNotNull { it.nota }
    val melhorNota = notas.maxOrNull()
    val notaDia = diaAtual?.nota
    val etiqueta = when {
        notaDia == null || notaDia != melhorNota -> null
        notas.size < 2 || melhorNota == 0 -> null
        notas.count { it == melhorNota } > 1 -> stringResource(R.string.empatado)
        else -> stringResource(R.string.melhor_dos_3_dias)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.perfil_nome, nomePerfil),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
            color = cores.texto,
            modifier = Modifier.weight(1f)
        )
        if (etiqueta != null) {
            Etiqueta(
                texto = etiqueta,
                fundo = cores.positivo.copy(alpha = 0.14f),
                cor = cores.positivo
            )
        }
    }
}

@Composable
private fun CartaoCondicoes(dia: DiaPrevisao, fluvial: Boolean) {
    val semVento = dia.classeVento !in 1..4
    val semDados = stringResource(R.string.sem_dados)

    // null quando faltam os dados: não é o mesmo que perder 0 pontos
    fun pontos(condicao: Condicao): Int? = when {
        condicao == Condicao.VENTO && semVento -> null
        condicao == Condicao.MAR && dia.alturaMaximaMar == null -> null
        condicao == Condicao.AGUA && dia.temperaturaMaximaAgua == null -> null
        else -> dia.penalizacoes.filter { it.condicao == condicao }.sumOf { it.pontos }
    }

    val direcao = dia.direcaoVento?.let { " " + stringResource(R.string.vento_direcao, it) } ?: ""
    val relacao = when (dia.relacaoVento) {
        "terral" -> " (${stringResource(R.string.vento_terral)})"
        "do mar" -> " (${stringResource(R.string.vento_do_mar)})"
        "lateral" -> " (${stringResource(R.string.vento_lateral)})"
        else -> ""
    }

    val linhas = buildList {
        add(Condicao.TEMPERATURA to Triple(Icons.Outlined.Thermostat, CorTemperatura,
            stringResource(R.string.temperatura_maxima) to stringResource(R.string.valor_graus, numero(dia.temperaturaMaxima))))
        add(Condicao.CHUVA to Triple(Icons.Outlined.Umbrella, CorChuva,
            stringResource(R.string.probabilidade_chuva) to stringResource(R.string.valor_percentagem, numero(dia.probabilidadeChuva))))
        add(Condicao.VENTO to Triple(Icons.Outlined.Air, CorVento,
            stringResource(R.string.vento) to if (semVento) semDados else "${descricaoVento(dia.classeVento)}$direcao$relacao"))
        // As praias fluviais não usam os dados do mar
        if (!fluvial) {
            add(Condicao.MAR to Triple(Icons.Outlined.Waves, CorMar,
                stringResource(R.string.altura_maxima_mar) to (dia.alturaMaximaMar?.let { stringResource(R.string.valor_metros, numero(it)) } ?: semDados)))
            add(Condicao.AGUA to Triple(Icons.Outlined.WaterDrop, CorAgua,
                stringResource(R.string.temperatura_agua) to (dia.temperaturaMaximaAgua?.let { stringResource(R.string.valor_graus, numero(it)) } ?: semDados)))
        }
    }

    Cartao(preenchimento = PaddingValues(horizontal = 16.dp, vertical = 4.dp), espaco = 0.dp) {
        linhas.forEachIndexed { indice, (condicao, dados) ->
            val (icone, cor, textos) = dados
            LinhaCondicao(icone, cor, textos.first, textos.second, pontos(condicao))
            if (indice < linhas.lastIndex) {
                HorizontalDivider(color = BeachDay.cores.linha)
            }
        }
    }
}

@Composable
private fun LinhaCondicao(
    icone: ImageVector,
    cor: Color,
    rotulo: String,
    valor: String,
    pontos: Int?
) {
    val cores = BeachDay.cores

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(cor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = rotulo,
                style = MaterialTheme.typography.bodySmall,
                color = cores.textoSecundario
            )
            Text(valor, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp), color = cores.texto)
        }
        Text(
            text = when {
                pontos == null -> "—"
                pontos > 0 -> "-$pontos"
                else -> "0"
            },
            style = EstiloNumero.copy(fontSize = 16.sp),
            color = when {
                pontos == null -> cores.textoSecundario
                pontos > 0 -> cores.negativo
                else -> cores.positivo
            }
        )
    }
}

@Composable
private fun CartaoAviso(aviso: AvisoIpma) {
    val cores = BeachDay.cores
    val (nivel, cor) = when (aviso.awarenessLevelID) {
        "red" -> stringResource(R.string.aviso_vermelho) to cores.negativo
        "orange" -> stringResource(R.string.aviso_laranja) to CorTemperatura
        else -> stringResource(R.string.aviso_amarelo) to CorEstrela
    }

    Cartao(modifier = Modifier.border(1.dp, cor.copy(alpha = 0.5f), RoundedCornerShape(22.dp))) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(cor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = cor, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.aviso_nivel, nivel, aviso.awarenessTypeName ?: "IPMA"),
                    style = MaterialTheme.typography.titleSmall,
                    color = cores.texto
                )
                aviso.text?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = cores.texto)
                }
            }
        }
    }
}

@Composable
private fun CartaoMapa(praia: Praia) {
    val context = LocalContext.current
    val cores = BeachDay.cores
    val forma = RoundedCornerShape(22.dp)
    var vezesCentrado by remember { mutableIntStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(forma)
            .border(1.dp, cores.linha, forma)
    ) {
        MapaPraia(praia, vezesCentrado, modifier = Modifier.fillMaxSize())

        BotaoRedondo(
            icone = Icons.Outlined.MyLocation,
            descricao = stringResource(R.string.centrar_mapa),
            onClick = { vezesCentrado++ },
            cor = Color.Black,
            fundo = Color.White.copy(alpha = 0.85f),
            tamanho = 36.dp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        )

        // Obrigatório pelas regras do OpenStreetMap. Em cima, para o botão não o tapar
        Text(
            text = stringResource(R.string.creditos_mapa),
            style = MaterialTheme.typography.labelSmall,
            color = Color.Black,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopEnd)
                // À esquerda fica o botão de centrar
                .padding(start = 56.dp, top = 10.dp, end = 10.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White.copy(alpha = 0.85f))
                .clickable { abrirMapa(context, "https://www.openstreetmap.org/copyright") }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )

        BotaoPrincipal(
            texto = stringResource(R.string.como_chegar),
            detalhe = stringResource(R.string.abre_google_maps),
            icone = Icons.Outlined.Directions,
            onClick = {
                abrirMapa(
                    context,
                    "https://www.google.com/maps/dir/?api=1&destination=${praia.latitude},${praia.longitude}"
                )
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
        )
    }
}

/** Mapa do OpenStreetMap (osmdroid) com um marcador na praia. */
@Composable
private fun MapaPraia(praia: Praia, vezesCentrado: Int, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    val mapa = remember {
        Configuration.getInstance().apply {
            load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            // Enquanto se mexe no mapa, o ecrã não faz scroll
            setOnTouchListener { vista, evento ->
                vista.parent?.requestDisallowInterceptTouchEvent(true)
                if (evento.action == MotionEvent.ACTION_UP) vista.performClick()
                false
            }
        }
    }

    DisposableEffect(mapa) {
        mapa.onResume()
        onDispose {
            mapa.onPause()
            mapa.onDetach()
        }
    }

    AndroidView(
        factory = { mapa },
        modifier = modifier,
        update = { vista ->
            val ponto = GeoPoint(praia.latitude, praia.longitude)
            // Se a praia é a mesma (só mudou a estrela), não mexe no que a pessoa está a ver
            val centro = ponto to vezesCentrado
            if (vista.tag == centro) return@AndroidView
            vista.tag = centro

            vista.controller.setZoom(14.0)
            vista.controller.setCenter(ponto)

            vista.overlays.removeAll { it is Marker }
            vista.overlays.add(
                Marker(vista).apply {
                    position = ponto
                    title = praia.nome
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                }
            )

            vista.invalidate()
        }
    )
}

private fun abrirMapa(context: Context, endereco: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, endereco.toUri()))
    } catch (erro: ActivityNotFoundException) {
        Log.w("BeachDay", "Nenhuma app abriu o mapa", erro)
        Toast.makeText(context, context.getString(R.string.sem_app_ligacao), Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun DialogoVisita(
    nomePraia: String,
    onCancelar: () -> Unit,
    onGuardar: (Int, String) -> Unit
) {
    var nota by rememberSaveable { mutableIntStateOf(5) }
    var comentario by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCancelar,
        shape = RoundedCornerShape(24.dp),
        title = { Text(stringResource(R.string.visita_a, nomePraia), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.como_correu), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { valor ->
                        FilterChip(
                            selected = nota == valor,
                            onClick = { nota = valor },
                            label = { Text("$valor") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BeachDay.cores.destaque,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                OutlinedTextField(
                    value = comentario,
                    onValueChange = { comentario = cortar(it, 500) },
                    maxLines = 5,
                    label = { Text(stringResource(R.string.comentario_opcional)) },
                    shape = RoundedCornerShape(16.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(nota, comentario) }) {
                Text(stringResource(R.string.guardar))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) {
                Text(stringResource(R.string.cancelar))
            }
        }
    )
}
