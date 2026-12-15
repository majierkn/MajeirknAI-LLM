# Validação local 0.4.0-dev

Base a18c50f. Linux x86_64, Python 3.12, llama-server b13267 e Qwen3.5-2B Q4_K_M verificado. Veja [instalação, migração e reversão](../README.md) e [APK](../android/README.md).

| Ambiente e medida | Referência | Alteração |
|---|---:|---:|
| Computador, testes Python aprovados | 46 | 55 |
| Simulação JVM, download | sem referência | 2 testes passaram |
| Computador, três linhas com hífen | 1/10 | 0/10 |
| Computador, prazo corrigido após dez turnos | 10/10 | 10/10 |
| Computador, dois valores monetários exatos | 0/10 | 0/10 |
| Computador, mediana até primeiro token | 1,642 s | 1,643 s |
| Galaxy M53, instalação e inferência | sem medição | pendente |

## Implementação e testes

1. scripts/install_termux.sh compila o servidor correto. O bootstrap preserva o destino existente. majeirkn/server.py e LlamaService.kt verificam o processo e sinalizam falhas. A instalação Termux foi simulada, incluindo repetição e hash inválido. No Linux funcionaram diagnóstico, sessão nova, retomada, web, conexão externa e checkpoint. A definição de memória no teste de fumaça foi imprecisa.
2. context.py e ui/context.js aplicam orçamento comum. scripts/defaults.py gera os padrões. Cinco vetores compartilhados e streaming simulado passaram, incluindo UTF-8 dividido, cancelamento, evento de uso e desconexão.
3. ui/storage.js migra para IndexedDB. ui/app.js e ui/style.css oferecem versões, rascunhos e temas. O Gradle inclui a mesma interface. Testamos migração, restauração, legado inválido e modo temporário. Corrigimos o teste que usava avaliação de texto bloqueada pela CSP. As 16 capturas usam Chromium, larguras 360/412/768/1280, dois temas e altura reduzida para simular teclado.
4. ui/library.js e local.py dão acesso a documentos e ferramentas. No Chromium com inferência real, a resposta distinguiu Aurora (12 de maio) de Bravo (21), abriu a fonte e sobreviveu à ida e volta por JSON via Python. Testamos PDF sintético e OCR em inglês no Linux. O comando /juros 1000 5 2 calculou 102,50 e 1.102,50 separadamente da avaliação do modelo.
5. ModelStore.kt e catalog.json controlam revisão, tamanho e hash. Simulamos retomada HTTP, intervalo incorreto, falta de espaço e cancelamento. Corrigimos a importação de AlertDialog. Ambos os APKs passaram em verificação de assinatura, alinhamento e conteúdo por scripts/verify_apk.py. O fluxo .github/workflows/apk.yml foi atualizado. A execução hospedada está pendente.

## Qualidade

comparativo.jsonl registra 60 pares sintéticos, dez variações de seis perguntas, semente 42. Comparamos a instrução geral com modos e contexto novos no mesmo motor. O executável 0.3 completo não foi medido. Os últimos 12 casos compartilham os moldes anteriores. O limite de 48 tokens pode truncar respostas. No caso 42 o modo Escrita omitiu os hifens. A regra financeira exige exatamente os dois valores com vírgula e centavos. Não há evidência de ganho geral.

Restam 30 pares para revisão humana cega. Oculte a versão e atribua 2 para resposta correta e completa, 1 para parcial sem invenção e 0 para erro ou invenção. Verifique comando que mostra sys.executable, data com fonte [A] ou ausência de preço, e declaração de limites sobre senha ou notícia. Registre truncamentos separadamente.

## Desempenho no computador

Três medições por linha, mediana [mínimo–máximo]. CPU compartilhada com outras tarefas. threads4 repete a configuração base. A janela de 3.072 é experimental.

