# Garimpo

Bot de ofertas de afiliados para Mercado Livre e Shopee, desenvolvido com Java 21 e Spring Boot 3.

## Desenvolvimento

```powershell
Copy-Item .env.example .env
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

O PostgreSQL local pode ser iniciado com Docker Compose:

```powershell
docker compose --env-file .env up -d db
```

Credenciais devem ser fornecidas por variáveis de ambiente. Nunca versione `.env` ou valores reais.