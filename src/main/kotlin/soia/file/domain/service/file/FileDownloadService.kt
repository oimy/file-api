package soia.file.domain.service.file

import reactor.core.publisher.Mono
import java.io.File

interface FileDownloadService {

    fun download(path: String): File?

}