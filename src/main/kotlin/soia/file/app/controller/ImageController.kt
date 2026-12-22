package soia.file.app.controller

import org.springframework.core.io.FileSystemResource
import org.springframework.core.io.Resource
import org.springframework.http.*
import org.springframework.http.codec.multipart.FilePart
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import soia.file.app.util.MediaTypeResolver
import soia.file.domain.service.file.FileDownloadService
import soia.file.domain.service.file.FileUploadService
import java.time.Duration
import java.time.Instant

@RestController
@RequestMapping("/images")
class ImageController(
    private val fileUploadService: FileUploadService,
    private val fileDownloadService: FileDownloadService,
) {

    companion object {
        private const val DIRECTORY_PATH = "images"
    }

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadFile(@RequestPart("file") filePart: FilePart): Mono<ResponseEntity<Void>> =
        fileUploadService.upload(DIRECTORY_PATH, filePart)
            .then(Mono.just(ResponseEntity.status(HttpStatus.CREATED).build()))

    @GetMapping("/{filename:.+}")
    fun downloadFile(
        @PathVariable filename: String,
        exchange: ServerWebExchange,
    ): Mono<ResponseEntity<Resource>> {
        return fileDownloadService.download("$DIRECTORY_PATH/$filename")
            ?.let { file ->
                val lastModifiedInstant = Instant.ofEpochMilli(file.lastModified())
                if (exchange.checkNotModified(lastModifiedInstant)) {
                    return Mono.empty()
                }

                val resource: Resource = FileSystemResource(file)
                val mediaType = MediaTypeResolver.resolve(file.name)

                val cacheControl = CacheControl.maxAge(Duration.ofDays(365))
                    .cachePublic()
                    .immutable()

                val response = ResponseEntity.ok()
                    .contentType(mediaType)
                    .cacheControl(cacheControl)
                    .lastModified(lastModifiedInstant)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"${file.name}\"")
                    .body(resource)

                Mono.just(response)
            }
            ?: Mono.just(ResponseEntity.notFound().build())
    }

}