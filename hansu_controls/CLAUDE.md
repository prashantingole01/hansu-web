# Hansu Controls website

Company website for Hansu Controls: a home page, a list of product catalogue PDFs, and an About Us page,
all editable by the client's team from an admin panel.

## Current scope: Phase 1
Phase 1 is the work we're doing now. The quote is in Claude Docs ("Quotation: Phase 1 - Hansu Controls Website";
the "Version 2 (23 Dec 2026)" tab is current, "Version 1" is kept for reference):
₹2,00,000 on the standard plan (₹2,20,000 or ₹2,40,000 if the client holds back 10%; Version 1 was ₹1,60,000),
live 3 weeks (15 working days) after the advance, working demo on day 10.
Build only what the quote lists. Anything else is a change request.

### Working on now: catalogue list
The home page design is done (still static data in `src/data/company.ts`). The catalogue list is built end to end:
- Public page at `#/catalogues`: one row per PDF with View (opens in a new tab) and Download, loaded from `/api/catalogues`.
- Backend: `catalogue/` package, `catalogues` table (`V4__catalogues.sql`), PDFs stored through `FileService` in the
  `catalogues` folder, 20 MB limit.
- Admin screen at `#/admin`: list in page order with up/down buttons, Edit, View and Delete; add/edit form with Title
  and PDF (Browse, then Upload, then Save). New catalogues go at the bottom.
- Still to do: load the client's 14 PDFs through the admin screen once they send them.
- Don't start About Us or the other admin screens yet.
- The quote prices the home page as editable from admin ("Home page with dynamic header", ₹20,000), so the home
  page's company details and product photos still have to move to the backend later.

### Full Phase 1 (later)
Public website:
- Home page with a header showing the company logo, name, address, email addresses and phone numbers, plus product photos
- Catalogue list of the client's 14 product catalogue PDFs; each opens in the browser and can be downloaded
- About Us page (quote Version 2, 23 Dec 2026):
  - Fixed sections, not edited from admin: brief history, type of manufacturing, key persons, product list
  - From admin: manufacturing and testing facilities (name, description, photo), machines (name, make and model,
    specification or capacity, quantity) and the customer list (name, logo, industry)
- Works on desktop, tablet and mobile; English only

Admin panel:
- Secure sign-in, with a screen to change the password
- Edit company details and product images; changes show on the site straight away
- Add, edit and remove catalogues, and upload each catalogue file (up to 20 MB)
- Add, edit and delete facilities, machines and customers shown on About Us (the fixed sections stay out of admin)

Hosting: one cloud server in Mumbai (for example AWS Lightsail) running the app, MySQL and the uploaded files,
with HTTPS on the client's existing domain, daily backups, uptime monitoring,
clean page addresses and page titles, and Google Search Console.

Not in Phase 1: product filters, datasheet and drawing pages, offline downloads, enquiry forms, email
notifications, online ordering or prices, ERP/CRM integration, logo design or content writing.

## Parked work: product catalogue
Tag `v0-product-catalogue` holds the earlier product catalogue build: products with code and material,
datasheet and drawing pages, and admin product editing. On `main` that code stays in place but is turned off:
- Don't link its pages (`datasheet`, `drawing`, admin product screens) from the Phase 1 site.
- Don't delete the `product/` package or the `products` tables. Later phases may bring the pages back.
- Phase 1 catalogues are a new entity (title, PDF file, display order), not `Product`.

## Layout
- `hansu_service/`: Spring Boot 4 backend, Java 21, Maven wrapper. Package: `com.example.store`
  - `catalogue/`: Phase 1 catalogue list. Public `GET /api/catalogues` and `GET /api/catalogues/{id}/{name}.pdf`
    (serves the PDF under its title); admin CRUD and `PUT /api/admin/catalogues/order` under `/api/admin/catalogues`
  - `files/`: file upload and storage (`FileStorage` interface, `LocalFileStorage` implementation). Reuse it for catalogue PDFs, the logo and photos.
  - `config/`: security (HTTP Basic on `/api/admin/**`), API error handling
  - `product/`: parked product catalogue code (see above)
- `hansu_web/`: React 19 + TypeScript + Vite frontend
  - `src/pages/`: public pages
  - `src/components/SiteHeader.tsx`, `SiteFooter.tsx`, `site.css`: top bar, sticky header (logo + menu) and footer, shared by every public page. Add new pages to the `NAV` list in `SiteHeader.tsx`.
  - `src/data/company.ts`: company details, registration numbers, ISO badges, product photos (static until the admin panel edits them)
  - `src/data/catalogues.ts`: public catalogue list client (`/api/catalogues`), size and file name helpers
  - `src/pageTitle.ts`: per-page browser tab titles (the hash router keeps one HTML page)
  - Shared page frame classes (`site-page`, `site-container`, `site-page-head`) live in `site.css`
  - `src/admin/`: admin panel. `#/admin` is the catalogue list; the parked product admin is at `#/admin/products` (not linked)
  - `src/router.ts`: hash-based routes

## Commands
Backend (from `hansu_service/`):
- Run: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (needs MySQL on localhost:3306, db `store`)
- Test: `./mvnw test`

Frontend (from `hansu_web/`):
- Dev server: `npm run dev` (sends `/api` requests to localhost:8080)
- Build: `npm run build` (runs a type check, then the Vite build)
- Lint: `npm run lint` (oxlint)

## Conventions
- Flyway owns the database schema (`ddl-auto=validate`). Change the schema only through a new migration in `hansu_service/src/main/resources/db/migration/`, never through Hibernate.
- `.gitignore` excludes `*.sql` (to keep database dumps out of git), with an exception for that migration folder. Put migrations anywhere else and they won't be tracked.
- Never commit `.env` files, `.pem` files or credentials.

## Phase 1 changes still to make to the existing code
- Store the admin user in the database. Today the password comes from `ADMIN_PASSWORD` (`admin-dev` in dev), which a password-change screen can't update.
- Production keeps uploads on the server's own disk (`LocalFileStorage`), not Cloudflare R2.

## Gotchas
- `application-dev.properties` mentions a `docker-compose.yml` that isn't in the repo. Locally, MySQL runs in the
  Docker container `store-mysql` (`docker start store-mysql`).
- `BackendApplicationTests` boots the whole app with no profile, so it has no database address and fails in
  `./mvnw test`. The other tests don't need a database.
- Uploads that are never saved to a catalogue (uploaded, then Cancel) stay in the uploads folder; nothing cleans them up yet.
