package soia.file.app.controller

import org.springframework.core.ResolvableType
import org.springframework.core.io.Resource
import org.springframework.core.io.buffer.DataBufferLimitException
import org.springframework.http.*
import org.springframework.http.codec.ResourceHttpMessageWriter
import org.springframework.http.codec.multipart.FilePart
import org.springframework.http.codec.multipart.Part
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Mono
import reactor.core.scheduler.Schedulers
import soia.file.app.util.MediaTypeResolver
import soia.file.app.controller.payloads.StoredFileResource
import soia.file.domain.exception.InvalidFilenameException
import soia.file.domain.service.file.FileDownloadService
import soia.file.domain.service.file.FileUploadService
import soia.file.domain.service.file.values.StoredFile
import java.nio.charset.StandardCharsets
import java.time.Duration

@RestController
@RequestMapping("/videos")
class VideoController(
    private val fileUploadService: FileUploadService,
    private val fileDownloadService: FileDownloadService,
) {

    companion object {
        private const val DIRECTORY_PATH = "videos"

        private val CACHE_MAX_AGE = Duration.ofMinutes(1)
        private val RESOURCE_TYPE = ResolvableType.forClass(Resource::class.java)
        private const val READ_BUFFER_SIZE = 64 * 1024
    }

    private val resourceWriter = ResourceHttpMessageWriter(READ_BUFFER_SIZE)

    @PostMapping(consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadFile(@RequestPart("file") part: Part): Mono<ResponseEntity<Void>> {
        val filePart = part as? FilePart
            ?: return Mono.just(ResponseEntity.badRequest().build())

        return fileUploadService.upload(DIRECTORY_PATH, filePart)
            .then(Mono.just(ResponseEntity.status(HttpStatus.CREATED).build()))
    }

    @GetMapping("/{filename:.+}")
    fun downloadFile(@PathVariable filename: String, exchange: ServerWebExchange): Mono<Void> =
        Mono.usingWhen(
            fileDownloadService.open(DIRECTORY_PATH, filename),
            { file -> write(file, exchange).thenReturn(file) },
            { file -> Mono.fromRunnable<Void> { file.close() }.subscribeOn(Schedulers.boundedElastic()) },
        )
            .switchIfEmpty(Mono.defer {
                exchange.response.statusCode = HttpStatus.NOT_FOUND
                exchange.response.setComplete().then(Mono.empty())
            })
            .then()

    private fun write(file: StoredFile, exchange: ServerWebExchange): Mono<Void> {
        val request = exchange.request
        val response = exchange.response
        response.headers.setCacheControl(CacheControl.maxAge(CACHE_MAX_AGE).cachePublic())

        if (exchange.checkNotModified(file.etag, file.lastModified.toInstant())) {
            return response.setComplete()
        }

        response.headers.contentDisposition = ContentDisposition.inline()
            .filename(file.name, StandardCharsets.UTF_8)
            .build()
        val resource = StoredFileResource(file)
        val mediaType = MediaTypeResolver.resolve(file.name)

        if (request.method == HttpMethod.HEAD) {
            return resourceWriter.addDefaultHeaders(response, resource, mediaType, emptyMap())
                .then(Mono.defer { response.setComplete() })
        }

        return resourceWriter.write(Mono.just(resource), null, RESOURCE_TYPE, mediaType, request, response, emptyMap())
    }

    @ExceptionHandler(InvalidFilenameException::class)
    fun handleInvalidFilename(): ResponseEntity<Void> =
        ResponseEntity.badRequest().build()

    @ExceptionHandler(DataBufferLimitException::class)
    fun handleUploadTooLarge(): ResponseEntity<Void> =
        ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).build()

}
