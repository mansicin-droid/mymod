package com.example.data.model

data class TailscaleDevice(
  val id: String,
  val nodeId: String,
  val name: String,
  val hostname: String,
  val os: String,
  val addresses: List<String>,
  val user: String,
  val online: Boolean,
  val authorized: Boolean,
  val advertisesExitNode: Boolean,
  val lastSeen: String,
) {
  val ipv4: String
    get() = addresses.firstOrNull { it.contains('.') && !it.contains(':') } ?: addresses.firstOrNull().orEmpty()

  val displayName: String
    get() = hostname.ifBlank { name.substringBefore('.') }.ifBlank { id }
}

sealed class TailscaleDevicesState {
  data object Idle : TailscaleDevicesState()
  data object Loading : TailscaleDevicesState()
  data class Loaded(
    val accountEmail: String,
    val devices: List<TailscaleDevice>,
    val fetchedAtMs: Long,
  ) : TailscaleDevicesState()
  data class Error(val message: String, val httpCode: Int? = null) : TailscaleDevicesState()
}
