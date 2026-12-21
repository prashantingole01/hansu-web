import { useEffect, useState } from 'react'

export type Route =
  | { page: 'catalog' }
  | { page: 'datasheet'; code: string }
  | { page: 'drawing'; code: string }
  | { page: 'admin' }
  | { page: 'admin-new' }
  | { page: 'admin-edit'; code: string }

export const paths = {
  catalog: () => '#/',
  datasheet: (code: string) => `#/products/${encodeURIComponent(code)}/datasheet`,
  drawing: (code: string) => `#/products/${encodeURIComponent(code)}/drawing`,
  admin: () => '#/admin',
  adminNew: () => '#/admin/new',
  adminEdit: (code: string) => `#/admin/products/${encodeURIComponent(code)}`,
}

function parse(hash: string): Route {
  let m = hash.match(/^#\/products\/([^/]+)\/(datasheet|drawing)$/)
  if (m) return { page: m[2] as 'datasheet' | 'drawing', code: decodeURIComponent(m[1]) }
  if (hash === '#/admin' || hash === '#/admin/') return { page: 'admin' }
  if (hash === '#/admin/new') return { page: 'admin-new' }
  m = hash.match(/^#\/admin\/products\/([^/]+)$/)
  if (m) return { page: 'admin-edit', code: decodeURIComponent(m[1]) }
  return { page: 'catalog' }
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