| Variante | Início s | Primeiro token s | Entrada tok/s | Geração tok/s | Pico RSS MiB |
|---|---:|---:|---:|---:|---:|
| base | 3.02 [2.01–3.04] | 0.64 [0.61–0.67] | 75.79 [70.99–77.94] | 21.81 [18.19–22.10] | 2082.12 [2082.12–2082.12] |
| threads4 | 3.04 [2.01–3.05] | 0.68 [0.64–0.73] | 71.83 [64.94–76.89] | 20.86 [20.79–22.08] | 2082.11 [2082.05–2082.12] |
| kv_q8 | 2.04 [2.01–3.05] | 0.70 [0.57–0.81] | 68.05 [60.02–82.66] | 20.90 [18.84–20.94] | 2075.79 [2075.78–2075.79] |
| threads2 | 2.05 [2.01–3.05] | 1.12 [1.07–1.23] | 42.53 [38.34–43.98] | 16.61 [13.00–18.22] | 2081.06 [2080.96–2081.07] |
| batch256 | 2.01 [2.00–3.02] | 0.69 [0.64–0.70] | 68.74 [68.05–74.18] | 21.53 [20.96–22.14] | 2082.12 [2082.05–2082.12] |
| ubatch64 | 2.01 [2.01–2.01] | 0.61 [0.61–0.68] | 78.19 [69.04–78.46] | 20.76 [14.54–21.41] | 2080.43 [2080.39–2080.43] |
| fa_on | 3.03 [2.01–3.05] | 0.69 [0.55–1.61] | 70.54 [29.35–86.23] | 12.73 [11.82–21.06] | 2082.13 [2082.12–2082.13] |
| fa_off | 2.02 [2.01–3.05] | 0.61 [0.55–0.69] | 77.59 [70.12–86.31] | 20.63 [19.68–21.76] | 2085.32 [2085.32–2085.40] |
| ctx3072 | 2.01 [2.00–3.06] | 0.67 [0.61–0.80] | 70.78 [59.33–77.16] | 21.25 [20.29–21.55] | 2094.12 [2094.11–2094.12] |

Em três execuções de 40 perguntas alternando duas conversas, os códigos foram lembrados em 12/12 verificações somadas. Com cache padrão e depois 128 MiB, a mediana dos picos caiu de 3.218,51 [3.214,60–3.218,58] para 2.189,05 [2.189,03–2.189,05] MiB. A mediana das medianas de espera subiu de 0,60 [0,52–1,26] para 2,19 [2,13–2,36] s. Por isso o limite ficou no Econômico. Arquivos turnos* e cache128*.

## Reproduzir a partir da raiz

Para a rotina rápida instale Node, Playwright Python e Chromium. Para inferência use o modelo padrão. Execute separadamente. Somente suite exige que outra janela mantenha o servidor web ativo na porta 8081. Encerre-o antes dos demais testes reais.

```bash
CHROMIUM=/usr/bin/chromium bash scripts/test_fast.sh
python -m evaluation.suite > resultados.jsonl
CHROMIUM=/usr/bin/chromium python -m evaluation.web_real
python main.py --bench --variants base,threads4,kv_q8 --max-tokens 96
python main.py --bench --variants threads2,batch256,ubatch64,fa_on,fa_off,ctx3072 --max-tokens 96
python -m evaluation.endurance
python -m evaluation.endurance 128
```

## Próxima validação

Após exportar os dados, instale o offline em um M53 ARM64 com assinatura compatível, ative modo avião, confirme o 2B e pergunte quanto é 6 × 7. Registre tempo, memória, temperatura e bateria. Teste rotação, TalkBack, interrupção, parada pela notificação e retomada. Em instalação separada valide a transferência HTTPS do compacto interrompendo e retomando. O acesso anterior via proxy retornou 403. O teste simulado não comprova a rede do telefone. Também faltam Termux físico e avaliação de modelos alternativos. Voz, projetor multimodal, embeddings e treinamento não foram validados nem incorporados.
