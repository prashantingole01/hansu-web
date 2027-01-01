# Hansu Controls website

Company website for Hansu Controls: a home page and a list of product catalogue PDFs, editable by the client's
team from an admin panel. An About Us page may follow later.

## Current scope: Phase 1 = home page + catalogue list
Decided 2026-12-25: Phase 1 is the "Home + catalogue list" tier, ₹1,20,000, 50% advance and 50% at go-live
(no demo instalment, nothing held back). Included extras: 3 months of defect fixes, the admin guide, a recorded
one-hour training, and uploading their 14 catalogues. About Us is not in Phase 1 (later, quoted separately).
The quote in Claude Docs ("Quotation: Phase 1 - Hansu Controls Website") still shows Version 2 (₹2,00,000 with
About Us); its wording for the home page, catalogue list, admin and hosting is what this tier covers.
Build only what this scope lists. Anything else is a change request, built on `unpaid-extras` (see Branches).

## Branches: paid and unpaid work
- `main` holds only the paid scope. It is what goes on the client's server, and what they get at handover.
- `unpaid-extras` = `main` + work the client hasn't paid for, each restored there by reverting the commit that
  removed it from `main`:
  - The earlier product catalogue (product list, datasheet and drawing pages, admin product screens,
    `/api/products`): revert of 618f531. Tag `v0-product-catalogue` still holds the original build.
  - Reordering (decided 2026-12-25): the ← → tab arrows and ↑ ↓ product arrows on `/admin/photos`, the ↑ ↓
    catalogue arrows on `/admin`, and `PUT /api/admin/catalogues/order`, `/api/admin/product-groups/order` and
    `/api/admin/product-groups/{id}/order`: revert of a34278a. On `main`, everything keeps the order it was added in.
  - The change-password screen (decided 2026-12-25): `/admin/password`, its "Change password" link in the admin
    menu, and `GET /api/admin/account` and `PUT /api/admin/account/password`: revert of 713a2cc. The quote still
    lists "a screen to change the password"; the user chose not to update the quote.
  - Moving products between tabs (decided 2026-12-25): the Tab dropdown on the Edit product form, and
    `PUT /api/admin/product-photos/{id}` accepting a new `groupId` (the product goes to the end of that tab):
    revert of bf9b9c5. On `main` the Edit form shows the tab as text and the API answers 400 to a different
    `groupId`; the Add product form still has the Tab dropdown. On `unpaid-extras` a move into a full tab
    (30 products) is refused too: 75f575d for the API, and the merge ec7b53d marks full tabs "(full)" in the Edit
    form's dropdown. Bring both along when moving goes to `main`.
- Paid work goes on `main`. Afterwards, merge `main` into `unpaid-extras` to keep it current.
- Unpaid work (a change request, or About Us before it's paid) goes on `unpaid-extras` or a branch from it.
- Never merge `unpaid-extras` into `main` until the client pays. Then merge or cherry-pick just the paid feature.
- Keep this file the same on both branches: change it on `main` and merge.
- `main`'s git history still contains the product catalogue (first commit). At handover, give the client the files
  of `main` in a fresh repository, not this repository with its history.
- `phase1-home-and-catalogues` is retired (merged into `main`).

### Built so far: home page, catalogue list, admin sign-in, clean page addresses
Home page, editable from admin (decided 2026-12-24):
- Header details come from `GET /api/site`: logo, name, full address, short address (top bar), phone numbers, emails.
  Admin screen `/admin/company`. Only these are editable: the tagline, ISO text and badges, and registration numbers
  (GSTIN, GeM, Udyam) stay fixed in `src/data/company.ts`.
- Product photos are tabs with products (name + photo), also from `/api/site`. Admin screen `/admin/photos`: add,
  rename and delete tabs; add, edit (name and photo) and delete products. A product stays in the tab it was added to.
  New tabs and products go at the end (reordering and moving between tabs are on `unpaid-extras`). A tab can only be deleted once it is empty; empty tabs are hidden on the website.
- A tab holds at most 30 products (decided 2026-12-25, given free on `main`): `MAX_PHOTOS_PER_TAB` in
  `ProductPhotoService`, sent to admin as each tab's `maxPhotos`. The API refuses the 31st with a 400 on `groupId`;
  on `/admin/photos` a full tab's "+ Add product" is greyed out with the note "This tab is full", and the Add product
  form marks full tabs "(full)" in its Tab dropdown so they can't be picked. Editing a product in a full tab still works.
- At most 10 tabs (decided 2026-12-26, given free on `main`): `MAX_TABS` in `ProductPhotoService`.
  `GET /api/admin/product-groups` answers `{groups, maxTabs}`, and the API refuses the 11th tab with a 409. On
  `/admin/photos` "+ Add tab" is greyed out with the note "The home page has 10 tabs, the most it can hold."
- On the website, tabs that don't fit on one line wrap onto a second line on tablets and desktops. On phones (760 px
  and narrower) the tab bar stays one line and scrolls sideways, faded at an edge with more tabs beyond it
  (`HomePage.tsx` sets `data-more-left` / `data-more-right` on the tab list).
