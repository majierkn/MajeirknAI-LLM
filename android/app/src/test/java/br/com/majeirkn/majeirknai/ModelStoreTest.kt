package br.com.majeirkn.majeirknai

import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class ModelStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val item = JSONObject().apply {
        put("name","test.gguf")
        put("size",3L)
        put("sha256","ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        put("revision","a".repeat(40))
        put("source","https://huggingface.co/test/sample")
    }

    private class Reply(url: URL, val range: String): HttpsURLConnection(url) {
        override fun getResponseCode() = 206
        override fun getHeaderField(name: String) = range
        override fun getInputStream() = "bc".byteInputStream()
        override fun usingProxy() = false
        override fun connect() {}
        override fun disconnect() {}
        override fun getCipherSuite() = "test"
        override fun getLocalCertificates(): Array<java.security.cert.Certificate>? = null
        override fun getServerCertificates(): Array<java.security.cert.Certificate>? = null
    }

    @Test fun resume() {
        val target = File(temp.root,"model")
        val partial = File(temp.root,"test.gguf.part")
        partial.writeText("a")
        val wrong = ModelStore(item,connect={Reply(it,"bytes 0-1/3")})
        assertThrows(IllegalStateException::class.java) {wrong.install(target,null) {}}
        assertEquals("a",partial.readText())
        lateinit var response: Reply
        val store=ModelStore(item,connect={Reply(it,"bytes 1-2/3").also { r->response=r }})
        store.install(target,null) {}
        assertEquals("bytes=1-",response.getRequestProperty("Range"))
        assertTrue(store.valid(target))
        assertFalse(partial.exists())
    }

    @Test fun preserveExisting() {
        val target=temp.newFile("model")
        target.writeText("abc")
        val store=ModelStore(item)
        for (bad in listOf("abd","ab","abcd")) {
            assertThrows(IllegalStateException::class.java) { store.install(target,{bad.byteInputStream()}) {} }
            assertTrue(store.valid(target))
        }
        val low=ModelStore(item,space={0L})
        assertThrows(IllegalStateException::class.java) { low.install(target,{"abc".byteInputStream()}) {} }
        store.cancel()
        assertThrows(InterruptedException::class.java) { store.install(target,{"abc".byteInputStream()}) {} }
        assertTrue(store.valid(target))
    }
}
