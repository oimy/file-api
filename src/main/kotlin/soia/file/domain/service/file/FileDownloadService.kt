package soia.file.domain.service.file

import reactor.core.publisher.Mono
import soia.file.domain.service.file.values.StoredFile

interface FileDownloadService {

    /** 파일을 열어 반환합니다. 닫는 것은 호출자의 책임이며, 파일이 없으면 빈 [Mono]를 반환합니다. */
    fun open(directory: String, filename: String): Mono<StoredFile>

}
