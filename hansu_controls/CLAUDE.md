# Hansu Controls website

Website for Hansu Controls: a public product catalogue plus an admin panel.
Client quotes are in Claude Docs, not in this repo. Scope is whatever the accepted quote says.

## Layout
- `hansu_service/`: Spring Boot 3 backend, Java 21, Maven wrapper. Package: `com.example.store`
  - `product/`: Product entity, public API (`ProductController`), admin API (`AdminProductController`)
  - `files/`: datasheet and drawing uploads (`FileStorage` interface, `LocalFileStorage` implementation)
  - `config/`: security (HTTP Basic on `/api/admin/**`), API error handling
- `hansu_web/`: React 19 + TypeScript + Vite frontend
  - `src/pages/`: public pages (catalogue, datasheet, drawing)
  - `src/admin/`: admin panel (product list and form, file upload)
  - `src/router.ts`: hash-based routes (`#/`, `#/products/:code/datasheet`, `#/admin`, ...)

## Commands
Backend (from `hansu_service/`):
- Run: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (needs MySQL on localhost:3306, db `store`)
- Test: `./mvnw test`

Frontend (from `hansu_web/`):
- Dev server: `npm run dev` (sends `/api` requests to localhost:8080)
- Build: `npm run build` (runs a type check, then the Vite build)
- Lint: `npm run lint` (oxlint)

## Conventions
- Flyway owns the database schema (`ddl-auto=validate`). Change the schema only through a new migration, never through Hibernate.
- The server rejects uploads over 20 MB with a 413. Datasheets are PDF only; drawings can be PDF, PNG, JPEG or WebP.
- A product is identified by its unique `code`. Inactive products don't appear on the public site.
- The admin password comes from `ADMIN_PASSWORD`; the backend won't start without it. In dev it is `admin-dev`.
- Never commit `.env` files, `.pem` files or credentials.

## Gotchas
- `.gitignore` excludes `*.sql` (to keep database dumps out of git), with an exception for `hansu_service/src/main/resources/db/migration/`. Put new migrations there, or they won't be tracked.
- `application-dev.properties` mentions a `docker-compose.yml` that isn't in the repo.
- Production file storage is planned to be Cloudflare R2 (only local storage exists so far).
