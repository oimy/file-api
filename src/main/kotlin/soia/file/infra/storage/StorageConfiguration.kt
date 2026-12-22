package soia.file.infra.storage

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.nio.file.Path
import java.nio.file.Paths

@Configuration
@EnableConfigurationProperties(StorageProperties::class)
class StorageConfiguration {

    @Bean
    fun storageLocation(storageProperties: StorageProperties): Path {
        return Paths.get(storageProperties.rootPath)
            .toAbsolutePath()
            .normalize()
    }

}