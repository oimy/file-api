package soia.file.domain.service.file

import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import soia.file.domain.service.file.values.StoredFile
import soia.file.domain.util.StoragePathResolver
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.TimeUnit

@Service
class FileDownloadServiceImpl(
    private val storagePathResolver: StoragePathResolver,
) :
    FileDownloadService {

    override fun open(directory: String, filename: String): Mono<StoredFile> =
        Mono.fromCallable { openFile(storagePathResolver.resolve(directory, filename)) }
            .subscribeOn(Schedulers.boundedElastic())

    private fun openFile(path: Path): StoredFile? {
        if (!Files.isRegularFile(path)) {
            return null
        }

        return try {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java)
            val lastModified = attributes.lastModifiedTime()
            val etag = "\"${attributes.size()}-${lastModified.to(TimeUnit.NANOSECONDS)}\""
            val channel = FileChannel.open(path, StandardOpenOption.READ)

            StoredFile(name = path.fileName.toString(), etag = etag, lastModified = lastModified, channel = channel)
        } catch (_: NoSuchFileException) {
            null
        }
    }

}
