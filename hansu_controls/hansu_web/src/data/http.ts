// Shared by the API clients of the website and the admin panel.
// In dev, Vite proxies /api to the Spring Boot app on :8080 (see vite.config.ts).

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

/** GETs a public JSON endpoint; any non-2xx answer becomes an ApiError. */
export async function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  const res = await fetch(path, { signal, headers: { Accept: 'application/json' } })
  if (!res.ok) throw new ApiError(res.status, `Request failed (${res.status})`)
  return res.json() as Promise<T>
}

/** True when a file URL points at a PDF (uploaded files keep their real extension). */
export const isPdf = (url: string) => /\.pdf($|[?#])/i.test(url)
