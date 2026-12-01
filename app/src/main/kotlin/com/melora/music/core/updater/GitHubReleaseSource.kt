package com.melora.music.core.updater

import android.os.Build
import com.melora.music.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.io.ByteArrayOutputStream

class GitHubReleaseSource {
    private var cachedBody: String? = null
    private var etag: String? = null
    private var blockedUntil = 0L

    suspend fun latest(includePrerelease: Boolean): UpdateRelease? = withContext(Dispatchers.IO) {
        null
    }

    private fun read(url: String, conditional: Boolean = false): String {
        require(isTrustedUrl(url))
        var current = url
        repeat(6) {
            val connection = URI(current).toURL().openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (conditional) etag?.let { connection.setRequestProperty("If-None-Match", it) }
            try {
                when (connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        current = URI(current).resolve(connection.getHeaderField("Location")).toString()
                        require(isTrustedUrl(current))
                    }
                    304 -> return cachedBody ?: throw UpdateException(UpdateFailure.METADATA)
                    403, 429 -> {
                        val retry = connection.getHeaderField("Retry-After")?.toLongOrNull()?.times(1000)?.plus(System.currentTimeMillis())
                        val reset = connection.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()?.times(1000)
                        blockedUntil = maxOf(retry ?: 0L, reset ?: 0L, System.currentTimeMillis() + 60_000)
                        throw UpdateException(UpdateFailure.RATE_LIMIT)
                    }
                    200 -> {
                        val body = connection.inputStream.use { input ->
                            val output = ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                total += read
                                if (total > 2 * 1024 * 1024) throw UpdateException(UpdateFailure.METADATA)
                                output.write(buffer, 0, read)
                            }
                            String(output.toByteArray(), Charsets.UTF_8)
                        }
                        if (conditional) { cachedBody = body; etag = connection.getHeaderField("ETag") }
                        return body
                    }
                    else -> throw UpdateException(UpdateFailure.NETWORK)
                }
            } finally { connection.disconnect() }
        }
        throw UpdateException(UpdateFailure.NETWORK)
    }

    companion object {
        private const val RELEASES_URL = ""
        fun isTrustedUrl(value: String): Boolean = false
    }
}
