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
        if (destaque == null || conteudos.none { it.id == destaque?.id }) {
            destaque = conteudos.firstOrNull()
        }
    }

    MaterialTheme {
        Row(Modifier.fillMaxSize().background(Color(0xFF21191A))) {
            Column(
                Modifier.width(174.dp).fillMaxHeight().background(Color(0xFF171314)).padding(horizontal = 12.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Text("DUNA TV", color = Dourado, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
                    modifier = Modifier.padding(start = 8.dp, bottom = 22.dp))
                listOf("INÍCIO", "TV AO VIVO", "FILMES", "SÉRIES", "PERFIL", "CONFIGURAÇÕES").forEach { nome ->
                    val ativo = aba == nome
                    Row(
                        Modifier.fillMaxWidth().height(42.dp)
                            .background(if (ativo) Color(0xFFE58A59) else Color.Transparent, RoundedCornerShape(5.dp))
                            .clickable {
                                if (nome in listOf("INÍCIO", "TV AO VIVO", "FILMES", "SÉRIES")) {
                                    aba = nome
                                    categoriaSelecionada = "all"
                                    destaque = null
                                }
                            }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            when (nome) {
                                "INÍCIO" -> "⌂"
                                "TV AO VIVO" -> "▣"
                                "FILMES" -> "▤"
                                "SÉRIES" -> "▥"
                                "PERFIL" -> "♙"
                                else -> "⚙"
                            },
                            color = if (ativo) Color(0xFF241916) else Color.LightGray,
                            fontSize = 17.sp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(nome.lowercase().replaceFirstChar { it.uppercase() },
                            color = if (ativo) Color(0xFF241916) else Color(0xFFE1DADB),
                            fontSize = 13.sp, fontWeight = if (ativo) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }

            if (aba == "INÍCIO") {
                Column(
                    Modifier.weight(1f).fillMaxHeight().padding(30.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Bem-vindo à Duna TV", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text("Escolha uma seção no menu para começar.", color = Color.LightGray, fontSize = 16.sp)
                }
            } else {
                Column(
                    Modifier.weight(0.48f).fillMaxHeight().background(Color(0xFF241C1D)).padding(start = 12.dp, end = 8.dp, top = 18.dp)
                ) {
                    Text(aba, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp, bottom = 12.dp))
                    if (categorias.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = categoriaSelecionada == "all",
                                onClick = { categoriaSelecionada = "all"; destaque = null },
                                label = { Text("Todos", fontSize = 11.sp) }
                            )
                            categorias.forEach { categoria ->
                                FilterChip(
                                    selected = categoriaSelecionada == categoria.id,
                                    onClick = { categoriaSelecionada = categoria.id; destaque = null },
                                    label = { Text(categoria.nome, maxLines = 1, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    when {
                        carregando -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Dourado)
                        }
                        erro.isNotBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(erro, color = Color.White, fontSize = 13.sp)
                                TextButton(onClick = { categoriaSelecionada = "all" }) { Text("Tentar novamente", color = Dourado) }
                            }
                        }
                        conteudos.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Nenhum conteúdo encontrado.", color = Color.LightGray)
                        }
                        else -> androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(conteudos.size) { index ->
                                val item = conteudos[index]
                                val ativo = destaque?.id == item.id
                                Row(
                                    Modifier.fillMaxWidth().height(52.dp)
                                        .background(if (ativo) Color(0xFF49302B) else Color.Transparent, RoundedCornerShape(4.dp))
                                        .clickable { destaque = item }.padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text((index + 1).toString().padStart(3, '0'), color = Color.LightGray, fontSize = 10.sp,
                                        modifier = Modifier.width(28.dp))
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                        contentDescription = item.nome,
                                        modifier = Modifier.size(width = 42.dp, height = 40.dp).background(Color(0xFF342A2B), RoundedCornerShape(4.dp)),
                                        contentScale = ContentScale.Fit,
                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text(if (aba == "TV AO VIVO") "TV" else "D", color = Dourado, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        } }
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Text(item.nome, color = if (ativo) Color.White else Color(0xFFE1DADB),
                                        fontSize = 12.sp, maxLines = 2, fontWeight = if (ativo) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }

                Column(
                    Modifier.weight(0.52f).fillMaxHeight().background(Color(0xFF2A2021)).padding(horizontal = 22.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    val item = destaque
                    if (item == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Selecione um conteúdo na lista.", color = Color.LightGray)
                        }
                    } else {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(contexto).data(item.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                            contentDescription = item.nome,
                            modifier = Modifier.fillMaxWidth().weight(0.72f).background(Color(0xFF171314), RoundedCornerShape(6.dp)),
                            contentScale = if (aba == "TV AO VIVO") ContentScale.Fit else ContentScale.Fit,
                            loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Dourado)
                            } },
                            error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("DUNA TV", color = Dourado, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            } }
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(item.nome, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            when (aba) {
                                "TV AO VIVO" -> "Canal ao vivo"
                                "FILMES" -> "Filme"
                                else -> "Série"
                            },
                            color = Color(0xFFE6A16F), fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (aba == "TV AO VIVO") "Selecione assistir para abrir a transmissão."
                            else "Selecione assistir para abrir este conteúdo.",
                            color = Color(0xFFC9BFC0), fontSize = 12.sp, maxLines = 3
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { abrirConteudo(item) },
                            modifier = Modifier.widthIn(min = 170.dp).height(46.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE58A59), contentColor = Color(0xFF211615)),
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(if (aba == "SÉRIES") "VER EPISÓDIOS" else "▶  ASSISTIR", fontWeight = FontWeight.Bold)
                        }
                    }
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
