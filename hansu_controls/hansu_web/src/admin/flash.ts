// A short confirmation to show on the next admin page after navigating, e.g. 'Added "…"' on the catalogue list.
let pending: string | null = null

export function flashOnNextPage(message: string) {
  pending = message
}

/** Read it while rendering (React may render twice), then call clearFlash from an effect. */
export function peekFlash(): string | null {
  return pending
}

export function clearFlash() {
  pending = null
}
