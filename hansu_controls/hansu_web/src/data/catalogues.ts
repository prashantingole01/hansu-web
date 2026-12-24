// Catalogue PDFs listed on the public Catalogues page, from the backend (CatalogueController).
// The client's team adds, edits, reorders and deletes them in the admin panel (#/admin).

export interface Catalogue {
  id: number
  title: string
  /** Serves the PDF under the catalogue's title, e.g. /api/catalogues/3/Flameproof-Junction-Box.pdf. */
  fileUrl: string
  sizeBytes: number
}

/** Every catalogue in page order. */
export async function fetchCatalogues(signal?: AbortSignal): Promise<Catalogue[]> {
  const res = await fetch('/api/catalogues', { signal, headers: { Accept: 'application/json' } })
  if (!res.ok) throw new Error(`Request failed (${res.status})`)
  return (await res.json()) as Catalogue[]
}

const MB = 1024 * 1024

/** "3.4 MB", "820 KB". */
export function formatSize(bytes: number) {
  if (bytes >= MB) return `${(bytes / MB).toFixed(1)} MB`
  return `${Math.max(1, Math.round(bytes / 1024))} KB`
}

/** File name for Download, e.g. "Flameproof Start-Stop Push Button Station.pdf" (no characters files can't have). */
export function downloadName(title: string) {
  return `${title.replace(/[\\/:*?"<>|]+/g, '-').trim()}.pdf`
}
