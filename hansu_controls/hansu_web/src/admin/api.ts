// Client for the admin APIs (backend: AdminCatalogueController, and the parked AdminProductController),
// plus the admin sign-in state.
import { useSyncExternalStore } from 'react'
import { ApiError } from '../data/products'

// ---------- Sign-in state ----------

interface Session {
  username: string
  /** Value of the Authorization header (HTTP Basic). */
  header: string
}

// Kept in sessionStorage so a reload doesn't sign you out; it is cleared when the tab closes.
const STORAGE_KEY = 'hansu.admin.session'
const listeners = new Set<() => void>()
let session: Session | null = readStored()

function readStored(): Session | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as Session) : null
  } catch {
    return null
  }
}

function setSession(next: Session | null) {
  session = next
  if (next) sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next))
  else sessionStorage.removeItem(STORAGE_KEY)
  listeners.forEach((l) => l())
}

export function useSession(): Session | null {
  return useSyncExternalStore(
    (l) => {
      listeners.add(l)
      return () => listeners.delete(l)
    },
    () => session,
  )
}

function basicHeader(username: string, password: string) {
  // btoa only takes Latin-1, so encode as UTF-8 first.
  const bytes = new TextEncoder().encode(`${username}:${password}`)
  return 'Basic ' + btoa(String.fromCharCode(...bytes))
}

/** Checks the credentials against the API and keeps them if they work. */
export async function signIn(username: string, password: string): Promise<void> {
  const header = basicHeader(username, password)
  await request('/api/admin/catalogues', { headers: { Authorization: header } }, false)
  setSession({ username, header })
}

export function signOut() {
  setSession(null)
}

// ---------- Requests ----------

/** 400/409 from the API: `errors` maps request fields (e.g. "title", "fileUrl") to messages. */
export class FieldErrors extends ApiError {
  readonly errors: Record<string, string>

  constructor(status: number, message: string, errors: Record<string, string>) {
    super(status, message)
    this.name = 'FieldErrors'
    this.errors = errors
  }
}

async function request<T>(path: string, init: RequestInit = {}, useSession = true): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  // Makes Spring Security answer 401 without a Basic challenge, so the browser shows no login popup.
  headers.set('X-Requested-With', 'XMLHttpRequest')
  if (useSession && session) headers.set('Authorization', session.header)

  const res = await fetch(path, { ...init, headers })
  if (res.status === 204) return undefined as T
  if (res.ok) return (await res.json()) as T

  if (res.status === 401) {
    if (useSession) setSession(null)
    throw new ApiError(401, useSession ? 'Your session has ended. Please sign in again' : 'Wrong username or password')
  }
  const body = (await res.json().catch(() => null)) as { detail?: string; errors?: Record<string, string> } | null
  const message = body?.detail ?? `Request failed (${res.status})`
  if (body?.errors) throw new FieldErrors(res.status, message, body.errors)
  throw new ApiError(res.status, message)
}

// ---------- Catalogues ----------

export interface AdminCatalogue {
  id: number
  title: string
  /** The uploaded PDF (/api/files/catalogues/…); send it back unchanged to keep the file. */
  fileUrl: string
  /** Where the public site serves the PDF, under the catalogue's title. */
  publicUrl: string
  sizeBytes: number
  createdAt: string | null
}

export interface CatalogueRequest {
  title: string
  fileUrl: string
}

/** Every catalogue in page order. */
export function listCatalogues(signal?: AbortSignal) {
  return request<AdminCatalogue[]>('/api/admin/catalogues', { signal })
}

/** Resolves to null when there is no catalogue with this id. */
export async function getCatalogue(id: number, signal?: AbortSignal): Promise<AdminCatalogue | null> {
  try {
    return await request<AdminCatalogue>(`/api/admin/catalogues/${id}`, { signal })
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null
    throw e
  }
}

