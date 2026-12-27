package app.mihon.companion.data

import kotlinx.serialization.Serializable

@Serializable
data class SourceDto(
    val id: Long,
    val name: String,
    val lang: String = "",
)

@Serializable
data class SourcesResponse(
    val sources: List<SourceDto> = emptyList(),
)

@Serializable
data class MangaDto(
    val title: String,
    val source: Long,
    val sourceName: String,
    val url: String,
    val cover: String? = null,
    val inLibrary: Boolean = false,
) {
    val key: String get() = "$source|$url"
}

@Serializable
data class SearchResponse(
    val results: List<MangaDto> = emptyList(),
)

@Serializable
data class LibraryResponse(
    val items: List<MangaDto> = emptyList(),
)

@Serializable
data class AddItemRequest(
    val source: Long,
    val url: String,
    val title: String? = null,
    val cover: String? = null,
)

@Serializable
data class AddBulkRequest(
    val items: List<AddItemRequest>,
)

@Serializable
data class AddResultDto(
    val source: Long,
    val url: String,
    val success: Boolean,
    val id: Long? = null,
    val title: String? = null,
    val alreadyInLibrary: Boolean = false,
    val error: String? = null,
)

@Serializable
data class AddResponse(
    val results: List<AddResultDto> = emptyList(),
)

@Serializable
data class ErrorResponse(
    val error: String? = null,
)

data class ServerConfig(
    val port: Int = DEFAULT_PORT,
    val token: String = "",
) {
    val baseUrl: String get() = "http://127.0.0.1:$port"

    companion object {
        const val DEFAULT_PORT = 8080
        const val MAX_ADD_ITEMS = 50
        const val SEARCH_LIMIT = 50
    }
}

data class AddSummary(
    val added: Int,
    val alreadyInLibrary: Int,
    val failed: Int,
    val results: List<AddResultDto>,
) {
    val message: String
        get() = buildString {
            append("Added $added")
            if (alreadyInLibrary > 0) append(", already in library $alreadyInLibrary")
            if (failed > 0) append(", failed $failed")
            append('.')
        }
}

fun summarizeAddResults(results: List<AddResultDto>): AddSummary {
    val added = results.count { it.success && !it.alreadyInLibrary }
    val already = results.count { it.success && it.alreadyInLibrary }
    val failed = results.count { !it.success }
    return AddSummary(added, already, failed, results)
}
