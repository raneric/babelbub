package app.tapslate.core.http

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {

    @Test
    fun localHosts() {
        listOf(
            "localhost", "127.0.0.1", "10.0.2.2", "10.1.2.3", "172.16.0.1", "172.31.255.255",
            "192.168.1.20", "169.254.10.1", "100.101.102.103", "::1", "[::1]", "fd12:3456::1",
            "fe80::1", "mypc", "nas.local", "server.lan", "box.home.arpa", "LOCALHOST",
        ).forEach { assertTrue(it, LocalNetwork.isLocalHost(it)) }
    }

    @Test
    fun internetHosts() {
        listOf(
            "api.openai.com", "8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.1.1", "100.128.0.1",
            "2001:4860::8888", "11.0.0.1", "1.2.3", "", "example.localhost.com",
        ).forEach { assertFalse(it, LocalNetwork.isLocalHost(it)) }
    }

    @Test
    fun httpOnlyAllowedForLocalHosts() {
        assertTrue(LocalNetwork.isAllowedUrl("http://192.168.1.20:11434/v1/chat/completions"))
        assertTrue(LocalNetwork.isAllowedUrl("http://localhost:1234/v1"))
        assertTrue(LocalNetwork.isAllowedUrl("https://api.openai.com/v1"))
        assertTrue(LocalNetwork.isAllowedUrl("https://192.168.1.20/v1"))
        assertFalse(LocalNetwork.isAllowedUrl("http://api.openai.com/v1"))
        assertFalse(LocalNetwork.isAllowedUrl("api.openai.com/v1"))
        assertFalse(LocalNetwork.isAllowedUrl(""))
    }

    @Test
    fun localUrl() {
        assertTrue(LocalNetwork.isLocalUrl("http://10.0.2.2:11434/v1"))
        assertTrue(LocalNetwork.isLocalUrl("https://llm.lan/v1"))
        assertFalse(LocalNetwork.isLocalUrl("https://openrouter.ai/api/v1"))
        assertFalse(LocalNetwork.isLocalUrl("not a url"))
    }
}
