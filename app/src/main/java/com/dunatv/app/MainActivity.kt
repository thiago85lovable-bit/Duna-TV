package com.dunatv.app

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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

private const val SERVIDOR = "http://aston.lat"
private val Fundo = Color(0xFFFDF1F5)
private val Painel = Color(0xFFFFFFFF)
private val Dourado = Color(0xFFA63B60)
private val LoginFundo = Color(0xFF100811)
private val LoginPainel = Color(0xFF211321)
private val LoginAccent = Color(0xFFFF2E9D)

data class Categoria(val id: String, val nome: String)
data class Conteudo(val id: String, val nome: String, val imagem: String, val extensao: String = "", val epgChannelId: String = "")
data class Episodio(val id: String, val nome: String, val temporada: String, val extensao: String)
data class ProgramaEpg(val titulo: String, val inicio: String, val fim: String, val descricao: String)

class MainActivity : ComponentActivity() {
    private fun aplicarTelaImersiva() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        aplicarTelaImersiva()
        setContent { TelaLogin() }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) aplicarTelaImersiva()
    }
}

@Composable
fun TelaLogin() {
    var usuario by remember { mutableStateOf("") }
    var senha by remember { mutableStateOf("") }
    var carregando by remember { mutableStateOf(false) }
    var mensagem by remember { mutableStateOf("") }
    var autenticado by remember { mutableStateOf(false) }
    var verificandoSessao by remember { mutableStateOf(true) }
    val contexto = LocalContext.current
    val preferencias = remember { contexto.getSharedPreferences("duna_login", android.content.Context.MODE_PRIVATE) }

    fun validarAcesso(u: String, s: String, salvar: Boolean) {
        if (u.isBlank() || s.isBlank()) {
            verificandoSessao = false
            carregando = false
            mensagem = "Informe usuário e senha."
            return
        }
        carregando = true
        thread {
            var resultado = ""
            var sucesso = false
            try {
                val json = JSONObject(chamadaXtream(u.trim(), s, "get_account_info"))
                val info = json.optJSONObject("user_info")
                sucesso = info?.optString("auth") == "1" &&
                    info.optString("status").equals("Active", ignoreCase = true)
                if (!sucesso) resultado = "Usuário ou senha inválidos/inativos."
            } catch (_: Exception) {
                resultado = "Falha ao conectar. Verifique sua internet e tente novamente."
            }
            contexto.mainExecutor.execute {
                carregando = false
                verificandoSessao = false
                autenticado = sucesso
                mensagem = resultado
                if (sucesso && salvar) {
                    preferencias.edit()
                        .putString("usuario", u.trim())
                        .putString("senha", s)
                        .apply()
                } else if (!sucesso && salvar) {
                    preferencias.edit().clear().apply()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val usuarioSalvo = preferencias.getString("usuario", "").orEmpty()
        val senhaSalva = preferencias.getString("senha", "").orEmpty()
        if (usuarioSalvo.isNotBlank() && senhaSalva.isNotBlank()) {
            usuario = usuarioSalvo
            senha = senhaSalva
            validarAcesso(usuarioSalvo, senhaSalva, true)
        } else {
            verificandoSessao = false
        }
    }

    if (autenticado) {
        TelaCatalogo(usuario.trim(), senha)
        return
    }

    MaterialTheme {
        Box(
            Modifier.fillMaxSize().background(LoginFundo).padding(horizontal = 28.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            if (verificandoSessao) {
                CircularProgressIndicator(color = LoginAccent)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 1050.dp).heightIn(max = 560.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(34.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(0.9f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher),
                            contentDescription = "Logo Duna TV",
                            modifier = Modifier.size(220.dp),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(18.dp))
                        Text("DUNA TV", color = LoginAccent, fontSize = 32.sp,
                            fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                        Text("Seu entretenimento em um só lugar.",
                            color = Color(0xFFC69AAF), fontSize = 14.sp)
                    }
                    Column(
                        modifier = Modifier.weight(1.1f).widthIn(max = 470.dp)
                            .background(LoginPainel, RoundedCornerShape(22.dp))
                            .padding(horizontal = 28.dp, vertical = 26.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Bem-vindo!", color = Color(0xFFFFF4FA),
                            fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("Entre para continuar assistindo.",
                            color = Color(0xFFC69AAF), fontSize = 14.sp)
                        Spacer(Modifier.height(24.dp))
                        OutlinedTextField(
                            value = usuario,
                            onValueChange = { usuario = it; mensagem = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Usuário") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Next),
                            colors = campoCores()
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = senha,
                            onValueChange = { senha = it; mensagem = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Senha") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            colors = campoCores()
                        )
                        if (mensagem.isNotBlank()) {
                            Spacer(Modifier.height(12.dp))
                            Text(mensagem, color = Color(0xFFFF7B9D), fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = {
                                if (!carregando) {
                                    if (usuario.isBlank() || senha.isBlank()) mensagem = "Informe usuário e senha."
                                    else validarAcesso(usuario, senha, true)
                                }
                            },
                            enabled = !carregando,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LoginAccent, contentColor = Color.White)
                        ) {
                            if (carregando) CircularProgressIndicator(
                                Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp
                            ) else Text("ENTRAR", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Seu acesso ficará salvo neste aparelho.",
                            color = Color(0xFFC69AAF), fontSize = 12.sp)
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
    var serieSelecionada by remember { mutableStateOf<Conteudo?>(null) }
    var episodios by remember { mutableStateOf(emptyList<Episodio>()) }
    var carregandoEpisodios by remember { mutableStateOf(false) }
    var erroEpisodios by remember { mutableStateOf("") }
    var temporadaAtiva by remember { mutableStateOf("") }
    var mostrarEpisodiosPlayer by remember { mutableStateOf(false) }
    var menuTemporadasAberto by remember { mutableStateOf(false) }
    var descricaoDetalhe by remember { mutableStateOf("") }
    var generoDetalhe by remember { mutableStateOf("") }
    var anoDetalhe by remember { mutableStateOf("") }
    var notaDetalhe by remember { mutableStateOf("") }
    var requisicaoEpisodios by remember { mutableIntStateOf(0) }
    var reproducao by remember { mutableStateOf<Pair<String, String>?>(null) }
    var telaCheiaAtiva by remember { mutableStateOf(false) }
    var mostrarLista by remember { mutableStateOf(false) }
    var consultaPesquisa by remember { mutableStateOf("") }
    var resultadosPesquisa by remember { mutableStateOf(emptyList<Pair<String, Conteudo>>()) }
    var pesquisando by remember { mutableStateOf(false) }
    var canalAtual by remember { mutableStateOf<Conteudo?>(null) }
    var epg by remember { mutableStateOf(emptyList<ProgramaEpg>()) }
    var carregandoEpg by remember { mutableStateOf(false) }
    val cacheCategorias = remember { java.util.concurrent.ConcurrentHashMap<String, List<Categoria>>() }
    val cacheConteudos = remember { java.util.concurrent.ConcurrentHashMap<String, List<Conteudo>>() }
    val contexto = LocalContext.current
    val playerCompartilhado = remember(contexto) { ExoPlayer.Builder(contexto).build() }
    DisposableEffect(playerCompartilhado) {
        onDispose { playerCompartilhado.release() }
    }
    LaunchedEffect(reproducao?.second) {
        val urlAtiva = reproducao?.second
        if (urlAtiva.isNullOrBlank()) {
            playerCompartilhado.stop()
            playerCompartilhado.clearMediaItems()
        } else {
            playerCompartilhado.setMediaItem(MediaItem.fromUri(urlAtiva))
            playerCompartilhado.prepare()
            playerCompartilhado.playWhenReady = true
        }
    }
    val larguraCategorias = ((categorias.maxOfOrNull { it.nome.length } ?: 12) * 6.5f + 34f)
        .coerceIn(112f, 210f).dp
    val nomeCategoriaAtual = categorias.firstOrNull { it.id == categoriaSelecionada }?.nome ?: "Todos"

    fun pararReproducao() {
        playerCompartilhado.stop()
        playerCompartilhado.clearMediaItems()
        reproducao = null
        telaCheiaAtiva = false
        mostrarEpisodiosPlayer = false
    }

    LaunchedEffect(aba == "PESQUISA") {
        if (aba == "PESQUISA" && resultadosPesquisa.isEmpty()) {
            pesquisando = true
            thread {
                val encontrados = mutableListOf<Pair<String, Conteudo>>()
                listOf("TV AO VIVO" to "get_live_streams", "FILMES" to "get_vod_streams", "SÉRIES" to "get_series").forEach { (modulo, acao) ->
                    try {
                        lerConteudos(JSONArray(chamadaXtream(usuario, senha, acao)), modulo).forEach { encontrados.add(modulo to it) }
                    } catch (_: Exception) { }
                }
                contexto.mainExecutor.execute { resultadosPesquisa = encontrados; pesquisando = false }
            }
        }
    }

    LaunchedEffect(aba, categoriaSelecionada) {
        val abaSolicitada = aba
        val categoriaSolicitada = categoriaSelecionada
        if (abaSolicitada == "INÍCIO") {
            categorias = emptyList()
            conteudos = emptyList()
            carregando = false
            erro = ""
        } else {
            val chaveConteudo = "$abaSolicitada:$categoriaSolicitada"
            val catsEmCache = cacheCategorias[abaSolicitada]
            val itemsEmCache = cacheConteudos[chaveConteudo]
            if (catsEmCache != null) categorias = catsEmCache else categorias = emptyList()
            if (itemsEmCache != null) {
                conteudos = itemsEmCache
                carregando = false
                erro = ""
            } else {
                conteudos = emptyList()
                carregando = true
                erro = ""
            }
            if (itemsEmCache == null || catsEmCache == null) {
                thread {
                    var cats = catsEmCache ?: emptyList()
                    var items = itemsEmCache ?: emptyList()
                    var falha = ""
                    try {
                        val categoriaAction = when (abaSolicitada) {
                            "TV AO VIVO" -> "get_live_categories"
                            "FILMES" -> "get_vod_categories"
                            else -> "get_series_categories"
                        }
                        val conteudoAction = when (abaSolicitada) {
                            "TV AO VIVO" -> "get_live_streams"
                            "FILMES" -> "get_vod_streams"
                            else -> "get_series"
                        }
                        val params = if (categoriaSolicitada == "all") emptyMap()
                            else mapOf("category_id" to categoriaSolicitada)
                        val futureCats = if (catsEmCache == null) {
                            java.util.concurrent.CompletableFuture.supplyAsync {
                                lerCategorias(JSONArray(chamadaXtream(usuario, senha, categoriaAction)))
                            }
                        } else null
                        val futureItems = if (itemsEmCache == null) {
                            java.util.concurrent.CompletableFuture.supplyAsync {
                                lerConteudos(JSONArray(chamadaXtream(usuario, senha, conteudoAction, params)), abaSolicitada)
                            }
                        } else null
                        if (futureCats != null) {
                            cats = futureCats.get()
                            cacheCategorias[abaSolicitada] = cats
                        }
                        if (futureItems != null) {
                            items = futureItems.get()
                            cacheConteudos[chaveConteudo] = items
                        }
                    } catch (_: Exception) {
                        falha = "Não foi possível carregar o catálogo. Tente novamente."
                    }
                    contexto.mainExecutor.execute {
                        if (aba == abaSolicitada && categoriaSelecionada == categoriaSolicitada) {
                            categorias = cats
                            conteudos = items
                            erro = falha
                            carregando = false
                        }
                    }
                }
            }
        }
    }

    fun abrirConteudo(item: Conteudo) {
        // Entrar nos detalhes de qualquer filme/série encerra o conteúdo anterior imediatamente.
        pararReproducao()
        itemSelecionado = item
        descricaoDetalhe = ""
        generoDetalhe = ""
        anoDetalhe = ""
        notaDetalhe = ""
        episodios = emptyList()
        erroEpisodios = ""
        carregandoEpisodios = true
        requisicaoEpisodios += 1
        val requisicaoAtual = requisicaoEpisodios
        if (aba == "SÉRIES") serieSelecionada = item else serieSelecionada = null
        thread {
            var lista = emptyList<Episodio>()
            var falha = ""
            var descricao = ""
            var genero = ""
            var ano = ""
            var nota = ""
            try {
                val resposta = if (aba == "SÉRIES") {
                    JSONObject(chamadaXtream(usuario, senha, "get_series_info", mapOf("series_id" to item.id)))
                } else {
                    JSONObject(chamadaXtream(usuario, senha, "get_vod_info", mapOf("vod_id" to item.id)))
                }
                val info = resposta.optJSONObject("info")
                descricao = info?.optString("plot").orEmpty().ifBlank { info?.optString("description").orEmpty() }
                genero = info?.optString("genre").orEmpty()
                ano = info?.optString("releaseDate").orEmpty().ifBlank { info?.optString("year").orEmpty() }
                nota = info?.optString("rating").orEmpty()
                if (aba == "SÉRIES") {
                    lista = lerEpisodios(resposta)
                    if (lista.isEmpty()) falha = "Não foram encontrados episódios para esta série."
                }
            } catch (_: Exception) {
                if (aba == "SÉRIES") falha = "Não foi possível carregar os episódios."
            }
            contexto.mainExecutor.execute {
                if (requisicaoEpisodios == requisicaoAtual && itemSelecionado?.id == item.id) {
                    episodios = lista
                    erroEpisodios = falha
                    if (lista.isNotEmpty()) temporadaAtiva = lista.first().temporada
                    descricaoDetalhe = descricao
                    generoDetalhe = genero
                    anoDetalhe = ano
                    notaDetalhe = nota
                    carregandoEpisodios = false
                }
            }
        }
    }
    var destaque by remember { mutableStateOf<Conteudo?>(null) }
    LaunchedEffect(conteudos, aba) {
        if (aba != "TV AO VIVO") destaque = conteudos.firstOrNull()
    }

    MaterialTheme {
        Row(Modifier.fillMaxSize().background(Color(0xFFFDF1F5)).alpha(if (telaCheiaAtiva) 0f else 1f)) {
            Column(Modifier.width(58.dp).fillMaxHeight().background(Color(0xFFF9E1E9)).padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("D", color = Dourado, fontSize = 24.sp, fontWeight = FontWeight.Black)
                listOf("PESQUISA", "TV AO VIVO", "FILMES", "SÉRIES").forEach { nome ->
                    val ativo = aba == nome
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        .background(if (ativo) Color(0xFFF4AEC3) else Color.Transparent, RoundedCornerShape(5.dp))
                        .clickable {
                            if (nome != aba) pararReproducao()
                            aba = nome
                            if (nome == "PESQUISA") { consultaPesquisa = ""; resultadosPesquisa = emptyList(); pesquisando = false }
                            categoriaSelecionada = "all"
                            destaque = null
                            canalAtual = null
                            epg = emptyList()
                            categorias = emptyList()
                            conteudos = emptyList()
                            erro = ""
                            carregando = nome != "INÍCIO"
                            mostrarLista = false
                        }
                        .padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(when (nome) { "PESQUISA" -> "⌕"; "TV AO VIVO" -> "▣"; "FILMES" -> "▤"; else -> "▥" },
                            color = if (ativo) Color(0xFF3A2029) else Color(0xFF8A6672), fontSize = 17.sp)
                        Text(when (nome) { "PESQUISA" -> "Buscar"; "TV AO VIVO" -> "Ao vivo"; "FILMES" -> "Filmes"; else -> "Séries" },
                            color = if (ativo) Color(0xFF3A2029) else Color(0xFF8A6672), fontSize = 8.sp, maxLines = 1)
                    }
                }
            }
            if (aba == "PESQUISA") {
                Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFDF1F5)).padding(18.dp)) {
                    Text("PESQUISA INTELIGENTE", color = Color(0xFF3A2029), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Text("Encontre canais, filmes e séries em um só lugar.", color = Color(0xFF8A6672), fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = consultaPesquisa, onValueChange = { consultaPesquisa = it },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        placeholder = { Text("Digite o nome do canal, filme ou série") },
                        leadingIcon = { Text("⌕", color = Dourado, fontSize = 22.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF3A2029), unfocusedTextColor = Color(0xFF3A2029),
                            focusedBorderColor = Dourado, unfocusedBorderColor = Color(0xFFD9B9C5), cursorColor = Dourado
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    val termo = consultaPesquisa.trim()
                    val termoNormalizado = normalizarBusca(termo)
                    val filtrados = if (termoNormalizado.isBlank()) emptyList() else resultadosPesquisa
                        .filter { normalizarBusca(it.second.nome).contains(termoNormalizado) }
                        .sortedWith(compareBy<Pair<String, Conteudo>> {
                            val nome = normalizarBusca(it.second.nome)
                            when {
                                nome == termoNormalizado -> 0
                                nome.startsWith(termoNormalizado) -> 1
                                else -> 2
                            }
                        }.thenBy { it.second.nome })
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (termo.isBlank()) "BUSQUE EM TODO O CATÁLOGO" else "${filtrados.size} RESULTADOS",
                            color = Dourado, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        if (pesquisando) CircularProgressIndicator(Modifier.size(16.dp), color = Dourado, strokeWidth = 2.dp)
                    }
                    when {
                        pesquisando && resultadosPesquisa.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado) }
                        termo.isBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Digite o que deseja assistir.", color = Color(0xFF8A6672), fontSize = 13.sp) }
                        filtrados.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum resultado encontrado.", color = Color(0xFF8A6672), fontSize = 13.sp) }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp), modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtrados) { (modulo, item) ->
                                Column(Modifier.fillMaxWidth().clickable {
                                    if (modulo == "TV AO VIVO") {
                                        aba = "TV AO VIVO"; categoriaSelecionada = "all"; canalAtual = item
                                        reproducao = item.nome to "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${item.id}.ts"
                                        epg = emptyList(); carregandoEpg = true
                                        thread {
                                            val lista = try { carregarEpgXmltv(usuario, senha, item.epgChannelId, item.id) } catch (_: Exception) { emptyList() }
                                            contexto.mainExecutor.execute { if (canalAtual?.id == item.id) { epg = lista; carregandoEpg = false } }
                                        }
                                    } else {
                                        aba = modulo; categoriaSelecionada = "all"; abrirConteudo(item)
                                    }
                                }) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                        contentDescription = item.nome,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Color(0xFFF9E1E9), RoundedCornerShape(7.dp)),
                                        contentScale = ContentScale.Crop,
                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("DUNA TV", color = Dourado, fontSize = 10.sp) } }
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(item.nome, color = Color(0xFF3A2029), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    Text(modulo, color = Dourado, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else if (aba == "TV AO VIVO") {
                Column(Modifier.width(larguraCategorias).fillMaxHeight().background(Color(0xFFF9E1E9)).padding(9.dp)) {
                    Text("CATEGORIAS", color = Color(0xFF3A2029), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp, bottom = 9.dp))
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado, modifier = Modifier.size(22.dp)) }
                        erro.isNotBlank() -> Text(erro, color = Color(0xFF3A2029), fontSize = 11.sp)
                        else -> androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            item { CategoriaLinha("Todos", categoriaSelecionada == "all") { categoriaSelecionada = "all" } }
                            items(categorias.size) { i ->
                                val cat = categorias[i]
                                CategoriaLinha(cat.nome, categoriaSelecionada == cat.id) {
                                    categoriaSelecionada = cat.id
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(0.30f).fillMaxHeight().background(Color(0xFFFBE9EF)).padding(8.dp)) {
                    Text(nomeCategoriaAtual.uppercase(), color = Color(0xFF3A2029), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp, bottom = 9.dp))
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado, modifier = Modifier.size(22.dp)) }
                        conteudos.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum canal nesta categoria.", color = Color(0xFF8A6672), fontSize = 11.sp) }
                        else -> androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            items(conteudos.size) { index ->
                                val item = conteudos[index]
                                val ativo = canalAtual?.id == item.id
                                Row(Modifier.fillMaxWidth().height(48.dp)
                                    .background(if (ativo) Color(0xFFF4AEC3) else Color.Transparent, RoundedCornerShape(4.dp))
                                    .clickable {
                                        canalAtual = item
                                        reproducao = item.nome to "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${item.id}.ts"
                                        epg = emptyList()
                                        carregandoEpg = true
                                        thread {
                                            var lista = emptyList<ProgramaEpg>()
                                            try {
                                                lista = carregarEpgXmltv(usuario, senha, item.epgChannelId, item.id)
                                            } catch (_: Exception) { }
                                            contexto.mainExecutor.execute {
                                                if (canalAtual?.id == item.id) {
                                                    epg = lista
                                                    carregandoEpg = false
                                                }
                                            }
                                        }
                                    }.padding(horizontal = 5.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                        contentDescription = item.nome, modifier = Modifier.size(34.dp).background(Color(0xFFF9E1E9), RoundedCornerShape(3.dp)),
                                        contentScale = ContentScale.Fit,
                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("TV", color = Dourado, fontSize = 10.sp, fontWeight = FontWeight.Bold) } }
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text((index + 1).toString().padStart(3, '0'), color = if (ativo) Color(0xFF3A2029) else Color(0xFF8A6672), fontSize = 9.sp)
                                        Text(item.nome, color = if (ativo) Color(0xFF3A2029) else Color(0xFF3A2029), fontSize = 10.sp,
                                            maxLines = 2, fontWeight = if (ativo) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(0.70f).fillMaxHeight().background(Color(0xFFFDF1F5)).padding(0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (reproducao != null && !telaCheiaAtiva) {
                        MiniPlayerCanal(reproducao!!.first, playerCompartilhado,
                            modifier = Modifier.fillMaxWidth().aspectRatio(2.05f),
                            onTelaCheia = { telaCheiaAtiva = true })
                    } else if (reproducao == null) {
                        Box(Modifier.fillMaxWidth().aspectRatio(2.05f).background(Color.Black), contentAlignment = Alignment.Center) {
                            Text("Escolha um canal", color = Color(0xFF8A6672), fontSize = 11.sp)
                        }
                    }
                    Text("PROGRAMAÇÃO • EPG", color = Dourado, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 5.dp, bottom = 5.dp))
                    when {
                        canalAtual == null -> Text("A programação aparecerá aqui.", color = Color(0xFF8A6672), fontSize = 10.sp)
                        carregandoEpg -> CircularProgressIndicator(color = Dourado, modifier = Modifier.size(18.dp))
                        epg.isEmpty() -> Text("Não há informações de programação disponíveis para este canal.", color = Color(0xFF8A6672), fontSize = 10.sp)
                        else -> androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(epg.size) { i ->
                                val programa = epg[i]
                                Column(Modifier.fillMaxWidth().background(Color(0xFFFFFFFF), RoundedCornerShape(4.dp)).padding(7.dp)) {
                                    Text("${programa.inicio} – ${programa.fim}", color = Dourado, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(programa.titulo, color = Color(0xFF3A2029), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    if (programa.descricao.isNotBlank()) Text(programa.descricao, color = Color(0xFF8A6672), fontSize = 9.sp, maxLines = 3)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.width(larguraCategorias).fillMaxHeight().background(Color(0xFFF9E1E9)).padding(9.dp)) {
                    Text("CATEGORIAS", color = Color(0xFF3A2029), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    when {
                        carregando && categorias.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado) }
                        erro.isNotBlank() && categorias.isEmpty() -> Text(erro, color = Color(0xFF8A6672), fontSize = 10.sp)
                        else -> androidx.compose.foundation.lazy.LazyColumn {
                            item { CategoriaLinha("Todos", categoriaSelecionada == "all") { categoriaSelecionada = "all"; itemSelecionado = null } }
                            items(categorias.size) { i ->
                                val cat = categorias[i]
                                CategoriaLinha(cat.nome, categoriaSelecionada == cat.id) { categoriaSelecionada = cat.id; itemSelecionado = null }
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFDF1F5)).padding(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(nomeCategoriaAtual.uppercase(), color = Color(0xFF3A2029), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${conteudos.size} títulos", color = Color(0xFF8A6672), fontSize = 10.sp)
                    }
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado) }
                        erro.isNotBlank() -> Text(erro, color = Color(0xFF8A6672), fontSize = 11.sp)
                        conteudos.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum título nesta categoria.", color = Color(0xFF8A6672), fontSize = 11.sp) }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 112.dp),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(conteudos) { item ->
                                Column(Modifier.fillMaxWidth().clickable { destaque = item; abrirConteudo(item) }) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                        contentDescription = item.nome,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Color(0xFFF9E1E9), RoundedCornerShape(7.dp)),
                                        contentScale = ContentScale.Crop,
                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("DUNA TV", color = Dourado, fontSize = 10.sp) } }
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Text(item.nome, color = Color(0xFF3A2029), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    BackHandler(telaCheiaAtiva) { pararReproducao() }
    if (telaCheiaAtiva && reproducao != null) {
        Dialog(
            onDismissRequest = { pararReproducao() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize()) {
                PlayerDuna(
                    titulo = reproducao!!.first,
                    player = playerCompartilhado,
                    modifier = Modifier.fillMaxSize(),
                    telaCheia = true,
                    onTelaCheia = { pararReproducao() },
                    onFechar = { pararReproducao() }
                )
                if (aba == "SÉRIES" && serieSelecionada != null && episodios.isNotEmpty()) {
                    Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) {
                        Button(onClick = { mostrarEpisodiosPlayer = !mostrarEpisodiosPlayer },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xDD3A2029)),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(if (mostrarEpisodiosPlayer) "✕ FECHAR" else "☰ EPISÓDIOS", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    if (mostrarEpisodiosPlayer) {
                        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(300.dp)
                            .background(Color(0xF2FDF1F5), RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)).padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("EPISÓDIOS", color = Dourado, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { mostrarEpisodiosPlayer = false }, contentPadding = PaddingValues(4.dp)) {
                                    Text("✕", color = Color(0xFF3A2029), fontSize = 16.sp)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Box {
                                OutlinedButton(onClick = { menuTemporadasAberto = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("$temporadaAtiva  ▾", color = Color(0xFF3A2029), fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = menuTemporadasAberto, onDismissRequest = { menuTemporadasAberto = false }) {
                                    episodios.map { it.temporada }.distinct().forEach { temporada ->
                                        DropdownMenuItem(text = { Text(temporada) }, onClick = {
                                            temporadaAtiva = temporada; menuTemporadasAberto = false
                                        })
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("Escolha um episódio", color = Color(0xFF3A2029), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(episodios.filter { it.temporada == temporadaAtiva }) { ep ->
                                    Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(8.dp)).clickable {
                                        reproducao = "${ep.temporada} • ${ep.nome}" to "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                                        mostrarEpisodiosPlayer = false
                                    }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("▶", color = Dourado, fontSize = 14.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(ep.nome, color = Color(0xFF3A2029), fontSize = 11.sp, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    BackHandler(mostrarLista) { mostrarLista = false }
    if (mostrarLista) {
        Dialog(onDismissRequest = { mostrarLista = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.88f).background(Color(0xFFFDF1F5), RoundedCornerShape(12.dp)).padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (aba == "TV AO VIVO") "CANAIS" else if (aba == "FILMES") "FILMES" else "SÉRIES", color = Dourado, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { mostrarLista = false }) { Text("FECHAR", color = Color(0xFF3A2029)) }
                }
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { CategoriaLinha("Todos", categoriaSelecionada == "all") { categoriaSelecionada = "all" } }
                    items(categorias.size) { i ->
                        val cat = categorias[i]
                        CategoriaLinha(cat.nome, categoriaSelecionada == cat.id) { categoriaSelecionada = cat.id }
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    carregando -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Dourado) }
                    erro.isNotBlank() -> Text(erro, color = Color(0xFF3A2029), modifier = Modifier.weight(1f))
                    else -> androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(conteudos.size) { i ->
                            val item = conteudos[i]
                            Row(Modifier.fillMaxWidth().background(if ((aba == "TV AO VIVO" && canalAtual?.id == item.id) || (aba != "TV AO VIVO" && destaque?.id == item.id)) Color(0x55F4AEC3) else Color.Transparent, RoundedCornerShape(5.dp)).clickable {
                                if (aba == "TV AO VIVO") {
                                    canalAtual = item
                                    reproducao = item.nome to "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${item.id}.ts"
                                    epg = emptyList()
                                    carregandoEpg = true
                                    thread {
                                        var lista = emptyList<ProgramaEpg>()
                                        try {
                                            lista = carregarEpgXmltv(usuario, senha, item.epgChannelId, item.id)
                                        } catch (_: Exception) { }
                                        contexto.mainExecutor.execute {
                                            if (canalAtual?.id == item.id) {
                                                epg = lista
                                                carregandoEpg = false
                                            }
                                        }
                                    }
                                } else destaque = item
                                mostrarLista = false
                            }.padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                SubcomposeAsyncImage(model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(), contentDescription = item.nome, modifier = Modifier.size(42.dp, 48.dp), contentScale = ContentScale.Fit)
                                Spacer(Modifier.width(9.dp))
                                Text(item.nome, color = Color(0xFF3A2029), fontSize = 12.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }

    itemSelecionado?.let { item ->
        BackHandler { itemSelecionado = null }
        val temporadas = episodios.map { it.temporada }.distinct()
        Dialog(
            onDismissRequest = { itemSelecionado = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Row(
                Modifier.fillMaxSize()
                    .background(Color(0xFFFDF1F5))
                    .padding(start = 18.dp, end = 22.dp, top = 14.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Capa inteira à esquerda, ocupando toda a altura disponível.
                Box(Modifier.weight(0.38f).fillMaxHeight()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                        contentDescription = item.nome,
                        modifier = Modifier.fillMaxSize().background(Color(0xFFF9E1E9), RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Fit,
                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("DUNA TV", color = Dourado, fontSize = 12.sp) } }
                    )
                    Button(
                        enabled = aba != "SÉRIES" || episodios.isNotEmpty(),
                        onClick = {
                            if (aba == "SÉRIES") {
                                val ep = episodios.firstOrNull { it.temporada == temporadaAtiva } ?: episodios.firstOrNull()
                                if (ep != null) reproducao = "${ep.temporada} • ${ep.nome}" to "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                            } else {
                                val ext = item.extensao.ifBlank { "mp4" }
                                reproducao = item.nome to "$SERVIDOR/movie/${enc(usuario)}/${enc(senha)}/${item.id}.$ext"
                            }
                            itemSelecionado = null
                            telaCheiaAtiva = true
                        },
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp).fillMaxWidth(0.82f).height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA63B60), contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("▶  ASSISTIR AGORA", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }

                // Informações, sinopse e episódios ficam na área restante.
                Column(
                    Modifier.weight(0.62f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            item.nome,
                            color = Color(0xFF3A2029),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { itemSelecionado = null },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("←  VOLTAR", color = Dourado, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    val metadados = listOf(
                        anoDetalhe,
                        generoDetalhe,
                        if (notaDetalhe.isNotBlank()) "Nota $notaDetalhe" else ""
                    ).filter { it.isNotBlank() }.joinToString(" • ")
                    if (metadados.isNotBlank()) {
                        Text(metadados, color = Color(0xFF8A6672), fontSize = 10.sp, maxLines = 2)
                    }

                    Text("SINOPSE", color = Dourado, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(
                        descricaoDetalhe.ifBlank { "Sinopse não disponível." },
                        color = Color(0xFF3A2029),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.weight(if (aba == "SÉRIES") 0.34f else 1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    )

                    if (aba == "SÉRIES") {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "EPISÓDIOS",
                                color = Color(0xFF3A2029),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Box {
                                OutlinedButton(
                                    onClick = { menuTemporadasAberto = true },
                                    enabled = temporadas.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        temporadaAtiva.ifBlank { temporadas.firstOrNull().orEmpty() } + "  ▾",
                                        color = Color(0xFF3A2029),
                                        fontSize = 11.sp
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuTemporadasAberto,
                                    onDismissRequest = { menuTemporadasAberto = false }
                                ) {
                                    temporadas.forEach { temporada ->
                                        DropdownMenuItem(
                                            text = { Text(temporada) },
                                            onClick = {
                                                temporadaAtiva = temporada
                                                menuTemporadasAberto = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        when {
                            carregandoEpisodios -> Box(
                                Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) { CircularProgressIndicator(color = Dourado) }

                            erroEpisodios.isNotBlank() -> Box(
                                Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(erroEpisodios, color = Color(0xFF8A6672), fontSize = 11.sp)
                            }

                            else -> androidx.compose.foundation.lazy.LazyColumn(
                                Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                items(episodios.filter { it.temporada == temporadaAtiva }) { ep ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .background(Color.White, RoundedCornerShape(9.dp))
                                            .clickable {
                                                val url = "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                                                reproducao = "${ep.temporada} • ${ep.nome}" to url
                                                itemSelecionado = null
                                                telaCheiaAtiva = true
                                            }
                                            .padding(horizontal = 9.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(32.dp)
                                                .background(Color(0xFFF9E1E9), RoundedCornerShape(50)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("▶", color = Dourado, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                ep.nome,
                                                color = Color(0xFF3A2029),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                            Text("Episódio ${ep.id}", color = Color(0xFF8A6672), fontSize = 9.sp)
                                        }
                                        Text("▶", color = Dourado, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoriaLinha(nome: String, selecionada: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)
        .background(if (selecionada) Color(0xFFF4AEC3) else Color.Transparent, RoundedCornerShape(4.dp))
        .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(nome, color = if (selecionada) Color(0xFF3A2029) else Color(0xFF3A2029), fontSize = 10.sp,
            maxLines = 2, fontWeight = if (selecionada) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun MiniPlayerCanal(
    titulo: String,
    player: ExoPlayer,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onTelaCheia: () -> Unit
) {
    PlayerDuna(
        titulo = titulo,
        player = player,
        modifier = modifier,
        telaCheia = false,
        onTelaCheia = onTelaCheia
    )
}

private fun criarPlayer(contexto: android.content.Context, url: String): ExoPlayer =
    ExoPlayer.Builder(contexto).build().apply {
        setMediaItem(MediaItem.fromUri(url))
        repeatMode = Player.REPEAT_MODE_OFF
        playWhenReady = true
        prepare()
    }

@Composable
private fun PlayerDuna(
    titulo: String,
    player: ExoPlayer,
    modifier: Modifier = Modifier,
    telaCheia: Boolean,
    onTelaCheia: () -> Unit,
    onFechar: (() -> Unit)? = null
) {
    var tocando by remember { mutableStateOf(player.isPlaying) }
    var modoImagem by remember { mutableIntStateOf(if (telaCheia) AspectRatioFrameLayout.RESIZE_MODE_FILL else AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var controlesVisiveis by remember { mutableStateOf(false) }
    var tituloVisivel by remember { mutableStateOf(true) }
    var falha by remember { mutableStateOf("") }
    var posicao by remember { mutableLongStateOf(0L) }
    var duracao by remember { mutableLongStateOf(0L) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { tocando = isPlaying }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                falha = error.errorCodeName
                tocando = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    LaunchedEffect(tituloVisivel, telaCheia) {
        if (tituloVisivel) {
            kotlinx.coroutines.delay(3000)
            tituloVisivel = false
        }
    }

    LaunchedEffect(falha) {
        if (falha.isNotBlank()) {
            kotlinx.coroutines.delay(3500)
            falha = ""
        }
    }

    LaunchedEffect(controlesVisiveis, telaCheia) {
        if (controlesVisiveis && !telaCheia) {
            kotlinx.coroutines.delay(3000)
            controlesVisiveis = false
        }
    }

    LaunchedEffect(player) {
        while (true) {
            posicao = player.currentPosition.coerceAtLeast(0L)
            duracao = player.duration.takeIf { it > 0 } ?: 0L
            tocando = player.isPlaying
            kotlinx.coroutines.delay(500)
        }
    }

    val formatos = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "AJUSTAR",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "ESTICAR",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "ZOOM"
    )

    if (telaCheia) {
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(dialogWindow) {
            val window = dialogWindow
            val oldFlags = window?.decorView?.systemUiVisibility ?: 0
            val oldWidth = window?.attributes?.width ?: WindowManager.LayoutParams.MATCH_PARENT
            val oldHeight = window?.attributes?.height ?: WindowManager.LayoutParams.MATCH_PARENT
            val oldCutoutMode = window?.attributes?.layoutInDisplayCutoutMode
                ?: WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
            window?.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            window?.setBackgroundDrawableResource(android.R.color.black)
            window?.setDimAmount(0f)
            window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            window?.attributes = window?.attributes?.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window?.decorView?.setPadding(0, 0, 0, 0)
            window?.let { fullscreenWindow ->
                WindowCompat.setDecorFitsSystemWindows(fullscreenWindow, false)
                val controller = WindowCompat.getInsetsController(fullscreenWindow, fullscreenWindow.decorView)
                controller.systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                fullscreenWindow.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
            }
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window?.setLayout(oldWidth, oldHeight)
                window?.attributes = window?.attributes?.apply { layoutInDisplayCutoutMode = oldCutoutMode }
                window?.let { fullscreenWindow ->
                    WindowCompat.setDecorFitsSystemWindows(fullscreenWindow, true)
                    WindowCompat.getInsetsController(fullscreenWindow, fullscreenWindow.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
                window?.decorView?.systemUiVisibility = oldFlags
            }
        }
        LaunchedEffect(controlesVisiveis) {
            if (controlesVisiveis) {
                kotlinx.coroutines.delay(3000)
                controlesVisiveis = false
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black).clickable {
            if (tituloVisivel) tituloVisivel = false else controlesVisiveis = !controlesVisiveis
        }) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = modoImagem
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(true)
                } },
                update = { it.player = player; it.resizeMode = modoImagem },
                modifier = Modifier.fillMaxSize()
            )
            if (tituloVisivel) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .background(Color(0xB8000000)).padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(7.dp).background(if (tocando) Color(0xFFA63B60) else Dourado, RoundedCornerShape(50)))
                    Spacer(Modifier.width(9.dp))
                    Text(titulo, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            if (falha.isNotBlank()) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Não foi possível reproduzir", color = Color.White)
                    Text(falha, color = Color(0xFF8A6672), fontSize = 11.sp)
                    TextButton(onClick = { falha = ""; player.prepare(); player.play() }) {
                        Text("TENTAR NOVAMENTE", color = Dourado)
                    }
                }
            }
            if (controlesVisiveis) {
                Row(
                    Modifier.align(Alignment.Center).background(Color(0x99000000), RoundedCornerShape(32.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(onClick = {
                        if (duracao > 0L) player.seekTo((player.currentPosition - 10000L).coerceAtLeast(0L))
                        controlesVisiveis = true
                    }) { Text("↶ 10", color = Color.White, fontSize = 14.sp) }
                    TextButton(onClick = {
                        if (player.isPlaying) player.pause() else { falha = ""; player.play() }
                        tocando = player.isPlaying
                        controlesVisiveis = true
                    }) {
                        Text(if (tocando) "Ⅱ" else "▶", color = Color.White, fontSize = 25.sp)
                    }
                    TextButton(onClick = {
                        if (duracao > 0L) player.seekTo((player.currentPosition + 10000L).coerceAtMost(duracao))
                        controlesVisiveis = true
                    }) { Text("10 ↷", color = Color.White, fontSize = 14.sp) }
                }
                if (duracao > 0L) {
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, bottom = 34.dp)
                            .background(Color(0xAA100E12), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Slider(
                            value = posicao.coerceIn(0L, duracao).toFloat(),
                            onValueChange = { player.seekTo(it.toLong()) },
                            valueRange = 0f..duracao.toFloat(),
                            modifier = Modifier.fillMaxWidth().height(22.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Dourado,
                                activeTrackColor = Dourado,
                                inactiveTrackColor = Color(0xFF8A6672)
                            )
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${posicao / 60000}:${((posicao / 1000) % 60).toString().padStart(2, '0')}", color = Color.White, fontSize = 9.sp)
                            Text("${duracao / 60000}:${((duracao / 1000) % 60).toString().padStart(2, '0')}", color = Color.White, fontSize = 9.sp)
                        }
                    }
                }
                TextButton(
                    onClick = { onFechar?.invoke() ?: onTelaCheia() },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Color(0xCC100E12)),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    Text("VOLTAR", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Box(
        modifier.background(Color.Black)
            .then(if (!telaCheia) Modifier.clickable { onTelaCheia() } else Modifier)
    ) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = modoImagem
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(true)
                } },
                update = { it.player = player; it.resizeMode = modoImagem },
                modifier = Modifier.fillMaxSize()
            )
            if (!telaCheia && tituloVisivel) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .background(Color(0xB8000000)).padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(6.dp).background(if (tocando) Color(0xFFA63B60) else Dourado, RoundedCornerShape(50)))
                    Spacer(Modifier.width(7.dp))
                    Text(titulo, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            if (!telaCheia && controlesVisiveis) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(5.dp)
                        .background(Color(0xAA100E12), RoundedCornerShape(6.dp))
                        .clickable {
                            val idx = formatos.indexOfFirst { it.first == modoImagem }
                            modoImagem = formatos[(idx + 1) % formatos.size].first
                            controlesVisiveis = true
                        }.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatos.first { it.first == modoImagem }.second, color = Color.White, fontSize = 8.sp)
                }
                Row(
                    Modifier.align(Alignment.Center).background(Color(0x99000000), RoundedCornerShape(30.dp))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(onClick = {
                        if (duracao > 0L) player.seekTo((player.currentPosition - 10000L).coerceAtLeast(0L))
                        controlesVisiveis = true
                    }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) {
                        Text("↶ 10", color = Color.White, fontSize = 10.sp)
                    }
                    TextButton(onClick = {
                        if (player.isPlaying) player.pause() else { falha = ""; player.play() }
                        tocando = player.isPlaying
                        controlesVisiveis = true
                    }, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)) {
                        Text(if (tocando) "Ⅱ" else "▶", color = Dourado, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = {
                        if (duracao > 0L) player.seekTo((player.currentPosition + 10000L).coerceAtMost(duracao))
                        controlesVisiveis = true
                    }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) {
                        Text("10 ↷", color = Color.White, fontSize = 10.sp)
                    }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Color(0xDD100E12)).padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    if (duracao > 0L) {
                        Slider(
                            value = posicao.coerceAtMost(duracao).toFloat(),
                            onValueChange = { player.seekTo(it.toLong()) },
                            valueRange = 0f..duracao.toFloat(),
                            modifier = Modifier.fillMaxWidth().height(20.dp),
                            colors = SliderDefaults.colors(thumbColor = Dourado, activeTrackColor = Dourado, inactiveTrackColor = Color(0xFF8A6672))
                        )
                    }
                }
            }
            if (falha.isNotBlank()) {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Não foi possível reproduzir", color = Color.White, fontSize = 12.sp)
                    Text(falha, color = Color(0xFF8A6672), fontSize = 9.sp)
                    TextButton(onClick = { falha = ""; player.prepare(); player.play() }) {
                        Text("TENTAR NOVAMENTE", color = Dourado)
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        if (telaCheia) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TextButton(onClick = {
                if (player.isPlaying) player.pause() else { falha = ""; player.play() }
                tocando = player.isPlaying
            }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                Text(if (tocando) "Ⅱ PAUSAR" else "▶ PLAY", color = Dourado, fontSize = if (telaCheia) 13.sp else 9.sp)
            }
            TextButton(onClick = {
                val idx = formatos.indexOfFirst { it.first == modoImagem }
                modoImagem = formatos[(idx + 1) % formatos.size].first
            }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(formatos.first { it.first == modoImagem }.second, color = Color.White, fontSize = if (telaCheia) 12.sp else 8.sp)
            }
            TextButton(onClick = onTelaCheia, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text("VOLTAR", color = Dourado, fontSize = 12.sp)
            }
        }
        }
        if (telaCheia) {
            if (duracao > 0L) {
                Slider(
                    value = posicao.coerceAtMost(duracao).toFloat(),
                    onValueChange = { player.seekTo(it.toLong()) },
                    valueRange = 0f..duracao.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Dourado, activeTrackColor = Dourado)
                )
            } else {
                Text("TRANSMISSÃO AO VIVO", color = Dourado, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("VOLUME", color = Color(0xFF8A6672), fontSize = 10.sp)
                var volume by remember(player) { mutableFloatStateOf(player.volume) }
                Slider(
                    value = volume,
                    onValueChange = { volume = it; player.volume = it },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(thumbColor = Dourado, activeTrackColor = Dourado)
                )
                Text("${(volume * 100).toInt()}%", color = Color.White, fontSize = 10.sp)
            }
        }
    }
}

private fun carregarEpgXmltv(
    usuario: String,
    senha: String,
    epgChannelId: String,
    streamId: String
): List<ProgramaEpg> {
    val url = URL("$SERVIDOR/xmltv.php?username=${enc(usuario)}&password=${enc(senha)}")
    val conexao = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 20000
        readTimeout = 60000
        setRequestProperty("Accept", "application/xml,text/xml")
    }
    try {
        if (conexao.responseCode !in 200..299) throw IllegalStateException("Falha ao baixar XMLTV")
        val parser = android.util.Xml.newPullParser()
        parser.setInput(conexao.inputStream, "UTF-8")
        val idsAceitos = setOf(epgChannelId, streamId).filter { it.isNotBlank() }.toSet()
        val programas = mutableListOf<ProgramaEpg>()
        var evento = parser.eventType
        var canal = ""
        var inicio = ""
        var fim = ""
        var titulo = ""
        var descricao = ""
        while (evento != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && programas.size < 12) {
            when (evento) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> {
                        canal = parser.getAttributeValue(null, "channel").orEmpty()
                        inicio = parser.getAttributeValue(null, "start").orEmpty()
                        fim = parser.getAttributeValue(null, "stop").orEmpty()
                        titulo = ""
                        descricao = ""
                    }
                    "title" -> if (canal in idsAceitos) titulo = parser.nextText().trim()
                    "desc" -> if (canal in idsAceitos) descricao = parser.nextText().trim()
                }
                org.xmlpull.v1.XmlPullParser.END_TAG -> if (parser.name == "programme" &&
                    canal in idsAceitos && titulo.isNotBlank()) {
                    programas.add(ProgramaEpg(titulo, horarioXmltv(inicio), horarioXmltv(fim), descricao))
                }
            }
            evento = parser.next()
        }
        return programas
    } finally {
        conexao.disconnect()
    }
}

private fun horarioXmltv(valor: String): String {
    return try {
        val formatoEntrada = java.text.SimpleDateFormat("yyyyMMddHHmmss Z", java.util.Locale.US)
        val data = formatoEntrada.parse(valor.trim())
            ?: return valor.takeIf { it.length >= 12 }?.substring(8, 12)?.let { "${it.substring(0, 2)}:${it.substring(2, 4)}" }.orEmpty()
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(data)
    } catch (_: Exception) {
        valor.takeIf { it.length >= 12 }?.substring(8, 12)?.let { "${it.substring(0, 2)}:${it.substring(2, 4)}" }.orEmpty()
    }
}

@Composable
private fun TelaPlayer(titulo: String, url: String, onFechar: () -> Unit) {
    val contexto = LocalContext.current
    val player = remember(url) { criarPlayer(contexto, url) }
    BackHandler { onFechar() }
    DisposableEffect(player) { onDispose { player.release() } }
    Dialog(
        onDismissRequest = onFechar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        PlayerDuna(
            titulo = titulo,
            player = player,
            modifier = Modifier.fillMaxSize(),
            telaCheia = true,
            onTelaCheia = onFechar,
            onFechar = onFechar
        )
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

private fun normalizarBusca(valor: String): String =
    java.text.Normalizer.normalize(valor, java.text.Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .lowercase(java.util.Locale.ROOT)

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
        val epgId = obj.optString("epg_channel_id").ifBlank { obj.optString("epg_id") }
        if (id.isNotBlank()) lista.add(Conteudo(id, nome, imagem, ext, epgId))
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
    unfocusedLabelColor = Color(0xFF8A6672),
    cursorColor = Dourado
)

