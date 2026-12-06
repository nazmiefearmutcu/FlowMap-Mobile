package com.nazmiefearmutcu.flowmap.mobile.data

import com.nazmiefearmutcu.flowmap.mobile.core.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** HTTP failure with the status code kept, so callers can spot region blocks (451/403). */
class HttpError(val code: Int, val url: String, message: String) : IOException("HTTP $code: $message")

val HttpError.isRegionBlock: Boolean get() = code == 451 || code == 403

object Http {
    const val USER_AGENT = "FlowMapMobile/1.0 (Android; market-data reader)"

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val req = chain.request()
                chain.proceed(if (req.header("User-Agent") != null) req else req.newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()
    }

    /** Headers some public endpoints expect from a browser (Nasdaq, CNN); never anything personal. */
    val BROWSER_HEADERS = mapOf(
        "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36",
        "Accept" to "application/json, text/plain, */*",
    )

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        call(Request.Builder().url(url).get().apply { headers.forEach { (k, v) -> header(k, v) } }.build())

    /** POST with a JSON body (Hyperliquid's info API). */
    suspend fun postJson(url: String, json: String): String =
        call(Request.Builder().url(url).post(json.toRequestBody("application/json".toMediaType())).build())

    /** First [bytes] of a response (an HTTP range request), for very large public files. */
    suspend fun getRange(url: String, bytes: Int): String =
        call(Request.Builder().url(url).header("Range", "bytes=0-${bytes - 1}").get().build())

    private suspend fun call(request: Request): String = withContext(Dispatchers.IO) {
        val url = request.url.toString()
        val call = client.newCall(request)
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        val body = it.body?.string().orEmpty()
                        if (!cont.isActive) return
                        if (!it.isSuccessful) {
                            cont.resumeWithException(HttpError(it.code, url, body.take(200)))
                        } else {
                            cont.resume(body)
                        }
                    }
                }
            })
        }
    }
}

/** Human-readable reason for a failed request, used in error banners. */
fun Throwable.userMessage(): String = when (this) {
    is HttpError -> when {
        isRegionBlock -> tr("This venue refuses connections from your region (HTTP $code).", "Bu borsa bölgenden gelen bağlantıları reddediyor (HTTP $code).")
        code == 429 || code == 418 -> tr("Rate limited by the venue. Try again in a minute.", "Borsanın istek sınırına ulaşıldı. Bir dakika sonra yeniden dene.")
        code >= 500 -> tr("The venue is having problems (HTTP $code).", "Borsada bir sorun var (HTTP $code).")
        else -> tr("Request failed (HTTP $code).", "İstek başarısız (HTTP $code).")
    }
    is java.net.UnknownHostException -> tr("No internet connection.", "İnternet bağlantısı yok.")
    is java.net.SocketTimeoutException -> tr("The venue did not answer in time.", "Borsa zamanında yanıt vermedi.")
    is IOException -> tr("Network error: ${message ?: "connection lost"}", "Ağ hatası: ${message ?: "bağlantı koptu"}")
    else -> message ?: javaClass.simpleName
}
