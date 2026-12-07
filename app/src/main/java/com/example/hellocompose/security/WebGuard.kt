package com.example.hellocompose.security

import java.net.InetAddress
import java.net.URL

/**
 * Проверка URL для инструментов агента: только http/https и только публичные
 * адреса, чтобы модель не ходила в LAN, loopback и link-local.
 */
object WebGuard {

    fun safeUrl(raw: String, allowPrivate: Boolean = false): URL? {
        val url = runCatching { URL(raw) }.getOrNull() ?: return null
        if (url.protocol != "http" && url.protocol != "https") return null
        if (allowPrivate) return url
        val host = url.host.lowercase().trimEnd('.')
        if (host.isBlank()) return null
        if (host == "localhost" || host.endsWith(".local")) return null
        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull() ?: return null
        if (addresses.isEmpty()) return null
        if (addresses.any { !isPublicAddress(it) }) return null
        return url
    }

    fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return false
        }
        val bytes = address.address
        return if (bytes.size == 4) {
            val a = bytes[0].toInt() and 0xff
            val b = bytes[1].toInt() and 0xff
            val c = bytes[2].toInt() and 0xff
            when {
                a == 0 || a == 10 || a == 127 -> false
                a == 169 && b == 254 -> false
                a == 172 && b in 16..31 -> false
                a == 192 && b == 168 -> false
                a == 100 && b in 64..127 -> false
                a == 192 && b == 0 && c == 0 -> false
                a >= 224 -> false
                else -> true
            }
        } else {
            val b0 = bytes[0].toInt() and 0xff
            val b1 = bytes[1].toInt() and 0xff
            when {
                b0 == 0xfc || b0 == 0xfd -> false
                b0 == 0xfe && (b1 and 0xc0) == 0x80 -> false
                bytes.all { it == 0.toByte() } -> false
                else -> true
            }
        }
    }
}
