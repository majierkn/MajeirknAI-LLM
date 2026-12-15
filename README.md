# Majeirkn AI 0.4.0-dev

Chat local em português com Qwen3.5-2B Q4_K_M e llama-server b13267. [Instalação Android](android/README.md) · [Modelo](MODEL_CARD.md) · [Resultados e limitações](evaluation/README.md) · [Histórico](CHANGELOG.md)

## Termux e navegador

Extraia o código desta versão em uma pasta nova no diretório pessoal do Termux. Abra essa pasta. A instalação usa internet, compila o servidor e baixa cerca de 1,31 GB de pesos em uma etapa separada. Reserve espaço adicional para fontes, compilação e arquivos parciais.

```bash
bash scripts/install.sh
bash scripts/download_model.sh 0
python main.py --doctor
python main.py --new
```

Saia com Ctrl+D antes de executar outro comando na mesma porta. Use `python main.py --resume latest` para continuar ou `python main.py --web --no-browser` e abra http://127.0.0.1:8081 no navegador. Adicione à tela inicial para usar como PWA. A geração exige o servidor em execução. Feche o serviço do APK antes de iniciar o Termux. Use `--attach` apenas com um servidor local conhecido e compatível.

O instalador verifica o executável antes de trocar o link em ~/majeirkn-build/current. Verifique LLAMA_BUILD_DIR e LLAMA_SERVER se o diagnóstico apontar outra versão. A variável LLAMA_SERVER tem prioridade. Para usar um pacote de runtime, forneça MAJEIRKN_RUNTIME_URL de uma release oficial e MAJEIRKN_RUNTIME_SHA256 obtido de fonte confiável. O bootstrap usa main por padrão e recusa uma pasta existente. Esta versão local deve ser instalada da cópia fornecida.

## Conversar e consultar

- Use /modo para escolher Geral, Estudo, Programação, Escrita ou Documentos. Use /retry para repetir e /temporaria para conversas temporárias. Interrompa a geração antes de trocar de conversa.
- No modo Documentos da web, adicione TXT, Markdown ou código UTF-8 de até 2 MiB ao projeto. Abra a fonte para conferir. A busca lexical fornece até três trechos e pode perder sinônimos ou contradições. Revise ou apague os fatos que salvar explicitamente no projeto.
- No terminal use /doc caminho e /desanexar. PDF com texto requer pdfinfo e pdftotext do Poppler, até 60 páginas e 8 MiB. Para PNG ou JPEG use /ocr caminho com Tesseract e dados de idioma instalados.
- Experimente /calc 2 * 3, /converter 2 km m, /juros 1000 5 2 e /hora. Confira resultados importantes.
- Ajuste model_path em config.json caso escolha outro GGUF com scripts/download_model.sh. Para regenerar padrões comuns execute python scripts/defaults.py com configuração pública. Nunca publique prompts privados.

## Dados, atualização e reversão

Exporte conversas em JSON e Markdown antes de atualizar. No terminal use `/export conversa.json`, `/export conversa.md` e `/import conversa.json`. Guarde separadamente cópias de ~/.majeirkn (ou MAJEIRKN_HOME), documentos, fatos e configuração. O JSON de conversa não inclui a biblioteca. Proteja esses arquivos, que podem conter texto sensível.

O terminal, cada navegador e a WebView têm históricos separados. Mantenha a mesma origem, inclusive porta. A migração para IndexedDB conserva os dados antigos até a limpeza. Confira as conversas antes de apagar qualquer cópia. Restaurar o legado pode descartar alterações recentes. Para voltar, abra a revisão a18c50f em outra pasta com cópias dos dados anteriores. Use Markdown para consulta se o formato novo for incompatível. Veja também as precauções do APK.

O servidor usa loopback sem autenticação por sessão. Outros processos locais podem alcançá-lo. Evite dispositivos compartilhados e não exponha a porta à rede. A instalação e o download de modelos precisam de rede. O chat usa inferência local. O histórico salvo pode exceder o contexto enviado ao modelo.
