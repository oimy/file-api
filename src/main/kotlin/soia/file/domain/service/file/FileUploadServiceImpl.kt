package soia.file.domain.service.file

import org.springframework.http.codec.multipart.FilePart
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import java.nio.file.Files
import java.nio.file.Path

@Service
class FileUploadServiceImpl(
    private val storageLocation: Path,
) :
    FileUploadService {

    override fun upload(path: String, filePart: FilePart): Mono<Void> {
        val destinationPath: Path = storageLocation
            .resolve("${path.trimStart('/')}/${filePart.filename()}")
            .normalize()

        require(destinationPath.startsWith(storageLocation)) { "detected directory traversal" }

        return Mono.fromCallable {
            val parentDir = destinationPath.parent
            if (parentDir != null && Files.notExists(parentDir)) {
                Files.createDirectories(parentDir)
            }
        }
            .subscribeOn(Schedulers.boundedElastic())
            .then(filePart.transferTo(destinationPath))
    }

}