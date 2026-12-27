# Mimo · teste privado

A versão de teste usa uma função Node 24 e Postgres no projeto Neon `mimo-test`. O Mimo usa somente o Gemini para texto e imagem no Hyox. O Live Cam mantém a chave pessoal do aparelho e a conexão direta com o Google.

## Login e créditos

O app exige login Google no Firebase do projeto mimo-240d6. Configure o pacote Android, o certificado da compilação e o cliente OAuth Web no Firebase. O servidor valida a assinatura e a validade do token Firebase em cada pedido de saldo e geração. Não há convite nem cadastro manual de aparelho. Qualquer usuário com login Google válido nesse projeto pode consumir o saldo compartilhado.

A instalação mantém um identificador aleatório fora do backup. O banco guarda seu hash e os lançamentos. Sair da conta preserva o saldo no aparelho. Limpar os dados ou reinstalar pode gerar outro identificador. O limite geral continua valendo mesmo se o identificador mudar.

Cada instalação tem 20 créditos e uma imagem por 24 horas a partir do primeiro uso. O conjunto tem 40 créditos e duas imagens nas últimas 24 horas. Flash custa 1, Pro custa 2, Thinking custa 3 e imagem custa 10. Só pode haver um pedido por vez por instalação. Falhas após o envio ao provedor podem gastar créditos. O uso das APIs pessoais não consome esse saldo.

Com o Gemini, Thinking usa um planejamento e uma resposta final. O planejador escolhe de zero a dois auxiliares dentre funções e modelos permitidos. As tarefas leem os dados fornecidos, não executam código nem gravam arquivos. Os resultados são resumidos no histórico de atividade da sessão. O app envia até 24 mensagens recentes, com até 16 mil caracteres no total, e até 12 mil caracteres do arquivo de texto anexado. Imagens geradas devem ser baixadas para ficar salvas.

## Manutenção

- Execute `node --test server/server.test.mjs` com Node 24. Os testes simulam a API sem cobrar.
- A configuração inicial do banco está em schema.sql. A função usa o DATABASE_URL injetado pelo Neon. Implante index.mjs, auth.mjs e plugins.mjs juntos na raiz do ZIP na função mimo mantendo o segredo MIMO_SIGNING_KEY.
- budget-test.sql opera somente em uma cópia temporária da tabela e da função. Para preparar essa cópia, use a versão de schema.sql que o script de teste imprime com `node server/test-schema.mjs`. Execute o resultado completo na mesma sessão do editor SQL.

## Hyox

Na branch `backup/jaykhz-2026-12-16` do Hyox-bots, inicie com `npm start` usando a variável existente `GEMINI_API_KEY` do Mimic. A porta HTTP 25366 deve permanecer encaminhada pelo domínio HTTPS configurado. O GET /health confirma apenas que o processo atende. A consulta autenticada de modelos verifica se há um modelo de texto permitido.

A função assina cada pedido com o segredo Ed25519 `MIMO_SIGNING_KEY` em formato PEM PKCS8. A chave pública correspondente está em `src/mimo-gateway.mjs`. Em caso de troca, atualize os dois lados. Mantenha sincronizados os nomes dos modelos permitidos. Antes de desativar ou transferir o domínio, remova a configuração de assinatura da função para interromper o envio de conteúdo ao host.
