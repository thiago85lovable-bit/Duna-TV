package com.dunatv.app

import android.os.Bundle
import android.app.DownloadManager
import android.net.Uri
import android.os.Environment
import java.io.File
import java.util.UUID
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.constraintlayout.compose.Dimension
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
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
import androidx.media3.exoplayer.DefaultLoadControl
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
data class Conteudo(val id: String, val nome: String, val imagem: String, val extensao: String = "", val epgChannelId: String = "", val categoriaId: String = "")
data class Favorito(val modulo: String, val conteudo: Conteudo)
data class DownloadOffline(val downloadId: Long, val nome: String, val caminho: String, val url: String)
data class ProgressoDownload(val baixado: Long, val total: Long, val velocidade: Long, val status: Int)
data class Episodio(val id: String, val nome: String, val temporada: String, val extensao: String)
data class ProgramaEpg(val titulo: String, val inicio: String, val fim: String, val descricao: String, val inicioMs: Long = 0L, val fimMs: Long = 0L)
data class HistoricoAssistido(val conteudoId: String, val titulo: String, val imagem: String, val modulo: String, val episodioId: String, val episodioNome: String, val temporada: String, val url: String, val posicao: Long, val duracao: Long, val atualizadoEm: Long)

class MainActivity : ComponentActivity() {
    var reproduzindoAtivo: Boolean = false

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (reproduzindoAtivo && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val parametros = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
                .build()
            enterPictureInPictureMode(parametros)
        }
    }

    private fun aplicarTelaImersiva() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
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
        setContent { TelaLogin(); VerificadorAtualizacao() }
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
    var moduloDetalhe by remember { mutableStateOf("FILMES") }
    var serieSelecionada by remember { mutableStateOf<Conteudo?>(null) }
    var episodios by remember { mutableStateOf(emptyList<Episodio>()) }
    var carregandoEpisodios by remember { mutableStateOf(false) }
    var erroEpisodios by remember { mutableStateOf("") }
    var temporadaAtiva by remember { mutableStateOf("") }
    var mostrarEpisodiosPlayer by remember { mutableStateOf(false) }
    var mostrarConfirmarSaida by remember { mutableStateOf(false) }
    var mostrarCanaisPlayer by remember { mutableStateOf(false) }
    var controlesTvVisiveis by remember { mutableStateOf(false) }
    var menuCategoriasPlayer by remember { mutableStateOf(false) }
    var menuTemporadasAberto by remember { mutableStateOf(false) }
    var descricaoDetalhe by remember { mutableStateOf("") }
    var generoDetalhe by remember { mutableStateOf("") }
    var anoDetalhe by remember { mutableStateOf("") }
    var notaDetalhe by remember { mutableStateOf("") }
    var elencoDetalhe by remember { mutableStateOf("") }
    var requisicaoEpisodios by remember { mutableIntStateOf(0) }
    var reproducao by remember { mutableStateOf<Pair<String, String>?>(null) }
    var telaCheiaAtiva by remember { mutableStateOf(false) }
    var mostrarLista by remember { mutableStateOf(false) }
    var consultaPesquisa by remember { mutableStateOf("") }
    var resultadosPesquisa by remember { mutableStateOf(emptyList<Pair<String, Conteudo>>()) }
    var filtradosPesquisa by remember { mutableStateOf(emptyList<Pair<String, Conteudo>>()) }
    var requisicaoFiltroPesquisa by remember { mutableIntStateOf(0) }
    var pesquisando by remember { mutableStateOf(false) }
    var canalAtual by remember { mutableStateOf<Conteudo?>(null) }
    var epg by remember { mutableStateOf(emptyList<ProgramaEpg>()) }
    var carregandoEpg by remember { mutableStateOf(false) }
    val contexto = LocalContext.current
    val atividade = contexto as? MainActivity
    DisposableEffect(reproducao) {
        atividade?.reproduzindoAtivo = reproducao != null
        val janela = atividade?.window
        if (reproducao != null) janela?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else janela?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            atividade?.reproduzindoAtivo = false
            janela?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    val preferenciasCatalogo = remember(contexto) { contexto.getSharedPreferences("duna_catalogo_cache", android.content.Context.MODE_PRIVATE) }
    val cacheCategorias = remember(contexto) {
        java.util.concurrent.ConcurrentHashMap<String, List<Categoria>>().apply {
            preferenciasCatalogo.all.forEach { (chave, valor) ->
                if (chave.startsWith("categorias:") && valor is String) try {
                    val lista = lerCategorias(JSONArray(valor))
                    put(chave.removePrefix("categorias:"), lista)
                } catch (_: Exception) { }
            }
        }
    }
    val cacheConteudos = remember(contexto) {
        java.util.concurrent.ConcurrentHashMap<String, List<Conteudo>>().apply {
            preferenciasCatalogo.all.forEach { (chave, valor) ->
                if (chave.startsWith("conteudos:") && valor is String) try {
                    val modulo = chave.removePrefix("conteudos:").substringBeforeLast(":")
                    val json = JSONArray(valor)
                    val lista = mutableListOf<Conteudo>()
                    for (i in 0 until json.length()) {
                        val obj = json.optJSONObject(i) ?: continue
                        lista.add(Conteudo(obj.optString("id"), obj.optString("nome"), obj.optString("imagem"), obj.optString("extensao"), obj.optString("epgChannelId"), obj.optString("categoriaId")))
                    }
                    put(chave.removePrefix("conteudos:"), lista)
                } catch (_: Exception) { }
            }
        }
    }
    val gerenciadorDownloads = remember(contexto) { contexto.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager }
    val preferenciasDownloads = remember(contexto) { contexto.getSharedPreferences("duna_downloads", android.content.Context.MODE_PRIVATE) }
    var downloads by remember(contexto) {
        mutableStateOf(run {
            val lista = mutableListOf<DownloadOffline>()
            try {
                val json = JSONArray(preferenciasDownloads.getString("lista", "[]") ?: "[]")
                for (i in 0 until json.length()) {
                    val obj = json.optJSONObject(i) ?: continue
                    lista.add(DownloadOffline(obj.optLong("id"), obj.optString("nome"), obj.optString("caminho"), obj.optString("url")))
                }
            } catch (_: Exception) { }
            lista
        })
    }
    val preferenciasHistorico = remember(contexto) { contexto.getSharedPreferences("duna_historico", android.content.Context.MODE_PRIVATE) }
    var historicoAssistido by remember(contexto) {
        mutableStateOf(run {
            val lista = mutableListOf<HistoricoAssistido>()
            try {
                val json = JSONArray(preferenciasHistorico.getString("lista", "[]") ?: "[]")
                for (i in 0 until json.length()) {
                    val o = json.optJSONObject(i) ?: continue
                    lista.add(HistoricoAssistido(
                        o.optString("conteudoId"), o.optString("titulo"), o.optString("imagem"),
                        o.optString("modulo"), o.optString("episodioId"), o.optString("episodioNome"),
                        o.optString("temporada"), o.optString("url"), o.optLong("posicao"),
                        o.optLong("duracao"), o.optLong("atualizadoEm")
                    ))
                }
            } catch (_: Exception) { }
            lista.sortedByDescending { it.atualizadoEm }
        })
    }
    var historicoAtual by remember { mutableStateOf<HistoricoAssistido?>(null) }
    var posicaoInicialPendente by remember { mutableLongStateOf(0L) }
    val progressoDownloads = remember { androidx.compose.runtime.mutableStateMapOf<Long, ProgressoDownload>() }
    val amostrasDownloads = remember { mutableMapOf<Long, Pair<Long, Long>>() }
    val velocidadesEstaveis = remember { mutableMapOf<Long, Long>() }
    val estimativasEstaveis = remember { mutableMapOf<Long, Long>() }
    LaunchedEffect(downloads) {
        while (true) {
            downloads.forEach { item ->
                val cursor = try { gerenciadorDownloads.query(DownloadManager.Query().setFilterById(item.downloadId)) } catch (_: Exception) { null }
                try {
                    if (cursor != null && cursor.moveToFirst()) {
                        val baixado = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val agora = System.currentTimeMillis()
                        val anterior = amostrasDownloads[item.downloadId]
                        val velocidadeNova = if (anterior != null && agora > anterior.second) {
                            ((baixado - anterior.first).coerceAtLeast(0L) * 1000L / (agora - anterior.second))
                        } else 0L
                        val velocidadeAnterior = velocidadesEstaveis[item.downloadId] ?: 0L
                        val velocidade = when {
                            velocidadeNova > 0L && velocidadeAnterior > 0L ->
                                (velocidadeAnterior * 0.70 + velocidadeNova * 0.30).toLong().coerceAtLeast(1L)
                            velocidadeNova > 0L -> velocidadeNova
                            else -> velocidadeAnterior
                        }
                        if (velocidade > 0L) {
                            velocidadesEstaveis[item.downloadId] = velocidade
                            if (total > baixado) estimativasEstaveis[item.downloadId] = (total - baixado) / velocidade
                        }
                        amostrasDownloads[item.downloadId] = baixado to agora
                        progressoDownloads[item.downloadId] = ProgressoDownload(baixado, total, velocidade, status)
                    }
                } catch (_: Exception) { } finally { cursor?.close() }
            }
            kotlinx.coroutines.delay(1000)
        }
    }
    fun salvarDownloads(lista: List<DownloadOffline>) {
        val json = JSONArray()
        lista.forEach { json.put(JSONObject().put("id", it.downloadId).put("nome", it.nome).put("caminho", it.caminho).put("url", it.url)) }
        preferenciasDownloads.edit().putString("lista", json.toString()).apply()
    }
    fun iniciarDownload(url: String, nome: String) {
        try {
            val nomeArquivo = nome.replace(Regex("[^A-Za-z0-9._-]"), "_").take(70).ifBlank { "DunaTV" } + "_" + UUID.randomUUID().toString().take(8) + "." + (url.substringAfterLast('.').substringBefore('?').takeIf { it.length in 2..5 } ?: "mp4")
            val destino = File(contexto.getExternalFilesDir(Environment.DIRECTORY_MOVIES), nomeArquivo)
            val pedido = DownloadManager.Request(Uri.parse(url))
                .setTitle(nome)
                .setDescription("Download para assistir offline no Duna TV")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(contexto, Environment.DIRECTORY_MOVIES, nomeArquivo)
            val id = gerenciadorDownloads.enqueue(pedido)
            downloads = (downloads + DownloadOffline(id, nome, destino.absolutePath, url)).toMutableList()
            salvarDownloads(downloads)
            aba = "DOWNLOADS"
        } catch (_: Exception) { }
    }
    fun excluirDownload(item: DownloadOffline) {
        try { gerenciadorDownloads.remove(item.downloadId) } catch (_: Exception) { }
        try { File(item.caminho).delete() } catch (_: Exception) { }
        downloads = downloads.filterNot { it.downloadId == item.downloadId }.toMutableList()
        salvarDownloads(downloads)
    }
    val preferenciasFavoritos = remember(contexto) { contexto.getSharedPreferences("duna_favoritos", android.content.Context.MODE_PRIVATE) }
    var favoritos by remember(contexto) {
        mutableStateOf(run {
            val lista = mutableListOf<Favorito>()
            try {
                val json = JSONArray(preferenciasFavoritos.getString("lista", "[]") ?: "[]")
                for (i in 0 until json.length()) {
                    val obj = json.optJSONObject(i) ?: continue
                    val modulo = obj.optString("modulo")
                    val item = Conteudo(
                        obj.optString("id"), obj.optString("nome"), obj.optString("imagem"),
                        obj.optString("extensao"), obj.optString("epgChannelId")
                    )
                    if (modulo.isNotBlank() && item.id.isNotBlank()) lista.add(Favorito(modulo, item))
                }
            } catch (_: Exception) { }
            lista
        })
    }
    fun salvarFavoritos(lista: List<Favorito>) {
        val json = JSONArray()
        lista.forEach { fav ->
            json.put(JSONObject().put("modulo", fav.modulo).put("id", fav.conteudo.id)
                .put("nome", fav.conteudo.nome).put("imagem", fav.conteudo.imagem)
                .put("extensao", fav.conteudo.extensao).put("epgChannelId", fav.conteudo.epgChannelId))
        }
        preferenciasFavoritos.edit().putString("lista", json.toString()).apply()
    }
    fun alternarFavorito(item: Conteudo, modulo: String) {
        val chave = "$modulo:${item.id}"
        val existe = favoritos.any { "${it.modulo}:${it.conteudo.id}" == chave }
        favoritos = (if (existe) favoritos.filterNot { "${it.modulo}:${it.conteudo.id}" == chave }
            else favoritos + Favorito(modulo, item)).toMutableList()
        salvarFavoritos(favoritos)
    }
    val playerCompartilhado = remember(contexto) { criarExoPlayer(contexto) }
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
    LaunchedEffect(reproducao?.second, posicaoInicialPendente) {
        if (!reproducao?.second.isNullOrBlank() && posicaoInicialPendente > 0L) {
            repeat(100) {
                if (playerCompartilhado.playbackState == Player.STATE_READY) {
                    playerCompartilhado.seekTo(posicaoInicialPendente)
                    posicaoInicialPendente = 0L
                    return@LaunchedEffect
                }
                kotlinx.coroutines.delay(100)
            }
        }
    }
    val larguraCategorias = ((categorias.maxOfOrNull { it.nome.length } ?: 12) * 6.5f + 34f)
        .coerceIn(112f, 210f).dp
    val categoriasExibidas = if (aba == "SÉRIES") listOf(Categoria("recentes", "Recentes")) + categorias.filterNot { it.id == "recentes" || normalizarBusca(it.nome).contains("novel") } else categorias
    val nomeCategoriaAtual = if (categoriaSelecionada == "recentes") "Recentes" else categorias.firstOrNull { it.id == categoriaSelecionada }?.nome ?: "Todos"

    fun salvarHistorico(item: HistoricoAssistido) {
        val atualizado = item.copy(atualizadoEm = System.currentTimeMillis())
        historicoAssistido = (historicoAssistido.filterNot {
            it.conteudoId == atualizado.conteudoId && it.modulo == atualizado.modulo &&
                it.episodioId == atualizado.episodioId
        } + atualizado).sortedByDescending { it.atualizadoEm }
        val json = JSONArray()
        historicoAssistido.forEach { h ->
            json.put(JSONObject().put("conteudoId", h.conteudoId).put("titulo", h.titulo)
                .put("imagem", h.imagem).put("modulo", h.modulo).put("episodioId", h.episodioId)
                .put("episodioNome", h.episodioNome).put("temporada", h.temporada).put("url", h.url)
                .put("posicao", h.posicao).put("duracao", h.duracao).put("atualizadoEm", h.atualizadoEm))
        }
        preferenciasHistorico.edit().putString("lista", json.toString()).apply()
    }
    fun iniciarEpisodio(serie: Conteudo, ep: Episodio, abrirTelaCheia: Boolean = false) {
        val url = "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
        val salvo = historicoAssistido.firstOrNull {
            it.modulo == "SÉRIES" && it.conteudoId == serie.id && it.episodioId == ep.id
        }
        historicoAtual = HistoricoAssistido(
            serie.id, serie.nome, serie.imagem, "SÉRIES", ep.id, ep.nome, ep.temporada,
            url, salvo?.posicao ?: 0L, salvo?.duracao ?: 0L, System.currentTimeMillis()
        )
        posicaoInicialPendente = salvo?.posicao ?: 0L
        salvarHistorico(historicoAtual!!)
        reproducao = "${ep.temporada} • ${ep.nome}" to url
        if (abrirTelaCheia) telaCheiaAtiva = true
    }
    // O retorno do player ao vivo preserva a reprodução no modo reduzido.
    // Mantém a sessão ao vivo ativa ao recolher a tela cheia.
    fun voltarDoPlayer() {
        if (aba == "TV AO VIVO") {
            telaCheiaAtiva = false
            mostrarCanaisPlayer = false
            playerCompartilhado.playWhenReady = true
            if (playerCompartilhado.playbackState == Player.STATE_IDLE) playerCompartilhado.prepare()
        } else {
            playerCompartilhado.stop()
            playerCompartilhado.clearMediaItems()
            historicoAtual = null
            posicaoInicialPendente = 0L
            reproducao = null
            telaCheiaAtiva = false
            mostrarEpisodiosPlayer = false
        }
    }

    fun pararReproducao() {
        playerCompartilhado.stop()
        playerCompartilhado.clearMediaItems()
        historicoAtual = null
        posicaoInicialPendente = 0L
        reproducao = null
        telaCheiaAtiva = false
        mostrarEpisodiosPlayer = false
    }

    LaunchedEffect(aba == "PESQUISA") {
        if (aba == "PESQUISA" && resultadosPesquisa.isEmpty() && !pesquisando) {
            pesquisando = true
            thread(name = "duna-search-load") {
                val encontrados = java.util.Collections.synchronizedList(mutableListOf<Pair<String, Conteudo>>())
                val tarefas = listOf(
                    "TV AO VIVO" to "get_live_streams",
                    "FILMES" to "get_vod_streams",
                    "SÉRIES" to "get_series"
                ).map { (modulo, acao) ->
                    java.util.concurrent.CompletableFuture.runAsync {
                        try {
                            lerConteudos(JSONArray(chamadaXtream(usuario, senha, acao)), modulo)
                                .forEach { encontrados.add(modulo to it) }
                        } catch (_: Exception) { }
                    }
                }
                tarefas.forEach { try { it.get() } catch (_: Exception) { } }
                contexto.mainExecutor.execute {
                    resultadosPesquisa = encontrados.toList()
                    pesquisando = false
                }
            }
        }
    }

    LaunchedEffect(consultaPesquisa, resultadosPesquisa) {
        val termo = normalizarBusca(consultaPesquisa.trim())
        val id = ++requisicaoFiltroPesquisa
        if (termo.isBlank()) {
            filtradosPesquisa = emptyList()
        } else {
            val base = resultadosPesquisa
            thread(name = "duna-search-filter") {
                val filtrados = base.asSequence()
                    .filter { normalizarBusca(it.second.nome).contains(termo) }
                    .sortedWith(compareBy<Pair<String, Conteudo>> {
                        val nome = normalizarBusca(it.second.nome)
                        when {
                            nome == termo -> 0
                            nome.startsWith(termo) -> 1
                            else -> 2
                        }
                    }.thenBy { it.second.nome })
                    .toList()
                contexto.mainExecutor.execute {
                    if (id == requisicaoFiltroPesquisa) filtradosPesquisa = filtrados
                }
            }
        }
    }

    fun salvarCacheCategorias(modulo: String, lista: List<Categoria>) {
        val json = JSONArray()
        lista.forEach { json.put(JSONObject().put("category_id", it.id).put("category_name", it.nome)) }
        preferenciasCatalogo.edit().putString("categorias:$modulo", json.toString()).apply()
    }
    fun salvarCacheConteudos(chave: String, lista: List<Conteudo>) {
        val json = JSONArray()
        lista.forEach { json.put(JSONObject().put("id", it.id).put("nome", it.nome).put("imagem", it.imagem)
            .put("extensao", it.extensao).put("epgChannelId", it.epgChannelId).put("categoriaId", it.categoriaId)) }
        preferenciasCatalogo.edit().putString("conteudos:$chave", json.toString()).apply()
    }

    LaunchedEffect(aba, categoriaSelecionada, historicoAssistido) {
        if (aba == "SÉRIES" && categoriaSelecionada == "recentes") {
            conteudos = historicoAssistido.filter { it.modulo == "SÉRIES" }
                .distinctBy { it.conteudoId }
                .sortedByDescending { it.atualizadoEm }
                .map { Conteudo(it.conteudoId, it.titulo, it.imagem) }
            carregando = false
            erro = ""
        }
    }
    LaunchedEffect(aba, categoriaSelecionada) {
        val abaSolicitada = aba
        val categoriaSolicitada = categoriaSelecionada
        if (abaSolicitada == "SÉRIES" && categoriaSolicitada == "recentes") {
            categorias = cacheCategorias["SÉRIES"] ?: categorias
            conteudos = historicoAssistido.filter { it.modulo == "SÉRIES" }
                .distinctBy { it.conteudoId }
                .sortedByDescending { it.atualizadoEm }
                .map { Conteudo(it.conteudoId, it.titulo, it.imagem) }
            carregando = false
            erro = ""
        } else if (abaSolicitada == "NOVELAS") {
            categorias = emptyList()
            conteudos = emptyList()
            carregando = true
            erro = ""
            thread(name = "duna-novelas") {
                var cats = emptyList<Categoria>()
                var items = emptyList<Conteudo>()
                var falha = ""
                try {
                    val respostaCategorias = JSONArray(chamadaXtream(usuario, senha, "get_series_categories"))
                    cats = lerCategoriasNovelas(respostaCategorias)
                    val ids = if (categoriaSolicitada == "all") cats.map { it.id }
                        else cats.filter { it.id == categoriaSolicitada }.map { it.id }
                    val encontrados = mutableListOf<Conteudo>()
                    ids.forEach { id ->
                        val respostaSeries = JSONArray(chamadaXtream(usuario, senha, "get_series", mapOf("category_id" to id)))
                        encontrados.addAll(lerConteudos(respostaSeries, "SÉRIES"))
                    }
                    items = encontrados.distinctBy { it.id }
                } catch (_: Exception) {
                    falha = "Não foi possível carregar as novelas. Tente novamente."
                }
                contexto.mainExecutor.execute {
                    if (aba == "NOVELAS" && categoriaSelecionada == categoriaSolicitada) {
                        categorias = cats
                        conteudos = items
                        erro = falha
                        carregando = false
                    }
                }
            }
        } else if (abaSolicitada == "INÍCIO" || abaSolicitada == "FAVORITOS" || abaSolicitada == "DOWNLOADS") {
            categorias = emptyList()
            conteudos = emptyList()
            carregando = false
            erro = ""
        } else {
            val chaveConteudoCompleto = "$abaSolicitada:all"
            val catsEmCache = cacheCategorias[abaSolicitada]
                ?.filterNot { abaSolicitada == "SÉRIES" && normalizarBusca(it.nome).contains("novel") }
            val itemsEmCache = cacheConteudos[chaveConteudoCompleto]
            if (catsEmCache != null) categorias = catsEmCache else categorias = emptyList()
            fun filtrarCategoria(lista: List<Conteudo>, categoriasAtuais: List<Categoria> = catsEmCache ?: emptyList()): List<Conteudo> {
                if (categoriaSolicitada != "all") return lista.filter { it.categoriaId == categoriaSolicitada }
                if (abaSolicitada == "SÉRIES") {
                    val idsPermitidos = categoriasAtuais.map { it.id }.toSet()
                    return lista.filter { it.categoriaId in idsPermitidos }
                }
                return lista
            }
            if (itemsEmCache != null) {
                conteudos = filtrarCategoria(itemsEmCache)
                carregando = false
                erro = ""
            } else {
                conteudos = emptyList()
                carregando = true
                erro = ""
            }
            val chaveAtualizacao = "atualizado:$abaSolicitada:v2"
            val cacheVencido = System.currentTimeMillis() - preferenciasCatalogo.getLong(chaveAtualizacao, 0L) > 6L * 60L * 60L * 1000L
            if (itemsEmCache == null || catsEmCache == null || cacheVencido) {
                thread {
                    var cats = catsEmCache ?: emptyList()
                    var todosItems = itemsEmCache ?: emptyList()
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
                        val futureCats = if (catsEmCache == null || cacheVencido) {
                            java.util.concurrent.CompletableFuture.supplyAsync {
                                lerCategorias(JSONArray(chamadaXtream(usuario, senha, categoriaAction)), preservarNomeOriginal = abaSolicitada == "TV AO VIVO")
                            }
                        } else null
                        val futureItems = if (itemsEmCache == null || cacheVencido) {
                            java.util.concurrent.CompletableFuture.supplyAsync {
                                lerConteudos(JSONArray(chamadaXtream(usuario, senha, conteudoAction)), abaSolicitada)
                            }
                        } else null
                        if (futureCats != null) {
                            cats = futureCats.get().filterNot { abaSolicitada == "SÉRIES" && normalizarBusca(it.nome).contains("novel") }
                            cacheCategorias[abaSolicitada] = cats
                            salvarCacheCategorias(abaSolicitada, cats)
                        }
                        if (futureItems != null) {
                            todosItems = futureItems.get()
                            cacheConteudos[chaveConteudoCompleto] = todosItems
                            salvarCacheConteudos(chaveConteudoCompleto, todosItems)
                        }
                        preferenciasCatalogo.edit().putLong(chaveAtualizacao, System.currentTimeMillis()).apply()
                    } catch (_: Exception) {
                        if (catsEmCache == null || itemsEmCache == null) falha = "Não foi possível carregar o catálogo. Tente novamente."
                    }
                    val exibidos = filtrarCategoria(todosItems, cats)
                    contexto.mainExecutor.execute {
                        if (aba == abaSolicitada && categoriaSelecionada == categoriaSolicitada) {
                            categorias = cats
                            conteudos = exibidos
                            erro = falha
                            carregando = false
                        }
                    }
                }
            }
        }
    }

    fun abrirConteudo(item: Conteudo, modulo: String = if (aba == "NOVELAS") "SÉRIES" else aba) {
        // Entrar nos detalhes de qualquer filme/série encerra o conteúdo anterior imediatamente.
        pararReproducao()
        itemSelecionado = item
        moduloDetalhe = modulo
        descricaoDetalhe = ""
        generoDetalhe = ""
        anoDetalhe = ""
        notaDetalhe = ""
        elencoDetalhe = ""
        episodios = emptyList()
        erroEpisodios = ""
        carregandoEpisodios = true
        requisicaoEpisodios += 1
        val requisicaoAtual = requisicaoEpisodios
        if (modulo == "SÉRIES") serieSelecionada = item else serieSelecionada = null
        thread {
            var lista = emptyList<Episodio>()
            var falha = ""
            var descricao = ""
            var genero = ""
            var ano = ""
            var nota = ""
            var elenco = ""
            try {
                val resposta = if (modulo == "SÉRIES") {
                    JSONObject(chamadaXtream(usuario, senha, "get_series_info", mapOf("series_id" to item.id)))
                } else {
                    JSONObject(chamadaXtream(usuario, senha, "get_vod_info", mapOf("vod_id" to item.id)))
                }
                val info = resposta.optJSONObject("info")
                descricao = info?.optString("plot").orEmpty().ifBlank { info?.optString("description").orEmpty() }
                genero = info?.optString("genre").orEmpty()
                ano = info?.optString("releaseDate").orEmpty().ifBlank { info?.optString("year").orEmpty() }
                nota = info?.optString("rating").orEmpty()
                elenco = info?.optString("cast").orEmpty().ifBlank { info?.optString("actors").orEmpty() }
                if (modulo == "SÉRIES") {
                    lista = lerEpisodios(resposta)
                    if (lista.isEmpty()) falha = "Não foram encontrados episódios para esta série."
                }
            } catch (_: Exception) {
                if (modulo == "SÉRIES") falha = "Não foi possível carregar os episódios."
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
                    elencoDetalhe = elenco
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
        Row(Modifier.fillMaxSize().background(Color(0xFFFDF1F5)).alpha(if (telaCheiaAtiva || itemSelecionado != null) 0f else 1f)) {
            Column(Modifier.width(64.dp).fillMaxHeight().background(Color(0xFFF9E1E9)).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("D", color = Dourado, fontSize = 24.sp, fontWeight = FontWeight.Black)
                listOf("PESQUISA", "TV AO VIVO", "FILMES", "SÉRIES", "NOVELAS", "FAVORITOS", "DOWNLOADS").forEach { nome ->
                    val ativo = aba == nome
                    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)
                        .background(if (ativo) Color(0xFFF4AEC3) else Color.Transparent, RoundedCornerShape(5.dp))
                        .clickable {
                            if (nome != aba) pararReproducao()
                            aba = nome
                            if (nome == "PESQUISA") { consultaPesquisa = ""; filtradosPesquisa = emptyList() }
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
                        .padding(vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(when (nome) { "PESQUISA" -> "⌕"; "TV AO VIVO" -> "▣"; "FILMES" -> "▤"; "SÉRIES" -> "▥"; "NOVELAS" -> "♡"; "FAVORITOS" -> "♥"; else -> "↓" },
                            color = if (ativo) Color(0xFF3A2029) else Color(0xFF8A6672), fontSize = 15.sp)
                        Text(when (nome) { "PESQUISA" -> "Buscar"; "TV AO VIVO" -> "Ao vivo"; "FILMES" -> "Filmes"; "SÉRIES" -> "Séries"; "NOVELAS" -> "Novelas"; "FAVORITOS" -> "Favoritos"; else -> "Downloads" },
                            color = if (ativo) Color(0xFF3A2029) else Color(0xFF8A6672), fontSize = 7.sp, maxLines = 1)
                    }
                }
            }
            if (aba == "DOWNLOADS") {
                Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFDF1F5)).padding(18.dp)) {
                    Text("MEUS DOWNLOADS", color = Color(0xFF3A2029), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Text("${downloads.size} arquivos • atualização em tempo real", color = Color(0xFF8A6672), fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    if (downloads.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Seus filmes e episódios baixados aparecerão aqui.", color = Color(0xFF8A6672), fontSize = 13.sp)
                        }
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(downloads, key = { it.downloadId }) { item ->
                                val cursor = try { gerenciadorDownloads.query(DownloadManager.Query().setFilterById(item.downloadId)) } catch (_: Exception) { null }
                                val metricas = progressoDownloads[item.downloadId]
                                var statusTexto = "Na fila"
                                var progresso = 0
                                var concluido = false
                                try {
                                    if (cursor != null && cursor.moveToFirst()) {
                                        when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                                            DownloadManager.STATUS_SUCCESSFUL -> { statusTexto = if (File(item.caminho).exists()) "Disponível offline" else "Arquivo não encontrado"; concluido = File(item.caminho).exists(); progresso = 100 }
                                            DownloadManager.STATUS_FAILED -> statusTexto = "Falha no download"
                                            DownloadManager.STATUS_RUNNING -> {
                                                val baixado = metricas?.baixado ?: cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                                                val total = metricas?.total ?: cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                                                progresso = if (total > 0) (baixado * 100 / total).toInt() else 0
                                                val velocidade = metricas?.velocidade ?: velocidadesEstaveis[item.downloadId] ?: 0L
                                                val segundosRestantes = if (velocidade > 0L && total > baixado) {
                                                    ((total - baixado) / velocidade).also { estimativasEstaveis[item.downloadId] = it }
                                                } else estimativasEstaveis[item.downloadId]
                                                val restante = segundosRestantes?.let { formatarTempo(it) } ?: "calculando..."
                                                statusTexto = "Baixando • $progresso% • ${formatarBytes(velocidade)}/s • faltam $restante • ${formatarBytes(baixado)} / ${if (total > 0) formatarBytes(total) else "tamanho desconhecido"}"
                                            }
                                            DownloadManager.STATUS_PAUSED -> statusTexto = "Pausado"
                                        }
                                    } else if (File(item.caminho).exists()) { statusTexto = "Disponível offline"; concluido = true; progresso = 100 }
                                    else statusTexto = "Download indisponível"
                                } catch (_: Exception) { statusTexto = "Verificando download" }
                                finally { cursor?.close() }
                                Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(9.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).clickable(enabled = concluido) {
                                        reproducao = item.nome to Uri.fromFile(File(item.caminho)).toString()
                                        telaCheiaAtiva = true
                                    }) {
                                        Text(item.nome, color = Color(0xFF3A2029), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                                        Text(statusTexto, color = if (concluido) Dourado else Color(0xFF8A6672), fontSize = 10.sp)
                                        if (!concluido && progresso > 0) LinearProgressIndicator(progress = progresso / 100f, modifier = Modifier.fillMaxWidth().padding(top = 5.dp), color = Dourado)
                                    }
                                    TextButton(onClick = { excluirDownload(item) }) { Text("Excluir", color = Color(0xFFA63B60), fontSize = 10.sp) }
                                    if (concluido) TextButton(onClick = {
                                        reproducao = item.nome to Uri.fromFile(File(item.caminho)).toString()
                                        telaCheiaAtiva = true
                                    }) { Text("▶", color = Dourado) }
                                }
                            }
                        }
                    }
                }
            } else if (aba == "FAVORITOS") {
                Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFFDF1F5)).padding(18.dp)) {
                    Text("MEUS FAVORITOS", color = Color(0xFF3A2029), fontSize = 19.sp, fontWeight = FontWeight.Black)
                    Text("${favoritos.size} itens salvos neste aparelho", color = Color(0xFF8A6672), fontSize = 11.sp)
                    Spacer(Modifier.height(12.dp))
                    if (favoritos.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Você ainda não adicionou favoritos.", color = Color(0xFF8A6672), fontSize = 13.sp)
                        }
                    } else {
                        val gruposFavoritos = listOf(
                            "TV AO VIVO" to favoritos.filter { it.modulo == "TV AO VIVO" },
                            "FILMES" to favoritos.filter { it.modulo == "FILMES" },
                            "SÉRIES" to favoritos.filter { it.modulo == "SÉRIES" }
                        )
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            gruposFavoritos.forEach { (tipo, itensTipo) ->
                                if (itensTipo.isNotEmpty()) {
                                    item(key = "cabecalho:$tipo") {
                                        Text(tipo, color = Dourado, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    item(key = "linha:$tipo") {
                                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(itensTipo, key = { "${it.modulo}:${it.conteudo.id}" }) { favorito ->
                                                Column(Modifier.width(104.dp).clickable {
                                                    if (favorito.modulo == "TV AO VIVO") {
                                                        aba = "TV AO VIVO"
                                                        canalAtual = favorito.conteudo
                                                        reproducao = favorito.conteudo.nome to "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${favorito.conteudo.id}.ts"
                                                        epg = emptyList()
                                                        carregandoEpg = true
                                                        thread {
                                                            val lista = try { carregarEpgXmltv(usuario, senha, favorito.conteudo.epgChannelId, favorito.conteudo.id) } catch (_: Exception) { emptyList() }
                                                            contexto.mainExecutor.execute { if (canalAtual?.id == favorito.conteudo.id) { epg = lista; carregandoEpg = false } }
                                                        }
                                                    } else {
                                                        aba = favorito.modulo
                                                        categoriaSelecionada = "all"
                                                        abrirConteudo(favorito.conteudo, favorito.modulo)
                                                    }
                                                }) {
                                                    SubcomposeAsyncImage(
                                                        model = ImageRequest.Builder(contexto).data(favorito.conteudo.imagem.takeIf { it.isNotBlank() }).crossfade(true).build(),
                                                        contentDescription = favorito.conteudo.nome,
                                                        modifier = Modifier.fillMaxWidth().aspectRatio(if (tipo == "TV AO VIVO") 16f / 9f else 2f / 3f).background(Color(0xFFF9E1E9), RoundedCornerShape(7.dp)),
                                                        contentScale = if (tipo == "TV AO VIVO") ContentScale.Fit else ContentScale.Crop,
                                                        error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("DUNA TV", color = Dourado, fontSize = 10.sp) } }
                                                    )
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(limparNumeracao(favorito.conteudo.nome), color = Color(0xFF3A2029), fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (aba == "PESQUISA") {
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
                    val filtrados = filtradosPesquisa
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
                                        aba = modulo; categoriaSelecionada = "all"; abrirConteudo(item, modulo)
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
                            items(categoriasExibidas.size) { i ->
                                val cat = categoriasExibidas[i]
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
                                    IconButton(
                                        onClick = { alternarFavorito(item, "TV AO VIVO") },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Text(
                                            if (favoritos.any { it.modulo == "TV AO VIVO" && it.conteudo.id == item.id }) "♥" else "♡",
                                            color = Dourado, fontSize = 17.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Column(Modifier.weight(0.70f).fillMaxHeight().background(Color(0xFFFDF1F5)).padding(0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (reproducao != null && !telaCheiaAtiva) {
                        MiniPlayerCanal(reproducao!!.first, playerCompartilhado,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                            onTelaCheia = { telaCheiaAtiva = true })
                    } else if (reproducao == null) {
                        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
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

    BackHandler(telaCheiaAtiva) { voltarDoPlayer() }
    BackHandler(enabled = !telaCheiaAtiva && !mostrarLista && itemSelecionado == null && !mostrarConfirmarSaida) { mostrarConfirmarSaida = true }
    if (mostrarConfirmarSaida) AlertDialog(onDismissRequest = { mostrarConfirmarSaida = false }, title = { Text("Sair do Duna TV?") }, text = { Text("Deseja realmente fechar o aplicativo?") }, confirmButton = { TextButton(onClick = { atividade?.finish() }) { Text("SIM, SAIR", color = Dourado) } }, dismissButton = { TextButton(onClick = { mostrarConfirmarSaida = false }) { Text("CANCELAR", color = Dourado) } })
    if (telaCheiaAtiva && reproducao != null) {
        Dialog(
            onDismissRequest = { voltarDoPlayer() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Box(Modifier.fillMaxSize()) {
                PlayerDuna(
                    titulo = reproducao!!.first,
                    player = playerCompartilhado,
                    modifier = Modifier.fillMaxSize(),
                    telaCheia = true,
                    onTelaCheia = { voltarDoPlayer() },
                    onFechar = { voltarDoPlayer() },
                    tvAoVivo = aba == "TV AO VIVO",
                    programaAtual = if (aba == "TV AO VIVO") epg.firstOrNull()?.titulo.orEmpty() else "",
                    programaProximo = if (aba == "TV AO VIVO") epg.getOrNull(1)?.titulo.orEmpty() else "",
                    epgProgramas = if (aba == "TV AO VIVO") epg else emptyList(),
                    logoCanal = if (aba == "TV AO VIVO") canalAtual?.imagem.orEmpty() else "",
                    onListaCanais = { mostrarCanaisPlayer = !mostrarCanaisPlayer },
                    onControlesVisibilityChanged = { controlesTvVisiveis = it },
                    onProgress = { pos, dur ->
                        historicoAtual?.let { h ->
                            if (pos > 0L) salvarHistorico(h.copy(posicao = pos, duracao = dur))
                        }
                    },
                    onMostrarEpisodios = if (serieSelecionada != null) ({ mostrarEpisodiosPlayer = true }) else null,
                    onProximoEpisodio = if (serieSelecionada != null) {
                        {
                            val serie = serieSelecionada
                            val atualId = historicoAtual?.episodioId
                            val indice = episodios.indexOfFirst { it.id == atualId }
                            if (serie != null && indice >= 0 && indice + 1 < episodios.size) {
                                iniciarEpisodio(serie, episodios[indice + 1], true)
                            }
                        }
                    } else null
                )
                if (aba == "TV AO VIVO") {
                    if (mostrarCanaisPlayer) {
                        Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(300.dp)
                            .background(Color(0xE63A2029), RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)).padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("CANAIS", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { mostrarCanaisPlayer = false }) { Text("✕", color = Color.White) }
                            }
                            Box {
                                OutlinedButton(onClick = { menuCategoriasPlayer = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("▾  ${nomeCategoriaAtual}", color = Color.White, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = menuCategoriasPlayer, onDismissRequest = { menuCategoriasPlayer = false }) {
                                    DropdownMenuItem(text = { Text("Todos") }, onClick = { categoriaSelecionada = "all"; menuCategoriasPlayer = false })
                                    categorias.forEach { cat ->
                                        DropdownMenuItem(text = { Text(cat.nome) }, onClick = { categoriaSelecionada = cat.id; menuCategoriasPlayer = false })
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                items(conteudos, key = { it.id }) { canal ->
                                    Row(Modifier.fillMaxWidth()
                                        .background(if (canalAtual?.id == canal.id) Color(0x66F4AEC3) else Color.Transparent, RoundedCornerShape(6.dp))
                                        .clickable {
                                            canalAtual = canal
                                            reproducao = canal.nome to "$SERVIDOR/live/${enc(usuario)}/${enc(senha)}/${canal.id}.ts"
                                            mostrarCanaisPlayer = false
                                            epg = emptyList()
                                            carregandoEpg = true
                                            thread {
                                                val lista = try { carregarEpgXmltv(usuario, senha, canal.epgChannelId, canal.id) } catch (_: Exception) { emptyList() }
                                                contexto.mainExecutor.execute { if (canalAtual?.id == canal.id) { epg = lista; carregandoEpg = false } }
                                            }
                                        }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("▶", color = Dourado, fontSize = 11.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(canal.nome, color = Color.White, fontSize = 11.sp, maxLines = 2)
                                    }
                                }
                            }
                        }
                    }
                }
                if (serieSelecionada != null && episodios.isNotEmpty()) {
                    if (mostrarEpisodiosPlayer) {
                        Column(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(280.dp)
                            .background(Color(0xF02A1724), RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                            .padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("EPISÓDIOS", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                TextButton(onClick = { mostrarEpisodiosPlayer = false }, contentPadding = PaddingValues(4.dp)) {
                                    Text("✕", color = Color(0xFFFF8BC5), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Box {
                                OutlinedButton(onClick = { menuTemporadasAberto = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text("$temporadaAtiva  ▾", color = Color.White, fontSize = 12.sp)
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
                            Text("Escolha um episódio", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(6.dp))
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(episodios.filter { it.temporada == temporadaAtiva }) { ep ->
                                    Row(Modifier.fillMaxWidth().background(Color(0x553A2029), RoundedCornerShape(8.dp)).clickable {
                                        serieSelecionada?.let { iniciarEpisodio(it, ep) }
                                        mostrarEpisodiosPlayer = false
                                    }.padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("▶", color = Dourado, fontSize = 14.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(ep.nome, color = Color.White, fontSize = 11.sp, maxLines = 2, modifier = Modifier.weight(1f))
                                        TextButton(onClick = {
                                            val url = "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                                            iniciarDownload(url, "${serieSelecionada?.nome ?: "Série"} - ${ep.temporada} - ${ep.nome}")
                                        }, contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) {
                                            Text("↓", color = Dourado, fontSize = 16.sp)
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
            val detalheView = LocalView.current
            val detalheWindow = (detalheView.parent as? DialogWindowProvider)?.window
            DisposableEffect(detalheWindow) {
                detalheWindow?.apply {
                    setBackgroundDrawableResource(android.R.color.transparent)
                    setDimAmount(0f)
                    setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                    addFlags(
                        WindowManager.LayoutParams.FLAG_FULLSCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    )
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        attributes = attributes.apply {
                            layoutInDisplayCutoutMode =
                                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                        }
                    }
                    WindowCompat.setDecorFitsSystemWindows(this, false)
                    val insets = WindowCompat.getInsetsController(this, decorView)
                    insets.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    insets.hide(WindowInsetsCompat.Type.systemBars())
                    decorView.systemUiVisibility = (
                        View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    )
                    decorView.setPadding(0, 0, 0, 0)
                }
                onDispose { }
            }
            Row(
                Modifier.fillMaxSize()
                    .background(Color(0xFFFDF1F5))
                    .padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 18.dp),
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
                            modifier = Modifier.width(42.dp).height(38.dp),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("←", color = Dourado, fontSize = 19.sp, fontWeight = FontWeight.Bold)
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
                        modifier = Modifier.weight(if (moduloDetalhe == "SÉRIES") 0.25f else 0.62f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    )
                    if (elencoDetalhe.isNotBlank()) {
                        Text("ELENCO", color = Dourado, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(elencoDetalhe, color = Color(0xFF3A2029), fontSize = 10.sp,
                            lineHeight = 14.sp, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().weight(if (moduloDetalhe == "SÉRIES") 0.14f else 0.24f)
                                .verticalScroll(rememberScrollState()))
                    }

                    val favoritoDetalhe = favoritos.any { it.modulo == moduloDetalhe && it.conteudo.id == item.id }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            enabled = moduloDetalhe != "SÉRIES" || episodios.isNotEmpty(),
                            onClick = {
                                if (moduloDetalhe == "SÉRIES") {
                                    val salvo = historicoAssistido.firstOrNull { it.modulo == "SÉRIES" && it.conteudoId == item.id }
                                    val ep = episodios.firstOrNull { it.id == salvo?.episodioId }
                                        ?: episodios.firstOrNull { it.temporada == temporadaAtiva } ?: episodios.firstOrNull()
                                    if (ep != null) iniciarEpisodio(item, ep)
                                } else {
                                    val ext = item.extensao.ifBlank { "mp4" }
                                    val url = "$SERVIDOR/movie/${enc(usuario)}/${enc(senha)}/${item.id}.$ext"
                                    val salvo = historicoAssistido.firstOrNull { it.modulo == "FILMES" && it.conteudoId == item.id }
                                    historicoAtual = HistoricoAssistido(item.id, item.nome, item.imagem, "FILMES", "", "", "", url,
                                        salvo?.posicao ?: 0L, salvo?.duracao ?: 0L, System.currentTimeMillis())
                                    posicaoInicialPendente = salvo?.posicao ?: 0L
                                    salvarHistorico(historicoAtual!!)
                                    reproducao = item.nome to url
                                }
                                itemSelecionado = null
                                telaCheiaAtiva = true
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA63B60), contentColor = Color.White),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(if (historicoAssistido.any { it.modulo == moduloDetalhe && it.conteudoId == item.id }) "▶ Continuar" else "▶ Assistir", fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { alternarFavorito(item, moduloDetalhe) },
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Dourado)
                        ) {
                            Text(if (favoritoDetalhe) "♥ Favorito" else "♡ Favoritar", fontSize = 11.sp)
                        }
                        if (moduloDetalhe == "FILMES") {
                            OutlinedButton(
                                onClick = {
                                    val ext = item.extensao.ifBlank { "mp4" }
                                    iniciarDownload("$SERVIDOR/movie/${enc(usuario)}/${enc(senha)}/${item.id}.$ext", item.nome)
                                },
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp),
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Dourado)
                            ) { Text("↓ Download", fontSize = 11.sp) }
                        }
                    }

                    if (moduloDetalhe == "SÉRIES") {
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
                            if (episodios.isNotEmpty()) {
                                Button(onClick = {
                                    episodios.forEach { ep ->
                                        val url = "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                                        iniciarDownload(url, "${item.nome} - ${ep.temporada} - ${ep.nome}")
                                    }
                                    aba = "DOWNLOADS"
                                }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), colors = ButtonDefaults.buttonColors(containerColor = Dourado, contentColor = Color.White)) {
                                    Text("↓ BAIXAR TUDO", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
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
                                                iniciarEpisodio(item, ep, true)
                                                itemSelecionado = null
                                            }
                                            .padding(horizontal = 9.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(width = 42.dp, height = 28.dp)
                                                .background(Color(0xFFF9E1E9), RoundedCornerShape(6.dp)),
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
                                            Text("Toque para assistir", color = Color(0xFF8A6672), fontSize = 9.sp)
                                        }
                                        Button(onClick = {
                                            val url = "$SERVIDOR/series/${enc(usuario)}/${enc(senha)}/${ep.id}.${ep.extensao.ifBlank { "mp4" }}"
                                            iniciarDownload(url, "${serieSelecionada?.nome ?: "Série"} - ${ep.temporada} - ${ep.nome}")
                                        }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp), modifier = Modifier.height(30.dp), colors = ButtonDefaults.buttonColors(containerColor = Dourado, contentColor = Color.White)) {
                                            Text("BAIXAR", fontSize = 9.sp, fontWeight = FontWeight.Bold)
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

private fun criarExoPlayer(contexto: android.content.Context): ExoPlayer {
    val buffer = DefaultLoadControl.Builder()
        .setBufferDurationsMs(30000, 60000, 2500, 5000)
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()
    return ExoPlayer.Builder(contexto).setLoadControl(buffer).build()
}

private fun criarPlayer(contexto: android.content.Context, url: String): ExoPlayer =
    criarExoPlayer(contexto).apply {
        setMediaItem(MediaItem.fromUri(url))
        repeatMode = Player.REPEAT_MODE_OFF
        playWhenReady = true
        prepare()
    }

@Composable
private fun PlayerOverlayButton(
    texto: String,
    modifier: Modifier = Modifier,
    tamanhoTexto: androidx.compose.ui.unit.TextUnit = 22.sp,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .background(Color(0xCC242424), RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(texto, color = Color.White, fontSize = tamanhoTexto, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PlayerFooterAction(icone: String, texto: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .background(Color(0x55000000), RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(icone, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(texto, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun PlayerDuna(
    titulo: String,
    player: ExoPlayer,
    modifier: Modifier = Modifier,
    telaCheia: Boolean,
    onTelaCheia: () -> Unit,
    onFechar: (() -> Unit)? = null,
    tvAoVivo: Boolean = false,
    programaAtual: String = "",
    programaProximo: String = "",
    epgProgramas: List<ProgramaEpg> = emptyList(),
    logoCanal: String = "",
    onListaCanais: (() -> Unit)? = null,
    onControlesVisibilityChanged: ((Boolean) -> Unit)? = null,
    onProgress: ((Long, Long) -> Unit)? = null,
    onProximoEpisodio: (() -> Unit)? = null,
    onMostrarEpisodios: (() -> Unit)? = null
) {
    var tocando by remember { mutableStateOf(player.isPlaying) }
    var modoImagem by remember { mutableIntStateOf(if (telaCheia) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var controlesVisiveis by remember { mutableStateOf(false) }
    var falha by remember { mutableStateOf("") }
    var posicao by remember { mutableLongStateOf(0L) }
    var duracao by remember { mutableLongStateOf(0L) }
    var velocidadeAtual by remember { mutableFloatStateOf(1f) }
    var legendasAtivas by remember { mutableStateOf(false) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { tocando = isPlaying }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                falha = error.errorCodeName
                tocando = false
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(falha) {
        if (falha.isNotBlank()) {
            kotlinx.coroutines.delay(3500)
            falha = ""
        }
    }
    LaunchedEffect(controlesVisiveis) {
        onControlesVisibilityChanged?.invoke(controlesVisiveis)
        if (controlesVisiveis) {
            kotlinx.coroutines.delay(5000)
            controlesVisiveis = false
        }
    }
    LaunchedEffect(player) {
        while (true) {
            posicao = player.currentPosition.coerceAtLeast(0L)
            duracao = player.duration.takeIf { it > 0 } ?: 0L
            tocando = player.isPlaying
            if (posicao > 0L) onProgress?.invoke(posicao, duracao)
            kotlinx.coroutines.delay(1000)
        }
    }

    // Mesmas opções do controle de proporção do TV ao vivo.
    val formatos = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "ORIGINAL",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "ZOOM",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "ESTICAR"
    )
    fun alternarVelocidade() {
        velocidadeAtual = when (velocidadeAtual) {
            1f -> 2f
            2f -> 4f
            4f -> 8f
            else -> 1f
        }
        player.setPlaybackSpeed(velocidadeAtual)
        controlesVisiveis = true
    }
    fun alternarLegendas() {
        legendasAtivas = !legendasAtivas
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, !legendasAtivas).build()
        controlesVisiveis = true
    }
    fun alternarFormato() {
        val idx = formatos.indexOfFirst { it.first == modoImagem }
        modoImagem = formatos[(idx + 1) % formatos.size].first
        controlesVisiveis = true
    }

    if (telaCheia) {
        val view = LocalView.current
        val contexto = LocalContext.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        var bloqueado by remember { mutableStateOf(false) }
        var brilho by remember { mutableFloatStateOf(0.72f) }
        val audioManager = remember { contexto.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager }
        var volume by remember { mutableFloatStateOf(
            audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() /
                audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        ) }
        var proporcao by remember { mutableIntStateOf(0) }
        val nomesProporcao = listOf("Original", "Zoom", "Esticar")
        val modosProporcao = listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FILL
        )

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
            window?.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            window?.attributes = window?.attributes?.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window?.decorView?.setPadding(0, 0, 0, 0)
            window?.let {
                WindowCompat.setDecorFitsSystemWindows(it, false)
                val controller = WindowCompat.getInsetsController(it, it.decorView)
                controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
                it.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    )
            }
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
                window?.setLayout(oldWidth, oldHeight)
                window?.attributes = window?.attributes?.apply { layoutInDisplayCutoutMode = oldCutoutMode }
                window?.let {
                    WindowCompat.setDecorFitsSystemWindows(it, true)
                    WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars())
                }
                window?.decorView?.systemUiVisibility = oldFlags
            }
        }

        LaunchedEffect(brilho, dialogWindow) {
            dialogWindow?.attributes = dialogWindow?.attributes?.apply { screenBrightness = brilho.coerceIn(0.05f, 1f) }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = modosProporcao[proporcao]
                    setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setKeepContentOnPlayerReset(false)
                } },
                update = { it.player = player; it.resizeMode = modosProporcao[proporcao]; it.keepScreenOn = true },
                modifier = Modifier.fillMaxSize()
            )

            if (tvAoVivo) {
                val formatoHora = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
                var agoraMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        agoraMs = System.currentTimeMillis()
                        kotlinx.coroutines.delay(15000)
                    }
                }
                val agoraTexto = formatoHora.format(java.util.Date(agoraMs))
                val epgOrdenado = epgProgramas.sortedBy { it.inicioMs }
                val atual = epgOrdenado.firstOrNull { it.inicioMs > 0L && it.fimMs > agoraMs }
                val proximos = epgOrdenado.filter { it.inicioMs > agoraMs }.let { lista ->
                    if (atual != null) lista.dropWhile { it.inicioMs != atual.inicioMs }.drop(1) else lista
                }.take(3)
                val progressoEpg = atual?.let { programa ->
                    if (programa.inicioMs > 0L && programa.fimMs > programa.inicioMs) {
                        ((agoraMs - programa.inicioMs).toFloat() / (programa.fimMs - programa.inicioMs).toFloat()).coerceIn(0f, 1f)
                    } else 0f
                } ?: 0f
                Box(Modifier.fillMaxSize()) {
                    if (!controlesVisiveis) {
                        Box(Modifier.fillMaxSize().clickable { controlesVisiveis = true })
                    } else {
                    Text(
                        "‹",
                        color = Color.White,
                        fontSize = 34.sp,
                        lineHeight = 34.sp,
                        modifier = Modifier.align(Alignment.TopStart)
                            .padding(start = 18.dp, top = 10.dp)
                            .clickable { onFechar?.invoke() ?: onTelaCheia() }
                    )
                    Column(
                        Modifier.align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(start = 0.dp, end = 0.dp, bottom = 0.dp)
                            .background(Color(0xED0A120E), RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (logoCanal.isNotBlank()) {
                                SubcomposeAsyncImage(
                                    model = logoCanal, contentDescription = "Logo do canal",
                                    modifier = Modifier.size(36.dp).background(Color(0x0DFFFFFF), RoundedCornerShape(5.dp)).padding(2.dp),
                                    contentScale = ContentScale.Fit
                                )
                            } else Spacer(Modifier.width(36.dp))
                            Text(titulo, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, modifier = Modifier.weight(1f).padding(start = 7.dp))
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                                Text(agoraTexto, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("● AO VIVO", color = Dourado, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(atual?.titulo ?: "Nenhum programa encontrado", color = Color.White, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1)
                        if (atual != null && atual.inicio.isNotBlank() && atual.fim.isNotBlank()) {
                            Text("${atual.inicio} – ${atual.fim}", color = Color(0xFFD1D5DB), fontSize = 9.sp)
                        }
                        LinearProgressIndicator(
                            progress = { progressoEpg },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp),
                            color = Dourado,
                            trackColor = Color(0x55FFFFFF)
                        )
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                proporcao = (proporcao + 1) % nomesProporcao.size
                            }.padding(start = 7.dp, end = 0.dp, top = 4.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Tela: ${nomesProporcao[proporcao]}",
                                color = Color(0xFFD6AD62), fontSize = 11.sp, fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("⛶", color = Color(0xFFD6AD62), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        if (proximos.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text("A SEGUIR", color = Color(0xFFB7C0BB), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            proximos.forEachIndexed { indice, programa ->
                                Text(
                                    "${programa.inicio}  ${programa.titulo}",
                                    color = if (indice == 0) Color.White else Color(0xFFD1D5DB),
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    }
                }
                return
            }

            if (controlesVisiveis || bloqueado) {
                Box(Modifier.fillMaxSize().background(Color(0x35000000)).clickable {
                    if (!bloqueado) controlesVisiveis = !controlesVisiveis
                })
            } else {
                Box(Modifier.fillMaxSize().clickable { controlesVisiveis = true })
            }

            if (bloqueado) {
                PlayerOverlayButton(
                    texto = "🔓",
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 22.dp),
                    onClick = { bloqueado = false; controlesVisiveis = true }
                )
            } else if (controlesVisiveis && !tvAoVivo) {
                Row(
                    Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 12.dp)
                        .background(Color(0xCC241824), RoundedCornerShape(24.dp))
                        .clickable { onFechar?.invoke() ?: onTelaCheia() }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text("‹", color = Color.White, fontSize = 24.sp, lineHeight = 24.sp)
                    Text("VOLTAR", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Column(
                    Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .background(Color(0xE620101A), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    fun tempoPlayer(ms: Long): String {
                        val totalSegundos = (ms.coerceAtLeast(0L) / 1000L)
                        return String.format(java.util.Locale.getDefault(), "%02d:%02d:%02d",
                            totalSegundos / 3600L, (totalSegundos % 3600L) / 60L, totalSegundos % 60L)
                    }
                    val progressoAtual = if (duracao > 0L) posicao.toFloat() / duracao.toFloat() else 0f
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(tempoPlayer(posicao), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(tempoPlayer(duracao), color = Color(0xFFFFB7D6), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                    Slider(
                        value = progressoAtual.coerceIn(0f, 1f),
                        onValueChange = { if (duracao > 0L) player.seekTo((it * duracao).toLong()) },
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFFF2E9D),
                            activeTrackColor = Color(0xFFFF2E9D),
                            inactiveTrackColor = Color(0x66FFFFFF)
                        )
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Controles principais agrupados no canto esquerdo.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { player.seekTo((player.currentPosition - 10000L).coerceAtLeast(0L)) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) { Text("↶ 10s", color = Color.White, fontSize = 12.sp) }
                            TextButton(
                                onClick = {
                                    if (player.isPlaying) player.pause()
                                    else { falha = ""; player.play() }
                                    tocando = player.isPlaying
                                },
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp)
                            ) {
                                Text(if (tocando) "Ⅱ PAUSAR" else "▶ PLAY", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = { player.seekTo((player.currentPosition + 10000L).coerceAtMost(duracao)) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) { Text("10s ↷", color = Color.White, fontSize = 12.sp) }
                        }

                        if (onMostrarEpisodios != null) {
                            TextButton(
                                onClick = onMostrarEpisodios,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("☰ EPISÓDIOS", color = Color(0xFFFF8BC5), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (onProximoEpisodio != null) {
                            TextButton(
                                onClick = onProximoEpisodio,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("PRÓXIMO ▶", color = Color(0xFFFF8BC5), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Spacer(Modifier.weight(1f))
                        // Proporção sempre no canto inferior direito.
                        TextButton(
                            onClick = { alternarFormato() },
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp)
                        ) {
                            Text(
                                "⛶ " + (formatos.firstOrNull { it.first == modoImagem }?.second ?: "ORIGINAL"),
                                color = Color(0xFFFF8BC5),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else if (controlesVisiveis) {
                ConstraintLayout(Modifier.fillMaxSize()) {
                    val (voltar, nome, trava, config, brilhoIcon, brilhoBarra, volumeIcon, volumeBarra,
                        anterior, play, proximo, logo, agora, seguinte, canais, aspecto) = createRefs()
                    val multi = createRef()

                    PlayerOverlayButton("‹", Modifier.constrainAs(voltar) {
                        start.linkTo(parent.start); end.linkTo(parent.end)
                        top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.06f; verticalBias = 0.11f
                    }, onClick = { onFechar?.invoke() ?: onTelaCheia() })

                    Text(titulo, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, modifier = Modifier.constrainAs(nome) {
                            start.linkTo(parent.start, margin = 0.dp); end.linkTo(parent.end, margin = 0.dp)
                            top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                            horizontalBias = 0.11f; verticalBias = 0.11f
                            width = Dimension.percent(0.55f)
                        })

                    PlayerOverlayButton(if (bloqueado) "🔓" else "🔒", Modifier.constrainAs(trava) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.84f; verticalBias = 0.11f
                    }, onClick = { bloqueado = true; controlesVisiveis = false })

                    PlayerOverlayButton("⚙", Modifier.constrainAs(config) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.94f; verticalBias = 0.11f
                    }, onClick = { proporcao = (proporcao + 1) % nomesProporcao.size })

                    Text("☼", color = Color.White, fontSize = 25.sp, modifier = Modifier.constrainAs(brilhoIcon) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.10f; verticalBias = 0.27f
                    })
                    Slider(
                        value = brilho, onValueChange = { brilho = it },
                        valueRange = 0.05f..1f,
                        modifier = Modifier.constrainAs(brilhoBarra) {
                            start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                            horizontalBias = 0.10f; verticalBias = 0.51f
                        }.rotate(-90f).width(180.dp).height(28.dp),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.LightGray)
                    )

                    Text("◖))", color = Color.White, fontSize = 22.sp, modifier = Modifier.constrainAs(volumeIcon) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.90f; verticalBias = 0.27f
                    })
                    Slider(
                        value = volume, onValueChange = {
                            volume = it
                            audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                                (it * audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)).toInt(),
                                0)
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.constrainAs(volumeBarra) {
                            start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                            horizontalBias = 0.90f; verticalBias = 0.51f
                        }.rotate(-90f).width(180.dp).height(28.dp),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.LightGray)
                    )

                    PlayerOverlayButton("◀|", Modifier.constrainAs(anterior) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.25f; verticalBias = 0.50f
                    }, onClick = { player.seekTo((player.currentPosition - 10000L).coerceAtLeast(0L)) })

                    PlayerOverlayButton(if (tocando) "Ⅱ" else "▶", Modifier.constrainAs(play) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.50f; verticalBias = 0.50f
                    }, tamanhoTexto = 30.sp, onClick = {
                        if (player.isPlaying) player.pause() else { falha = ""; player.play() }
                        tocando = player.isPlaying
                    })

                    PlayerOverlayButton("|▶", Modifier.constrainAs(proximo) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.74f; verticalBias = 0.50f
                    }, onClick = { player.seekTo((player.currentPosition + 10000L).coerceAtMost(duracao)) })

                    if (logoCanal.isNotBlank()) {
                        SubcomposeAsyncImage(
                            model = logoCanal, contentDescription = "Logo do canal",
                            modifier = Modifier.constrainAs(logo) {
                                start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                                horizontalBias = 0.06f; verticalBias = 0.78f
                                width = Dimension.value(58.dp); height = Dimension.value(38.dp)
                            }, contentScale = ContentScale.Fit
                        )
                    }

                    Text("Agora: ${programaAtual.ifBlank { "Nenhum programa encontrado" }}",
                        color = Color.White, fontSize = 15.sp, maxLines = 1,
                        modifier = Modifier.constrainAs(agora) {
                            start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                            horizontalBias = 0.10f; verticalBias = 0.72f
                            width = Dimension.percent(0.72f)
                        })
                    Text("Próximo: ${programaProximo.ifBlank { "Nenhum programa encontrado" }}",
                        color = Color.White, fontSize = 15.sp, maxLines = 1,
                        modifier = Modifier.constrainAs(seguinte) {
                            start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                            horizontalBias = 0.10f; verticalBias = 0.82f
                            width = Dimension.percent(0.72f)
                        })

                    PlayerFooterAction("▣", "Lista de Canais", Modifier.constrainAs(canais) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.23f; verticalBias = 0.93f
                    }) { onListaCanais?.invoke() }

                    PlayerFooterAction("□", nomesProporcao[proporcao], Modifier.constrainAs(aspecto) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.50f; verticalBias = 0.93f
                    }) {
                        proporcao = (proporcao + 1) % nomesProporcao.size
                        controlesVisiveis = true
                    }

                    PlayerFooterAction("▦", "Multi-tela", Modifier.constrainAs(multi) {
                        start.linkTo(parent.start); end.linkTo(parent.end); top.linkTo(parent.top); bottom.linkTo(parent.bottom)
                        horizontalBias = 0.77f; verticalBias = 0.93f
                    }) { falha = "Multitelas será integrada na próxima etapa" }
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
        }
        return
    }

    Box(
        modifier.background(Color.Black).clickable { onTelaCheia() }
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
    }
}

private fun carregarEpgXmltv(
    usuario: String,
    senha: String,
    epgChannelId: String,
    streamId: String
): List<ProgramaEpg> {
    // Prioriza o EPG da API Xtream: os timestamps evitam diferenças de fuso/horário.
    try {
        val resposta = JSONObject(chamadaXtream(usuario, senha, "get_short_epg",
            mapOf("stream_id" to streamId, "limit" to "20")))
        val lista = resposta.optJSONArray("epg_listings")
        if (lista != null && lista.length() > 0) {
            val programas = mutableListOf<ProgramaEpg>()
            for (i in 0 until lista.length()) {
                val item = lista.optJSONObject(i) ?: continue
                fun timestamp(chave: String, dataChave: String): Long {
                    val bruto = item.optString(chave).toLongOrNull() ?: 0L
                    val ms = if (bruto in 1L..9999999999L) bruto * 1000L else bruto
                    return ms.takeIf { it > 0L } ?: timestampXtream(item.optString(dataChave))
                }
                val inicioMs = timestamp("start_timestamp", "start")
                val fimMs = timestamp("stop_timestamp", "end")
                val titulo = decodificarTextoEpg(item.optString("title")).trim()
                if (titulo.isNotBlank() && inicioMs > 0L && fimMs > inicioMs) {
                    programas.add(ProgramaEpg(titulo, horarioTimestamp(inicioMs), horarioTimestamp(fimMs),
                        decodificarTextoEpg(item.optString("description")).trim(), inicioMs, fimMs))
                }
            }
            if (programas.isNotEmpty()) return programas.sortedBy { it.inicioMs }
        }
    } catch (_: Exception) { }

    // Fallback XMLTV usando o identificador EPG informado pelo provedor.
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
        var canal = ""; var inicio = ""; var fim = ""; var titulo = ""; var descricao = ""
        while (evento != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            when (evento) {
                org.xmlpull.v1.XmlPullParser.START_TAG -> when (parser.name) {
                    "programme" -> {
                        canal = parser.getAttributeValue(null, "channel").orEmpty()
                        inicio = parser.getAttributeValue(null, "start").orEmpty()
                        fim = parser.getAttributeValue(null, "stop").orEmpty()
                        titulo = ""; descricao = ""
                    }
                    "title" -> if (canal in idsAceitos) titulo = parser.nextText().trim()
                    "desc" -> if (canal in idsAceitos) descricao = parser.nextText().trim()
                }
                org.xmlpull.v1.XmlPullParser.END_TAG -> if (parser.name == "programme" &&
                    canal in idsAceitos && titulo.isNotBlank()) {
                    val inicioMs = timestampXmltv(inicio); val fimMs = timestampXmltv(fim)
                    if (inicioMs > 0L && fimMs > inicioMs) {
                        programas.add(ProgramaEpg(titulo, horarioTimestamp(inicioMs), horarioTimestamp(fimMs),
                            descricao, inicioMs, fimMs))
                    }
                }
            }
            evento = parser.next()
        }
        return programas.sortedBy { it.inicioMs }
    } finally { conexao.disconnect() }
}

private fun decodificarTextoEpg(valor: String): String {
    if (valor.isBlank()) return ""
    return try {
        String(android.util.Base64.decode(valor, android.util.Base64.DEFAULT), Charsets.UTF_8)
            .takeIf { it.isNotBlank() } ?: valor
    } catch (_: Exception) { valor }
}

private fun timestampXtream(valor: String): Long = try {
    val formato = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
    formato.timeZone = java.util.TimeZone.getDefault()
    formato.parse(valor.trim())?.time ?: 0L
} catch (_: Exception) { 0L }

private fun horarioTimestamp(valor: Long): String =
    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(valor))

private fun timestampXmltv(valor: String): Long = try {
    val match = Regex("^(\\d{14})(?:\\s*([+-]\\d{4}))?$").find(valor.trim()) ?: return 0L
    val zona = match.groupValues[2]
    val formato = java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US).apply {
        isLenient = false
        timeZone = if (zona.isBlank()) java.util.TimeZone.getDefault()
            else java.util.TimeZone.getTimeZone("GMT${zona.substring(0, 3)}:${zona.substring(3, 5)}")
    }
    formato.parse(match.groupValues[1])?.time ?: 0L
} catch (_: Exception) { 0L }

private fun horarioXmltv(valor: String): String {
    val timestamp = timestampXmltv(valor)
    return if (timestamp > 0L) horarioTimestamp(timestamp) else ""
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
                val titulo = limparNumeracao(ep.optString("title").ifBlank { "Episódio ${i + 1}" })
                val ext = ep.optString("container_extension").ifBlank { "mp4" }
                resultado.add(Episodio(id, titulo, "Temporada $temporada", ext))
            }
        }
    }
    return resultado
}

private fun formatarBytes(valor: Long): String {
    if (valor <= 0L) return "0 B"
    val unidades = listOf("B", "KB", "MB", "GB")
    var n = valor.toDouble()
    var i = 0
    while (n >= 1024 && i < unidades.lastIndex) { n /= 1024.0; i++ }
    return String.format(java.util.Locale.US, "%.1f %s", n, unidades[i])
}

private fun formatarTempo(segundos: Long): String {
    val s = segundos.coerceAtLeast(0L)
    return when {
        s >= 3600 -> "${s / 3600}h ${(s % 3600) / 60}min"
        s >= 60 -> "${s / 60}min ${s % 60}s"
        else -> "${s}s"
    }
}

private fun limparNumeracao(valor: String): String =
    valor.trim().replace(Regex("^(?:[0-9]{1,4}\\s*[-.)_:]\\s*|\\([0-9]{1,4}\\)\\s*)"), "").trim()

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

private fun normalizarNomeCategoria(nomeOriginal: String): String {
    var nome = nomeOriginal.trim()
    val prefixo = Regex("(?i)^(?:FILMES?|S[ÉE]RIES|C[ÉE]LULAS|NOVELAS)(?:\\s*\\|\\s*|\\s*[-:–]\\s*|\\s+)")
    while (prefixo.containsMatchIn(nome)) nome = nome.replaceFirst(prefixo, "").trim()
    nome = nome.replace(Regex("(?i)\\s*\\|\\s*(?:FILMES?|S[ÉE]RIES|C[ÉE]LULAS|NOVELAS)\\s*$"), "").trim()
    return nome.trim('|', ' ', '-', ':', '–')
}

private fun lerCategorias(json: JSONArray, preservarNomeOriginal: Boolean = false): List<Categoria> {
    val lista = mutableListOf<Categoria>()
    for (i in 0 until json.length()) {
        val obj = json.optJSONObject(i) ?: continue
        val id = obj.optString("category_id")
        val nomeOriginal = obj.optString("category_name").trim()
        val nome = if (preservarNomeOriginal) nomeOriginal else normalizarNomeCategoria(nomeOriginal)
        if (id.isNotBlank() && nome.isNotBlank()) lista.add(Categoria(id, nome))
    }
    return lista
}

private fun lerCategoriasNovelas(json: JSONArray): List<Categoria> {
    val lista = mutableListOf<Categoria>()
    for (i in 0 until json.length()) {
        val obj = json.optJSONObject(i) ?: continue
        val id = obj.optString("category_id")
        val original = obj.optString("category_name").trim()
        if (normalizarBusca(original).contains("novel")) {
            val nome = normalizarNomeCategoria(original)
            if (id.isNotBlank() && nome.isNotBlank()) lista.add(Categoria(id, nome))
        }
    }
    return lista
}

private fun lerConteudos(json: JSONArray, aba: String): List<Conteudo> {
    val lista = mutableListOf<Conteudo>()
    for (i in 0 until json.length()) {
        val obj = json.optJSONObject(i) ?: continue
        val id = if (aba == "SÉRIES") obj.optString("series_id") else obj.optString("stream_id")
        val nome = limparNumeracao(obj.optString("name", "Sem título"))
        val imagem = if (aba == "SÉRIES") obj.optString("cover") else obj.optString("stream_icon")
        val ext = obj.optString("container_extension")
        val epgId = obj.optString("epg_channel_id").ifBlank { obj.optString("epg_id") }
        val categoriaId = obj.optString("category_id")
        if (id.isNotBlank()) lista.add(Conteudo(id, nome, imagem, ext, epgId, categoriaId))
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