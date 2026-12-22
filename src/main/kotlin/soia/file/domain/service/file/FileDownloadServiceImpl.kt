package soia.file.domain.service.file

import org.springframework.stereotype.Service
import java.io.File
import java.nio.file.Path

@Service
class FileDownloadServiceImpl(
    private val storageLocation: Path,
) :
    FileDownloadService {

    override fun download(path: String): File? {
        val filePath: Path = storageLocation.resolve(path).normalize()
        require(filePath.startsWith(storageLocation)) { "detected directory traversal" }

        val file = filePath.toFile()
        if (!file.exists() || !file.isFile) {
            return null
        }

        return file
    }

}