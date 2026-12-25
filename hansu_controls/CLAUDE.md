# Hansu Controls website

Company website for Hansu Controls: a home page, a list of product catalogue PDFs, and an About Us page,
all editable by the client's team from an admin panel.

## Current scope: Phase 1
Phase 1 is the work we're doing now. The quote is in Claude Docs ("Quotation: Phase 1 - Hansu Controls Website";
the "Version 2 (23 Dec 2026)" tab is current, "Version 1" is kept for reference):
₹2,00,000 on the standard plan (₹2,20,000 or ₹2,40,000 if the client holds back 10%; Version 1 was ₹1,60,000),
live 3 weeks (15 working days) after the advance, working demo on day 10.
Build only what the quote lists. Anything else is a change request.

### Built so far: home page, catalogue list, admin sign-in, clean page addresses
Home page, editable from admin (decided 2026-12-24):
- Header details come from `GET /api/site`: logo, name, full address, short address (top bar), phone numbers, emails.
  Admin screen `/admin/company`. Only these are editable: the tagline, ISO text and badges, and registration numbers
  (GSTIN, GeM, Udyam) stay fixed in `src/data/company.ts`.
- Product photos are tabs with products (name + photo), also from `/api/site`. Admin screen `/admin/photos`: add,
  rename, reorder and delete tabs; add, edit, move between tabs, reorder and delete products. A tab can only be deleted
  once it is empty; empty tabs are hidden on the website.
- Backend: `site/` package, tables `company_details` (one row), `product_groups`, `product_photos`
  (`V5__home_page.sql`, seeded with the old static data). Seeded logo and photos point at the frontend's own files
  (`/logo.png`, `/products/...`) until the admin uploads replacements.

Catalogue list, built end to end:
- Public page at `/catalogues`: one row per PDF with View (opens in a new tab) and Download, loaded from `/api/catalogues`.
- Backend: `catalogue/` package, `catalogues` table (`V4__catalogues.sql`), PDFs stored through `FileService` in the
  `catalogues` folder, 20 MB limit.
- Admin screen at `/admin`: list in page order with up/down buttons, Edit, View and Delete; add/edit form with Title
  and PDF (Browse, then Upload, then Save). New catalogues go at the bottom.

Admin sign-in (decided 2026-12-24):
- One admin user in the `admin_users` table (`V6__admin_users.sql`, `account/` package), password stored as bcrypt.
  On a start with an empty table, the app creates it from `ADMIN_USERNAME` (default `admin`) and `ADMIN_PASSWORD`
  (`admin-dev` in dev), and refuses to start if `ADMIN_PASSWORD` is empty. Once the user exists, both are ignored.
- Change-password screen at `/admin/password` (linked in the admin menu): asks for the current password; the new one
  must be 12 to 64 characters, differ from the current one and not contain the username.
- No "forgot password" (decided). To reset: delete the `admin_users` row and restart with `ADMIN_PASSWORD` set.

Clean page addresses:
- `src/router.ts` uses the History API: `/catalogues`, `/admin/photos/3`, no `#/`. Old `#/...` links are rewritten to
  the clean form. An unknown address shows a "Page not found" page (with a noindex tag).
- In production, Spring Boot serves the website from the same jar (decided): `./mvnw -Pwebsite package` builds
  `hansu_web` into it. `config/WebsiteConfig` answers page addresses with `index.html`, caches `/assets/**` for a
  year and sends everything else no-cache. An unknown `/api/...` address is still a 404 (401 when not signed in).

Still to do:
- Load the client's 14 PDFs through the admin screen once they send them.
- Client material for the home page, uploaded through admin: a larger or vector logo (the current one is 122×41),
  original product photos (the current ones are cut from their product sheet and enlarged), photos for the two
  products that only have dimension drawings (WP Start Stop PB Station, FRP PB Station with Ammeter), and the
  official ISO badge files (replaced in `public/badges/`, not through admin).