- Product photos are made smaller on upload (decided 2026-12-28, given free on `main`): `files/ImageShrinker` stores
  them at most 800 px on the longest side (`FileKind.PRODUCT_PHOTO`'s `maxImageSide`), as JPEG (quality 0.85), or as
  PNG when the photo has see-through parts. It turns phone photos upright from their EXIF orientation, and re-saving
  drops their metadata (GPS position too). A photo is never made heavier: an upload lighter than its re-saved version
  is kept as uploaded, if it is at most 1600 px. Over 100 megapixels, or unreadable: refused (415). The 5 MB upload
  limit stays (decided). The logo and catalogues are stored as uploaded. TwelveMonkeys ImageIO (pure Java, BSD) reads
  the CMYK JPEGs and WebP files that Java's own ImageIO can't.
- Backend: `site/` package, tables `company_details` (one row), `product_groups`, `product_photos`
  (`V5__home_page.sql`, seeded with the old static data). Seeded logo and photos point at the frontend's own files
  (`/logo.png`, `/products/...`) until the admin uploads replacements.

Catalogue list, built end to end:
- Public page at `/catalogues`: one row per PDF with View (opens in a new tab) and Download, loaded from `/api/catalogues`.
- Backend: `catalogue/` package, `catalogues` table (`V4__catalogues.sql`), PDFs stored through `FileService` in the
  `catalogues` folder, 20 MB limit.
- Admin screen at `/admin`: list in page order with Edit, View and Delete; add/edit form with Title and PDF (Browse,
  then Upload, then Save). New catalogues go at the bottom (reordering is on `unpaid-extras`). A title is one line
  (like the company and tab fields), since it also becomes the PDF's file name when downloaded.
- At most 30 catalogues (decided 2026-12-25, given free on `main`): `MAX_CATALOGUES` in `CatalogueService`.
  `GET /api/admin/catalogues` answers `{catalogues, maxCatalogues}`, and the API refuses the 31st with a 409. On
  `/admin` a full list's "+ Add catalogue" is greyed out with the note "The list is full"; `/admin/catalogues/new`
  checks first and shows "The list is full" before any PDF is uploaded. Editing and deleting still work.
- Risky PDFs are refused (decided 2026-12-28): `files/PdfCheck` (Apache PDFBox, Apache licence) looks through every
  object of an uploaded PDF and refuses scripts, actions that start a program, hidden or attached files, XFA forms and
  embedded Flash: 415 with "This PDF contains scripts or attached files, which a catalogue doesn't need. Save it again
  with "Print to PDF" and upload that." PDFs that need a password to open, or can't be read, are refused too. Links,
  "open at page 1" and copy restrictions are fine: PDFs from Chrome, LibreOffice and Ghostscript (PDF/A too) pass. Each
  refusal is logged as a warning. What is inside fonts and images isn't checked (no virus scanner, decided). A 19 MB,
  160-page PDF takes about 0.6 s.

Admin sign-in (decided 2026-12-24):
- One admin user in the `admin_users` table (`V6__admin_users.sql`, `account/` package), password stored as bcrypt.
  On a start with an empty table, the app creates it from `ADMIN_USERNAME` (default `admin`) and `ADMIN_PASSWORD`
  (`admin-dev` in dev), and refuses to start if `ADMIN_PASSWORD` is empty. Once the user exists, both are ignored.
- The sign-in page starts with an empty Username field (decided 2026-12-28), so it gives no hint of the username. It
  helps most with an `ADMIN_USERNAME` other than `admin`, worth choosing at go-live.
- On `main` there is no change-password screen. To change or reset the password: delete the `admin_users` row and
  restart with a new `ADMIN_PASSWORD`.
- Strong password rule (decided 2026-12-26, part of "secure sign-in"): on that first start the app refuses to start
  if `ADMIN_PASSWORD` breaks `account/PasswordRules`: 12 to 64 characters (at most 72 bytes), without the username or
  the company name "hansu", and not in `common-passwords.txt` (46,145 passwords of 12+ characters from SecLists' 1
  million list, MIT, licence in the file's header). A ready-made `{bcrypt}...` value can't be checked and is let
  through. Dev switches the check off (`app.admin.check-password-strength=false`), since `admin-dev` is too short.
- Lockout (decided 2026-12-26): 5 wrong passwords from one address within 15 minutes block that address from admin
  for 15 minutes (`config/SignInLockout`, counts in memory, a restart clears them). Blocked requests get 429 with
  Retry-After and "Too many wrong passwords. Try again in N minutes." before the password is checked; a right password
  clears the count; requests without a password (the website) are never blocked; each block is logged as a warning.
  `server.forward-headers-strategy=native` makes the app count the visitor's own address behind an HTTPS web server
  (Caddy or nginx) at go-live; without it everyone would share one address and one bot would block the real admin.
- Overall pause (decided 2026-12-28, part of "secure sign-in"), against a botnet whose thousands of addresses each stay
  under the 5-try block: 20 wrong passwords from all addresses together within an hour pause admin sign-in for an hour
  (`SignInLockout.MAX_FAILURES_OVERALL`, `PAUSE`). During it, a request with a password gets 429 with Retry-After and
  "Sign-in is paused for security. Try again in N minutes." (the user's choice) before the password is checked, even a
  right one. Addresses that signed in with the right password within 30 days skip the pause (decided; their own block
  still applies). They are remembered in memory (at most 100, IPv6 by /64), so after a restart, or from a new address
  such as mobile data, the pause applies. Each pause is logged as a warning and keeps the attack check red.
- Inactivity sign-out (decided 2026-12-28, part of "secure sign-in"): after 30 minutes without mouse, keyboard or touch
  activity (an upload's progress counts too), an admin tab forgets the password and shows the sign-in page with "You
  were signed out after 30 minutes without activity. Please sign in again." A minute before, a notice at the top offers
  "Stay signed in". `admin/IdleSignOut.tsx`, with the clock in `admin/api.ts` (`IDLE_MINUTES`). Each tab keeps its own
  clock in sessionStorage, and a reload after 30 idle minutes doesn't sign back in. It runs only in the browser: HTTP
  Basic keeps no session on the server that could expire.
- On `unpaid-extras`, the change-password screen at `/admin/password` (linked in the admin menu) asks for the
  current password; the new one must differ from the current one and meet the same `PasswordRules` as the first
  password (f666282 on `unpaid-extras`; bring it along when the screen goes to `main`).
- No "forgot password" (decided).

Rate limits for public traffic (decided 2026-12-28):
- `config/RateLimiter` and `RateLimitFilter`: each address may send 600 requests a minute and download 500 MB of
  stored files (catalogue PDFs, photos) an hour, counted in bytes since PDF viewers fetch one PDF in many pieces. A full
  browse of 10 full tabs is about 310 requests. Signed-in admin calls (`/api/admin/**`) aren't counted.
- Over a limit: 429 with Retry-After and "Too many requests from your network. Please try again after some time." (the
  user's wording), as JSON for API calls (the home and catalogue pages show it) and as a plain page otherwise.
- The public API (`/api/site`, `/api/catalogues/**`, `/api/files/**`) answers HEAD as well as GET (decided 2026-12-28),
  for link checkers and download managers. A HEAD on a stored file or PDF counts like downloading it (the app still
  reads the file), so HEAD can't get round the download limit.
- Counts are in memory (a restart clears them) for at most 20,000 addresses, IPv6 by /64. Refusals are logged as a
  warning at most every 10 minutes per address. Behind the HTTPS web server it counts each visitor's own address
  (`server.forward-headers-strategy=native`), like the lockout.

Alerts for blocks and floods (decided 2026-12-28, goes with the quote's uptime monitoring):
- `config/AttackCheck`, at `GET /actuator/attacks` (public, like `/actuator/health`): 200 `{"status":"CLEAR"}`, or 503
  `{"status":"ATTACK"}` for 15 minutes after the last wrong-password block or rate-limit refusal (any one counts,
  decided), and for as long as sign-in is paused. The public answer has no times (decided 2026-12-28: they would let an
  attacker watch their attack work and time the next wave). With the admin password (`curl -u admin
  https://<domain>/actuator/attacks`) it adds `lastSignInBlock`, `lastRateLimit`, `signInPausedUntil` and `clearsAt`, in
  India time. Addresses are never shown, only logged.
- Admin change log (decided 2026-12-28, from the OWASP review): `config/AdminAudit` writes one INFO line per change made
  in the admin panel, once it is saved: "Admin change by <user> from <address>: deleted catalogue 12 "..."". Logged:
  uploads, catalogues added/changed/deleted, tabs added/renamed/deleted, products added/changed/deleted, and company
  details (which fields, with their new values). Typed text is put on one line and cut to 100 characters, so it can't
  forge log lines. The services call `AdminAudit.record`; a new admin change should too. On the server:
  `hansu-logs admin` (any day, today included). On `unpaid-extras`, e543a71 adds the lines for reordering, moving a
  product to another tab, the password change and product catalogue items: bring them along with those features.
- Admin activity table (decided 2026-12-29, given free on `main`): `activity/` package, table `admin_activity` (V7).
  One row per admin add, change or delete on the website (POST/PUT/PATCH/DELETE under `/api/admin`, uploads left
  out: they change nothing until saved), SUCCESS or FAILURE with the reason the admin was told
  (`ActivityReasonAdvice`), and only the fields that changed, old and new, as JSON (each value cut to 300 characters).
  The services call `Activity.describe` first, so a failure still says what was tried, then `Activity.changed` per
  field; when they never got that far, `ActivityRecorder` takes the action and item from the address. Replaced or
  deleted photos and logos stay on disk until their row expires (`Activity.keepFile`); PDFs are deleted as before.
  Rows older than a year are deleted as new ones come in, with the old files only they kept (`ActivityStore`). Times
  are UTC in the database; `sudo hansu-logs activity [days]` shows India time. A new admin change should call
  `Activity` too.
- The uptime monitor set up at go-live watches it next to `/actuator/health`, so its usual "down" alert says blocks or
  floods are happening (decided: no email from the app). It is not part of `/actuator/health`, which stays UP during
  an attack. `management.endpoints.web.exposure.include=health,attacks`: nothing else under `/actuator` is exposed.

Clean page addresses:
- `src/router.ts` uses the History API: `/catalogues`, `/admin/photos/3`, no `#/` (the site was never live with
  `#/` addresses, so nothing redirects them). An unknown address shows a "Page not found" page (with a noindex tag).
- In production, Spring Boot serves the website from the same jar (decided): `./mvnw -Pwebsite package` builds
  `hansu_web` into it. `config/WebsiteConfig` answers page addresses with `index.html`, caches `/assets/**` for a
  year and sends everything else no-cache. An unknown `/api/...` address is still a 404 (401 when not signed in).

Still to do:
- Load the client's 14 PDFs through the admin screen once they send them.
- Client material for the home page, uploaded through admin: a larger or vector logo (the current one is 122×41),
  original product photos (the current ones are cut from their product sheet and enlarged), photos for the two
  products that only have dimension drawings (WP Start Stop PB Station, FRP PB Station with Ammeter), and the
  official ISO badge files (replaced in `public/badges/`, not through admin).
- Go-live: the Mumbai server, HTTPS on their domain, daily backups, uptime monitoring (two monitors: `/actuator/health`
  for the site, `/actuator/attacks` for blocks and floods), Google Search Console. The app runs as the plain jar (built
  from `main` with `-Pwebsite`) under systemd, behind Caddy for HTTPS, with MySQL installed on the server; not Docker
  (decided 2026-12-28), so the server's automatic security updates patch Java and MySQL too. The steps and the files
  to copy onto the server are in `deploy/` (see Layout).
- Deliverables: admin guide (PDF, mention the limits: 10 tabs, 30 products per tab, 30 catalogues; product photos are
  made smaller automatically, to 800 px; the password rule; the public rate limits and their message; the 15-minute
  block after 5 wrong passwords and the hour's pause after 20 from anywhere; the sign-out after 30 minutes without
  activity; what an attack alert means and what to do; why a catalogue PDF can be refused and how to save it again),
  recorded one-hour training, hosting and domain in the client's name.
- Don't start About Us or its admin screens (not paid).

### Phase 1 scope in full
Public website:
- Home page with a header showing the company logo, name, address, email addresses and phone numbers, plus product photos
- Catalogue list of the client's 14 product catalogue PDFs; each opens in the browser and can be downloaded
- Works on desktop, tablet and mobile; English only

Admin panel:
- Secure sign-in, with a screen to change the password (the screen is on `unpaid-extras`, see Branches)
- Edit company details and product images; changes show on the site straight away
- Add, edit and remove catalogues, and upload each catalogue file (up to 20 MB)

Hosting: one cloud server in Mumbai (for example AWS Lightsail) running the app, MySQL and the uploaded files,
with HTTPS on the client's existing domain, daily backups, uptime monitoring,
clean page addresses and page titles, and Google Search Console.

Built beyond the quote's wording and kept in the paid scope (decided 2026-12-25): product tab management (add,
rename, delete tabs; add, delete products), the footer's registration numbers, ISO badges and map link, and the
limits of 10 tabs, 30 products per tab and 30 catalogues, shrinking product photos on upload (2026-12-28), and the
admin activity table (2026-12-29).
Reordering and moving products between tabs were moved to `unpaid-extras` the same day.

Not in Phase 1: About Us, product filters, datasheet and drawing pages, offline downloads, enquiry forms, email
notifications, online ordering or prices, ERP/CRM integration, logo design or content writing.

About Us, if the client buys it later (quote Version 2, 23 Dec 2026): fixed sections (brief history, type of
manufacturing, key persons, product list), plus admin screens for facilities (name, description, photo), machines
(name, make and model, specification or capacity, quantity) and customers (name, logo, industry).

## Layout
- `deploy/`: the go-live files, copied onto the server (not part of the build). `README.md` has the setup steps in
  order, the checks before handover and how to restore a backup. `hansu.service` (systemd: starts the jar, read-only
  except `/var/lib/hansu`), `hansu.env.example` (the settings, with `<...>` blanks for the passwords; the filled-in
  copy lives only on the server), `Caddyfile` (HTTPS for the domain, passes each visitor's address), `Caddyfile.preview` (decided 2026-12-30:
  the same on the server's static IP, with Let's Encrypt's short-lived IP certificate, for showing the client the site
  before the domain moves), `backup.sh`
  (nightly database dump, 30 days kept, plus an rclone copy of it and the uploads off the server), `daily-logs.sh`
  (decided 2026-12-29: each night files the day's logs in `/var/log/hansu/{app,caddy,backup,mysql}/<date>.log`,
  compresses older days and deletes days past 90; the app and Caddy from the journal, MySQL from its error log, the
  backup's cron line writes its own day file; systemd's start/stop/crash lines get their time added), and keeps a
  one-line summary of each day in `/var/log/hansu/summary.log` (counts only, kept for good). The Caddyfile logs every
  visitor request (passwords and cookies blanked by Caddy, response headers left out), so the visitor log holds IP
  addresses: hence 90 days, journal too. `hansu-logs` (installed in `/usr/local/bin`, needs jq) reads any day or today
  the same way: `summary`, `history`, `problems`, `show <source>`, `visitor <ip>`, `admin`, `follow`, and
  `sudo hansu-logs check` for the server's log and backup setup. Both scripts take env overrides (`LOG_DIR`,
  `JOURNALCTL`, `APP_UNIT`, ...), which is how they were tested on a laptop with `systemd-run --user` units.
- `hansu_service/`: Spring Boot 4 backend, Java 21, Maven wrapper. Package: `com.hansucontrols.service` (renamed from
  the starter's `com.example.store` on 2026-12-28; Maven `com.hansucontrols:service`, jar `target/hansucontrols.jar`)
  - `site/`: home page content. Public `GET /api/site` (company details + tabs with products, no-cache); admin
    `/api/admin/company`, `/api/admin/product-groups` (tabs) and `/api/admin/product-photos`
  - `catalogue/`: Phase 1 catalogue list. Public `GET /api/catalogues` and `GET /api/catalogues/{id}/{name}.pdf`
    (serves the PDF under its title); admin CRUD under `/api/admin/catalogues`
  - `files/`: file upload and storage (`FileStorage` interface, `LocalFileStorage` implementation). Each `FileKind`
    has its own folder, types and size limit: catalogue PDFs 20 MB, logo 2 MB, product photos 5 MB (PNG, JPEG, WebP).
    `ImageShrinker` (with `ExifOrientation`) makes product photos smaller before they are stored; `PdfCheck` refuses
    PDFs with scripts or hidden files.
  - `activity/`: the admin activity table (`AdminActivity`, `Activity` for the services, `ActivityRecorder` writing one
    row per admin change, `ActivityStore` keeping a year of rows)
  - `account/`: the admin user (`admin_users`), first-start creation (`AdminBootstrap`) and the strong-password rule
    (`PasswordRules`, with `resources/com/hansucontrols/service/account/common-passwords.txt`). On `unpaid-extras` also
    `GET /api/admin/account` and `PUT /api/admin/account/password`
  - `config/`: security (HTTP Basic on `/api/admin/**`, users from `account/`, the wrong-password lockout in
    `SignInLockout` and `SignInLockoutFilter`, the security headers, the public rate limits in `RateLimiter` and
    `RateLimitFilter`, the uptime monitor's attack check `AttackCheck`), API error handling, serving the built website
    (`WebsiteConfig`)
  - On `unpaid-extras` only: `product/` (the product catalogue API) and the datasheet and drawing upload kinds
  - `db/migration/V1`–`V3` create the product tables. They stay on `main` too (Flyway's history can't lose them),
    unused there.
- `hansu_web/`: React 19 + TypeScript + Vite frontend, npm name `hansucontrols.web`
  - `src/pages/`: public pages
  - `src/components/SiteHeader.tsx`, `SiteFooter.tsx`, `site.css`: sticky header (logo + menu), the top bar under it (moved there 2027-01-01) and footer, shared by every public page; their page background is `--site-bg` (soft navy, 2027-01-01; the admin keeps `--bg`). Add new pages to the `NAV` list in `SiteHeader.tsx`.
  - `src/data/site.ts`: `useSite()` loads `/api/site` once per page load, shared by the header, footer and home page; phone and map link helpers
  - `src/data/company.ts`: the details admin doesn't edit: tagline, ISO standard and badges, registration numbers
  - `src/data/catalogues.ts`: public catalogue list client (`/api/catalogues`), size and file name helpers
  - `src/data/http.ts`: `ApiError`, `getJson` (used by `site.ts` and `catalogues.ts`; on a 429 its error carries the
    server's message, see `isRateLimited`) and `isPdf`
  - `src/pageTitle.ts`: per-page browser tab titles (the site is one HTML page)
  - Shared page frame classes (`site-page`, `site-container`, `site-page-head`) live in `site.css`
  - `src/admin/`: admin panel. Menu, in this order: Company (`/admin/company`), Products (`/admin/photos`, the home
    page tabs), Catalogues (`/admin`, also the page that opens after sign-in), then the user name and Sign out
    (`unpaid-extras` adds Change password, `/admin/password`). On the Products screen, messages about a tab show
    inside that tab's section. On `unpaid-extras`, the product catalogue admin is at `/admin/products` (not linked).
  - `src/router.ts`: page addresses (`paths` builds them, `parse` reads them). A plain `<a href="/...">` inside the
    site moves without a page reload; links to `/api/`, files, other sites or new tabs are left to the browser.

## Commands
Backend (from `hansu_service/`):
- Run: `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev` (needs MySQL on localhost:3306, db `store`)
- Test: `./mvnw test`
- Production jar with the website inside: `./mvnw -Pwebsite package` (runs `npm ci` and `npm run build` in
  `hansu_web/`), then `java -jar target/hansucontrols.jar` with the database and `ADMIN_PASSWORD` set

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
- The database names differ (decided 2026-12-29): production uses database `catalogue` and MySQL user `hansu-store`,
  and runs the app as the Linux user `hansu-user` (`deploy/`); dev keeps database and user `store` (`application-dev.properties`, the `store-mysql` container,
  `~/store-uploads`), names left over from the starter app.
- `application-dev.properties` mentions a `docker-compose.yml` that isn't in the repo. Locally, MySQL runs in the
  Docker container `store-mysql` (`docker start store-mysql`).
- No test starts the whole app or needs a database. The starter's `HansuControlsApplicationTests` did, without a
  database address, so it always failed; it was deleted (2026-12-29). A new migration or entity is checked by starting
  the jar against the dev database: with `ddl-auto=validate` the app refuses to start if a table doesn't match.
- Uploads that are never saved (uploaded, then Cancel, on any admin form) stay in the uploads folder; nothing cleans them up yet.
- The seeded logo and product photos (`/logo.png`, `/products/...`) are frontend files. Once the admin replaces one, the
  API only accepts uploads, so it can't be set back to the frontend file except by SQL.
- `./mvnw -Pwebsite package` runs `npm ci`, which deletes and reinstalls `hansu_web/node_modules`.
- The "Page not found" page comes back with HTTP 200 (the server can't tell which page addresses exist). The noindex
  tag keeps it out of Google; Search Console may list such addresses as "soft 404".
- Uploaded product photos are decoded and uploaded PDFs are read, so a test that uploads one needs a real file
  (`files/TestImages`, e.g. `SMALL_PNG`; `files/TestPdfs`, e.g. `SIMPLE`, and risky ones such as `scriptOnOpen()`);
  a few header bytes are refused as damaged.
- `@WebMvcTest` classes `@Import(TestAdminUser.class)` (admin / `test-pass`), because security now reads users from
  the database.
- Test classes with the same setup share one Spring context, and so one `SignInLockout` and one `RateLimiter`: a test
  that sends wrong passwords, or hundreds of requests, should use its own remote address (`SignInLockoutWebTest` and
  `RateLimitWebTest` do), or it blocks 127.0.0.1 for the rest. `RateLimitWebTest` also runs its `RateLimiter` on a
  clock that doesn't move (`@TestBean`), since on the real clock a slow moment refills a request and breaks exact counts.
  The tests sharing a context must also send fewer than 20 wrong passwords in all, or the overall pause stops their
  admin requests; `SignInPauseWebTest` has its own `SignInLockout` (`@TestBean`) for that reason.
- Admin activity in tests: a service test inside `ActivityDrafts.start(...)` acts as an admin request, so old photos and
  logos are kept instead of deleted, and `ActivityDrafts.changes()` shows what was recorded. `@WebMvcTest` classes
  record nothing unless they `@MockitoBean ActivityStore` (as `ActivityWebTest` does).
- `/actuator/attacks` answers 503 while blocks or floods are recent. Never use it as a server health check (a load
  balancer or restart script would take the site down during an attack): that is `/actuator/health`.
- Locally, 5 wrong passwords on the admin sign-in block you for 15 minutes too, and 20 from anywhere within an hour
  pause sign-in for an hour (unless you signed in successfully before); restarting the backend clears both.
- Every response but stored files and catalogue PDFs carries a Content-Security-Policy (decided 2026-12-28,
  `SecurityConfig.CONTENT_SECURITY_POLICY`): scripts, styles, fonts, images and API calls only from the site itself,
  no inline scripts. Anything from another site (analytics, a map embed, a font CDN) or an inline script is blocked
  until the policy allows it. Vite's dev server doesn't send it: check such changes with the jar (`-Pwebsite`).
  PDFs are left out because `object-src 'none'` can stop Chrome's viewer from showing them. Referrer-Policy is
  `strict-origin-when-cross-origin`.
- The Maven wrapper checks the Maven it downloads against `distributionSha256Sum` in
  `.mvn/wrapper/maven-wrapper.properties`. When moving to another Maven version, change both lines: the new
  `distributionUrl` and the SHA-256 of that `-bin.zip`, checked against the SHA-512 Apache publishes for it.
- `pom.xml` pins Tomcat 11.0.30 (`tomcat.version`; Spring Boot 4.2.0 brings 11.0.27, with CVE-2026-118028). Remove the
  pin when moving to Spring Boot 4.2.1 or later, which brings 11.0.30 itself.
