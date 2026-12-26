# Gestión de Reparto

Sistema web para repartidores: clientes, pedidos, ventas, cobros, stock por vehículo y rutas.

- `backend/`: Java 21+, Spring Boot, PostgreSQL, Flyway
- `frontend/`: Angular 21

## Desarrollo

1. Copiar `.env.example` a `.env` y completarlo.
2. Backend, en `http://localhost:8080`:
   - Sin Docker, con PostgreSQL embebido: `cd backend` y `./mvnw spring-boot:test-run`
   - Con Docker: `docker compose up --build`
3. Frontend, en `http://localhost:4200`: `cd frontend`, `npm install` y `npm start`

En Windows (PowerShell o CMD) usar `.\mvnw.cmd` en lugar de `./mvnw`.

El primer administrador se crea al arrancar con `ADMIN_EMAIL` y `ADMIN_PASSWORD`.

## Tests

- `cd backend` y `./mvnw test` (usa un PostgreSQL temporal, no toca tus datos)
- `cd frontend` y `npm test -- --watch=false`
