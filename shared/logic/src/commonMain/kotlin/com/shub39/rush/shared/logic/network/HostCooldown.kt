/*
 * Copyright (C) 2026  Shubham Gorai
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.shub39.rush.shared.logic.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.HttpHeaders
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource

/** Leaves a host alone for a while after it answers "too many requests" or "overloaded". */
internal class HostCooldown(private val clock: TimeSource = TimeSource.Monotonic) {
    // Replaced, never mutated: providers answer on several threads at once.
    @Volatile private var resting = emptyMap<String, TimeMark>()

    fun isResting(host: String): Boolean = resting[host]?.hasNotPassedNow() == true

    fun rest(host: String, retryAfterSeconds: Long?) {
        val wait: Duration = (retryAfterSeconds ?: 30L).coerceIn(1L, 600L).seconds
        resting = resting + (host to clock.markNow() + wait)
    }
}

private val sharedCooldown = HostCooldown()

internal class HostRestingException(host: String) : Exception("$host asked us to wait")

internal fun HttpClient.withCooldown(): HttpClient = apply {
    plugin(HttpSend).intercept { request ->
        val host = request.url.host
        if (sharedCooldown.isResting(host)) throw HostRestingException(host)
        val call = execute(request)
        val status = call.response.status.value
        if (status == 429 || status == 503) {
            sharedCooldown.rest(host, call.response.headers[HttpHeaders.RetryAfter]?.toLongOrNull())
        }
        call
    }
}
