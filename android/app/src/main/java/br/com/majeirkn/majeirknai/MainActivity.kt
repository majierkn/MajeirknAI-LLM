package br.com.majeirkn.majeirknai

import androidx.appcompat.app.AlertDialog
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
    private val prefs by lazy { getSharedPreferences("models", MODE_PRIVATE) }
    private val catalog by lazy {
        val items = assets.open("webui/catalog.json").bufferedReader().use {
            org.json.JSONObject(it.readText()).getJSONArray("models")
        }
        List(items.length()) { ModelStore(items.getJSONObject(it)) }
    }
    private var selected = 0
    private val spec get() = catalog[selected]
    private val bundled get() = assets.list("")?.contains(spec.name) == true
    private fun modelFile(id: Int) = File(filesDir, "models/" + if (id == 0) "model.gguf" else catalog[id].name)
    private val model get() = modelFile(selected)
    private lateinit var choose: Button
    private lateinit var cancel: Button
    private var rollback = false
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
        selected = prefs.getInt("active",0).coerceIn(catalog.indices)
        choose = findViewById(R.id.choose)
        cancel = findViewById(R.id.cancel)
        choose.setOnClickListener { chooseModel() }
        cancel.setOnClickListener { spec.cancel() }
        if (LlamaService.live) {
            waitForServer()
            return
        }
        validateSelected()
    }

    private fun chooseModel() {
        if (copyingModel) return
        val options = catalog.mapIndexed { i, entry ->
            val label = if (i==0) "padrão" else "experimental"
            "${entry.name} • ${entry.size/1000000} MB • $label"
        } + listOf("Remover modelo selecionado", "Perfil de desempenho")
        AlertDialog.Builder(this).setTitle("Modelos locais").setItems(options.toTypedArray()) { _, i ->
            when (i) {
                catalog.size -> {
                    val active = prefs.getInt("active",0)
                    val removable = catalog.indices.filter { it != active || !modelFile(it).exists() }
                    AlertDialog.Builder(this).setTitle("Remover modelo ou download parcial")
                        .setItems(removable.map { catalog[it].name }.toTypedArray()) { _, index ->
                            val id = removable[index]
                            val name = catalog[id].name
                            AlertDialog.Builder(this).setMessage("Remover $name e download parcial?")
                                .setPositiveButton("Remover") { _, _ ->
                                    val file = modelFile(id)
                                    val partial = File(file.parentFile, "$name.part")
                                    val ok = (!file.exists() || file.delete()) && (!partial.exists() || partial.delete())
                                    offerModel(if (ok) "Modelo removido." else "Não foi possível remover.")
                                }.setNegativeButton("Cancelar",null).show()
                        }.show()
                }
                catalog.size+1 -> AlertDialog.Builder(this).setTitle("Aplicar na próxima carga")
                    .setItems(arrayOf("Econômico • 2 threads","Equilibrado • 4 threads","Qualidade experimental • 4 threads, 3072 tokens")) { _, profile ->
                        prefs.edit().putInt("profile",profile).apply()
                        validateSelected()
                    }.show()
                else -> { selected=i; validateSelected() }
            }
        }.show()
    }

    private fun validateSelected() {
        choose.visibility = View.GONE
        download.visibility = View.GONE
        pickModelButton.visibility = View.GONE
        progress.visibility = View.VISIBLE
        LlamaService.phase = Phase.VALIDATING
        if (!model.exists()) {
            if (bundled) install(null) else offerModel()
            return
        }
        status.text = "Verificando ${spec.name}…"
        copyExecutor.execute {
            val valid = runCatching { spec.valid(model) }.getOrDefault(false)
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
        choose.visibility = View.VISIBLE
        download.setOnClickListener { install(null) }
        download.text = if (bundled) "Instalar modelo incluído" else "Baixar modelo"
        val free = filesDir.usableSpace/1000000
        val tip = if (bundled) "Incluído no APK" else "Prefira Wi-Fi"
        status.text = "$message\n\n${spec.name}\n${spec.size/1000000} MB • $free MB livres • $tip. Mantenha o app aberto."
        pickModelButton.visibility = View.VISIBLE
        download.visibility = View.VISIBLE
    }

    private fun launchModelPicker() {
        if (!copyingModel) pickModel.launch(arrayOf("*/*"))
    }

    private fun install(uri: Uri?) {
        if (copyingModel) return
        LlamaService.phase = Phase.INSTALLING
        spec.cancelled = false
        choose.visibility = View.GONE
        cancel.visibility = View.VISIBLE
        copyingModel = true
        download.visibility = View.GONE
        pickModelButton.visibility = View.GONE
        progress.visibility = View.VISIBLE
        progress.isIndeterminate = false
        progress.progress = 0
        progress.keepScreenOn = true
        val action = if (uri != null) "Importando" else if (bundled) "Instalando" else "Baixando"
        status.text = "$action ${spec.name}…"
        copyExecutor.execute {
            try {
                val local: (() -> java.io.InputStream)? = when {
                    uri != null -> ({ contentResolver.openInputStream(uri) ?: error("Não foi possível abrir o arquivo.") })
                    bundled -> ({ assets.open(spec.name) })
                    else -> null
                }
                spec.install(model, local) { percent ->
                    runOnUiThread {
                        progress.progress = percent
                        status.text = if (percent == 100) "Conferindo SHA-256…" else "$action ${spec.name} • $percent%"
                    }
                }
                runOnUiThread {
                    progress.keepScreenOn = false
                    cancel.visibility = View.GONE
                    copyingModel = false
                    if (!isDestroyed && !isFinishing) startServer(model.absolutePath)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.keepScreenOn = false
                    cancel.visibility = View.GONE
                    copyingModel = false
                    if (!isDestroyed && !isFinishing) offerModel(when {
                        spec.cancelled -> "Instalação cancelada."
                        e is IllegalStateException -> e.message ?: "Verifique o modelo."
                        else -> "Instalação interrompida. Confira a rede ou importe o arquivo."
                    })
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
                if (mainFrame && LlamaService.live && exportText == null) runCatching {
                    val body = org.json.JSONObject(message.data ?: "")
                    when (body.optString("action")) {
                        "models" -> {
                            AlertDialog.Builder(this@MainActivity).setMessage("Parar IA para escolher modelo ou perfil?")
                                .setPositiveButton("Parar IA") { _, _ -> LlamaService.stop(this@MainActivity) }
                                .setNegativeButton("Cancelar",null).show()
                            return@runCatching
                        }
                        "generating", "ready" -> {
                            LlamaService.updateWork(if (body.optString("action") == "generating") Phase.GENERATING else Phase.READY)
                            return@runCatching
                        }
                    }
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
                if (!LlamaService.live || view.url?.startsWith("$origin/") != true) return false
                openFile?.onReceiveValue(null)
                openFile = callback
                selectDocument.launch(arrayOf("*/*"))
                return true
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                if (url == "$origin/" && LlamaService.live) {
                    val info = org.json.JSONObject.quote(LlamaService.applied)
                    view.evaluateJavascript("document.getElementById('applied').textContent=$info",null)
                }
            }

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
        choose.visibility = View.GONE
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
                        prefs.edit().putInt("active", selected).apply()
                        rollback = false
                        if (LlamaService.phase != Phase.GENERATING) LlamaService.updateWork(Phase.READY)
                        webView.postDelayed(monitor, 500)
                        webView.loadUrl(LlamaService.baseUrl())
                    } else {
                        val previous = prefs.getInt("active",0)
                        if (selected != previous && !rollback && !LlamaService.live) {
                            rollback=true
                            selected=previous
                            android.widget.Toast.makeText(this, "Falha na carga. Voltando ao modelo anterior.", android.widget.Toast.LENGTH_LONG).show()
                            validateSelected()
                        } else offerModel(LlamaService.failure.ifBlank { "Servidor indisponível. Confira a porta 8081." })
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
        if (copyingModel) spec.cancel()
        copyExecutor.shutdownNow()
        webView.removeCallbacks(monitor)
        super.onDestroy()
    }
}
