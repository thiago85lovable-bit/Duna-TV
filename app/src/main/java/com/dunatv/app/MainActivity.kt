package com.dunatv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

private const val SERVIDOR = "http://alp2.x500.cloud"
private val Fundo = Color(0xFF090B12)
private val Painel = Color(0xFF151925)
private val Dourado = Color(0xFFD6AD62)

data class Categoria(val id: String, val nome: String)
data class Conteudo(val id: String, val nome: String, val imagem: String, val extensao: String = "")
data class Episodio(val id: String, val nome: String, val temporada: String, val extensao: String)
data class ProgramaEpg(val titulo: String, val inicio: String, val fim: String, val descricao: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TelaLogin() }
    }
}

@Composable
fun TelaLogin() {
    var usuario by remember { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var carregando by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf("") }
    var autenticado by remember { mutableStateOf(false) }
    val contexto = LocalContext.current

    if (autenticado) {
        TelaCatalogo(usuario.trim(), senha)
        return
    }

    MaterialTheme {
        Box(Modifier.fillMaxSize().background(Fundo), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("DUNA TV", color = Dourado, fontSize = 38.sp, fontWeight = FontWeight.Black, letterSpacing = 7.sp)
                Spacer(Modifier.height(8.dp))
                Text("Seu entretenimento em um só lugar.", color = Color.LightGray, fontSize = 15.sp)
                Spacer(Modifier.height(22.dp))
                Column(Modifier.fillMaxWidth().background(Painel, RoundedCornerShape(20.dp)).padding(24.dp)) {
                    Text("Entrar", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("Digite seu usuário e senha para continuar.", color = Color.Gray, fontSize = 14.sp)
                    Spacer(Modifier.height(20.dp))
                    OutlinedTextField(
                        value = usuario, onValueChange = { usuario = it; mensagem = "" },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Usuário") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                        colors = campoCores()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = senha, onValueChange = { senha = it; mensagem = "" },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Senha") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        colors = campoCores()
                    )
                    if (mensagem.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(mensagem, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            if (usuario.isBlank() || senha.isBlank()) mensagem = "Informe usuário e senha."
                            else if (!carregando) {
                                carregando = true
                                mensagem = ""
                                val u = usuario.trim()
                                val s = senha
                                thread {
                                    var resultado = ""
                                    var sucesso = false
                                    try {
                                        val json = JSONObject(chamadaXtream(u, s, "get_account_info"))
                                        val info = json.optJSONObject("user_info")
                                        sucesso = info?.optString("auth") == "1" &&
                                            info.optString("status").equals("Active", ignoreCase = true)
                                        if (!sucesso) resultado = "Usuário ou senha inválidos/inativos."
                                    } catch (_: Exception) {
                                        resultado = "Falha ao conectar. Verifique sua internet e tente novamente."
                                    }
                                    contexto.mainExecutor.execute {
                                        carregando = false
                                        autenticado = sucesso
                                        mensagem = resultado
                                    }
                                }
                            }
                        },
                        enabled = !carregando,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Dourado, contentColor = Color.Black)
                    ) {
                        if (carregando) CircularProgressIndicator(Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
                        else Text("ENTRAR", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun TelaCatalogo(usuario: String, senha: String) {
    var aba by remember { mutableStateOf("TV AO VIVO") }
    var categorias by remember { mutableStateOf(emptyList<Categoria>()) }
    var conteudos by remember { mutableStateOf(emptyList<Conteudo>()) }
    var categoriaSelecionada by remember { mutableStateOf("all") }
    var carregando by remember { mutableStateOf(true) }
    var erro by remember { mutableStateOf("") }
    var itemSelecionado by remember { mutableStateOf<Conteudo?>(null) }
    var episodios by remember { mutableStateOf(emptyList<Episodio>()) }
    var carregandoEpisodios by remember { mutableStateOf(false) }
    var erroEpisodios by remember { mutableStateOf("") }
    var reproducao by remember { mutableStateOf<Pair<String, String>?>(null) }
    var canalAtual by remember { mutableStateOf<Conteudo?>(null) }
    var epg by remember { mutableStateOf(emptyList<ProgramaEpg>()) }
    var carregandoEpg by remember { mutableStateOf(false) }
    val contexto = LocalContext.current

    LaunchedEffect(aba, categoriaSelecionada) {
        if (aba == "INÍCIO") {
            categorias = emptyList()
            conteudos = emptyList()
            carregando = false
            erro = ""
        } else {
            carregando = true
            erro = ""
            thread {
                var cats = emptyList<Categoria>()
                var items = emptyList<Conteudo>()
                var falha = ""
                try {
                    val categoriaAction = when (aba) {
                        "TV AO VIVO" -> "get_live_categories"
                        "FILMES" -> "get_vod_categories"
                        else -> "get_series_categories"
                    }
                    val conteudoAction = when (aba) {
                        "TV AO VIVO" -> "get_live_streams"
                        "FILMES" -> "get_vod_streams"
                        else -> "get_series"
                    }
                    cats = lerCategorias(JSONArray(chamadaXtream(usuario, senha, categoriaAction)))
                    val params = if (categoriaSelecionada == "all") emptyMap()
                        else mapOf("category_id" to categoriaSelecionada)
                    items = lerConteudos(JSONArray(chamadaXtream(usuario, senha, conteudoAction, params)), aba)
                } catch (_: Exception) {
                    falha = "Não foi possível carregar o catálogo. Tente novamente."
                }
                contexto.mainExecutor.execute {
                    categorias = cats
                    conteudos = items
                    erro = falha
                    carregando = false
                }
            }
        }
    }

    fun abrirConteudo(item: Conteudo) {
        if (aba == "SÉRIES") {
            itemSelecionado = item
            episodios = emptyList()
            erroEpisodios = ""
            carregandoEpisodios = true
            thread {
                var lista = emptyList<Episodio>()
                var falha = ""
                try {
                    val resposta = JSONObject(chamadaXtream(usuario, senha, "get_series_info", mapOf("series_id" to item.id)))
                    lista = lerEpisodios(resposta)
                    if (lista.isEmpty()) falha = "Não foram encontrados episódios para esta série."
                } catch (_: Exception) {
                    falha = "Não foi possível carregar os episódios."
                }
                contexto.mainExecutor.execute {
                    episodios = lista
                    erroEpisodios = falha
                    carregandoEpisodios = false
                }
            }
        } else {
            val url = if (aba == "TV AO VIVO") {
                "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${item.id}.ts"
            } else {
                val ext = item.extensao.ifBlank { "mp4" }
                "$SERVIDOR/movie/${enc(usuario)}/${enc(senha)}/${item.id}.$ext"
            }
            reproducao = item.nome to url
        }
    }

    var destaque by remember { mutableStateOf<Conteudo?>(null) }
    LaunchedEffect(conteudos, aba) {
        destaque = conteudos.firstOrNull()
        if (aba != "TV AO VIVO") canalAtual = null
    }

    MaterialTheme {
        Row(Modifier.fillMaxSize().background(Color(0xFF21191A))) {
            Column(Modifier.width(58.dp).fillMaxHeight().background(Color(0xFF171314)).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("D", color = Dourado, fontSize = 24.sp, fontWeight = FontWeight.Black)
                listOf("INÍCIO", "TV AO VIVO", "FILMES", "SÉRIES").forEach { nome ->
                    val ativo = aba == nome
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        .background(if (ativo) Color(0xFFE58A59) else Color.Transparent, RoundedCornerShape(5.dp))
                        .clickable { aba = nome; categoriaSelecionada = "all"; destaque = null; canalAtual = null; epg = emptyList() }
                        .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(when (nome) { "INÍCIO" -> "⌂"; "TV AO VIVO" -> "▣"; "FILMES" -> "▤"; else -> "▥" },
                            color = if (ativo) Color(0xFF241916) else Color.LightGray, fontSize = 17.sp)
                        Text(when (nome) { "INÍCIO" -> "Início"; "TV AO VIVO" -> "Ao vivo"; "FILMES" -> "Filmes"; else -> "Séries" },
                            color = if (ativo) Color(0xFF241916) else Color.LightGray, fontSize = 8.sp, maxLines = 1)
                    }
                }
            }
            if (aba == "INÍCIO") {
                Column(Modifier.weight(1f).fillMaxHeight().padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text("Bem-vindo à Duna TV", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Text("Escolha uma seção no menu.", color = Color.LightGray, fontSize = 14.sp)
                }
            } else if (aba == "TV AO VIVO") {
                Column(Modifier.weight(0.28f).fillMaxHeight().background(Color(0xFF241C1D)).padding(9.dp)) {
                    Text("CATEGORIAS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp, bottom = 9.dp))
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado, modifier = Modifier.size(22.dp)) }
                        erro.isNotBlank() -> Text(erro, color = Color.White, fontSize = 11.sp)
                        else -> androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            item { CategoriaLinha("Todos", categoriaSelecionada == "all") { categoriaSelecionada = "all"; canalAtual = null; epg = emptyList() } }
                            items(categorias.size) { i ->
                                val cat = categorias[i]
                                CategoriaLinha(cat.nome, categoriaSelecionada == cat.id) {
                                    categoriaSelecionada = cat.id; canalAtual = null; epg = emptyList()
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(0.34f).fillMaxHeight().background(Color(0xFF2A2021)).padding(8.dp)) {
                    Text("CANAIS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp, bottom = 9.dp))
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado, modifier = Modifier.size(22.dp)) }
                        conteudos.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum canal nesta categoria.", color = Color.LightGray, fontSize = 11.sp) }
                        else -> androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            items(conteudos.size) { index ->
                                val item = conteudos[index]
                                val ativo = canalAtual?.id == item.id
                                Row(Modifier.fillMaxWidth().height(48.dp)
                                    .background(if (ativo) Color(0xFFE58A59) else Color.Transparent, RoundedCornerShape(4.dp))
                                    .clickable {
                                        canalAtual = item
                                        epg = emptyList()
                                        carregandoEpg = true
                                        thread {
                                            var lista = emptyList<ProgramaEpg>()
                                            try {
                                                val json = JSONObject(chamadaXtream(usuario, senha, "get_short_epg", mapOf("stream_id" to item.id, "limit" to "5")))
                                                lista = lerEpg(json)
                                            } catch (_: Exception) { }
                                            contexto.mainExecutor.execute { epg = lista; carregandoEpg = false }
                                        }
                                    }.padding(horizontal = 5.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                        contentDescription = item.nome, modifier = Modifier.size(34.dp).background(Color(0xFF382D2E), RoundedCornerShape(3.dp)),
                                        contentScale = ContentScale.Fit,
                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("TV", color = Dourado, fontSize = 10.sp, fontWeight = FontWeight.Bold) } }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text((index + 1).toString().padStart(3, '0'), color = if (ativo) Color(0xFF281B17) else Color(0xFFB9AEB0), fontSize = 9.sp)
                                        Text(item.nome, color = if (ativo) Color(0xFF281B17) else Color.White, fontSize = 10.sp,
                                            maxLines = 2, fontWeight = if (ativo) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(0.38f).fillMaxHeight().background(Color(0xFF21191A)).padding(10.dp)) {
                    Text("REPRODUZINDO", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    if (canalAtual != null) {
                        MiniPlayerCanal(canalAtual!!.nome, "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${canalAtual!!.id}.ts")
                    } else {
                        Box(Modifier.fillMaxWidth().weight(0.52f).background(Color.Black, RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
                            Text("Escolha um canal", color = Color.LightGray, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("PROGRAMAÇÃO • EPG", color = Dourado, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    when {
                        canalAtual == null -> Text("A programação aparecerá aqui.", color = Color.LightGray, fontSize = 10.sp)
                        carregandoEpg -> CircularProgressIndicator(color = Dourado, modifier = Modifier.size(18.dp))
                        epg.isEmpty() -> Text("Não há informações de programação disponíveis para este canal.", color = Color.LightGray, fontSize = 10.sp)
                        else -> androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(0.48f, fill = false), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(epg.size) { i ->
                                val programa = epg[i]
                                Column(Modifier.fillMaxWidth().background(Color(0xFF302526), RoundedCornerShape(4.dp)).padding(7.dp)) {
                                    Text("${programa.inicio} – ${programa.fim}", color = Dourado, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(programa.titulo, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    if (programa.descricao.isNotBlank()) Text(programa.descricao, color = Color.LightGray, fontSize = 9.sp, maxLines = 3)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.weight(0.34f).fillMaxHeight().background(Color(0xFF241C1D)).padding(9.dp)) {
                    Text("CATEGORIAS", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    androidx.compose.foundation.lazy.LazyColumn {
                        item { CategoriaLinha("Todos", categoriaSelecionada == "all") { categoriaSelecionada = "all"; destaque = null } }
                        items(categorias.size) { i ->
                            val cat = categorias[i]
                            CategoriaLinha(cat.nome, categoriaSelecionada == cat.id) { categoriaSelecionada = cat.id; destaque = null }
                        }
                    }
                }
                Column(Modifier.weight(0.34f).fillMaxHeight().background(Color(0xFF2A2021)).padding(8.dp)) {
                    Text(aba, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado) }
                        erro.isNotBlank() -> Text(erro, color = Color.White, fontSize = 11.sp)
                        else -> androidx.compose.foundation.lazy.LazyColumn {
                            items(conteudos.size) { i ->
                                val item = conteudos[i]
                                Row(Modifier.fillMaxWidth().clickable { destaque = item }.padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                        contentDescription = item.nome, modifier = Modifier.size(38.dp, 48.dp), contentScale = ContentScale.Fit,
                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("D", color = Dourado) } }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(item.nome, color = Color.White, fontSize = 10.sp, maxLines = 2)
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(0.32f).fillMaxHeight().background(Color(0xFF21191A)).padding(12.dp)) {
                    val item = destaque
                    if (item != null) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                            contentDescription = item.nome, modifier = Modifier.fillMaxWidth().weight(0.65f).background(Color(0xFF171314), RoundedCornerShape(5.dp)),
                            contentScale = ContentScale.Fit,
                            error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("DUNA TV", color = Dourado) } }
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(item.nome, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { abrirConteudo(item) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE58A59), contentColor = Color.Black)) {
                            Text(if (aba == "SÉRIES") "VER EPISÓDIOS" else "ASSISTIR")
                        }
                    } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Selecione um conteúdo.", color = Color.LightGray, fontSize = 11.sp) }
                }
            }
        }
    }

    itemSelecionado?.let { item ->
        AlertDialog(
            onDismissRequest = { itemSelecionado = null },
            containerColor = Painel,
            title = { Text(item.nome, color = Color.White) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    when {
                        carregandoEpisodios -> CircularProgressIndicator(color = Dourado)
                        erroEpisodios.isNotBlank() -> Text(erroEpisodios, color = Color.LightGray)
                        else -> episodios.forEach { ep ->
                            TextButton(
                                onClick = {
                                    val url = "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                                    reproducao = "${ep.temporada} • ${ep.nome}" to url
                                    itemSelecionado = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${ep.temporada}  •  ${ep.nome}", color = Color.White)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { itemSelecionado = null }) { Text("Fechar", color = Dourado) } }
        )
    }

    reproducao?.let { (titulo, url) ->
        TelaPlayer(titulo, url, onFechar = { reproducao = null })
    }
}

@Composable
private fun CategoriaLinha(nome: String, selecionada: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)
        .background(if (selecionada) Color(0xFFE58A59) else Color.Transparent, RoundedCornerShape(4.dp))
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nome, color = if (selecionada) Color(0xFF281B17) else Color(0xFFE4DCDD), fontSize = 10.sp,
            maxLines = 2, fontWeight = if (selecionada) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun MiniPlayerCanal(titulo: String, url: String) {
    val contexto = LocalContext.current
    var telaCheia by remember { mutableStateOf(false) }
    val player = remember(url) {
        ExoPlayer.Builder(contexto).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { viewContext -> PlayerView(viewContext).apply {
            this.player = player
            useController = true
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
            setOnClickListener { telaCheia = true }
        } },
        update = { it.player = player },
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black, RoundedCornerShape(5.dp))
    )
    Text(titulo, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
    Text("Toque no vídeo para ampliar", color = Color.LightGray, fontSize = 9.sp)
    if (telaCheia) {
        Dialog(onDismissRequest = { telaCheia = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AndroidView(factory = { viewContext -> PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                } }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
                TextButton(onClick = { telaCheia = false }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Text("FECHAR", color = Color.White)
                }
            }
        }
    }
}

private fun lerEpg(json: JSONObject): List<ProgramaEpg> {
    val array = json.optJSONArray("epg_listings") ?: return emptyList()
    val lista = mutableListOf<ProgramaEpg>()
    for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val titulo = obj.optString("title").ifBlank { obj.optString("name") }
        if (titulo.isNotBlank()) lista.add(ProgramaEpg(titulo,
            obj.optString("start").ifBlank { obj.optString("start_time") },
            obj.optString("end").ifBlank { obj.optString("stop_time") },
            obj.optString("description")))
    }
    return lista
}

@Composable
private fun TelaPlayer(titulo: String, url: String, onFechar: () -> Unit) {
    val contexto = LocalContext.current
    var falha by remember(url) { mutableStateOf(false) }
    val player = remember(url) {
        ExoPlayer.Builder(contexto).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            playWhenReady = true
            prepare()
            addListener(object : Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    falha = true
                }
            })
        }
    }

    BackHandler { onFechar() }
    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Dialog(
        onDismissRequest = onFechar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(Modifier.fillMaxSize().background(Color.Black)) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF111111)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(titulo, color = Color.White, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, modifier = Modifier.weight(1f))
                TextButton(onClick = onFechar) { Text("FECHAR", color = Dourado) }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AndroidView(
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            this.player = player
                            useController = true
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                        }
                    },
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize()
                )
                if (falha) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Não foi possível reproduzir este conteúdo.", color = Color.White)
                        TextButton(onClick = {
                            falha = false
                            player.prepare()
                            player.play()
                        }) { Text("Tentar novamente", color = Dourado) }
                    }
                }
            }
        }
    }
}

private fun lerEpisodios(json: JSONObject): List<Episodio> {
    val resultado = mutableListOf<Episodio>()
    val temporadas = json.optJSONObject("episodes") ?: return resultado
    val chaves = temporadas.keys().asSequence().toList().sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE }
    chaves.forEach { temporada ->
        val lista = temporadas.optJSONArray(temporada) ?: return@forEach
        for (i in 0 until lista.length()) {
            val ep = lista.optJSONObject(i) ?: continue
            val id = ep.optString("id")
            if (id.isNotBlank()) {
                val titulo = ep.optString("title").ifBlank { "Episódio ${i + 1}" }
                val ext = ep.optString("container_extension").ifBlank { "mp4" }
                resultado.add(Episodio(id, titulo, "Temporada $temporada", ext))
            }
        }
    }
    return resultado
}

private fun enc(valor: String): String = URLEncoder.encode(valor, "UTF-8")

private fun chamadaXtream(
    usuario: String,
    senha: String,
    acao: String,
    parametros: Map<String, String> = emptyMap()
): String {
    val query = buildList {
        add("username=" + enc(usuario))
        add("password=" + enc(senha))
        if (acao != "get_account_info") add("action=" + enc(acao))
        parametros.forEach { (k, v) -> add(enc(k) + "=" + enc(v)) }
    }.joinToString("&")
    val conexao = (URL("$SERVIDOR/player_api.php?$query").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 20000
        readTimeout = 30000
        setRequestProperty("Accept", "application/json")
    }
    try {
        val codigo = conexao.responseCode
        if (codigo !in 200..299) throw IllegalStateException("HTTP $codigo")
        return conexao.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conexao.disconnect()
    }
}

private fun lerCategorias(json: JSONArray): List<Categoria> {
    val lista = mutableListOf<Categoria>()
    for (i in 0 until json.length()) {
        val obj = json.optJSONObject(i) ?: continue
        val id = obj.optString("category_id")
        val nome = obj.optString("category_name")
        if (id.isNotBlank() && nome.isNotBlank()) lista.add(Categoria(id, nome))
    }
    return lista
}

private fun lerConteudos(json: JSONArray, aba: String): List<Conteudo> {
    val lista = mutableListOf<Conteudo>()
    for (i in 0 until json.length()) {
        val obj = json.optJSONObject(i) ?: continue
        val id = if (aba == "SÉRIES") obj.optString("series_id") else obj.optString("stream_id")
        val nome = obj.optString("name", "Sem título")
        val imagem = if (aba == "SÉRIES") obj.optString("cover") else obj.optString("stream_icon")
        val ext = obj.optString("container_extension")
        if (id.isNotBlank()) lista.add(Conteudo(id, nome, imagem, ext))
    }
    return lista
}

@Composable
private fun campoCores() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Dourado,
    unfocusedBorderColor = Color.DarkGray,
    focusedLabelColor = Dourado,
    unfocusedLabelColor = Color.Gray,
    cursorColor = Dourado
)
