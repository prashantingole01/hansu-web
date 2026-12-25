import { useEffect, useRef, useState, type FormEvent } from 'react'
import { navigate, paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'
import Field from './Field'
import FileUpload from './FileUpload'
import { createCatalogue, FieldErrors, getCatalogue, listCatalogues, updateCatalogue, type AdminCatalogue } from './api'
import { flashOnNextPage } from './flash'

/** Add a catalogue (id null) or edit one: a title and its PDF. Saving goes back to the list. */
export default function CatalogueFormPage({ id }: { id: number | null }) {
  if (id === null) return <NewLoader />
  return <EditLoader id={id} />
}

/** Checks there is room before showing the Add form, so nobody uploads a PDF that can't be saved. */
function NewLoader() {
  const { data, error, loading, retry } = useApi('admin-catalogue-room', listCatalogues)

  if (error) return <main className="page"><LoadError error={error} onRetry={retry} /></main>
  if (loading || data === undefined) return <main className="page"><Loading label="Loading…" /></main>
  if (data.catalogues.length >= data.maxCatalogues) {
    return (
      <main className="page">
        <a className="back" href={paths.admin()}>← All catalogues</a>
        <h1>The list is full</h1>
        <p className="muted">The Catalogues page can hold {data.maxCatalogues} catalogues. Delete one to make room for a new one.</p>
      </main>
    )
  }
  return <CatalogueForm initial={null} />
}

function EditLoader({ id }: { id: number }) {
  const { data, error, loading, retry } = useApi(`admin-catalogue:${id}`, (signal) => getCatalogue(id, signal))

  if (error) return <main className="page"><LoadError error={error} onRetry={retry} /></main>
  if (loading || data === undefined) return <main className="page"><Loading label="Loading catalogue…" /></main>
  if (data === null) {
    return (
      <main className="page">
        <a className="back" href={paths.admin()}>← All catalogues</a>
        <h1>Catalogue not found</h1>
        <p className="muted">It may have been deleted.</p>
      </main>
    )
  }
  return <CatalogueForm initial={data} />
}

function CatalogueForm({ initial }: { initial: AdminCatalogue | null }) {
  const isNew = initial === null
  const [title, setTitle] = useState(initial?.title ?? '')
  const [fileUrl, setFileUrl] = useState(initial?.fileUrl ?? '')
  const [pendingUpload, setPendingUpload] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [alert, setAlert] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const topRef = useRef<HTMLDivElement>(null)

  const dirty = title !== (initial?.title ?? '') || fileUrl !== (initial?.fileUrl ?? '') || pendingUpload

  // Warn before closing the tab or reloading with unsaved changes.
  useEffect(() => {
    if (!dirty) return
    const onBeforeUnload = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => window.removeEventListener('beforeunload', onBeforeUnload)
  }, [dirty])

  function showAlert(message: string) {
    setAlert(message)
    topRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setAlert(null)
    const found: Record<string, string> = {}
    if (!title.trim()) found.title = 'Enter a title.'
    if (pendingUpload) found.fileUrl = "You chose a PDF but haven't uploaded it. Click Upload, or Clear it."
    else if (!fileUrl) found.fileUrl = 'Upload the catalogue PDF.'
    setErrors(found)
    if (Object.keys(found).length > 0) {
      showAlert('Some fields need fixing. They are highlighted below.')
      return
    }

    setBusy(true)
    try {
      const body = { title: title.trim(), fileUrl }
      const saved = isNew ? await createCatalogue(body) : await updateCatalogue(initial.id, body)
      flashOnNextPage(isNew ? `Added "${saved.title}".` : `Saved "${saved.title}".`)
      navigate(paths.admin())
    } catch (err) {
      if (err instanceof FieldErrors) {
        setErrors(err.errors)
        showAlert(err.errors.fileUrl ?? 'Some fields need fixing. They are highlighted below.')
      } else {
        showAlert(err instanceof Error ? err.message : String(err))
      }
      setBusy(false)
    }
  }

  function cancel() {
    if (dirty && !window.confirm('Discard unsaved changes?')) return
    navigate(paths.admin())
  }

  return (
    <main className="page">
      <div ref={topRef} />
      <a className="back" href={paths.admin()}>← All catalogues</a>

      <header className="page-head">
        <div>
          <p className="eyebrow">{isNew ? 'New catalogue' : 'Edit catalogue'}</p>
          <h1>{isNew ? 'Add catalogue' : initial.title}</h1>
        </div>
        {!isNew && (
          <a className="btn btn-outline" href={initial.publicUrl} target="_blank" rel="noreferrer">View PDF ↗</a>
        )}
      </header>

      {alert && <p className="form-alert" role="alert">{alert}</p>}

      <form className="admin-form catalogue-form" onSubmit={submit} noValidate>
        <section className="card form-section">
          <div className="form-grid">
            <Field label="Title" error={errors.title} hint="Shown on the Catalogues page, and used as the file name when someone downloads it." required wide>
              <input className="input" value={title} onChange={(e) => setTitle(e.target.value)} maxLength={200} required aria-invalid={errors.title ? true : undefined} />
            </Field>
            <div className="field wide">
              <span className="field-label">
                Catalogue PDF
                <span className="req"><span aria-hidden="true"> *</span><span className="sr-only"> (required)</span></span>
              </span>
              <FileUpload kind="catalogue" label="Catalogue PDF" value={fileUrl} onChange={setFileUrl} onPendingChange={setPendingUpload} />
              {errors.fileUrl && <p className="field-error" role="alert">{errors.fileUrl}</p>}
            </div>
          </div>
        </section>

        <div className="form-actions">
          <span className="muted small">{dirty ? 'Unsaved changes' : ''}</span>
          <button type="button" className="btn btn-outline" onClick={cancel}>Cancel</button>
          <button type="submit" className="btn" disabled={busy || (!isNew && !dirty)}>
            {busy ? 'Saving…' : isNew ? 'Add catalogue' : 'Save changes'}
          </button>
        </div>
      </form>
    </main>
  )
}
