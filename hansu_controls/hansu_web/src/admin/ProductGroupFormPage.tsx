import { useEffect, useState, type FormEvent } from 'react'
import { navigate, paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'
import Field from './Field'
import { createGroup, FieldErrors, getGroup, renameGroup, type AdminGroup } from './api'
import { flashOnNextPage } from './flash'

/** Add a home page tab (id null) or rename one. */
export default function ProductGroupFormPage({ id }: { id: number | null }) {
  if (id === null) return <GroupForm initial={null} />
  return <EditLoader id={id} />
}

function EditLoader({ id }: { id: number }) {
  const { data, error, loading, retry } = useApi(`admin-product-group:${id}`, (signal) => getGroup(id, signal))

  if (error) return <main className="page"><LoadError error={error} onRetry={retry} /></main>
  if (loading || data === undefined) return <main className="page"><Loading label="Loading tab…" /></main>
  if (data === null) {
    return (
      <main className="page">
        <a className="back" href={paths.adminPhotos()}>← All products</a>
        <h1>Tab not found</h1>
        <p className="muted">It may have been deleted.</p>
      </main>
    )
  }
  return <GroupForm initial={data} />
}

function GroupForm({ initial }: { initial: AdminGroup | null }) {
  const isNew = initial === null
  const [name, setName] = useState(initial?.name ?? '')
  const [error, setError] = useState<string | undefined>()
  const [alert, setAlert] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const dirty = name !== (initial?.name ?? '')

  useEffect(() => {
    if (!dirty) return
    const onBeforeUnload = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => window.removeEventListener('beforeunload', onBeforeUnload)
  }, [dirty])

  async function submit(e: FormEvent) {
    e.preventDefault()
    setAlert(null)
    const trimmed = name.trim()
    if (!trimmed) {
      setError('Enter the tab name.')
      return
    }
    setError(undefined)
    setBusy(true)
    try {
      const saved = isNew ? await createGroup(trimmed) : await renameGroup(initial.id, trimmed)
      flashOnNextPage(isNew ? `Added the "${saved.name}" tab. Add products to show it on the website.` : `Renamed the tab to "${saved.name}".`)
      navigate(paths.adminPhotos())
    } catch (err) {
      if (err instanceof FieldErrors && err.errors.name) setError(err.errors.name)
      else setAlert(err instanceof Error ? err.message : String(err))
      setBusy(false)
    }
  }

  function cancel() {
    if (dirty && !window.confirm('Discard unsaved changes?')) return
    navigate(paths.adminPhotos())
  }

  return (
    <main className="page">
      <a className="back" href={paths.adminPhotos()}>← All products</a>

      <header className="page-head">
        <div>
          <p className="eyebrow">{isNew ? 'New tab' : 'Rename tab'}</p>
          <h1>{isNew ? 'Add a tab' : initial.name}</h1>
        </div>
      </header>

      {alert && <p className="form-alert" role="alert">{alert}</p>}

      <form className="admin-form photo-form" onSubmit={submit} noValidate>
        <section className="card form-section">
          <div className="form-grid">
            <Field
              label="Tab name"
              error={error}
              hint={isNew ? 'Shown as a tab under "Our Products", e.g. Flameproof. New tabs go at the end, and stay hidden on the website until they have a product.' : 'Shown as a tab under "Our Products".'}
              required
              wide
            >
              <input className="input" value={name} onChange={(e) => setName(e.target.value)} maxLength={40} required autoFocus aria-invalid={error ? true : undefined} />
            </Field>
          </div>
        </section>

        <div className="form-actions">
          <span className="muted small">{dirty ? 'Unsaved changes' : ''}</span>
          <button type="button" className="btn btn-outline" onClick={cancel}>Cancel</button>
          <button type="submit" className="btn" disabled={busy || !dirty}>{busy ? 'Saving…' : isNew ? 'Add tab' : 'Save'}</button>
        </div>
      </form>
    </main>
  )
}
