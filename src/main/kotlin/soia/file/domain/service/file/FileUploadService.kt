package soia.file.domain.service.file

import org.springframework.http.codec.multipart.FilePart
import reactor.core.publisher.Mono

interface FileUploadService {

    fun upload(path: String, filePart: FilePart): Mono<Void>

}