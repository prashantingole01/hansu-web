// Site content from the backend (GET /api/site, SiteController): the company details in the header and footer,
// and the home page's product tabs. The client's team edits both in the admin panel (#/admin/company, #/admin/photos).
import { useEffect, useSyncExternalStore } from 'react'

export interface Company {
  name: string
  /** An uploaded logo (/api/files/logos/…) or the site's own /logo.png. */
  logoUrl: string
  /** Full postal address, one line per entry. */
  address: string[]
  /** Short form for the top bar. */
  shortAddress: string
  /** Indian numbers written for reading, without +91. The first is the main number. */
  phones: string[]
  /** The first is the main address, shown in the top bar. */
  emails: string[]
}

export interface ProductPhoto {
  id: number
  name: string
  imageUrl: string
}

/** A tab under "Our Products". The API leaves out tabs with no products. */
export interface ProductGroup {
  id: number
  name: string
  photos: ProductPhoto[]
}

export interface SiteContent {
  company: Company
  productGroups: ProductGroup[]
}

// ---------- One request per page load, shared by the header, footer and home page ----------

interface State {
  data?: SiteContent
  error?: Error
  loading: boolean
}

let state: State = { loading: false }
const listeners = new Set<() => void>()

function setState(next: State) {
  state = next
  listeners.forEach((l) => l())
}

function load() {
  if (state.loading || state.data) return
  setState({ loading: true })
  fetch('/api/site', { headers: { Accept: 'application/json' } })
    .then(async (res) => {
      if (!res.ok) throw new Error(`Request failed (${res.status})`)
      return (await res.json()) as SiteContent
    })
    .then(
      (data) => setState({ data, loading: false }),
      (error: unknown) => setState({ error: error instanceof Error ? error : new Error(String(error)), loading: false }),
    )
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

/** The site content, loaded once and shared. `site` is undefined until it arrives (or if loading failed). */
export function useSite(): { site: SiteContent | undefined; error: Error | undefined; retry: () => void } {
  const current = useSyncExternalStore(subscribe, () => state)
  useEffect(load, [])
  return { site: current.data, error: current.error, retry: load }
}

// ---------- Helpers ----------

/** Digits of an Indian number without the leading 0 of a landline: what follows +91. */
const nationalDigits = (phone: string) => phone.replace(/\D/g, '').replace(/^0/, '')

/** Dial link with the India country code, so it also works for callers outside India. */
export const telHref = (phone: string) => `tel:+91${nationalDigits(phone)}`

/** The number as shown with +91: "+91 98215 50302", or "+91 22 2769 1234" for a landline written "022 2769 1234". */
export const displayPhone = (phone: string) => `+91 ${phone.trim().replace(/^0[\s-]*/, '')}`

/** Google Maps search for the company's full address. */
export const mapHref = (company: Company) =>
  `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent([company.name, ...company.address].join(', '))}`
