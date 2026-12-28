package com.shub39.rush.shared.logic.network

import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

data class UpdateInfo(val version: String, val apkUrl: String)

object UpdateChecker {
    suspend fun checkLatest(): UpdateInfo? =
        runCatching {
            val response =
                sharedProviderHttpClient.get(
                    "https://api.github.com/repos/Shion6491/Lyrixa/releases/latest"
                ) {
                    header(HttpHeaders.Accept, "application/vnd.github+json")
                    header(HttpHeaders.UserAgent, "Lyrixa")
                }
            if (!response.status.isSuccess()) return null
            val root = providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
            val version =
                (root["tag_name"] as? JsonPrimitive)?.contentOrNull?.removePrefix("v")
                    ?: return null
            val assets = (root["assets"] as? JsonArray).orEmpty()
            val apkUrl =
                assets
                    .mapNotNull { asset ->
                        val obj = asset as? JsonObject ?: return@mapNotNull null
                        val name = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                        val url =
                            (obj["browser_download_url"] as? JsonPrimitive)?.contentOrNull
                        if (name.endsWith(".apk", ignoreCase = true)) url else null
                    }
                    .firstOrNull()
                    ?: return null
            if (!apkUrl.startsWith("https://github.com/Shion6491/Lyrixa/releases/download/")) {
                return null
            }
            UpdateInfo(version, apkUrl)
        }
            .getOrNull()

    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) =
            v.trim().removePrefix("v").split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val l = parts(latest)
        val c = parts(current)
        for (i in 0 until maxOf(l.size, c.size)) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }
}
