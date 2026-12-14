# Majeirkn AI 0.3.0 para Android

O aplicativo usa o Qwen3.5-2B Q4_K_M em Android 9 ou superior com sistema ARM64. O servidor roda no próprio aparelho. A velocidade e a memória disponível variam conforme o dispositivo.

## Primeiro uso

- **APK offline** — o aplicativo instala automaticamente o modelo que vem no APK. Reserve cerca de 5 GB livres antes de baixar para acomodar o instalador, o aplicativo e a cópia privada do modelo.
- **APK menor** — toque em **Baixar Qwen3.5-2B** com Wi-Fi ou em **Escolher o arquivo GGUF** para importar a mesma versão. Mantenha o app aberto. Se a conexão cair, toque novamente em baixar. A retomada depende do suporte do servidor a intervalos HTTP.

O aplicativo verifica os 1.312.165.056 bytes e o SHA-256 antes de substituir o arquivo anterior. O mesmo teste identifica modelos antigos na abertura. O arquivo exato é [Qwen3.5-2B-Q4_K_M.gguf](https://huggingface.co/SoAIHQ/Qwen3.5-2B-GGUF/resolve/377fa65bb36aa83414de1ab3b40f6f15b0324cdc/Qwen3.5-2B-Q4_K_M.gguf).

As versões de teste usam uma chave de depuração. Se a assinatura anterior for diferente, o Android bloqueará a atualização. Antes de desinstalar uma versão antiga, salve as conversas importantes, pois a desinstalação remove os dados privados.

## Compilação

Use JDK 17, Gradle 8.9, SDK Android 34, Build Tools 34.0.0, Bash, curl e readelf. Na pasta android, execute os comandos abaixo. A preparação verifica o pacote oficial llama.cpp b13267 para CPU ARM64 e as dependências nativas. O Android instala os binários em nativeLibraryDir.

```bash
bash prepare-runtime.sh
gradle assembleDebug
```

Para incluir o modelo no APK, execute também os comandos abaixo. O arquivo de saída é substituído, então copie a versão menor antes se quiser manter as duas.

```bash
bash ../scripts/download_model.sh
mkdir -p build/offline
cp ../models/Qwen3.5-2B-Q4_K_M.gguf build/offline/
gradle assembleDebug -PofflineModel
```

O resultado fica em `app/build/outputs/apk/debug/app-debug.apk`. O workflow APK Android ARM64 (CPU) produz a versão menor. Para validar no aparelho, abra a versão offline em modo avião, aguarde a instalação, envie duas perguntas relacionadas e reabra o aplicativo para conferir o histórico.
