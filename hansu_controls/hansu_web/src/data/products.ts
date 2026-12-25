// Types and client for the backend products API (backend: ProductController / ProductDtos).
import { ApiError, getJson } from './http'

/** One row of the catalogue list. */
export interface ProductSummary {
  code: string
  name: string
  material: string
  description: string | null
}

export interface Product extends ProductSummary {
  /** Uploaded datasheet PDF, or null when none has been uploaded. */
  datasheetUrl: string | null
  /** Uploaded drawing (PDF or image), or null when none has been uploaded. */
  drawingUrl: string | null
}

/** Catalogue rows. Both filters are exact matches; empty means "any". */
export function fetchProducts(filters: { material?: string; description?: string }, signal?: AbortSignal) {
  const params = new URLSearchParams()
  if (filters.material) params.set('material', filters.material)
  if (filters.description) params.set('description', filters.description)
  const qs = params.toString()
  return getJson<ProductSummary[]>(`/api/products${qs ? `?${qs}` : ''}`, signal)
}

export function fetchMaterials(signal?: AbortSignal) {
  return getJson<string[]>('/api/products/materials', signal)
}

/** Distinct descriptions, limited to one material when given. */
export function fetchDescriptions(material: string, signal?: AbortSignal) {
  const qs = material ? `?material=${encodeURIComponent(material)}` : ''
  return getJson<string[]>(`/api/products/descriptions${qs}`, signal)
}

/** Resolves to null when no product has this code. */
export async function fetchProduct(code: string, signal?: AbortSignal): Promise<Product | null> {
  try {
    return await getJson<Product>(`/api/products/${encodeURIComponent(code)}`, signal)
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null
    throw e
  }
}
