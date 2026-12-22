package soia.file.domain.service.file.values

import java.io.Closeable
import java.nio.channels.FileChannel
import java.nio.file.attribute.FileTime

/**
 * 열린 상태의 저장 파일입니다. 조회 중에 같은 이름의 파일이 교체되어도
 * [size]와 [channel]은 처음 연 파일을 그대로 가리킵니다. 사용 후 반드시 닫아야 합니다.
 */
class StoredFile(
    val name: String,
    val etag: String,
    val lastModified: FileTime,
    val channel: FileChannel,
) : Closeable {

    val size: Long = channel.size()

    override fun close() = channel.close()

}