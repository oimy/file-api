package soia.file.app.security

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.server.reactive.ServerHttpRequest
import org.springframework.stereotype.Component
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import org.springframework.web.util.pattern.PathPatternParser
import reactor.core.publisher.Mono
import java.security.MessageDigest

/**
 * Authorization 헤더가 업로드 키와 일치하는 업로드 요청만 통과시킵니다.
 * 컨트롤러에 도달하면 이미 본문을 디스크에 받은 뒤이므로, 그 전에 필터에서 거절합니다.
 */
@Component
@EnableConfigurationProperties(UploadProperties::class)
class UploadAuthorizationFilter(
    uploadProperties: UploadProperties,
) :
    WebFilter {

    companion object {
        private val UPLOAD_PATH = PathPatternParser.defaultInstance.parse("/images/**")
    }

    private val serverUploadKey = uploadProperties.key.toByteArray()

    override fun filter(exchange: ServerWebExchange, chain: WebFilterChain): Mono<Void> {
        if (!isUpload(exchange.request) || isAuthorized(exchange.request)) {
            return chain.filter(exchange)
        }

        exchange.response.statusCode = HttpStatus.UNAUTHORIZED
        return exchange.response.setComplete()
    }

    private fun isUpload(request: ServerHttpRequest): Boolean =
        request.method == HttpMethod.POST && UPLOAD_PATH.matches(request.path.pathWithinApplication())

    private fun isAuthorized(request: ServerHttpRequest): Boolean =
        request.headers.getFirst(HttpHeaders.AUTHORIZATION)
            ?.let {
                if (!it.startsWith("Bearer ")) return@let false
                val clientUploadKey = it.removePrefix("Bearer ").toByteArray()
                MessageDigest.isEqual(clientUploadKey, serverUploadKey)
            }
            ?: false

}
