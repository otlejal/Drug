package com.example.hellocompose.skills

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class FetchUrlGuardTest {

    private val skill = FetchUrlSkill()

    private fun public(host: String): Boolean =
        skill.isPublicAddress(InetAddress.getByName(host))

    @Test
    fun blocksLoopbackAndPrivateIpv4() {
        assertFalse(public("127.0.0.1"))
        assertFalse(public("10.1.2.3"))
        assertFalse(public("172.16.5.4"))
        assertFalse(public("172.31.255.1"))
        assertFalse(public("192.168.1.10"))
        assertFalse(public("169.254.10.10"))
        assertFalse(public("100.64.0.1"))
        assertFalse(public("0.0.0.0"))
    }

    @Test
    fun blocksPrivateIpv6AndLinkLocal() {
        assertFalse(public("::1"))
        assertFalse(public("::"))
        assertFalse(public("fd00::1"))
        assertFalse(public("fe80::1"))
    }

    @Test
    fun allowsPublicAddresses() {
        assertTrue(public("8.8.8.8"))
        assertTrue(public("1.1.1.1"))
        assertTrue(public("172.32.0.1"))
        assertTrue(public("2606:4700:4700::1111"))
    }
}
