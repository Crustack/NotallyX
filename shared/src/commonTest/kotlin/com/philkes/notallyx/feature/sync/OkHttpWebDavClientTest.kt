package com.philkes.notallyx.feature.sync

import com.philkes.notallyx.feature.sync.webdav.OkHttpWebDavClient
import com.philkes.notallyx.feature.sync.webdav.PutResult
import com.philkes.notallyx.feature.sync.webdav.WebDavCredentials
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OkHttpWebDavClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpWebDavClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = OkHttpWebDavClient()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun creds(allowInsecureHttp: Boolean = true) =
        WebDavCredentials(
            serverUrl = server.url("/dav").toString().trimEnd('/'),
            remoteBasePath = "/NotallyX",
            username = "alice",
            password = "secret",
            allowInsecureHttp = allowInsecureHttp,
        )

    @Test
    fun httpUrlRejectedUnlessExplicitlyAllowed() = runTest {
        val result = client.listResources(creds(allowInsecureHttp = false), "notes")
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as SyncException).error
        assertEquals(SyncError.InsecureHttpNotAllowed, err)
    }

    @Test
    fun pathTraversalRejected() = runTest {
        val result =
            client.get(
                creds().copy(remoteBasePath = "/NotallyX/../escape"),
                "manifest.json",
            )
        assertTrue(result.isFailure)
        val err = (result.exceptionOrNull() as SyncException).error
        assertEquals(SyncError.InvalidUrl, err)
    }

    @Test
    fun listResources_parsesMultiStatusPropfindResponse() = runTest {
        val xml =
            """
            <?xml version="1.0" encoding="utf-8"?>
            <d:multistatus xmlns:d="DAV:">
              <d:response>
                <d:href>/dav/NotallyX/notes/</d:href>
                <d:propstat>
                  <d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop>
                  <d:status>HTTP/1.1 200 OK</d:status>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/dav/NotallyX/notes/uuid-1.json</d:href>
                <d:propstat>
                  <d:prop>
                    <d:getetag>"abc-123"</d:getetag>
                    <d:getlastmodified>Thu, 10 Dec 2026 12:00:00 GMT</d:getlastmodified>
                    <d:resourcetype/>
                  </d:prop>
                  <d:status>HTTP/1.1 200 OK</d:status>
                </d:propstat>
              </d:response>
            </d:multistatus>
            """
                .trimIndent()
        server.enqueue(MockResponse(code = 207, body = xml))

        val resources = client.listResources(creds(), "notes").getOrThrow()
        assertEquals(1, resources.size)
        assertEquals("uuid-1.json", resources[0].name)
        assertEquals("\"abc-123\"", resources[0].etag)
        assertTrue(!resources[0].isCollection)

        val recorded = server.takeRequest()
        assertEquals("PROPFIND", recorded.method)
        assertEquals("1", recorded.headers["Depth"])
        assertTrue(recorded.headers["Authorization"]!!.startsWith("Basic "))
    }

    @Test
    fun putWithIfMatch_returnsSuccessOrPreconditionFailed() = runTest {
        server.enqueue(MockResponse.Builder().code(201).addHeader("ETag", "\"etag-2\"").build())
        server.enqueue(MockResponse(code = 412))

        val ok =
            client
                .put(
                    creds(),
                    "notes/u1.json",
                    """{"ok":true}""".encodeToByteArray(),
                    ifMatch = "\"etag-1\"",
                )
                .getOrThrow()
        assertEquals(PutResult.Success("\"etag-2\""), ok)

        val conflict =
            client
                .put(
                    creds(),
                    "notes/u1.json",
                    """{"ok":false}""".encodeToByteArray(),
                    ifMatch = "\"etag-1\"",
                )
                .getOrThrow()
        assertEquals(PutResult.PreconditionFailed, conflict)
    }

    @Test
    fun get_returnsNullOn304AndMaps401ToAuthenticationFailed() = runTest {
        server.enqueue(MockResponse(code = 304))
        server.enqueue(MockResponse(code = 401))

        assertNull(client.get(creds(), "labels.json", ifNoneMatch = "\"e1\"").getOrThrow())

        val authFailure = client.get(creds(), "manifest.json")
        assertTrue(authFailure.isFailure)
        assertEquals(
            SyncError.AuthenticationFailed,
            (authFailure.exceptionOrNull() as SyncException).error,
        )
    }
}
