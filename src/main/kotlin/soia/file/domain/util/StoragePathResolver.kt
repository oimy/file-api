package soia.file.domain.util

import org.springframework.stereotype.Component
import soia.file.domain.exception.InvalidFilenameException
import java.nio.file.InvalidPathException
import java.nio.file.Path

@Component
class StoragePathResolver(
    private val storageLocation: Path,
) {

    /**
     * 저장소 하위의 [directory] 안에 있는 [filename] 경로를 반환합니다.
     * [directory] 밖을 가리키거나 파일명으로 쓸 수 없는 값이면 [soia.file.domain.exception.InvalidFilenameException]을 던집니다.
     */
    fun resolve(directory: String, filename: String): Path {
        val directoryPath = storageLocation.resolve(directory.trimStart('/')).normalize()
        val filePath = try {
            directoryPath.resolve(filename).normalize()
        } catch (e: InvalidPathException) {
            throw InvalidFilenameException(e)
        }

        if (filePath == directoryPath || !filePath.startsWith(directoryPath)) {
            throw InvalidFilenameException()
        }
        return filePath
    }

}