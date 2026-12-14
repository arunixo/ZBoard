package app.zenithboard.core.privacy

import java.net.URLDecoder

/** Proxy protocols the tunnel layer knows how to open. */
enum class ProxyType(val scheme: String, val defaultPort: Int) {
    HTTP("http", 8080),
    SOCKS5("socks5", 1080),
}

/**
 * A user-supplied proxy endpoint.
 *
 * Parsing and validation live in :core so the settings screen, the tunnel layer and the
 * tests share one definition of a valid address. The password is kept in memory only for
 * as long as a client is built from this object and never appears in [redacted].
 */
data class ProxyConfig(
    val type: ProxyType,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null,
) {

    val hasCredentials: Boolean
        get() = !username.isNullOrEmpty()

    /** Form safe for logs and the settings screen: the password is never included. */
    fun redacted(): String = buildString {
        append(type.scheme)
        append("://")
        if (hasCredentials) {
            append(username)
            append('@')
        }
        append(host)
        append(':')
        append(port)
    }

    companion object {

        /**
         * Accepts `http://host:port`, `socks5://host:port`, optional `user:password@`
         * (percent-encoded) and bracketed IPv6 literals such as `[::1]:1080`.
         *
         * @throws IllegalArgumentException with a fixed, non-sensitive message when the
         * address is not a proxy URL. The message never echoes the input.
         */
        fun parse(raw: String): ProxyConfig {
            val text = raw.trim()
            require(text.isNotEmpty()) { "Proxy address is empty" }
            val schemeEnd = text.indexOf("://")
            require(schemeEnd > 0) { "Proxy address must start with http:// or socks5://" }

            val type = when (text.substring(0, schemeEnd).lowercase()) {
                ProxyType.HTTP.scheme -> ProxyType.HTTP
                ProxyType.SOCKS5.scheme, "socks" -> ProxyType.SOCKS5
                else -> throw IllegalArgumentException("Unsupported proxy scheme")
            }

            val authority = text.substring(schemeEnd + 3)
            require(authority.isNotEmpty() && authority.none { it == '/' || it.isWhitespace() }) {
                "Proxy address must be host:port"
            }

            val atIndex = authority.lastIndexOf('@')
            val userInfo = if (atIndex >= 0) authority.substring(0, atIndex) else null
            val hostAndPort = if (atIndex >= 0) authority.substring(atIndex + 1) else authority

            val host: String
            val port: Int
            if (hostAndPort.startsWith("[")) {
                val closing = hostAndPort.indexOf(']')
                require(closing >= 0) { "IPv6 proxy address must be bracketed" }
                host = hostAndPort.substring(1, closing)
                val afterBracket = hostAndPort.substring(closing + 1)
                port = if (afterBracket.startsWith(":")) parsePort(afterBracket.substring(1)) else type.defaultPort
            } else {
                val colon = hostAndPort.lastIndexOf(':')
                if (colon >= 0) {
                    host = hostAndPort.substring(0, colon)
                    port = parsePort(hostAndPort.substring(colon + 1))
                } else {
                    host = hostAndPort
                    port = type.defaultPort
                }
            }
            require(host.isNotBlank()) { "Proxy host is missing" }

            val credentials = userInfo?.let { encoded ->
                val separator = encoded.indexOf(':')
                if (separator < 0) {
                    decoded(encoded) to null
                } else {
                    decoded(encoded.substring(0, separator)) to decoded(encoded.substring(separator + 1))
                }
            }
            return ProxyConfig(type, host, port, credentials?.first, credentials?.second)
        }

        private fun parsePort(value: String): Int {
            val port = value.toIntOrNull()
            require(port != null && port in 1..65535) { "Proxy port must be between 1 and 65535" }
            return port
        }

        private fun decoded(value: String): String = URLDecoder.decode(value, "UTF-8")
    }
}
