package com.example.data.network

import com.example.data.model.TailscaleDevice
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class TailscaleApiClient {
  private val client = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .callTimeout(12, TimeUnit.SECONDS)
    .build()

  data class FetchFailure(
    val message: String,
    val httpCode: Int? = null,
  )

  suspend fun createAuthKey(apiToken: String): Result<String> = withContext(Dispatchers.IO) {
    val cleanToken = apiToken.trim()
    if (cleanToken.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Tailscale API anahtarı boş."))
    }
    // If user already provided a device auth key (tskey-auth-...), use it directly
    if (cleanToken.startsWith("tskey-auth-")) {
      return@withContext Result.success(cleanToken)
    }

    val payload = JSONObject()
      .put("expirySeconds", 3600)
      .put("description", "Arama Android")
      .put(
        "capabilities",
        JSONObject().put(
          "devices",
          JSONObject().put(
            "create",
            JSONObject()
              .put("reusable", false)
              .put("ephemeral", false)
              .put("preauthorized", true),
          ),
        ),
      )
      .toString()

    val request = Request.Builder()
      .url("https://api.tailscale.com/api/v2/tailnet/-/keys")
      .header("Authorization", "Bearer $cleanToken")
      .header("Accept", "application/json")
      .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
      .build()

    try {
      client.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val msg = when (response.code) {
            401 -> "Tailscale API anahtarı geçersiz veya süresi dolmuş (HTTP 401)."
            403 -> "Bu API anahtarında Auth Key oluşturma izni yok (HTTP 403). Tailscale panelinden 'auth_keys' yazma yetkili anahtar oluşturun veya doğrudan 'tskey-auth-...' anahtarı girin."
            else -> "Auth Key oluşturulamadı (HTTP ${response.code})."
          }
          return@withContext Result.failure(TailscaleHttpException(msg, response.code))
        }
        val key = JSONObject(body).optString("key").trim()
        if (key.isEmpty()) {
          return@withContext Result.failure(IllegalStateException("Tailscale API boş Auth Key döndürdü."))
        }
        Result.success(key)
      }
    } catch (e: TailscaleHttpException) {
      Result.failure(e)
    } catch (e: Exception) {
      Result.failure(
        IllegalStateException(
          e.localizedMessage ?: "Tailscale API sunucusuna ulaşılamadı.",
        ),
      )
    }
  }

  suspend fun fetchDevices(apiToken: String): Result<List<TailscaleDevice>> = withContext(Dispatchers.IO) {
    val cleanToken = apiToken.trim()
    if (cleanToken.isEmpty()) {
      return@withContext Result.failure(IllegalArgumentException("Tailscale API anahtarı boş"))
    }

    val request = Request.Builder()
      .url("https://api.tailscale.com/api/v2/tailnet/-/devices?fields=all")
      .header("Authorization", "Bearer $cleanToken")
      .header("Accept", "application/json")
      .build()

    try {
      client.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val msg = when (response.code) {
            401 -> "API anahtarı geçersiz veya süresi dolmuş (HTTP 401)."
            403 -> "Bu anahtarın cihazları okuma yetkisi yok (HTTP 403)."
            else -> "Tailscale API hatası (HTTP ${response.code})."
          }
          return@withContext Result.failure(TailscaleHttpException(msg, response.code))
        }

        val json = JSONObject(body)
        val devicesArray = json.optJSONArray("devices") ?: JSONArray()
        val result = mutableListOf<TailscaleDevice>()

        for (i in 0 until devicesArray.length()) {
          val obj = devicesArray.optJSONObject(i) ?: continue
          val addrsJson = obj.optJSONArray("addresses") ?: JSONArray()
          val addresses = buildList {
            for (j in 0 until addrsJson.length()) {
              val value = addrsJson.optString(j)
              if (value.isNotBlank()) add(value)
            }
          }

          val enabledRoutes = obj.optJSONArray("enabledRoutes") ?: JSONArray()
          val advertisedRoutes = obj.optJSONArray("advertisedRoutes") ?: JSONArray()
          val routeAdvertisesExit = hasDefaultRoute(enabledRoutes) || hasDefaultRoute(advertisedRoutes)
          val advertisesExit = obj.optBoolean("advertisesExitNode", false) || routeAdvertisesExit

          val isOnline = if (obj.has("connectedToControl")) {
            obj.optBoolean("connectedToControl", false)
          } else {
            obj.optBoolean("online", false)
          }

          result.add(
            TailscaleDevice(
              id = obj.optString("id"),
              nodeId = obj.optString("nodeId"),
              name = obj.optString("name"),
              hostname = obj.optString("hostname"),
              os = obj.optString("os"),
              addresses = addresses,
              user = obj.optString("user"),
              online = isOnline,
              authorized = obj.optBoolean("authorized", true),
              advertisesExitNode = advertisesExit,
              lastSeen = obj.optString("lastSeen"),
            ),
          )
        }

        // Sort: exit nodes first, then online devices, then alphabetical
        val sorted = result.sortedWith(
          compareByDescending<TailscaleDevice> { it.advertisesExitNode }
            .thenByDescending { it.online }
            .thenBy { it.displayName.lowercase() },
        )
        Result.success(sorted)
      }
    } catch (e: TailscaleHttpException) {
      Result.failure(e)
    } catch (e: Exception) {
      Result.failure(
        IllegalStateException(
          e.localizedMessage ?: "Tailscale sunucusuna ulaşılamadı. İnternet bağlantınızı kontrol edin.",
        ),
      )
    }
  }

  private fun hasDefaultRoute(routes: JSONArray): Boolean {
    for (i in 0 until routes.length()) {
      val r = routes.optString(i)
      if (r == "0.0.0.0/0" || r == "::/0") return true
    }
    return false
  }
}

class TailscaleHttpException(
  message: String,
  val code: Int,
) : Exception(message)
