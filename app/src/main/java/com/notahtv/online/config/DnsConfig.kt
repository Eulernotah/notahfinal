package com.notahtv.online.config

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * CONFIGURAÇÃO DE DNS DO SERVIDOR IPTV — NOTAH TV ONLINE
 *
 * O cliente NUNCA vê nem digita o DNS. Ele informa apenas Usuário e Senha.
 * O app testa automaticamente os 3 DNS abaixo na ordem até conectar ao servidor ativo.
 *
 * Opcionalmente, você pode hospedar um JSON remoto (veja `dns-config.example.json`)
 * e colar a URL em [REMOTE_DNS_URL] para trocar os DNS no futuro sem gerar novo APK.
 */
object DnsConfig {

    /**
     * (Opcional) URL de um JSON remoto contendo a lista atualizada de DNS.
     * Deixe vazio ("") para usar os DNS fixos configurados em [FALLBACK_DNS_LIST].
     */
    const val REMOTE_DNS_URL: String = ""

    /**
     * Lista oficial de DNS do servidor NOTAH TV ONLINE com failover automático.
     */
    val FALLBACK_DNS_LIST: List<String> = listOf(
        "http://dns2.ppblack.com",
        "http://dns.pulseblack.cc",
        "http://dns.pulsepp.com"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    @Volatile
    private var cachedDnsList: List<String>? = null

    data class RemoteDnsPayload(
        @SerializedName("dns_list")
        val dnsList: List<String>? = null
    )

    fun normalizeDns(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    /**
     * Carrega a lista de DNS (tenta o JSON remoto primeiro se configurado,
     * depois faz fallback para [FALLBACK_DNS_LIST]).
     */
    suspend fun getActiveDnsList(forceRefresh: Boolean = false): List<String> = withContext(Dispatchers.IO) {
        if (!forceRefresh && !cachedDnsList.isNullOrEmpty()) {
            return@withContext cachedDnsList!!
        }

        val combined = LinkedHashSet<String>()

        if (REMOTE_DNS_URL.isNotBlank()) {
            try {
                val req = Request.Builder().url(REMOTE_DNS_URL).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string()
                        if (!body.isNullOrBlank()) {
                            val parsed = gson.fromJson(body, RemoteDnsPayload::class.java)
                            parsed?.dnsList?.forEach { url ->
                                if (url.isNotBlank()) combined.add(normalizeDns(url))
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Falha no remoto: segue silenciosamente para os DNS fixos
            }
        }

        FALLBACK_DNS_LIST.forEach { url ->
            if (url.isNotBlank()) combined.add(normalizeDns(url))
        }

        val result = combined.toList()
        cachedDnsList = result
        result
    }
}
