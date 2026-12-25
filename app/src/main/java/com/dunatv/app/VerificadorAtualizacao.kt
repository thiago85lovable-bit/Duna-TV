package com.dunatv.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private const val DUNA_UPDATE_URL = "https://179.188.222.23:8443/api/update/latest"

@Composable
fun VerificadorAtualizacao() {
    val context = LocalContext.current
    var release by remember { mutableStateOf<JSONObject?>(null) }
    var downloadId by remember { mutableStateOf<Long?>(null) }
    var progresso by remember { mutableStateOf(0f) }
    var instaladorAberto by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        thread {
            try {
                val connection = (URL(DUNA_UPDATE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12000
                    readTimeout = 15000
                    setRequestProperty("Accept", "application/json")
                }
                val result = try {
                    if (connection.responseCode !in 200..299) null
                    else JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                } finally {
                    connection.disconnect()
                }
                if (result != null && result.optBoolean("available")) {
                    val installed = if (Build.VERSION.SDK_INT >= 28) {
                        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
                    }
                    if (result.optLong("versionCode") > installed) {
                        context.mainExecutor.execute { release = result }
                    }
                }
            } catch (_: Exception) {
                // Falha de rede não impede a abertura do aplicativo.
            }
        }
    }

    LaunchedEffect(downloadId) {
        val id = downloadId ?: return@LaunchedEffect
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        while (true) {
            val query = DownloadManager.Query().setFilterById(id)
            val cursor = manager.query(query)
            var status = -1
            var total = -1L
            var baixado = 0L
            cursor?.use {
                if (it.moveToFirst()) {
                    status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    baixado = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                }
            }
            if (total > 0L) progresso = (baixado.toFloat() / total.toFloat()).coerceIn(0f, 1f)

            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    if (!instaladorAberto) {
                        instaladorAberto = true
                        val apkUri = manager.getUriForDownloadedFile(id)
                        if (apkUri != null) {
                            try {
                                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(installIntent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Download concluído. Toque na notificação para instalar.", Toast.LENGTH_LONG).show()
                            }
                        } else {
                            Toast.makeText(context, "Download concluído, mas não foi possível abrir o instalador.", Toast.LENGTH_LONG).show()
                        }
                    }
                    downloadId = null
                    return@LaunchedEffect
                }
                DownloadManager.STATUS_FAILED -> {
                    Toast.makeText(context, "Falha no download da atualização. Tente novamente.", Toast.LENGTH_LONG).show()
                    downloadId = null
                    return@LaunchedEffect
                }
            }
            delay(500)
        }
    }

    val atualizacao = release
    if (atualizacao != null) {
        val obrigatoria = atualizacao.optBoolean("mandatory")
        val baixando = downloadId != null
        AlertDialog(
            onDismissRequest = { if (!obrigatoria && !baixando) release = null },
            title = { Text(if (baixando) "Baixando atualização" else "Nova versão do Duna TV") },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(
                        "Versão ${atualizacao.optString("versionName")} disponível.\n\n" +
                            atualizacao.optString("releaseNotes").ifBlank { "Melhorias e correções." }
                    )
                    if (baixando) {
                        androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                        LinearProgressIndicator(progress = progresso)
                        Text("Download: ${(progresso * 100).toInt()}%")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !baixando,
                    onClick = {
                        val apkUrl = atualizacao.optString("apkUrl")
                        if (apkUrl.isBlank()) {
                            Toast.makeText(context, "Link da atualização inválido.", Toast.LENGTH_LONG).show()
                        } else if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                            Toast.makeText(context, "Autorize a instalação do Duna TV e toque em Atualizar novamente.", Toast.LENGTH_LONG).show()
                        } else {
                            try {
                                val request = DownloadManager.Request(Uri.parse(apkUrl))
                                    .setTitle("Atualização Duna TV")
                                    .setDescription("Baixando versão ${atualizacao.optString("versionName")}")
                                    .setMimeType("application/vnd.android.package-archive")
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    .setAllowedOverMetered(true)
                                    .setAllowedOverRoaming(false)
                                    .setDestinationInExternalFilesDir(context, android.os.Environment.DIRECTORY_DOWNLOADS, "Duna-TV-atualizacao.apk")
                                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                downloadId = manager.enqueue(request)
                                progresso = 0f
                            } catch (_: Exception) {
                                Toast.makeText(context, "Não foi possível iniciar o download.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) { Text(if (baixando) "BAIXANDO..." else "ATUALIZAR") }
            },
            dismissButton = {
                if (!obrigatoria && !baixando) TextButton(onClick = { release = null }) { Text("DEPOIS") }
            }
        )
    }
}
