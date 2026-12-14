package br.com.majeirkn.majeirknai

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

object ModelStore {
    const val NAME = "Qwen3.5-2B-Q4_K_M.gguf"
    const val SIZE = 1312165056L
    private const val SHA = "a8b50de00b780c0f3c16f07cb041a1ecd678b6e22fd8cde91e57fe4b5031523b"
    private const val SOURCE = "https://huggingface.co/SoAIHQ/Qwen3.5-2B-GGUF/resolve/377fa65bb36aa83414de1ab3b40f6f15b0324cdc/$NAME"

    fun valid(file: File): Boolean {
        if (file.length() != SIZE) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == SHA
    }

    @Synchronized
    fun install(target: File, local: (() -> InputStream)?, progress: (Int) -> Unit) {
        val dir = target.parentFile!!
        check(dir.isDirectory || dir.mkdirs()) { "Não foi possível criar a pasta do modelo." }
        val part = File(dir, if (local == null) "$NAME.part" else "import.part")
        if (local != null || part.length() >= SIZE) part.delete()
        var offset = part.length()
        var connection: HttpsURLConnection? = null
        try {
            val input = if (local != null) local() else {
                val http = URL(SOURCE).openConnection() as HttpsURLConnection
                connection = http
                http.connectTimeout = 20000
                http.readTimeout = 60000
                http.setRequestProperty("Accept-Encoding", "identity")
                if (offset > 0) http.setRequestProperty("Range", "bytes=$offset-")
                when (val code = http.responseCode) {
                    200 -> offset = 0
                    206 -> check(http.getHeaderField("Content-Range") == "bytes $offset-${SIZE - 1}/$SIZE") {
                        "O servidor enviou uma parte inesperada do modelo."
                    }
                    else -> error("Falha no download (HTTP $code). Tente novamente ou importe o arquivo.")
                }
                http.inputStream
            }
            input.use { source ->
                check(dir.usableSpace + part.length() >= SIZE + 64L * 1024 * 1024) {
                    "Espaço insuficiente. Libere pelo menos 1,4 GB."
                }
                FileOutputStream(part, offset > 0).use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var last = -1
                    while (true) {
                        if (Thread.currentThread().isInterrupted) throw InterruptedException()
                        val n = source.read(buffer)
                        if (n < 0) break
                        offset += n
                        check(offset <= SIZE) { "Arquivo maior que o esperado. Escolha $NAME." }
                        output.write(buffer, 0, n)
                        val percent = (100 * offset / SIZE).toInt()
                        if (last != percent) progress(percent)
                        last = percent
                    }
                    output.fd.sync()
                }
            }
            check(offset == SIZE) { "Arquivo incompleto. Tente de novo." }
            if (!valid(part)) {
                part.delete()
                error("O arquivo não corresponde ao modelo $NAME. Baixe novamente.")
            }
            check(part.renameTo(target)) { "Falha ao finalizar a instalação." }
            File(dir, "$NAME.part").delete()
        } finally {
            connection?.disconnect()
            if (local != null) part.delete()
        }
    }
}
