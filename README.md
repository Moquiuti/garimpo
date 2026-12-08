# Garimpo

Bot de ofertas de afiliados para Mercado Livre e Shopee, desenvolvido com Java 21 e Spring Boot 3.

## Desenvolvimento

```powershell
Copy-Item .env.example .env
.\mvnw.cmd clean test
$env:DB_PASSWORD = "defina-localmente"
.\mvnw.cmd spring-boot:run
```

O PostgreSQL local pode ser iniciado com Docker Compose:

```powershell
docker compose --env-file .env up -d db
```

O arquivo `.env` é usado pelo Compose, não carregado automaticamente pelo Spring.
Credenciais devem ser fornecidas por variáveis de ambiente. Nunca versione `.env` ou valores reais.
O `.gitignore` cobre arquivos comuns de credenciais, mas não impede `git add -f`,
nem remove arquivos já rastreados ou segredos do histórico. Revise as alterações
antes de commitar e use variáveis ou um gerenciador de segredos para valores reais.

O schema é criado pelo Flyway em `src/main/resources/db/migration`. A tabela `app_config`
começa vazia; ainda não há implementação de criptografia para guardar credenciais nela.
`created_at` e `updated_at` recebem o horário de criação no banco; a aplicação deverá
atualizar `updated_at` ao modificar um registro.

## Coleta manual

`POST /api/rules/{id}/run-now` busca e grava os produtos da regra existente e
retorna os produtos salvos; não aplica filtros nem envia mensagens. A rota usa a
segurança padrão do Spring Security: autenticação e token CSRF são obrigatórios.
Sem configuração explícita de usuário, a senha temporária é gerada na inicialização.
Para criar uma regra de teste, registre primeiro um destino e uma regra diretamente
no banco; o cadastro pelo painel ainda não foi implementado.
O `marketplace` da regra é normalizado com `trim` + maiúsculas antes de selecionar
o coletor. Quando não há coletor compatível, a resposta 422 lista os marketplaces
disponíveis para diagnóstico.

O coletor informa `discount_pct` em pontos percentuais (por exemplo, 25,00 para
25%). Preço anterior ausente ou não positivo resulta em desconto desconhecido.
Vendas e avaliação ausentes permanecem nulas. A avaliação é lida somente quando
há um atributo numérico `RATING` de 0 a 5. A busca depende da disponibilidade e
dos controles de acesso atuais da API do Mercado Livre.

## CI e deploy no Railway

Cada push executa `./mvnw test` com Java 21 no GitHub Actions. Pull requests
para `main` também executam o CI; configure a proteção da branch para exigir
o check `CI / test` antes do merge.

Após o merge, o push em `main` executa o CI e o Railway detecta o commit. Para
que o deploy automático **aguarde o sucesso do CI**, habilite **Wait for CI**
nas configurações do serviço Railway; sem essa opção, o deploy pode começar
antes do fim dos testes. Um workflow cancelado pode não bloquear o deploy se
outro workflow do mesmo commit tiver sucesso. Consulte a
[documentação do Railway](https://docs.railway.com/deployments/github-autodeploys)
para os requisitos e o comportamento completo.

O deploy ainda não foi realizado. Após aprovação, no Railway:

1. Crie um projeto e um serviço PostgreSQL. Em seguida, crie o serviço da aplicação
   conectando o repositório GitHub `Moquiuti/garimpo` e a branch desejada; autorize
   o Railway no GitHub. Para o fluxo acima, selecione `main` e habilite
   **Wait for CI** nas configurações do serviço. Novos commits nessa branch
   acionam deploy automático.
2. No serviço da aplicação, configure as variáveis no Railway:
   - `SPRING_PROFILES_ACTIVE=railway`
   - `DATABASE_URL=${{Postgres.DATABASE_URL}}` (ajuste `Postgres` ao nome do serviço).
   - `ADMIN_USER` e `ADMIN_PASSWORD`: credenciais administrativas próprias, fornecidas
     como variáveis do Railway, nunca commitadas.
3. Configure um domínio no serviço quando desejar acesso HTTP. O Railway fornece
   `PORT`; o Spring usa essa porta (ou 8080 se ausente), independentemente do
   `EXPOSE` do Dockerfile. O Flyway aplica as migrações na inicialização.

`railway.json` seleciona o `Dockerfile`, que compila a aplicação no próprio build.
URLs `postgres://` e `postgresql://` são convertidas para JDBC sem colocar usuário
e senha na URL JDBC; o único parâmetro opcional de URL suportado é `sslmode`.
Também é possível usar `DATABASE_URL` JDBC com `DB_USER` e `DB_PASSWORD` separados.
Teste primeiro em um projeto de homologação: conectar uma branch ao Railway pode
iniciar um deploy imediatamente. O perfil `railway` exige usuário e senha de admin;
o projeto ainda não está pronto para operação de produção.

Os logs de console usam JSON ECS. Cada requisição recebe um `X-Correlation-Id`
gerado pelo servidor; o mesmo identificador acompanha os logs da execução. Na
inicialização, logs da aplicação e do Flyway compartilham um identificador.
Para coleta, os eventos `collection_started`, `collection_completed` e
`collection_failed` registram `correlation_id`, marketplace da regra (bruto e
normalizado), status da chamada ao marketplace quando disponível, tempo e
quantidades retornada/salva; não são registrados credenciais nem texto de oferta.
Avaliação de regras, fila, envio WhatsApp e seus logs/validações ainda não existem.
Não há endpoints de criação/edição de regra, destino ou webhook a validar; a
validação atual cobre o identificador da rota existente.