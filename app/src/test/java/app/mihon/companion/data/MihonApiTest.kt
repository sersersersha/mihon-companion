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

        assertEquals("/search?q=X-Men&limit=50", recorded.path)
        assertEquals(1, response.results.size)
        assertEquals("X-Men", response.results.first().title)
        assertEquals("Demo", response.results.first().sourceName)
    }

    @Test
    fun tokenIsSentAsBearerAndHeader() {
        server.enqueue(MockResponse().setBody("""{"sources":[]}"""))
        api.testConnection(config(token = "secret-token"))
        val recorded = server.takeRequest()
        assertEquals("Bearer secret-token", recorded.getHeader("Authorization"))
        assertEquals("secret-token", recorded.getHeader("X-Auth-Token"))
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
