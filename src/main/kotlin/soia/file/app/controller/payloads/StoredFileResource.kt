package soia.file.app.controller.payloads

import org.springframework.core.io.AbstractResource
import soia.file.domain.service.file.values.StoredFile
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ReadableByteChannel

/**
 * 이미 열린 [soia.file.domain.service.file.values.StoredFile]을 읽는 리소스입니다.
 * FileSystemResource는 길이 확인과 전송 때 경로를 각각 다시 열어, 그 사이 파일이 교체되면 응답이 깨집니다.
 */
class StoredFileResource(
    private val file: StoredFile,
) :
    AbstractResource() {

    override fun exists(): Boolean = true

    override fun contentLength(): Long = file.size

    override fun getFilename(): String = file.name

    override fun getDescription(): String = "stored file [${file.name}]"

    override fun getInputStream(): InputStream = Channels.newInputStream(readableChannel())

    override fun readableChannel(): ReadableByteChannel = object : ReadableByteChannel {
        private var position = 0L
        private var open = true

        override fun read(dst: ByteBuffer): Int =
            file.channel.read(dst, position).also { if (it > 0) position += it }

        override fun isOpen(): Boolean = open

        override fun close() {
            open = false
        }
    }

}