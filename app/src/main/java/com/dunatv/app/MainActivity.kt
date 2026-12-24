package com.dunatv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.concurrent.thread

private const val SERVIDOR = "http://alp2.x500.cloud"
private val Fundo = Color(0xFF090B12)
private val Painel = Color(0xFF151925)
private val Dourado = Color(0xFFD6AD62)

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

    MaterialTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(Fundo),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "DUNA TV",
                    color = Dourado,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 7.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (autenticado) "Acesso autorizado" else "Seu entretenimento em um só lugar.",
                    color = Color.LightGray,
                    fontSize = 15.sp
                )
                Spacer(Modifier.height(22.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Painel, RoundedCornerShape(20.dp))
                        .padding(24.dp)
                ) {
                    Text(
                        if (autenticado) "Bem-vindo!" else "Entrar",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (autenticado) "Sua conta foi validada com sucesso." else "Digite seu usuário e senha para continuar.",
                        color = Color.Gray,
                        fontSize = 14.sp
                    )
                    if (!autenticado) {
                        Spacer(Modifier.height(20.dp))
                        OutlinedTextField(
                            value = usuario,
                            onValueChange = { usuario = it; mensagem = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Usuário") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Next
                            ),
                            colors = campoCores()
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = senha,
                            onValueChange = { senha = it; mensagem = "" },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Senha") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            colors = campoCores()
                        )
                    }
                    if (mensagem.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(mensagem, color = Color(0xFFFF8A80), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    if (autenticado) {
                        Button(
                            onClick = {
                                autenticado = false
                                usuario = ""
                                senha = ""
                                mensagem = ""
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Dourado,
                                contentColor = Color.Black
                            )
                        ) { Text("SAIR", fontWeight = FontWeight.Bold, letterSpacing = 2.sp) }
                    } else {
                        Button(
                            onClick = {
                                if (usuario.isBlank() || senha.isBlank()) {
                                    mensagem = "Informe usuário e senha."
                                } else if (!carregando) {
                                    carregando = true
                                    mensagem = ""
                                    val u = usuario.trim()
                                    val s = senha
                                    thread {
                                        var resultado = ""
                                        var sucesso = false
                                        try {
                                            val url = URL(
                                                "$SERVIDOR/player_api.php?username=" +
                                                    URLEncoder.encode(u, "UTF-8") +
                                                    "&password=" + URLEncoder.encode(s, "UTF-8")
                                            )
                                            val conexao = (url.openConnection() as HttpURLConnection).apply {
                                                requestMethod = "GET"
                                                connectTimeout = 15000
                                                readTimeout = 15000
                                                setRequestProperty("Accept", "application/json")
                                            }
                                            try {
                                                val codigo = conexao.responseCode
                                                val fluxo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
                                                val resposta = fluxo.bufferedReader().use { it.readText() }
                                                if (codigo in 200..299) {
                                                    val json = JSONObject(resposta)
                                                    val info = json.optJSONObject("user_info")
                                                    sucesso = info?.optString("auth") == "1" &&
                                                        info.optString("status").equals("Active", ignoreCase = true)
                                                    resultado = if (sucesso) "" else "Usuário ou senha inválidos/inativos."
                                                } else {
                                                    resultado = "Não foi possível conectar ao servidor (HTTP $codigo)."
                                                }
                                            } finally {
                                                conexao.disconnect()
                                            }
                                        } catch (e: Exception) {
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
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Dourado,
                                contentColor = Color.Black,
                                disabledContainerColor = Dourado.copy(alpha = 0.55f)
                            )
                        ) {
                            if (carregando) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color.Black,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("ENTRAR", fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            }
                        }
                    }
                }
            }
        }
    }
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
