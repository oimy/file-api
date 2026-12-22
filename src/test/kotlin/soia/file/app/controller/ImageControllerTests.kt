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
import kotlin.test.assertNotEquals

/** 실제 업로드 제한 설정까지 검증하기 위해 local 프로필로 실행합니다. */
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImageControllerTests(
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

    private val images: Path get() = storage.resolve("images")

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
        Files.createDirectories(images)
    }

    @Test
    fun `download returns the file with caching headers`() {
        Files.write(images.resolve("a.png"), byteArrayOf(1, 2, 3))

        get("a.png").expectStatus().isOk
            .expectHeader().contentType("image/png")
            .expectHeader().contentLength(3)
            .expectHeader().exists(HttpHeaders.ETAG)
            .expectHeader().exists(HttpHeaders.LAST_MODIFIED)
            .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "max-age=60, public")
            .expectBody().consumeWith { assertContentEquals(byteArrayOf(1, 2, 3), it.responseBody) }
    }

    @Test
    fun `matching ETag returns 304 that keeps Cache-Control`() {
        Files.write(images.resolve("a.png"), byteArrayOf(1, 2, 3))
        val etag = etagOf("a.png")

        client.get().uri("/images/a.png").header(HttpHeaders.IF_NONE_MATCH, etag).exchange()
            .expectStatus().isNotModified
            .expectHeader().valueEquals(HttpHeaders.ETAG, etag)
            .expectHeader().exists(HttpHeaders.CACHE_CONTROL)
            .expectBody().isEmpty
    }

    @Test
    fun `revalidation after an overwrite returns the new content`() {
        upload("a.png", byteArrayOf(1, 2, 3)).isCreated
        val before = etagOf("a.png")
        upload("a.png", byteArrayOf(4, 5, 6)).isCreated

        assertNotEquals(before, etagOf("a.png"))
        client.get().uri("/images/a.png").header(HttpHeaders.IF_NONE_MATCH, before).exchange()
            .expectStatus().isOk
            .expectBody().consumeWith { assertContentEquals(byteArrayOf(4, 5, 6), it.responseBody) }
    }

    @Test
    fun `single and multiple ranges are served`() {
        Files.write(images.resolve("a.png"), ByteArray(100) { it.toByte() })

        client.get().uri("/images/a.png").header(HttpHeaders.RANGE, "bytes=10-19").exchange()
            .expectStatus().isEqualTo(206)
            .expectBody().consumeWith { assertContentEquals(ByteArray(10) { i -> (i + 10).toByte() }, it.responseBody) }
        client.get().uri("/images/a.png").header(HttpHeaders.RANGE, "bytes=0-9,20-29").exchange()
            .expectStatus().isEqualTo(206)
            .expectHeader().valueMatches(HttpHeaders.CONTENT_TYPE, "multipart/byteranges.*")
            .expectBody().returnResult()
    }

    @Test
    fun `HEAD returns headers without a body`() {
        Files.write(images.resolve("a.svg"), ByteArray(100))

        client.head().uri("/images/a.svg").exchange()
            .expectStatus().isOk
            .expectHeader().contentType("image/svg+xml")
            .expectHeader().contentLength(100)
            .expectBody().isEmpty
    }

    @Test
    fun `unsatisfiable range returns 416`() {
        Files.write(images.resolve("a.png"), ByteArray(100))

        client.get().uri("/images/a.png").header(HttpHeaders.RANGE, "bytes=500-600").exchange()
            .expectStatus().isEqualTo(416)
    }

    @Test
    fun `missing files return 404`() {
        Files.write(images.resolve("a.png"), byteArrayOf(1))

        get("none.png").expectStatus().isNotFound
        get("a.png%2Fchild").expectStatus().isNotFound
        get("x".repeat(300)).expectStatus().isNotFound
    }

    @Test
    fun `download outside the image directory returns 400`() {
        Files.write(storage.resolve("secret.txt"), byteArrayOf(1))

        get("..%2F..%2Fetc%2Fpasswd").expectStatus().isBadRequest
        get("..%2Fsecret.txt").expectStatus().isBadRequest
        get("a%00.png").expectStatus().isBadRequest
    }

    @Test
    fun `upload with an unusable filename returns 400 and writes nothing`() {
        listOf("../../evil.txt", "../escaped.txt", ".", "").forEach {
            upload(it, byteArrayOf(1)).isBadRequest
        }

        assertEquals(listOf("images"), storage.toFile().list()?.toList())
        assertEquals(emptyList(), storedFiles())
    }

    @Test
    fun `non-ASCII filename is encoded in Content-Disposition`() {
        upload("한글.png", byteArrayOf(1)).isCreated

        get("%ED%95%9C%EA%B8%80.png").expectStatus().isOk
            .expectHeader().valueMatches(HttpHeaders.CONTENT_DISPOSITION, ".*filename\\*=UTF-8''%ED%95%9C%EA%B8%80\\.png.*")
    }

    @Test
    fun `upload larger than the 1MB framework default succeeds and leaves no temporary file`() {
        val content = ByteArray(5 * MB) { (it % 251).toByte() }

        upload("large.png", content).isCreated

        assertContentEquals(content, Files.readAllBytes(images.resolve("large.png")))
        assertEquals(listOf("large.png"), storedFiles())
    }

    @Test
    fun `upload over the configured limit returns 413`() {
        upload("huge.png", ByteArray(51 * MB)).isEqualTo(413)

        assertEquals(emptyList(), storedFiles())
    }

    @Test
    fun `missing file part returns 400`() {
        val body = MultipartBodyBuilder().apply { part("other", "value") }.build()

        client.post().uri("/images").header(HttpHeaders.AUTHORIZATION, CLIENT_UPLOAD_KEY).body(BodyInserters.fromMultipartData(body)).exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `file part sent as a plain form field returns 400`() {
        val body = MultipartBodyBuilder().apply { part("file", "value") }.build()

        client.post().uri("/images").header(HttpHeaders.AUTHORIZATION, CLIENT_UPLOAD_KEY).body(BodyInserters.fromMultipartData(body)).exchange()
            .expectStatus().isBadRequest
    }

    @Test
    fun `upload without the exact key returns 401 and writes nothing`() {
        val body = MultipartBodyBuilder().apply {
            part("file", ByteArrayResource(byteArrayOf(1))).filename("a.png")
        }.build()

        listOf(null, "", "wrong", CLIENT_UPLOAD_KEY.dropLast(1), "$CLIENT_UPLOAD_KEY-more").forEach { key ->
            client.post().uri("/images")
                .headers { headers -> key?.let { headers.set(HttpHeaders.AUTHORIZATION, it) } }
                .body(BodyInserters.fromMultipartData(body)).exchange()
                .expectStatus().isUnauthorized
        }

        assertEquals(emptyList(), storedFiles())
    }

    private fun get(encodedFilename: String): WebTestClient.ResponseSpec =
        client.get().uri(URI.create("http://localhost:$port/images/$encodedFilename")).exchange()

    private fun etagOf(filename: String): String =
        get(filename).expectBody().returnResult().responseHeaders.eTag!!

    private fun upload(filename: String, content: ByteArray): StatusAssertions {
        val body = MultipartBodyBuilder().apply {
            part("file", ByteArrayResource(content)).filename(filename)
        }.build()

        return client.post().uri("/images").header(HttpHeaders.AUTHORIZATION, CLIENT_UPLOAD_KEY).body(BodyInserters.fromMultipartData(body)).exchange().expectStatus()
    }

    private fun storedFiles(): List<String> = images.toFile().list().orEmpty().sorted()

}
