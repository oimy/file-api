package soia.file.app.security

import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties(prefix = "upload")
class UploadProperties(
    @field:NotBlank
    val key: String,
)
