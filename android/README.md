# Android 0.4.0-dev

Android 9 ou superior, ARM64. Os APKs locais são assinados com chave de depuração. Confira o SHA-256 do APK com SHA256SUMS.txt. A assinatura de distribuição e a validação em aparelho ainda estão pendentes.

1. Exporte as conversas antes de atualizar e guarde os documentos originais. Se a assinatura anterior for diferente, o Android recusará a atualização. Desinstalar ou limpar dados apaga o histórico privado. Preserve a instalação até confirmar as cópias.
2. Instale uma variante. O APK offline inclui Qwen3.5-2B Q4_K_M. O compacto precisa baixar ou importar o GGUF no primeiro uso. Reserve espaço para o modelo extraído, o arquivo temporário e eventual modelo anterior.
3. Confira o modelo em Modelos e desempenho. Pare a geração e o serviço para trocar de modelo. Se a rede cair, tente novamente para retomar. Em caso de hash incorreto confira a revisão e o arquivo no [catálogo](../majeirkn/ui/catalog.json). Não renomeie outro modelo para passar pela verificação.
4. Inicie o chat, pergunte quanto é 6 × 7 e teste em modo avião após a instalação completa. Se houver pouca memória ou calor, experimente Econômico. Pare pela notificação para liberar recursos. Se a porta estiver ocupada, encerre o servidor do Termux.
5. Para reverter, exporte novamente, preserve os dados e use o APK anterior com assinatura compatível. Uma versão inferior pode exigir reinstalação. A versão antiga pode não importar o novo JSON. Guarde Markdown e confirme que consegue lê-lo antes de remover algo.

## Compilar a partir da pasta android

Use JDK 17, Android SDK 34, Gradle 8.9 e Python 3.11+. O Gradle sincroniza a interface do projeto. Comece com build/offline vazio e use apenas o GGUF indicado.

```bash
bash prepare-runtime.sh
gradle testDebugUnitTest assembleDebug
python ../scripts/verify_apk.py app/build/outputs/apk/debug/app-debug.apk
cp app/build/outputs/apk/debug/app-debug.apk build/compact.apk
mkdir -p build/offline
cp ../models/Qwen3.5-2B-Q4_K_M.gguf build/offline/
gradle assembleDebug -PofflineModel
python ../scripts/verify_apk.py app/build/outputs/apk/debug/app-debug.apk --offline
```

Confira cada variante com apksigner verify e zipalign -c 4. Antes de distribuir, valide a política do serviço specialUse, a assinatura de produção, as licenças e o comportamento no aparelho.
