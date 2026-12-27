package app.mihon.companion.data

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MihonApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: MihonApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = MihonApi()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun searchSendsQueryAndReadsResults() {
        server.enqueue(
            MockResponse().setBody(
                """
                {"results":[{"title":"X-Men","source":7,"sourceName":"Demo","url":"/x","cover":"https://example.test/x.jpg","inLibrary":false}]}
                """.trimIndent(),
            ),
        )

        val response = api.search(config(), "X-Men")
        val recorded = server.takeRequest()

        assertEquals("/search?q=X-Men&limit=50&all=true", recorded.path)
        assertEquals(1, response.results.size)
        assertEquals("X-Men", response.results.first().title)
        assertEquals("Demo", response.results.first().sourceName)
    }

    @Test
    fun sourcesRequestsEveryInstalledSource() {
        server.enqueue(
            MockResponse().setBody(
                """
                {"sources":[{"id":7,"name":"Demo","lang":"en"},{"id":8,"name":"Comics","lang":"en"}]}
                """.trimIndent(),
            ),
        )

        val response = api.testConnection(config())
        val recorded = server.takeRequest()

        assertEquals("/sources?all=true", recorded.path)
        assertEquals(2, response.sources.size)
        assertEquals("Comics", response.sources[1].name)
    }

    @Test
    fun tokenIsSentAsBearerAndHeader() {
        server.enqueue(MockResponse().setBody("""{"sources":[]}"""))
        api.testConnection(config(token = "secret-token"))
        val recorded = server.takeRequest()
        assertEquals("/sources?all=true", recorded.path)
        assertEquals("Bearer secret-token", recorded.getHeader("Authorization"))
        assertEquals("secret-token", recorded.getHeader("X-Auth-Token"))
    }

    @Test
    fun searchKeepsTokenWhenRequestingAllSources() {
        server.enqueue(MockResponse().setBody("""{"results":[]}"""))
        api.search(config(token = "secret-token"), "Spider-Man")
        val recorded = server.takeRequest()
        assertEquals("/search?q=Spider-Man&limit=50&all=true", recorded.path)
        assertEquals("Bearer secret-token", recorded.getHeader("Authorization"))
        assertEquals("secret-token", recorded.getHeader("X-Auth-Token"))
    }

    @Test
    fun searchFallsBackWhenAllSourcesIsUnsupported() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Unknown query parameter"}"""))
        server.enqueue(
            MockResponse().setBody(
                """
                {"results":[{"title":"Spider-Man","source":7,"sourceName":"Demo","url":"/spider","inLibrary":false}]}
                """.trimIndent(),
            ),
        )

        val response = api.search(config(), "Spider-Man")
        val first = server.takeRequest()
        val second = server.takeRequest()

        assertEquals("/search?q=Spider-Man&limit=50&all=true", first.path)
        assertEquals("/search?q=Spider-Man&limit=50", second.path)
        assertEquals(1, response.results.size)
        assertEquals("Spider-Man", response.results.first().title)
    }

    @Test
    fun sourcesFallBackWhenAllSourcesIsUnsupported() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":"Unknown query parameter"}"""))
        server.enqueue(MockResponse().setBody("""{"sources":[{"id":7,"name":"Demo","lang":"en"}]}"""))

        val response = api.testConnection(config(token = "secret-token"))
        val first = server.takeRequest()
        val second = server.takeRequest()

        assertEquals("/sources?all=true", first.path)
        assertEquals("/sources", second.path)
        assertEquals("Bearer secret-token", first.getHeader("Authorization"))
        assertEquals("Bearer secret-token", second.getHeader("Authorization"))
        assertEquals("secret-token", second.getHeader("X-Auth-Token"))
        assertEquals(1, response.sources.size)
    }

    @Test
    fun searchDoesNotFallBackOnUnauthorized() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Unauthorized"}"""))
        try {
            api.search(config(token = "wrong"), "Spider-Man")
            throw AssertionError("Expected UnauthorizedException")
        } catch (e: UnauthorizedException) {
            assertTrue(e.message!!.contains("token"))
        }
        assertEquals(1, server.requestCount)
    }

    @Test
    fun addBulkPostsSelectedItems() {
        server.enqueue(
            MockResponse().setBody(
                """
                {"results":[{"source":7,"url":"/x","success":true,"title":"X-Men"}]}
                """.trimIndent(),
            ),
        )
        val summary = api.add(
            config(),
            listOf(
                MangaDto(title = "X-Men", source = 7, sourceName = "Demo", url = "/x"),
            ),
        )
        val recorded = server.takeRequest()
        assertEquals("/library/add-bulk", recorded.path)
        assertTrue(recorded.body.readUtf8().contains("\"url\":\"/x\""))
        assertEquals(1, summary.added)
    }

    @Test
    fun unauthorizedBecomesClearError() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Unauthorized"}"""))
        try {
            api.testConnection(config(token = "wrong"))
            throw AssertionError("Expected UnauthorizedException")
        } catch (e: UnauthorizedException) {
            assertTrue(e.message!!.contains("token"))
        }
    }

    @Test
    fun unreachableServerAsksToTurnOnLocalControl() {
        server.shutdown()
        try {
            api.testConnection(config())
            throw AssertionError("Expected UnreachableException")
        } catch (e: UnreachableException) {
            assertEquals("Turn on Local control server in Mihon Suite settings", e.message)
        }
    }

    private fun config(token: String = ""): ServerConfig {
        return ServerConfig(port = server.port, token = token)
    }
}
