package soia.file.domain.service.file

import org.springframework.http.codec.multipart.FilePart
import org.springframework.stereotype.Service
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import soia.file.domain.util.StoragePathResolver
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.*

@Service
class FileUploadServiceImpl(
    private val storagePathResolver: StoragePathResolver,
) :
    FileUploadService {

    /**
     * 같은 디렉터리의 임시 파일에 모두 쓴 뒤 원자적으로 교체합니다.
     * 업로드 도중의 조회나 업로드 실패로 불완전한 파일이 노출되지 않습니다.
     */
    override fun upload(path: String, filePart: FilePart): Mono<Void> =
        Mono.usingWhen(
            blocking {
                val destination = storagePathResolver.resolve(path, filePart.filename())
                prepareTemporaryPath(destination)
            },
            { upload ->
                filePart.transferTo(upload.temporary)
                    .then(blocking {
                        Files.move(
                            upload.temporary,
                            upload.destination,
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    })
            },
            { upload ->
                blocking { Files.deleteIfExists(upload.temporary) }
            },
        )
            .then()

    private fun prepareTemporaryPath(destination: Path): PendingUpload {
        Files.createDirectories(destination.parent)
        return PendingUpload(destination.resolveSibling(".upload-${UUID.randomUUID()}.tmp"), destination)
    }

    private fun <T : Any> blocking(block: () -> T): Mono<T> =
        Mono.fromCallable(block).subscribeOn(Schedulers.boundedElastic())

    private data class PendingUpload(
        val temporary: Path,
        val destination: Path,
    )

}
