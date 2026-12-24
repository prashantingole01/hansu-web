import { useEffect, useState } from 'react'

export type Route =
  | { page: 'home' }
  | { page: 'catalogues' }
  | { page: 'catalog' }
  | { page: 'datasheet'; code: string }
  | { page: 'drawing'; code: string }
  | { page: 'admin' }
  | { page: 'admin-catalogue-new' }
  | { page: 'admin-catalogue-edit'; id: number }
  | { page: 'admin-products' }
  | { page: 'admin-new' }
  | { page: 'admin-edit'; code: string }

export type AdminRoute = Extract<Route, { page: `admin${string}` }>

export const isAdminRoute = (route: Route): route is AdminRoute => route.page.startsWith('admin')

export const paths = {
  home: () => '#/',
  catalogues: () => '#/catalogues',
  // Parked product catalogue (see CLAUDE.md): reachable by URL, not linked from the Phase 1 site.
  catalog: () => '#/products',
  datasheet: (code: string) => `#/products/${encodeURIComponent(code)}/datasheet`,
  drawing: (code: string) => `#/products/${encodeURIComponent(code)}/drawing`,
  // Admin home: the catalogue list.
  admin: () => '#/admin',
  adminCatalogueNew: () => '#/admin/catalogues/new',
  adminCatalogueEdit: (id: number) => `#/admin/catalogues/${id}`,
  // Parked product admin: reachable by URL, not linked from the Phase 1 admin.
  adminProducts: () => '#/admin/products',
  adminNew: () => '#/admin/new',
  adminEdit: (code: string) => `#/admin/products/${encodeURIComponent(code)}`,
}

function parse(hash: string): Route {
  if (hash === '#/catalogues' || hash === '#/catalogues/') return { page: 'catalogues' }
  let m = hash.match(/^#\/products\/([^/]+)\/(datasheet|drawing)$/)
  if (m) return { page: m[2] as 'datasheet' | 'drawing', code: decodeURIComponent(m[1]) }
  if (hash === '#/products' || hash === '#/products/') return { page: 'catalog' }
  if (hash === '#/admin' || hash === '#/admin/') return { page: 'admin' }
  if (hash === '#/admin/catalogues/new') return { page: 'admin-catalogue-new' }
  m = hash.match(/^#\/admin\/catalogues\/(\d+)$/)
  if (m) return { page: 'admin-catalogue-edit', id: Number(m[1]) }
  if (hash === '#/admin/products' || hash === '#/admin/products/') return { page: 'admin-products' }
  if (hash === '#/admin/new') return { page: 'admin-new' }
  m = hash.match(/^#\/admin\/products\/([^/]+)$/)
  if (m) return { page: 'admin-edit', code: decodeURIComponent(m[1]) }
  return { page: 'home' }
}

export function navigate(hash: string) {
  window.location.hash = hash
}

export function useRoute(): Route {
  const [route, setRoute] = useState(() => parse(window.location.hash))
  useEffect(() => {
    const onChange = () => {
      setRoute(parse(window.location.hash))
      window.scrollTo(0, 0)
    }
    window.addEventListener('hashchange', onChange)
    return () => window.removeEventListener('hashchange', onChange)
  }, [])
  return route
}
