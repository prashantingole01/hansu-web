/** Loading and error placeholders shared by the pages. */

export function Loading({ label = 'Loading…' }: { label?: string }) {
  return (
    <div className="status" role="status">
      <span className="spinner" aria-hidden="true" />
      {label}
    </div>
  )
}

export function LoadError({ error, onRetry }: { error: Error; onRetry: () => void }) {
  return (
    <div className="status status-error" role="alert">
      <p>
        <strong>Couldn't load data.</strong> {error.message}. Check that the backend is running.
      </p>
      <button type="button" className="btn btn-outline" onClick={onRetry}>Try again</button>
    </div>
  )
}
