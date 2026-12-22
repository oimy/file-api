package soia.file.app.util

import org.springframework.http.MediaType

class MediaTypeResolver {

    companion object {
        fun resolve(filename: String): MediaType {
            val extension = filename.substringAfterLast('.', "").lowercase()

            return when (extension) {
                "png"         -> MediaType.IMAGE_PNG
                "gif"         -> MediaType.IMAGE_GIF
                "webp"        -> MediaType.parseMediaType("image/webp")
                "jpeg", "jpg" -> MediaType.IMAGE_JPEG
                "pdf"         -> MediaType.APPLICATION_PDF
                else          -> MediaType.APPLICATION_OCTET_STREAM
            }
        }
    }

}