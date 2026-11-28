package com.divinedoll.modhub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.OutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object Http {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "DivineDoll/NexMods/0.2.0")
                    .build()
            )
        }
        .build()

    suspend fun getString(url: String, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(url)
            headers.forEach { (k, v) -> builder.header(k, v) }
            val req = builder.build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Error HTTP ${resp.code} en ${req.url.host}")
                resp.body?.string() ?: throw IOException("Respuesta vacía")
            }
        }

    /** Descarga una URL y la escribe en [out] sin cerrarlo. */
    suspend fun download(url: String, out: OutputStream) = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Error HTTP ${resp.code} al descargar de ${req.url.host}")
            val body = resp.body ?: throw IOException("Descarga vacía")
            body.byteStream().use { it.copyTo(out, 64 * 1024) }
        }
    }
}

fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
