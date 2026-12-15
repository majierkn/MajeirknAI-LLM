package br.com.majeirkn.majeirknai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import java.io.File

/**
 * Servico em primeiro plano que executa o llama-server no proprio aparelho.
 *
 * O executável e as bibliotecas são instalados em nativeLibraryDir pelo Android.
 */
class LlamaService : Service() {

    enum class Phase { PREPARING, INSTALLING, VALIDATING, LOADING, READY, GENERATING, STOPPED, ERROR }

    companion object {
        @Volatile var phase = Phase.PREPARING
        @Volatile var identity = ""
        @Volatile var failure = ""
        @Volatile var live = false
        @Volatile var applied = ""
        private var activeService: LlamaService? = null

        fun updateWork(next: Phase) {
            if (!live) return
            phase = next
            activeService?.let { service ->
                service.wakeLock?.takeIf { it.isHeld }?.release()
                if (next == Phase.GENERATING) service.wakeLock?.acquire(120000L)
            }
        }
        const val PORT = 8081
        const val ACTION_START = "br.com.majeirkn.action.START"
        const val ACTION_STOP = "br.com.majeirkn.action.STOP"
        const val EXTRA_MODEL_PATH = "model_path"
        private const val NOTIFICATION_ID = 1001
        fun start(context: Context, modelPath: String) {
            if (!live) {
                phase = Phase.LOADING
                failure = ""
            }
            context.startForegroundService(
                Intent(context, LlamaService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_MODEL_PATH, modelPath)
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, LlamaService::class.java).setAction(ACTION_STOP)
            )
        }

        fun baseUrl(): String = "http://127.0.0.1:$PORT/"
    }

    private var process: Process? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServer()
            return START_NOT_STICKY
        }
        try { startServer(intent) } catch (_: Exception) {
            fail("Falha ao preparar a IA local.")
        }
        return START_NOT_STICKY
    }

    // ---------------------------------------------------------------- inicio

    private fun startServer(intent: Intent?) {
        startForeground(NOTIFICATION_ID, buildNotification())

        if (process != null) {
            return // o servidor ja esta rodando
        }

        val modelPath = intent?.getStringExtra(EXTRA_MODEL_PATH)
        if (modelPath.isNullOrBlank() || !File(modelPath).canRead()) {
            fail("Modelo indisponível.")
            return
        }

        // A tela pode apagar durante uma resposta longa.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MajeirknAI::server")
            .apply { acquire(120000L) }

        identity = "majeirkn-" + java.util.UUID.randomUUID()
        val nativeDir = File(applicationInfo.nativeLibraryDir)
        val webDir = prepareWebAssets()
        val command = buildCommand(nativeDir, webDir, modelPath)

        try {
            process = ProcessBuilder(command)
                .directory(nativeDir)
                .redirectErrorStream(true)
                .apply { environment()["LD_LIBRARY_PATH"] = nativeDir.absolutePath }
                .start()
            activeService = this
            live = true
            val started = requireNotNull(process)
            Thread {
                var reason = "Processo local encerrado. Abra novamente para recuperar a pergunta."
                try {
                    started.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            when {
                                "address already in use" in line.lowercase() -> reason = "Porta 8081 ocupada. Feche o outro servidor."
                                "allocate" in line.lowercase() && "fail" in line.lowercase() -> reason = "Memória insuficiente."
                                "invalid argument" in line.lowercase() -> reason = "Opção incompatível com o servidor."
                            }
                        }
                    }
                    started.waitFor()
                } finally {
                    android.os.Handler(mainLooper).post {
                        if (process === started) fail(reason)
                    }
                }
            }.start()
        } catch (_: Exception) {
            fail("Falha ao executar o servidor ARM64.")
        }
    }

    private fun fail(reason: String) {
        failure = reason
        phase = Phase.ERROR
        ServerLog.write(this, reason)
        stopServer()
    }

    /** Copia a interface web dos assets, onde o llama-server a serve com --path. */
    private fun prepareWebAssets(): File {
        val target = File(filesDir, "webui").apply { mkdirs() }
        copyAssetTree("webui", target)
        return target
    }

    private fun copyAssetTree(assetPath: String, target: File) {
        assets.list(assetPath)?.forEach { name ->
            val source = "$assetPath/$name"
            val destination = File(target, name)
            val children = assets.list(source)
            if (!children.isNullOrEmpty()) {
                destination.mkdirs()
                copyAssetTree(source, destination)
            } else {
                assets.open(source).use { input ->
                    destination.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }

    private fun buildCommand(nativeDir: File, webDir: File, modelPath: String): List<String> {
        val defaults = assets.open("webui/defaults.json").bufferedReader().use { org.json.JSONObject(it.readText()) }
        val profile = getSharedPreferences("models", MODE_PRIVATE).getInt("profile",1)
        val memory = android.app.ActivityManager.MemoryInfo()
        getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(memory)
        val hot = Build.VERSION.SDK_INT >= 29 && getSystemService(PowerManager::class.java)
            .currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
        val economical = profile == 0 || hot || memory.lowMemory
        val threads = if (economical) 2 else defaults.getInt("threads")
        val context = if (!economical && profile == 2) 3072 else defaults.getInt("context_size")
        val batch = if (economical) 256 else defaults.getInt("batch_size")
        val micro = if (economical) 64 else defaults.getInt("ubatch_size")
        val size = File(modelPath).length()/1000000
        applied = "$size MB • $threads threads • contexto $context • batch $batch/$micro" +
            if (economical) " • cache 128 MiB" else ""
        return listOf(
            File(nativeDir, "libllama-server.so").absolutePath,
            "--model", modelPath,
            "--alias", identity,
            "--ctx-size", context.toString(),
            "--batch-size", batch.toString(),
            "--ubatch-size", micro.toString(),
            "--threads", threads.toString(),
            "--host", "127.0.0.1",
            "--cors-origins", "localhost",
            "--port", PORT.toString(),
            "--parallel", "1",
            "--no-warmup",
            "--reasoning-budget", "0",
            "--path", webDir.absolutePath,
        ) + if (economical) listOf("--cache-ram", "128") else emptyList()
    }

    // --------------------------------------------------------------- parada

    private fun stopServer() {
        if (phase != Phase.ERROR) phase = Phase.STOPPED
        live = false
        activeService = null
        process?.destroy()
        process = null
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL && live)
            fail("Pouca memória. Feche outros aplicativos e use o perfil Econômico.")
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // O servidor continua: fechar a tela nao deve encerrar a conversa.
    }

    // --------------------------------------------------------- notificacao

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    getString(R.string.service_channel_name),
                    getString(R.string.service_channel_description),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }

        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, getString(R.string.service_channel_name))
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(getString(R.string.service_notification_text))
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_delete, "Parar IA", PendingIntent.getService(
                this, 1, Intent(this, LlamaService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setOngoing(true)
            .build()
    }
}
