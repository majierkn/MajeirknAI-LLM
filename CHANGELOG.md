# Evolução local a partir de a18c50f0ea3455a76455b34b2735ca282c0b57b4

## 1. Inicialização

Base com 46 testes verdes. O chat e a geração de APK existiam. O instalador compilava o alvo errado, o bootstrap removia dados, a conexão externa exigia pesos e a morte do processo não era propagada. Agora o instalador ativa uma versão testada por link atômico, o bootstrap recusa destino existente, o diagnóstico verifica o modelo, o servidor iniciado usa identidade por execução e o APK oferece parada explícita. No Linux b13267 a geração e o checkpoint funcionaram. Instalação no Termux, consumo, notificação e recuperação no M53 ainda requerem aparelho.
