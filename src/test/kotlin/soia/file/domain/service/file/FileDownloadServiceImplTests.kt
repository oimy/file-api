package soia.file.domain.service.file

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import soia.file.app.controller.payloads.StoredFileResource
import soia.file.domain.util.StoragePathResolver
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.Duration
import kotlin.test.assertEquals

class FileDownloadServiceImplTests {

    @TempDir
    lateinit var storage: Path

    @Test
    fun `opened file keeps its size and content after being replaced`() {
        val path = storage.resolve("images/a.png")
        Files.createDirectories(path.parent)
        Files.writeString(path, "old content")
        val service = FileDownloadServiceImpl(StoragePathResolver(storage))

        service.open("images", "a.png").block(Duration.ofSeconds(5))!!.use { file ->
            val replacement = Files.writeString(storage.resolve("new"), "new")
            Files.move(replacement, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)

            val resource = StoredFileResource(file)
            assertEquals(11, resource.contentLength())
            // 다중 Range 처리처럼 여러 번 읽어도 같은 내용이어야 합니다.
            repeat(2) { assertEquals("old content", resource.inputStream.reader().readText()) }
        }
    }

}
