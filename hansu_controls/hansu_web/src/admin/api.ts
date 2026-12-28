// Client for the admin APIs (backend: AdminCatalogueController, AdminCompanyController, AdminProductPhotoController,
// AdminAccountController and the parked AdminProductController), plus the admin sign-in state.
import { useSyncExternalStore } from 'react'
import { ApiError } from '../data/http'

// ---------- Sign-in state ----------

interface Session {
  username: string
  /** Value of the Authorization header (HTTP Basic). */
  header: string
}

// Kept in sessionStorage so a reload doesn't sign you out; it is cleared when the tab closes, on Sign out, and after
// IDLE_MINUTES without activity (see IdleSignOut). Each tab keeps its own copy and its own clock.
const STORAGE_KEY = 'hansu.admin.session'
const ACTIVE_KEY = 'hansu.admin.lastActive'
export const IDLE_MINUTES = 30
const IDLE_LIMIT_MS = IDLE_MINUTES * 60_000
/** How long before the idle sign-out the warning shows. */
export const IDLE_WARNING_MS = 60_000

const listeners = new Set<() => void>()
let lastActive = readLastActive()
let session: Session | null = readStored()
let signOutNotice: string | null = null
// A reload after a long break doesn't bring the session back.
signOutIfIdle()

function readStored(): Session | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as Session) : null
  } catch {
    return null
  }
}

function readLastActive(): number {
  try {
    const stored = Number(sessionStorage.getItem(ACTIVE_KEY))
    if (stored > 0) return stored
  } catch {
    /* storage blocked: there is no session to keep either */
  }
  return Date.now()
}

function setSession(next: Session | null) {
  session = next
  if (next) {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(next))
    signOutNotice = null
    markActive(Date.now())
  } else {
    sessionStorage.removeItem(STORAGE_KEY)
    sessionStorage.removeItem(ACTIVE_KEY)
  }
  listeners.forEach((l) => l())
}

function markActive(now: number) {
  lastActive = now
  sessionStorage.setItem(ACTIVE_KEY, String(now))
}

/** Milliseconds left before the idle sign-out (0 once it is due). */
export function idleTimeLeft(now = Date.now()): number {
  return Math.max(0, lastActive + IDLE_LIMIT_MS - now)
}

/** Signs out when the admin has been idle for IDLE_MINUTES; true if it did. */
export function signOutIfIdle(now = Date.now()): boolean {
  if (!session || idleTimeLeft(now) > 0) return false
  signOutNotice = `You were signed out after ${IDLE_MINUTES} minutes without activity. Please sign in again.`
  setSession(null)
  return true
}

/**
 * The admin moved the mouse, typed, or an upload made progress: restarts the idle clock. Checks first, so the first
 * mouse move after the computer wakes from sleep can't keep a session that has already run out.
 */
export function noteActivity() {
  const now = Date.now()
  if (signOutIfIdle(now)) return
  if (now - lastActive >= 1000) markActive(now) // mouse moves come many times a second
}

/** Why the admin was signed out, for the sign-in page; null after a normal Sign out. */
export function getSignOutNotice(): string | null {
  return signOutNotice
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
  signOutNotice = null
  setSession(null)
}

/**
 * Changes the signed-in admin's password (backend: AdminAccountController). The request still signs in with the
 * current password; once it succeeds, the saved sign-in switches to the new one, so the admin stays signed in.
 * Rejects with FieldErrors (errors.currentPassword or errors.newPassword) when a field is wrong.
 */
export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  const current = session
  if (!current) throw new ApiError(401, 'Your session has ended. Please sign in again')
  await request('/api/admin/account/password', jsonBody('PUT', { currentPassword, newPassword }))
  setSession({ username: current.username, header: basicHeader(current.username, newPassword) })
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
  if (useSession && signOutIfIdle()) throw new ApiError(401, getSignOutNotice()!)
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

/** Options for a request with a JSON body. */
function jsonBody(method: 'POST' | 'PUT', body: unknown): RequestInit {
  return { method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }
}

/** Resolves to null when the API answers 404. */
async function orNull<T>(promise: Promise<T>): Promise<T | null> {
  try {
    return await promise
  } catch (e) {
    if (e instanceof ApiError && e.status === 404) return null
    throw e
  }
}

// ---------- Company details (site header and footer) ----------

export interface AdminCompany {
  name: string
  /** The current logo; send it back unchanged to keep it. */
  logoUrl: string
  /** Postal address, one line per entry. */
  address: string[]
  /** Short form for the top bar. */
  shortAddress: string
  /** Without +91; the first is the main number. */
  phones: string[]
  /** The first is the main address. */
  emails: string[]
  updatedAt: string | null
}

