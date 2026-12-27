package app.mihon.companion.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class MihonApi(
    private val client: OkHttpClient = defaultClient(),
    private val json: Json = defaultJson(),
) {
    fun testConnection(config: ServerConfig): SourcesResponse {
        return withAllSourcesFallback(
            withAll = { sources(config, includeAll = true) },
            withoutAll = { sources(config, includeAll = false) },
        )
    }

    fun search(config: ServerConfig, query: String, limit: Int = ServerConfig.SEARCH_LIMIT): SearchResponse {
        return withAllSourcesFallback(
            withAll = { searchOnce(config, query, limit, includeAll = true) },
            withoutAll = { searchOnce(config, query, limit, includeAll = false) },
        )
    }

    fun library(config: ServerConfig): LibraryResponse {
        return get(config, "/library", LibraryResponse.serializer())
    }

    fun add(config: ServerConfig, items: List<MangaDto>): AddSummary {
        if (items.isEmpty()) {
            return AddSummary(0, 0, 0, emptyList())
        }
        val results = mutableListOf<AddResultDto>()
        items.chunked(ServerConfig.MAX_ADD_ITEMS).forEach { chunk ->
            results += addChunk(config, chunk).results
        }
        return summarizeAddResults(results)
    }

    private fun sources(config: ServerConfig, includeAll: Boolean): SourcesResponse {
        return get(config, "/sources", SourcesResponse.serializer(), includeAll = includeAll)
    }

    private fun searchOnce(
        config: ServerConfig,
        query: String,
        limit: Int,
        includeAll: Boolean,
    ): SearchResponse {
        val url = config.baseUrl.toHttpUrl().newBuilder()
            .addPathSegment("search")
            .addQueryParameter("q", query)
            .addQueryParameter("limit", limit.coerceIn(1, 100).toString())
            .apply { if (includeAll) addQueryParameter(ALL_SOURCES_PARAM, "true") }
            .build()
        return execute(config, Request.Builder().url(url).get().build(), SearchResponse.serializer())
    }

    private fun <T> withAllSourcesFallback(withAll: () -> T, withoutAll: () -> T): T {
        return try {
            withAll()
        } catch (e: ServerHttpException) {
            if (isUnsupportedAllSources(e)) withoutAll() else throw e
        }
    }

    private fun isUnsupportedAllSources(error: ServerHttpException): Boolean {
        return error.status == 400 || error.status == 404 || error.status == 422
    }

    private fun addChunk(config: ServerConfig, items: List<MangaDto>): AddResponse {
        val payload = AddBulkRequest(
            items = items.map {
                AddItemRequest(
                    source = it.source,
                    url = it.url,
                    title = it.title,
                    cover = it.cover,
                )
            },
        )
        val body = json.encodeToString(payload)
        return try {
            post(config, "/library/add-bulk", body, AddResponse.serializer())
        } catch (e: ServerHttpException) {
            if (e.status == 404) {
                post(config, "/library/add", body, AddResponse.serializer())
            } else {
                throw e
            }
        }
    }

    private fun <T> get(
        config: ServerConfig,
        path: String,
        serializer: kotlinx.serialization.KSerializer<T>,
        includeAll: Boolean = false,
    ): T {
        val url = config.baseUrl.toHttpUrl().newBuilder()
            .addPathSegments(path.trimStart('/'))
            .apply { if (includeAll) addQueryParameter(ALL_SOURCES_PARAM, "true") }
            .build()
        return execute(config, Request.Builder().url(url).get().build(), serializer)
    }

    private fun <T> post(
        config: ServerConfig,
        path: String,
        body: String,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): T {
        val url = config.baseUrl.toHttpUrl().newBuilder()
            .addPathSegments(path.trimStart('/'))
            .build()
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(JSON_MEDIA))
            .build()
        return execute(config, request, serializer)
    }

    private fun <T> execute(
        config: ServerConfig,
        request: Request,
        serializer: kotlinx.serialization.KSerializer<T>,
    ): T {
        val authed = authorize(request, config.token)
        val response = try {
            client.newCall(authed).execute()
        } catch (e: ConnectException) {
            throw UnreachableException(e)
        } catch (e: SocketTimeoutException) {
            throw UnreachableException(e)
        } catch (e: UnknownHostException) {
            throw UnreachableException(e)
        } catch (e: IOException) {
            throw UnreachableException(e)
        }

        response.use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code == 401) {
                throw UnauthorizedException()
            }
            if (!resp.isSuccessful) {
                val message = parseError(text) ?: "Mihon Suite returned HTTP ${resp.code}"
                throw ServerHttpException(resp.code, message)
            }
            return try {
                json.decodeFromString(serializer, text)
            } catch (e: Exception) {
                throw ServerHttpException(resp.code, "Could not read the Mihon Suite response")
            }
        }
    }

    private fun authorize(request: Request, token: String): Request {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return request
        return request.newBuilder()
            .header("Authorization", "Bearer $trimmed")
            .header("X-Auth-Token", trimmed)
            .build()
    }

    private fun parseError(body: String): String? {
        if (body.isBlank()) return null
        return try {
            json.decodeFromString(ErrorResponse.serializer(), body).error
        } catch (_: Exception) {
            body.take(180)
        }
    }

    companion object {
        private const val ALL_SOURCES_PARAM = "all"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun defaultJson(): Json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(150, TimeUnit.SECONDS)
            .build()
    }
}

class UnreachableException(cause: Throwable? = null) : Exception(
    "Turn on Local control server in Mihon Suite settings",
    cause,
)

class UnauthorizedException : Exception("The token does not match Mihon Suite. Check Settings.")

class ServerHttpException(
    val status: Int,
    override val message: String,
) : Exception(message)
