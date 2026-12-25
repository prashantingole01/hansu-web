// Clean page addresses (/catalogues, /admin/photos/3) with the browser's History API. The server answers every page
// address with index.html (backend: config.WebsiteConfig; in dev, the Vite server), and this file picks the page.
import { useMemo, useSyncExternalStore } from 'react'

export type Route =
  | { page: 'home' }
  | { page: 'catalogues' }
  | { page: 'catalog' }
  | { page: 'datasheet'; code: string }
  | { page: 'drawing'; code: string }
  | { page: 'not-found' }
  | { page: 'admin' }
  | { page: 'admin-catalogue-new' }
  | { page: 'admin-catalogue-edit'; id: number }
  | { page: 'admin-company' }
  | { page: 'admin-photos' }
  | { page: 'admin-photo-new'; groupId: number }
  | { page: 'admin-photo-edit'; id: number }
  | { page: 'admin-tab-new' }
  | { page: 'admin-tab-edit'; id: number }
  | { page: 'admin-password' }
  | { page: 'admin-products' }
  | { page: 'admin-new' }
  | { page: 'admin-edit'; code: string }

export type AdminRoute = Extract<Route, { page: `admin${string}` }>

export const isAdminRoute = (route: Route): route is AdminRoute => route.page.startsWith('admin')

export const paths = {
  home: () => '/',
  catalogues: () => '/catalogues',
  // Parked product catalogue (see CLAUDE.md): reachable by URL, not linked from the Phase 1 site.
  catalog: () => '/products',
  datasheet: (code: string) => `/products/${encodeURIComponent(code)}/datasheet`,
  drawing: (code: string) => `/products/${encodeURIComponent(code)}/drawing`,
  // Admin home: the catalogue list.
  admin: () => '/admin',
  adminCatalogueNew: () => '/admin/catalogues/new',
  adminCatalogueEdit: (id: number) => `/admin/catalogues/${id}`,
  // Home page content: the company details in the header and the product photo tabs.
  adminCompany: () => '/admin/company',
  adminPhotos: () => '/admin/photos',
  adminPhotoNew: (groupId: number) => `/admin/photos/new/${groupId}`,
  adminPhotoEdit: (id: number) => `/admin/photos/${id}`,
  adminTabNew: () => '/admin/photos/tabs/new',
  adminTabEdit: (id: number) => `/admin/photos/tabs/${id}`,
  adminPassword: () => '/admin/password',
  // Parked product admin: reachable by URL, not linked from the Phase 1 admin.
  adminProducts: () => '/admin/products',
  adminNew: () => '/admin/new',
  adminEdit: (code: string) => `/admin/products/${encodeURIComponent(code)}`,
}

/** The page for an address. A trailing slash is ignored; an address that matches nothing is "not found". */
export function parse(pathname: string): Route {
  const path = pathname.length > 1 ? pathname.replace(/\/+$/, '') : pathname
  const exact: Record<string, Route> = {
    '/': { page: 'home' },
    '/catalogues': { page: 'catalogues' },
    '/products': { page: 'catalog' },
    '/admin': { page: 'admin' },
    '/admin/catalogues/new': { page: 'admin-catalogue-new' },
    '/admin/company': { page: 'admin-company' },
    '/admin/photos': { page: 'admin-photos' },
    '/admin/photos/tabs/new': { page: 'admin-tab-new' },
    '/admin/password': { page: 'admin-password' },
    '/admin/products': { page: 'admin-products' },
    '/admin/new': { page: 'admin-new' },
  }
  if (exact[path]) return exact[path]

  let m = path.match(/^\/products\/([^/]+)\/(datasheet|drawing)$/)
  if (m) return { page: m[2] as 'datasheet' | 'drawing', code: decodeURIComponent(m[1]) }
  m = path.match(/^\/admin\/catalogues\/(\d+)$/)
  if (m) return { page: 'admin-catalogue-edit', id: Number(m[1]) }
  m = path.match(/^\/admin\/photos\/tabs\/(\d+)$/)
  if (m) return { page: 'admin-tab-edit', id: Number(m[1]) }
  m = path.match(/^\/admin\/photos\/new\/(\d+)$/)
  if (m) return { page: 'admin-photo-new', groupId: Number(m[1]) }
  m = path.match(/^\/admin\/photos\/(\d+)$/)
  if (m) return { page: 'admin-photo-edit', id: Number(m[1]) }
  m = path.match(/^\/admin\/products\/([^/]+)$/)
  if (m) return { page: 'admin-edit', code: decodeURIComponent(m[1]) }
  return { page: 'not-found' }
}

// ---------- Current address, shared by every useRoute() ----------

const listeners = new Set<() => void>()
const notify = () => listeners.forEach((l) => l())

// Addresses from before clean URLs (/#/catalogues) still work: swap them for the clean form, both on load and when
// one is opened while the site is already showing (the browser then changes only the hash, without a page load).
function replaceOldHashAddress() {
  if (!window.location.hash.startsWith('#/')) return false
  window.history.replaceState(null, '', window.location.hash.slice(1))
  return true
}
replaceOldHashAddress()

window.addEventListener('popstate', notify)
window.addEventListener('hashchange', () => {
  if (replaceOldHashAddress()) {
    window.scrollTo(0, 0)
    notify()
  }
})

/** Goes to an address inside the site without reloading the page, and starts at its top. */
export function navigate(path: string) {
  if (path === window.location.pathname + window.location.search) return
  window.history.pushState(null, '', path)
  window.scrollTo(0, 0)
  notify()
}

/**
 * Plain <a href="/catalogues"> links move within the site without a page reload. Left alone: links that open a new
 * tab or download, links with Ctrl/Cmd/Shift/Alt held, links to other sites, the API (PDFs, uploads) or a file,
 * and links to a spot on the current page (#contact).
 */
document.addEventListener('click', (e) => {
  if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return
  const a = (e.target as Element | null)?.closest?.('a')
  if (!a || !a.href || a.hasAttribute('download') || (a.target && a.target !== '_self')) return
  const url = new URL(a.href)
  if (url.origin !== window.location.origin) return
  if (url.pathname.startsWith('/api/') || /\.[a-z0-9]+$/i.test(url.pathname)) return
  if (url.hash && url.pathname === window.location.pathname) return
  e.preventDefault()
  navigate(url.pathname + url.search)
})

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

/** The page for the current address; re-renders when the address changes. */
export function useRoute(): Route {
  const pathname = useSyncExternalStore(subscribe, () => window.location.pathname)
  return useMemo(() => parse(pathname), [pathname])
}
