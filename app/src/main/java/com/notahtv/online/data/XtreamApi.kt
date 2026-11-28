package com.notahtv.online.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.notahtv.online.config.DnsConfig
import com.notahtv.online.data.model.CategoryItem
import com.notahtv.online.data.model.LiveStreamItem
import com.notahtv.online.data.model.SeriesInfoResponse
import com.notahtv.online.data.model.SeriesItem
import com.notahtv.online.data.model.VodStreamItem
import com.notahtv.online.data.model.XtreamAuthResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class LoginResult(
    val success: Boolean,
    val activeDns: String = "",
    val authResponse: XtreamAuthResponse? = null,
    val errorMessage: String = ""
)

object XtreamApi {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val gson = Gson()

    private const val USER_AGENT = "NotahTVOnline/1.0 (AndroidTV)"

    /**
     * Tenta autenticar automaticamente em todos os DNS configurados em [DnsConfig].
     * Retorna o primeiro DNS que responder com sucesso.
     */
    suspend fun loginWithFailover(username: String, password: String): LoginResult =
        withContext(Dispatchers.IO) {
            val dnsList = DnsConfig.getActiveDnsList(forceRefresh = true)
            if (dnsList.isEmpty()) {
                return@withContext LoginResult(
                    success = false,
                    errorMessage = "Nenhum DNS configurado no aplicativo."
                )
            }

            var lastError = "Não foi possível conectar ao servidor."

            for (dns in dnsList) {
                try {
                    val url = buildApiUrl(dns, username, password, null) ?: continue
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .get()
                        .build()

                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            val parsed = gson.fromJson(body, XtreamAuthResponse::class.java)
                            val userInfo = parsed?.userInfo
                            if (userInfo != null && userInfo.auth == 1) {
                                val status = userInfo.status.orEmpty()
                                if (status.equals("Active", ignoreCase = true) || status.isBlank()) {
                                    return@withContext LoginResult(
                                        success = true,
                                        activeDns = dns,
                                        authResponse = parsed
                                    )
                                } else {
                                    return@withContext LoginResult(
                                        success = false,
                                        errorMessage = "Conta com status: $status. Entre em contato com o suporte."
                                    )
                                }
                            } else {
                                lastError = "Usuário ou senha incorretos."
                            }
                        } else if (resp.code == 401 || resp.code == 403 || resp.code == 404) {
                            lastError = "Usuário ou senha inválidos."
                        }
                    }
                } catch (_: Exception) {
                    lastError = "Servidor indisponível. Verifique sua conexão com a internet."
                }
            }

            LoginResult(success = false, errorMessage = lastError)
        }

    suspend fun getLiveCategories(dns: String, user: String, pass: String): List<CategoryItem> =
        fetchList(dns, user, pass, "get_live_categories")

    suspend fun getLiveStreams(
        dns: String,
        user: String,
        pass: String,
        categoryId: String? = null
    ): List<LiveStreamItem> = fetchList(
        dns, user, pass, "get_live_streams",
        extra = if (!categoryId.isNullOrBlank()) mapOf("category_id" to categoryId) else emptyMap()
    )

    suspend fun getVodCategories(dns: String, user: String, pass: String): List<CategoryItem> =
        fetchList(dns, user, pass, "get_vod_categories")

    suspend fun getVodStreams(
        dns: String,
        user: String,
        pass: String,
        categoryId: String? = null
    ): List<VodStreamItem> = fetchList(
        dns, user, pass, "get_vod_streams",
        extra = if (!categoryId.isNullOrBlank()) mapOf("category_id" to categoryId) else emptyMap()
    )

    suspend fun getSeriesCategories(dns: String, user: String, pass: String): List<CategoryItem> =
        fetchList(dns, user, pass, "get_series_categories")

    suspend fun getSeries(
        dns: String,
        user: String,
        pass: String,
        categoryId: String? = null
    ): List<SeriesItem> = fetchList(
        dns, user, pass, "get_series",
        extra = if (!categoryId.isNullOrBlank()) mapOf("category_id" to categoryId) else emptyMap()
    )

    suspend fun getSeriesInfo(
        dns: String,
        user: String,
        pass: String,
        seriesId: Int
    ): SeriesInfoResponse? = withContext(Dispatchers.IO) {
        try {
            val url = buildApiUrl(
                dns, user, pass, "get_series_info",
                mapOf("series_id" to seriesId.toString())
            ) ?: return@withContext null
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                gson.fromJson(body, SeriesInfoResponse::class.java)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun buildLiveStreamUrl(dns: String, user: String, pass: String, streamId: Int): String {
        val base = DnsConfig.normalizeDns(dns)
        return "$base/live/$user/$pass/$streamId.m3u8"
    }

    fun buildVodStreamUrl(
        dns: String,
        user: String,
        pass: String,
        streamId: Int,
        extension: String?
    ): String {
        val base = DnsConfig.normalizeDns(dns)
        val ext = if (extension.isNullOrBlank()) "mp4" else extension
        return "$base/movie/$user/$pass/$streamId.$ext"
    }

    fun buildSeriesEpisodeUrl(
        dns: String,
        user: String,
        pass: String,
        episodeId: String,
        extension: String?
    ): String {
        val base = DnsConfig.normalizeDns(dns)
        val ext = if (extension.isNullOrBlank()) "mp4" else extension
        return "$base/series/$user/$pass/$episodeId.$ext"
    }

    private suspend inline fun <reified T> fetchList(
        dns: String,
        user: String,
        pass: String,
        action: String,
        extra: Map<String, String> = emptyMap()
    ): List<T> = withContext(Dispatchers.IO) {
        try {
            val url = buildApiUrl(dns, user, pass, action, extra) ?: return@withContext emptyList()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string().orEmpty()
                if (body.isBlank() || body == "null") return@withContext emptyList()
                val type = TypeToken.getParameterized(List::class.java, T::class.java).type
                gson.fromJson<List<T>>(body, type) ?: emptyList()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun buildApiUrl(
        dns: String,
        user: String,
        pass: String,
        action: String?,
        extra: Map<String, String> = emptyMap()
    ): String? {
        val base = DnsConfig.normalizeDns(dns)
        val builder = "$base/player_api.php".toHttpUrlOrNull()?.newBuilder() ?: return null
        builder.addQueryParameter("username", user)
        builder.addQueryParameter("password", pass)
        if (!action.isNullOrBlank()) {
            builder.addQueryParameter("action", action)
        }
        extra.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }
}