- Don't start About Us or its admin screens yet.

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
  - `site/`: home page content. Public `GET /api/site` (company details + tabs with products, no-cache); admin
    `/api/admin/company`, `/api/admin/product-groups` (tabs, their order, and each tab's product order) and
    `/api/admin/product-photos`
  - `catalogue/`: Phase 1 catalogue list. Public `GET /api/catalogues` and `GET /api/catalogues/{id}/{name}.pdf`
    (serves the PDF under its title); admin CRUD and `PUT /api/admin/catalogues/order` under `/api/admin/catalogues`
  - `files/`: file upload and storage (`FileStorage` interface, `LocalFileStorage` implementation). Each `FileKind`
    has its own folder, types and size limit: catalogue PDFs 20 MB, logo 2 MB, product photos 5 MB (PNG, JPEG, WebP).
  - `account/`: the admin user (`admin_users`), first-start creation (`AdminBootstrap`), `GET /api/admin/account`
    and `PUT /api/admin/account/password`
  - `config/`: security (HTTP Basic on `/api/admin/**`, users from `account/`), API error handling, serving the
    built website (`WebsiteConfig`)
  - `product/`: parked product catalogue code (see above)
- `hansu_web/`: React 19 + TypeScript + Vite frontend
  - `src/pages/`: public pages
  - `src/components/SiteHeader.tsx`, `SiteFooter.tsx`, `site.css`: top bar, sticky header (logo + menu) and footer, shared by every public page. Add new pages to the `NAV` list in `SiteHeader.tsx`.
  - `src/data/site.ts`: `useSite()` loads `/api/site` once per page load, shared by the header, footer and home page; phone and map link helpers
  - `src/data/company.ts`: the details admin doesn't edit: tagline, ISO standard and badges, registration numbers
  - `src/data/catalogues.ts`: public catalogue list client (`/api/catalogues`), size and file name helpers
  - `src/pageTitle.ts`: per-page browser tab titles (the site is one HTML page)
  - Shared page frame classes (`site-page`, `site-container`, `site-page-head`) live in `site.css`
  - `src/admin/`: admin panel. Menu, in this order: Company (`/admin/company`), Products (`/admin/photos`, the home
    page tabs), Catalogues (`/admin`, also the page that opens after sign-in), then Change password
    (`/admin/password`) beside the user name. The parked product admin is at `/admin/products` (not linked). On the
    Products screen, messages about a tab show inside that tab's section.
  - `src/router.ts`: page addresses (`paths` builds them, `parse` reads them). A plain `<a href="/...">` inside the
    site moves without a page reload; links to `/api/`, files, other sites or new tabs are left to the browser.

## Commands
Backend (from `hansu_service/`):
- Run: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (needs MySQL on localhost:3306, db `store`)
- Test: `./mvnw test`
- Production jar with the website inside: `./mvnw -Pwebsite package` (runs `npm ci` and `npm run build` in
  `hansu_web/`), then `java -jar target/backend-0.0.1-SNAPSHOT.jar` with the database and `ADMIN_PASSWORD` set

Frontend (from `hansu_web/`):
- Dev server: `npm run dev` (sends `/api` requests to localhost:8080)
- Build: `npm run build` (runs a type check, then the Vite build)
- Lint: `npm run lint` (oxlint)

## Conventions
- Flyway owns the database schema (`ddl-auto=validate`). Change the schema only through a new migration in `hansu_service/src/main/resources/db/migration/`, never through Hibernate.
- `.gitignore` excludes `*.sql` (to keep database dumps out of git), with an exception for that migration folder. Put migrations anywhere else and they won't be tracked.
- Never commit `.env` files, `.pem` files or credentials.

## Phase 1 changes still to make to the existing code
- Production keeps uploads on the server's own disk (`LocalFileStorage`), not Cloudflare R2.

## Gotchas
- `application-dev.properties` mentions a `docker-compose.yml` that isn't in the repo. Locally, MySQL runs in the
  Docker container `store-mysql` (`docker start store-mysql`).
- `BackendApplicationTests` boots the whole app with no profile, so it has no database address and fails in
  `./mvnw test`. The other tests don't need a database.
- Uploads that are never saved (uploaded, then Cancel, on any admin form) stay in the uploads folder; nothing cleans them up yet.
- The seeded logo and product photos (`/logo.png`, `/products/...`) are frontend files. Once the admin replaces one, the
  API only accepts uploads, so it can't be set back to the frontend file except by SQL.
- `./mvnw -Pwebsite package` runs `npm ci`, which deletes and reinstalls `hansu_web/node_modules`.
- The "Page not found" page comes back with HTTP 200 (the server can't tell which page addresses exist). The noindex
  tag keeps it out of Google; Search Console may list such addresses as "soft 404".
- `@WebMvcTest` classes `@Import(TestAdminUser.class)` (admin / `test-pass`), because security now reads users from
  the database.
