package soia.file.app.controller

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.HttpHeaders
import org.springframework.http.client.MultipartBodyBuilder
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.reactive.server.StatusAssertions
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.web.reactive.function.BodyInserters
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

@ActiveProfiles("local")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class VideoControllerTests(
    @param:LocalServerPort private val port: Int,
) {

    companion object {
        private const val MB = 1024 * 1024
        private const val SERVER_UPLOAD_KEY = "test-upload-key"
        private const val CLIENT_UPLOAD_KEY = "Bearer $SERVER_UPLOAD_KEY"

        @TempDir
        @JvmStatic
        lateinit var storage: Path

        @DynamicPropertySource
        @JvmStatic
        fun storageProperties(registry: DynamicPropertyRegistry) {
            registry.add("storage.root-path") { storage.toString() }
            registry.add("upload.key") { SERVER_UPLOAD_KEY }
        }
    }

    private val videos: Path get() = storage.resolve("videos")

    private val client: WebTestClient by lazy {
        WebTestClient.bindToServer()
            .baseUrl("http://localhost:$port")
            .responseTimeout(Duration.ofSeconds(30))
            .codecs { it.defaultCodecs().maxInMemorySize(16 * MB) }
            .build()
    }

    @BeforeEach
    fun cleanStorage() {
        storage.toFile().listFiles()?.forEach { it.deleteRecursively() }
        Files.createDirectories(videos)
    }

    @Test
    fun `upload and download video`() {
        val content = byteArrayOf(1, 2, 3, 4, 5)
        val filename = "test.mp4"

        upload(filename, content).isCreated

        get(filename).expectStatus().isOk
            .expectHeader().contentType("video/mp4")
            .expectHeader().contentLength(content.size.toLong())
            .expectBody().consumeWith { assertContentEquals(content, it.responseBody) }
    }

    @Test
    fun `missing video returns 404`() {
        get("none.mp4").expectStatus().isNotFound
    }

    @Test
    fun `range request returns only the requested part`() {
        Files.write(videos.resolve("a.mp4"), ByteArray(200_000) { (it % 251).toByte() })

        client.get().uri("/videos/a.mp4").header(HttpHeaders.RANGE, "bytes=150000-150099").exchange()
            .expectStatus().isEqualTo(206)
            .expectHeader().contentType("video/mp4")
            .expectHeader().valueEquals(HttpHeaders.CONTENT_RANGE, "bytes 150000-150099/200000")
            .expectBody().consumeWith {
                assertContentEquals(ByteArray(100) { i -> ((i + 150_000) % 251).toByte() }, it.responseBody)
            }
    }

    @Test
    fun `upload without a valid key returns 401 and writes nothing`() {
        listOf(null, "Bearer invalid-token", SERVER_UPLOAD_KEY).forEach { authorization ->
            upload("a.mp4", byteArrayOf(1), authorization).isUnauthorized
        }

        assertEquals(emptyList(), videos.toFile().list()?.toList())
    }

    private fun get(encodedFilename: String): WebTestClient.ResponseSpec =
        client.get().uri(URI.create("http://localhost:$port/videos/$encodedFilename")).exchange()

    private fun upload(
        filename: String,
        content: ByteArray,
        authorization: String? = CLIENT_UPLOAD_KEY,
    ): StatusAssertions {
        val body = MultipartBodyBuilder().apply {
            part("file", ByteArrayResource(content)).filename(filename)
        }.build()

        return client.post().uri("/videos")
            .headers { headers -> authorization?.let { headers.set(HttpHeaders.AUTHORIZATION, it) } }
            .body(BodyInserters.fromMultipartData(body))
            .exchange()
            .expectStatus()
    }
}