/** Adds a catalogue at the end of the list. */
export function createCatalogue(body: CatalogueRequest) {
  return request<AdminCatalogue>('/api/admin/catalogues', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function updateCatalogue(id: number, body: CatalogueRequest) {
  return request<AdminCatalogue>(`/api/admin/catalogues/${id}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

/** Removes the catalogue from the site and deletes its PDF. */
export function deleteCatalogue(id: number) {
  return request<void>(`/api/admin/catalogues/${id}`, { method: 'DELETE' })
}

/** Saves a new page order. `ids` must list every catalogue once; the API answers 409 if the list changed meanwhile. */
export function reorderCatalogues(ids: number[]) {
  return request<AdminCatalogue[]>('/api/admin/catalogues/order', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ids }),
  })
}

// ---------- Products (parked) ----------

export interface AdminProductSummary {
  code: string
  name: string
  material: string
  active: boolean
}

export interface AdminProduct {
  code: string
  name: string
  material: string
  description: string | null
  datasheetUrl: string | null
  drawingUrl: string | null
  price: number | null
  active: boolean
  createdAt: string | null
}

export interface ProductRequest {
  code: string
  name: string
  material: string
  description: string | null
  datasheetUrl: string | null
  drawingUrl: string | null
  active: boolean
}

// ---------- Uploads ----------

export type FileKind = 'catalogue' | 'datasheet' | 'drawing'

export interface UploadedFile {
  url: string
  originalName: string
  size: number
  contentType: string
}

/** Must match spring.servlet.multipart.max-file-size in the backend. */
export const MAX_UPLOAD_BYTES = 20 * 1024 * 1024

/** Uploaded files are served from here; anything else in a file field is an external link. */
export const isUploadedUrl = (url: string) => url.startsWith('/api/files/')

/**
 * Uploads a file with progress (fetch can't report upload progress, so this uses XMLHttpRequest).
 * Rejects with FieldErrors (errors.file) for type/size problems.
 */
export function uploadFile(kind: FileKind, file: File, onProgress: (fraction: number) => void, signal?: AbortSignal): Promise<UploadedFile> {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open('POST', '/api/admin/files')
    xhr.setRequestHeader('Accept', 'application/json')
    xhr.setRequestHeader('X-Requested-With', 'XMLHttpRequest')
    if (session) xhr.setRequestHeader('Authorization', session.header)
    xhr.upload.onprogress = (e) => e.lengthComputable && onProgress(e.loaded / e.total)

    xhr.onload = () => {
      let body: { detail?: string; errors?: Record<string, string> } | UploadedFile | null = null
      try {
        body = JSON.parse(xhr.responseText)
      } catch {
        /* non-JSON error page */
      }
      if (xhr.status === 201 && body) return resolve(body as UploadedFile)
      if (xhr.status === 401) {
        setSession(null)
        return reject(new ApiError(401, 'Your session has ended. Please sign in again'))
      }
      const err = body as { detail?: string; errors?: Record<string, string> } | null
      const message = err?.detail ?? `Upload failed (${xhr.status})`
      reject(err?.errors ? new FieldErrors(xhr.status, message, err.errors) : new ApiError(xhr.status, message))
    }
    xhr.onerror = () => reject(new ApiError(0, 'Upload failed. Check your connection and try again'))
    xhr.onabort = () => reject(new DOMException('Upload cancelled', 'AbortError'))
    signal?.addEventListener('abort', () => xhr.abort())

    const form = new FormData()
    form.append('kind', kind)
    form.append('file', file)
    xhr.send(form)
  })
}

// ---------- Endpoints ----------

export function listProducts(signal?: AbortSignal) {
  return request<AdminProductSummary[]>('/api/admin/products', { signal })
}

/** Resolves to null when no product has this code. */
export async function getProduct(code: string, signal?: AbortSignal): Promise<AdminProduct | null> {
  try {
    return await request<AdminProduct>(`/api/admin/products/${encodeURIComponent(code)}`, { signal })
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null
    throw e
  }
}

export function createProduct(body: ProductRequest) {
  return request<AdminProduct>('/api/admin/products', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}

export function updateProduct(code: string, body: ProductRequest) {
  return request<AdminProduct>(`/api/admin/products/${encodeURIComponent(code)}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}