export type CompanyRequest = Omit<AdminCompany, 'updatedAt'>

export function getCompany(signal?: AbortSignal) {
  return request<AdminCompany>('/api/admin/company', { signal })
}

export function updateCompany(body: CompanyRequest) {
  return request<AdminCompany>('/api/admin/company', jsonBody('PUT', body))
}

// ---------- Home page tabs and their product photos ----------

export interface AdminPhoto {
  id: number
  groupId: number
  name: string
  /** The current photo; send it back unchanged to keep it. */
  imageUrl: string
}

/** A tab with all its products, in page order. Tabs with no products are hidden on the website. */
export interface AdminGroup {
  id: number
  name: string
  photos: AdminPhoto[]
  /** The most products the tab can hold; the API refuses one more. */
  maxPhotos: number
}

/** True when the tab can't take another product. */
export const isFull = (group: AdminGroup) => group.photos.length >= group.maxPhotos

export interface PhotoRequest {
  groupId: number
  name: string
  imageUrl: string
}

/** Every tab, and the most tabs the home page can hold; the API refuses one more. */
export interface AdminGroupList {
  groups: AdminGroup[]
  maxTabs: number
}

/** Every tab in page order, with its products. */
export function listGroups(signal?: AbortSignal) {
  return request<AdminGroupList>('/api/admin/product-groups', { signal })
}

export function getGroup(id: number, signal?: AbortSignal) {
  return orNull(request<AdminGroup>(`/api/admin/product-groups/${id}`, { signal }))
}

/** Adds a tab at the end. */
export function createGroup(name: string) {
  return request<AdminGroup>('/api/admin/product-groups', jsonBody('POST', { name }))
}

export function renameGroup(id: number, name: string) {
  return request<AdminGroup>(`/api/admin/product-groups/${id}`, jsonBody('PUT', { name }))
}

/** Deletes an empty tab; the API answers 409 if it still has products. */
export function deleteGroup(id: number) {
  return request<void>(`/api/admin/product-groups/${id}`, { method: 'DELETE' })
}

/** Saves the tab order. `ids` must list every tab once; 409 if the list changed meanwhile. */
export function reorderGroups(ids: number[]) {
  return request<AdminGroup[]>('/api/admin/product-groups/order', jsonBody('PUT', { ids }))
}

/** Saves the order of one tab's products. `ids` must list every product in the tab once. */
export function reorderPhotos(groupId: number, ids: number[]) {
  return request<AdminPhoto[]>(`/api/admin/product-groups/${groupId}/order`, jsonBody('PUT', { ids }))
}

export function getPhoto(id: number, signal?: AbortSignal) {
  return orNull(request<AdminPhoto>(`/api/admin/product-photos/${id}`, { signal }))
}

/** Adds a product at the end of its tab. */
export function createPhoto(body: PhotoRequest) {
  return request<AdminPhoto>('/api/admin/product-photos', jsonBody('POST', body))
}

/** A product moved to another tab goes to the end of that tab. */
export function updatePhoto(id: number, body: PhotoRequest) {
  return request<AdminPhoto>(`/api/admin/product-photos/${id}`, jsonBody('PUT', body))
}

/** Removes the product from the website and deletes its uploaded photo. */
export function deletePhoto(id: number) {
  return request<void>(`/api/admin/product-photos/${id}`, { method: 'DELETE' })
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

export interface AdminCatalogueList {
  /** Every catalogue in page order. */
  catalogues: AdminCatalogue[]
  /** The most catalogues the list can hold; the API refuses one more (409). */
  maxCatalogues: number
}

/** Every catalogue in page order, and the most the list can hold. */
export function listCatalogues(signal?: AbortSignal) {
  return request<AdminCatalogueList>('/api/admin/catalogues', { signal })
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

/** Adds a catalogue at the end of the list; the API answers 409 when the list is full. */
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

export type FileKind = 'catalogue' | 'logo' | 'product_photo' | 'datasheet' | 'drawing'

export interface UploadedFile {
  url: string
  originalName: string
  size: number
  contentType: string
}

const MB = 1024 * 1024

/** Must match each kind's limit in the backend's FileKind. */
export const UPLOAD_LIMITS: Record<FileKind, number> = {
  catalogue: 20 * MB,
  logo: 2 * MB,
  product_photo: 5 * MB,
  datasheet: 20 * MB,
  drawing: 20 * MB,
}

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
    xhr.upload.onprogress = (e) => {
      noteActivity() // a long upload is the admin still working
      if (e.lengthComputable) onProgress(e.loaded / e.total)
    }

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
