package com.shub39.rush.shared.logic.network

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders

data class UpdateInfo(val version: String, val apkUrl: String)

object UpdateChecker {
    suspend fun checkLatest(): UpdateInfo? =
        runCatching {
            val client =
                HttpClient {
                    install(io.ktor.client.plugins.HttpTimeout) {
                        requestTimeoutMillis = 10_000
                        connectTimeoutMillis = 5_000
                    }
                }
            try {
                val body =
                    client
                        .get("https://api.github.com/repos/Shion6491/Lyrixa/releases/latest") {
                            header(HttpHeaders.Accept, "application/vnd.github+json")
                            header(HttpHeaders.UserAgent, "Lyrixa")
                        }
                        .bodyAsText()
                val version =
                    Regex(""""tag_name"\s*:\s*"v?([^"]+)"""").find(body)?.groupValues?.get(1)
                        ?: return null
                val apkUrl =
                    Regex(""""browser_download_url"\s*:\s*"([^"]+\.apk)"""")
                        .find(body)
                        ?.groupValues
                        ?.get(1)
                        ?: return null
                if (!apkUrl.startsWith("https://github.com/Shion6491/Lyrixa/releases/download/")) return null
                UpdateInfo(version, apkUrl)
            } finally {
                client.close()
            }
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
