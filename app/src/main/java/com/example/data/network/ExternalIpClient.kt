package com.example.data.network

import com.example.data.model.ExternalIpResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class ExternalIpClient {
  private val client = OkHttpClient.Builder()
    .connectTimeout(6, TimeUnit.SECONDS)
    .readTimeout(6, TimeUnit.SECONDS)
    .callTimeout(8, TimeUnit.SECONDS)
    .build()

  suspend fun fetchExternalIp(): Result<ExternalIpResult> = withContext(Dispatchers.IO) {
    val errors = mutableListOf<String>()

    fetchFromIpWhoIs().onSuccess { return@withContext Result.success(it) }
      .onFailure { errors.add("ipwho.is: ${it.message}") }

    fetchFromIpApiCo().onSuccess { return@withContext Result.success(it) }
      .onFailure { errors.add("ipapi.co: ${it.message}") }

    fetchFromIpify().onSuccess { return@withContext Result.success(it) }
      .onFailure { errors.add("ipify: ${it.message}") }

    Result.failure(
      IllegalStateException(
        errors.joinToString(" | ").ifBlank { "Dış IP servislerine ulaşılamadı" },
      ),
    )
  }

  private fun fetchFromIpWhoIs(): Result<ExternalIpResult> = runCatching {
    val start = System.currentTimeMillis()
    val request = Request.Builder()
      .url("https://ipwho.is/")
      .header("Accept", "application/json")
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) error("HTTP ${response.code}")
      val body = response.body?.string().orEmpty()
      val json = JSONObject(body)
      if (!json.optBoolean("success", true)) {
        error(json.optString("message", "Servis hatası"))
      }
      val connection = json.optJSONObject("connection")
      ExternalIpResult(
        ip = json.optString("ip"),
        countryCode = json.optString("country_code").uppercase(),
        countryName = json.optString("country"),
        city = json.optString("city"),
        isp = connection?.optString("isp").orEmpty()
          .ifBlank { connection?.optString("org").orEmpty() },
        provider = "ipwho.is",
        latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
      )
    }
  }

  private fun fetchFromIpApiCo(): Result<ExternalIpResult> = runCatching {
    val start = System.currentTimeMillis()
    val request = Request.Builder()
      .url("https://ipapi.co/json/")
      .header("Accept", "application/json")
      .header("User-Agent", "AramaDiagnostics/1.0")
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) error("HTTP ${response.code}")
      val body = response.body?.string().orEmpty()
      val json = JSONObject(body)
      val ip = json.optString("ip")
      if (ip.isBlank()) error("Boş IP yanıtı")
      ExternalIpResult(
        ip = ip,
        countryCode = json.optString("country_code").uppercase(),
        countryName = json.optString("country_name"),
        city = json.optString("city"),
        isp = json.optString("org"),
        provider = "ipapi.co",
        latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
      )
    }
  }

  private fun fetchFromIpify(): Result<ExternalIpResult> = runCatching {
    val start = System.currentTimeMillis()
    val request = Request.Builder()
      .url("https://api.ipify.org?format=json")
      .header("Accept", "application/json")
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) error("HTTP ${response.code}")
      val body = response.body?.string().orEmpty()
      val json = JSONObject(body)
      val ip = json.optString("ip")
      if (ip.isBlank()) error("Boş IP yanıtı")
      ExternalIpResult(
        ip = ip,
        countryCode = "??",
        countryName = "Ülke bilgisi alınamadı",
        city = "",
        isp = "",
        provider = "ipify.org",
        latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
      )
    }
  }
}
