package app.tapslate.core.http

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Tells local / LAN servers (Ollama, LM Studio, a PC on the same Wi-Fi or tailnet) apart from
 * internet hosts, from the URL alone: no DNS lookup.
 *
 * Local servers may be reached over plain http and need no API key. Every other host must
 * use https, so an API key or screen text never crosses the internet unencrypted.
 */
internal object LocalNetwork {

    /** True when [url] parses and its host is local; false for internet hosts and bad URLs. */
    fun isLocalUrl(url: String): Boolean {
        val host = url.trim().toHttpUrlOrNull()?.host ?: return false
        return isLocalHost(host)
    }

    /** https anywhere, or http to a local host. False for URLs that don't parse. */
    fun isAllowedUrl(url: String): Boolean {
        val parsed = url.trim().toHttpUrlOrNull() ?: return false
        return parsed.isHttps || isLocalHost(parsed.host)
    }

    fun isLocalHost(host: String): Boolean {
        val h = host.lowercase().trimEnd('.').removePrefix("[").removeSuffix("]")
        if (h.isEmpty()) return false
        if (h == "localhost" || LOCAL_SUFFIXES.any { h.endsWith(it) }) return true
        ipv4(h)?.let { return isPrivateV4(it) }
        if (':' in h) return isPrivateV6(h)
        // A single-label name ("mypc", "nas") only resolves on the local network.
        return '.' !in h
    }

    private val LOCAL_SUFFIXES = listOf(".localhost", ".local", ".lan", ".home.arpa", ".internal")

    private fun ipv4(host: String): IntArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val octets = parts.map { part ->
            if (part.isEmpty() || part.length > 3 || !part.all(Char::isDigit)) return null
            part.toInt().takeIf { it <= 255 } ?: return null
        }
        return octets.toIntArray()
    }

    private fun isPrivateV4(o: IntArray): Boolean = when {
        o[0] == 127 -> true                              // loopback
        o[0] == 10 -> true                               // 10.0.0.0/8
        o[0] == 172 && o[1] in 16..31 -> true            // 172.16.0.0/12
        o[0] == 192 && o[1] == 168 -> true               // 192.168.0.0/16
        o[0] == 169 && o[1] == 254 -> true               // link-local
        o[0] == 100 && o[1] in 64..127 -> true           // 100.64.0.0/10, e.g. Tailscale
        else -> false
    }

    private fun isPrivateV6(host: String): Boolean {
        if (host == "::1") return true
        val first = host.substringBefore(':').padStart(4, '0')
        return first.startsWith("fc") || first.startsWith("fd") ||   // unique local fc00::/7
            first.startsWith("fe8") || first.startsWith("fe9") ||    // link-local fe80::/10
            first.startsWith("fea") || first.startsWith("feb")
    }
}
