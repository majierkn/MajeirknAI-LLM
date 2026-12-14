package br.com.majeirkn.majeirknai

import br.com.majeirkn.majeirknai.LlamaService.Phase
import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.concurrent.Executors

/**
 * O seletor do Android retorna URIs content://, nao caminhos /storage confiaveis.
 * O modelo e copiado para filesDir/models, privado do aplicativo, antes de iniciar
 * o llama-server. Isso funciona com Scoped Storage no Android 10 ou superior.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var status: TextView
    private lateinit var pickModelButton: Button

    private lateinit var download: Button
    private val bundled by lazy { assets.list("")?.contains(ModelStore.NAME) == true }
    private val model by lazy { File(filesDir, "models/model.gguf") }
    private val copyExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var copyingModel = false

    private val pickModel = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) install(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webview)
        progress = findViewById(R.id.progress)
        status = findViewById(R.id.status)
        pickModelButton = findViewById(R.id.pick_model)
        pickModelButton.setOnClickListener { launchModelPicker() }
        configureWebView()

        download = findViewById(R.id.download)
        download.setOnClickListener { install(null) }
        if (LlamaService.live) {
            waitForServer()
            return
        }
        LlamaService.phase = Phase.VALIDATING
        if (!model.exists()) {
            if (bundled) install(null) else offerModel()
            return
        }
        status.text = "Verificando ${ModelStore.NAME}…"
        copyExecutor.execute {
            val valid = runCatching { ModelStore.valid(model) }.getOrDefault(false)
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    if (valid) startServer(model.absolutePath)
                    else offerModel("O modelo anterior está incompleto ou é de outra versão.")
                }
            }
        }
    }

    private fun offerModel(message: String = "Prepare a IA para uso offline.") {
        progress.visibility = View.GONE
        download.text = if (bundled) "Instalar modelo incluído" else "Baixar Qwen3.5-2B"
        val tip = if (bundled) "Incluído no APK" else "Prefira Wi-Fi"
        status.text = "$message\n\n${ModelStore.NAME}\n1,31 GB • $tip. Mantenha o app aberto."
        pickModelButton.visibility = View.VISIBLE
        download.visibility = View.VISIBLE
    }

    private fun launchModelPicker() {
        if (!copyingModel) pickModel.launch(arrayOf("*/*"))
    }

    private fun install(uri: Uri?) {
        if (copyingModel) return
        LlamaService.phase = Phase.INSTALLING
        copyingModel = true
        download.visibility = View.GONE
        pickModelButton.visibility = View.GONE
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = false
        progress.progress = 0
        progress.keepScreenOn = true
        val action = if (uri != null) "Importando" else if (bundled) "Instalando" else "Baixando"
        status.text = "$action ${ModelStore.NAME}…"
        copyExecutor.execute {
            try {
                val local: (() -> java.io.InputStream)? = when {
                    uri != null -> ({ contentResolver.openInputStream(uri) ?: error("Não foi possível abrir o arquivo.") })
                    bundled -> ({ assets.open(ModelStore.NAME) })
                    else -> null
                }
                ModelStore.install(model, local) { percent ->
                    runOnUiThread {
                        progress.progress = percent
                        status.text = if (percent == 100) "Conferindo SHA-256…" else "$action ${ModelStore.NAME} • $percent%"
                    }
                }
                runOnUiThread {
                    progress.keepScreenOn = false
                    copyingModel = false
                    if (!isDestroyed && !isFinishing) startServer(model.absolutePath)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.keepScreenOn = false
                    copyingModel = false
                    if (!isDestroyed && !isFinishing) offerModel(e.message ?: "Instalação interrompida. Tente novamente.")
                }
            }
        }
    }

    private var openFile: android.webkit.ValueCallback<Array<Uri>>? = null
    private var exportText: String? = null
    private val selectDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        openFile?.onReceiveValue(uri?.let { arrayOf(it) })
        openFile = null
    }
    private val saveDocument = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val text = exportText
        exportText = null
        if (uri != null && text != null) copyExecutor.execute {
            runCatching {
                requireNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(text) }
            }.onFailure { runOnUiThread {
                android.widget.Toast.makeText(this,"Não foi possível exportar.",android.widget.Toast.LENGTH_LONG).show()
            } }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        webView.settings.apply {
            allowFileAccess = false
            allowContentAccess = false
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            textZoom = 100
        }
        val origin = LlamaService.baseUrl().removeSuffix("/")
        if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER)) {
            androidx.webkit.WebViewCompat.addWebMessageListener(webView, "AndroidFiles", setOf(origin)) {
                _, message, _, mainFrame, _ ->
                if (mainFrame && exportText == null) runCatching {
                    val body = org.json.JSONObject(message.data ?: "")
                    val text = body.getString("text")
                    require(text.length <= 8388608)
                    exportText = text
                    saveDocument.launch(if (body.getString("name").endsWith(".md")) "conversa.md" else "conversas.json")
                }
            }
        }
        webView.webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: android.webkit.ValueCallback<Array<Uri>>,
                params: FileChooserParams): Boolean {
                if (view.url?.startsWith("$origin/") != true) return false
                openFile?.onReceiveValue(null)
                openFile = callback
                selectDocument.launch(arrayOf("*/*"))
                return true
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.toString() != "$origin/" || request.isRedirect
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url
                val allowed = LlamaService.live && url.scheme == "http" &&
                    url.encodedAuthority == "127.0.0.1:${LlamaService.PORT}" && !request.isRedirect &&
                    (request.method == "GET" || (request.method == "POST" &&
                        url.path in setOf("/apply-template","/tokenize","/v1/chat/completions")))
                if (allowed) return null
                return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), null)
            }
        }
    }

    private fun startServer(modelPath: String) {
        val model = File(modelPath)
        if (!model.isFile || !model.canRead() || model.length() == 0L) {
            status.text = getString(R.string.server_failed) + "\n\nO modelo salvo nao esta acessivel."
            progress.visibility = View.GONE
            pickModelButton.visibility = View.VISIBLE
            return
        }
        pickModelButton.visibility = View.GONE
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = true
        status.visibility = View.VISIBLE
        status.text = getString(R.string.loading_model)
        LlamaService.start(this, model.absolutePath)
        waitForServer()
    }

    private fun waitForServer() {
        copyExecutor.execute {
            val deadline = android.os.SystemClock.elapsedRealtime() + 300000
            var ready = false
            while (!Thread.currentThread().isInterrupted && android.os.SystemClock.elapsedRealtime() < deadline) {
                if (LlamaService.phase == Phase.ERROR || LlamaService.phase == Phase.STOPPED) break
                if (LlamaService.live && probeHealth(LlamaService.baseUrl())) {
                    ready = true
                    break
                }
                try { Thread.sleep(1000) } catch (_: InterruptedException) { return@execute }
            }
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    if (ready) {
                        findViewById<View>(R.id.loading).visibility = View.GONE
                        webView.visibility = View.VISIBLE
                        LlamaService.phase = Phase.READY
                        webView.postDelayed(monitor, 500)
                        webView.loadUrl(LlamaService.baseUrl())
                    } else {
                        offerModel(LlamaService.failure.ifBlank { "Servidor indisponível. Confira a porta 8081." })
                    }
                }
            }
        }
    }

    private val monitor = object : Runnable {
        override fun run() {
            if (isDestroyed || isFinishing) return
            if (!LlamaService.live) {
                webView.visibility = View.GONE
                findViewById<View>(R.id.loading).visibility = View.VISIBLE
                status.visibility = View.VISIBLE
                offerModel(LlamaService.failure.ifBlank { "IA interrompida." })
                download.text = "Reiniciar IA"
                download.setOnClickListener { download.visibility = View.GONE; startServer(model.absolutePath) }
            } else webView.postDelayed(this, 500)
        }
    }

    private fun probeHealth(base: String): Boolean {
        return try {
            val connection = java.net.URL(base + "props").openConnection() as java.net.HttpURLConnection
            connection.connectTimeout = 3000
            connection.readTimeout = 3000
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            try {
                connection.responseCode == 200 && connection.inputStream.bufferedReader().use {
                    org.json.JSONObject(it.readText()).optString("model_alias") == LlamaService.identity
                }
            } finally { connection.disconnect() }
        } catch (_: Exception) {
            false
        }
    }

    override fun onBackPressed() {
        if (webView.visibility == View.VISIBLE && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        copyExecutor.shutdownNow()
        webView.removeCallbacks(monitor)
        super.onDestroy()
    }
}
