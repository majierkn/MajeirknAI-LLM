package br.com.majeirkn.majeirknai

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

class ModelStore(
    entry: org.json.JSONObject,
    private val space: (File) -> Long = { it.usableSpace },
    private val connect: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection }
) {
    val name = entry.getString("name")
    val size = entry.getLong("size")
    private val sha = entry.getString("sha256")
    private val sourceUrl = entry.getString("source") + "/resolve/" + entry.getString("revision") + "/" + name
    @Volatile var cancelled = false
    @Volatile private var current: HttpsURLConnection? = null
    fun cancel() {
        cancelled = true
        current?.disconnect()
    }

    fun valid(file: File): Boolean {
        if (file.length() != size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == sha
    }

    private fun verifyCatalog() {
        require(name.matches(Regex("[a-zA-Z0-9_.-]+[.]gguf")) && size in 1..8000000000L)
        require(sha.matches(Regex("[0-9a-f]{64}")))
        require(sourceUrl.matches(Regex("https://huggingface[.]co/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/resolve/[a-f0-9]{40}/[A-Za-z0-9_.-]+")))
    }

    @Synchronized
    fun install(target: File, local: (() -> InputStream)?, progress: (Int) -> Unit) {
        verifyCatalog()
        val dir = target.parentFile!!
        check(dir.isDirectory || dir.mkdirs()) { "Não foi possível criar a pasta do modelo." }
        val part = File(dir, if (local == null) "$name.part" else "$name.import.part")
        if (local != null || part.length() >= size) part.delete()
        var offset = part.length()
        var connection: HttpsURLConnection? = null
        try {
            val input = if (local != null) local() else {
                val http = connect(URL(sourceUrl))
                http.useCaches = false
                connection = http
                current = http
                http.connectTimeout = 20000
                http.readTimeout = 60000
                http.setRequestProperty("Accept-Encoding", "identity")
                if (offset > 0) http.setRequestProperty("Range", "bytes=$offset-")
                when (val code = http.responseCode) {
                    200 -> offset = 0
                    206 -> check(http.getHeaderField("Content-Range") == "bytes $offset-${size - 1}/$size") {
                        "O servidor enviou uma parte inesperada do modelo."
                    }
                    else -> error("Falha no download (HTTP $code). Tente novamente ou importe o arquivo.")
                }
                http.inputStream
            }
            input.use { source ->
                check(space(dir) + part.length() >= size + 64L * 1024 * 1024) {
                    "Espaço insuficiente. Necessário: ${size / 1000000 + 68} MB."
                }
                FileOutputStream(part, offset > 0).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var last = -1
                    while (true) {
                        if (cancelled || Thread.currentThread().isInterrupted) throw InterruptedException()
                        val n = source.read(buffer)
                        if (n < 0) break
                        offset += n
                        check(offset <= size) { "Arquivo maior que o esperado. Escolha $name." }
                        output.write(buffer, 0, n)
                        val percent = (100 * offset / size).toInt()
                        if (last != percent) progress(percent)
                        last = percent
                    }
                    output.fd.sync()
                }
            }
            check(offset == size) { "Arquivo incompleto. Tente de novo." }
            if (!valid(part)) {
                part.delete()
                error("O arquivo não corresponde ao modelo $name. Baixe novamente.")
            }
            check(!cancelled) { "Cancelado" }
            check(part.renameTo(target)) { "Falha ao finalizar a instalação." }
            File(dir, "$name.part").delete()
        } finally {
            current = null
            connection?.disconnect()
            if (local != null) part.delete()
        }
    }
}
