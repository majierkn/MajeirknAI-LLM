# Cartão do modelo — configuração da Majeirkn AI

| Campo | Valor |
|---|---|
| Nome da aplicação | Majeirkn AI |
| Modelo subjacente | Qwen3.5-2B |
| Quantização | Q4_K_M |
| Formato | GGUF |
| Arquivo | Qwen3.5-2B-Q4_K_M.gguf |
| Tamanho publicado | Aproximadamente 1,31 GB |
| Runtime | llama.cpp |
| Idioma de interface | Português do Brasil |
| Execução | Local no dispositivo após instalação |
| Contexto inicial | 2.048 tokens |

## Proveniência

Os pesos vêm de uma conversão GGUF de terceiros do modelo Qwen3.5-2B. A conversão altera o formato e a precisão numérica para inferência; não é um treinamento independente nem um fine-tuning feito por este projeto.

Consulte a ficha e a licença do modelo original antes de uso ou redistribuição: https://huggingface.co/Qwen/Qwen3.5-2B

Conversão usada: https://huggingface.co/SoAIHQ/Qwen3.5-2B-GGUF

## Limitações conhecidas

- Este protótipo está orientado a texto; não configura o projetor multimodal separado.
- Não inclui navegação na internet, pesquisa em tempo real ou leitura autônoma de arquivos. O usuário seleciona documentos para consulta.
- Pode produzir respostas incorretas ou inventar detalhes.
- O uso de RAM, aquecimento e velocidade ainda precisam de medição no aparelho-alvo.

## Versão testada

Apache-2.0, arquitetura qwen35, template do GGUF, revisão `377fa65bb36aa83414de1ab3b40f6f15b0324cdc`, 1.312.165.056 bytes, SHA-256 `a8b50de00b780c0f3c16f07cb041a1ecd678b6e22fd8cde91e57fe4b5031523b`. Testado em Linux x86_64 com llama.cpp b13267. O [catálogo](majeirkn/ui/catalog.json) também oferece 0.8B e 4B experimentais. Apenas os metadados desses dois foram conferidos.

Por padrão, 4 threads, temperatura 0,1, top_p 0,8, top_k 40, min_p 0,05 e penalidade de repetição 1,0. Raciocínio estendido desligado. Com saída de 512 e margem de 96, sobram 1.440 tokens para a entrada formatada. Turnos antigos podem sair da janela. Veja a [avaliação](evaluation/README.md) antes de escolher um perfil.
