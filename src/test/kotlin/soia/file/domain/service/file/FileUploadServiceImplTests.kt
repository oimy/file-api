package soia.file.domain.service.file

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import org.springframework.http.HttpHeaders
import org.springframework.http.codec.multipart.FilePart
import org.springframework.core.io.buffer.DataBuffer
import reactor.core.publisher.Flux
import reactor.core.publisher.Mono
import soia.file.domain.util.StoragePathResolver
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.test.assertEquals

class FileUploadServiceImplTests {

    @TempDir
    lateinit var storage: Path

    private lateinit var service: FileUploadServiceImpl

    private val existing: Path get() = storage.resolve("images/a.png")

    @BeforeEach
    fun setUp() {
        service = FileUploadServiceImpl(StoragePathResolver(storage))
        Files.createDirectories(existing.parent)
        Files.writeString(existing, "old")
    }

    @Test
    fun `existing file stays intact until the upload has been written completely`() {
        val upload = service.upload("images", filePart { target ->
            Files.writeString(target, "partial")
            assertEquals("old", Files.readString(existing))
            Files.writeString(target, "new")
        })

        upload.block(Duration.ofSeconds(5))

        assertEquals("new", Files.readString(existing))
        assertEquals(listOf("a.png"), storedFiles())
    }

    @Test
    fun `failed upload keeps the existing file and removes the temporary file`() {
        val upload = service.upload("images", filePart { target ->
            Files.writeString(target, "partial")
            error("connection lost")
        })

        assertThrows<IllegalStateException> { upload.block(Duration.ofSeconds(5)) }

        assertEquals("old", Files.readString(existing))
        assertEquals(listOf("a.png"), storedFiles())
    }

    private fun storedFiles(): List<String> = existing.parent.toFile().list().orEmpty().sorted()

    private fun filePart(write: (Path) -> Unit): FilePart = object : FilePart {
        override fun name() = "file"
        override fun filename() = "a.png"
        override fun headers() = HttpHeaders()
        override fun content(): Flux<DataBuffer> = Flux.empty()
        override fun transferTo(dest: Path): Mono<Void> = Mono.fromRunnable { write(dest) }
    }

}
