import { cloneElement, useCallback, useEffect, useId, useRef, useState, type FormEvent, type ReactElement } from 'react'
import { navigate, paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'
import FileUpload from './FileUpload'
import { createProduct, FieldErrors, getProduct, updateProduct, type AdminProduct, type ProductRequest } from './api'

// ---------- Form state ----------

interface FormState {
  code: string
  name: string
  material: string
  description: string
  active: boolean
  datasheetUrl: string
  drawingUrl: string
}

function toForm(p: AdminProduct | null): FormState {
  return {
    code: p?.code ?? '',
    name: p?.name ?? '',
    material: p?.material ?? '',
    description: p?.description ?? '',
    active: p?.active ?? true,
    datasheetUrl: p?.datasheetUrl ?? '',
    drawingUrl: p?.drawingUrl ?? '',
  }
}

const orNull = (s: string) => (s.trim() ? s.trim() : null)

function toRequest(f: FormState): ProductRequest {
  return {
    code: f.code.trim(),
    name: f.name.trim(),
    material: f.material.trim(),
    description: orNull(f.description),
    datasheetUrl: orNull(f.datasheetUrl),
    drawingUrl: orNull(f.drawingUrl),
    active: f.active,
  }
}

// A message to show after navigating to another form (e.g. "Product created" on the new edit page).
let flashAfterNavigate: string | null = null

// ---------- Page ----------

export default function ProductFormPage({ code }: { code: string | null }) {
  if (code === null) return <ProductForm initial={null} />
  return <EditLoader code={code} />
}

function EditLoader({ code }: { code: string }) {
  const { data, error, loading, retry } = useApi(`admin-product:${code}`, (signal) => getProduct(code, signal))

  if (error) return <main className="page"><LoadError error={error} onRetry={retry} /></main>
  if (loading || data === undefined) return <main className="page"><Loading label="Loading product…" /></main>
  if (data === null) {
    return (
      <main className="page">
        <a className="back" href={paths.admin()}>← All products</a>
        <h1>Product not found</h1>
        <p className="muted">No product with code <span className="code">{code}</span>. It may have been renamed.</p>
      </main>
    )
  }
  return <ProductForm initial={data} />
}

function ProductForm({ initial }: { initial: AdminProduct | null }) {
  const isNew = initial === null
  const [savedCode, setSavedCode] = useState(initial?.code ?? null)
  const [form, setForm] = useState(() => toForm(initial))
  const [baseline, setBaseline] = useState(() => JSON.stringify(toForm(initial)))
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [alert, setAlert] = useState<string | null>(null)
  const [flash, setFlash] = useState<string | null>(() => {
    const f = flashAfterNavigate
    flashAfterNavigate = null
    return f
  })
  const [busy, setBusy] = useState(false)
  const [pending, setPending] = useState({ datasheet: false, drawing: false })
  const topRef = useRef<HTMLDivElement>(null)

  const dirty = JSON.stringify(form) !== baseline || pending.datasheet || pending.drawing
  const onDatasheetPending = useCallback((p: boolean) => setPending((s) => ({ ...s, datasheet: p })), [])
  const onDrawingPending = useCallback((p: boolean) => setPending((s) => ({ ...s, drawing: p })), [])

  // Warn before closing the tab or reloading with unsaved changes.
  useEffect(() => {
    if (!dirty) return
    const onBeforeUnload = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => window.removeEventListener('beforeunload', onBeforeUnload)
  }, [dirty])

  useEffect(() => {
    if (!flash) return
    const t = setTimeout(() => setFlash(null), 3500)
    return () => clearTimeout(t)
  }, [flash])

  const set = <K extends keyof FormState>(key: K, value: FormState[K]) => setForm((f) => ({ ...f, [key]: value }))
  const text = (key: 'code' | 'name' | 'material' | 'description') => ({
    value: form[key],
    onChange: (e: { target: { value: string } }) => set(key, e.target.value),
    'aria-invalid': errors[key] ? true : undefined,
  })

  function showAlert(message: string) {
    setAlert(message)
    topRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setErrors({})
    setAlert(null)
    if (pending.datasheet || pending.drawing) {
      const which = [pending.datasheet && 'datasheet', pending.drawing && 'drawing'].filter(Boolean).join(' and ')
      showAlert(`You chose a ${which} file but haven't uploaded it. Click Upload, or Clear it, then save.`)
      return
    }
    setBusy(true)
    try {
      const body = toRequest(form)
      const saved = savedCode === null ? await createProduct(body) : await updateProduct(savedCode, body)
      const next = toForm(saved)
      setForm(next)
      setBaseline(JSON.stringify(next))
      if (saved.code !== savedCode) {
        // New product, or renamed: move to the URL for its current code.
        flashAfterNavigate = isNew ? 'Product created' : 'Product saved'
        setSavedCode(saved.code)
        navigate(paths.adminEdit(saved.code))
      } else {
        setFlash('Product saved')
      }
    } catch (err) {
      if (err instanceof FieldErrors) {
        setErrors(err.errors)
        showAlert(err.status === 409 ? err.message : 'Some fields need fixing. They are highlighted below.')
      } else {
        showAlert(err instanceof Error ? err.message : String(err))
      }
    } finally {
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
      <a className="back" href={paths.admin()}>← All products</a>

      <header className="page-head">
        <div>
          <p className="eyebrow">{isNew ? 'New product' : 'Edit product'}</p>
          <h1>{isNew ? 'Create product' : initial.name}</h1>
          {!isNew && (
            <p className="meta">
              <span className="code">{savedCode}</span>
              <span className={form.active ? 'badge badge-on' : 'badge badge-off'}>{form.active ? 'Active' : 'Inactive'}</span>
            </p>
          )}
        </div>
        {!isNew && form.active && savedCode && (
          <a className="btn btn-outline" href={paths.datasheet(savedCode)} target="_blank" rel="noreferrer">View in catalogue ↗</a>
        )}
      </header>

      {flash && <p className="form-flash" role="status">{flash}</p>}
      {alert && <p className="form-alert" role="alert">{alert}</p>}

      <form className="admin-form" onSubmit={submit}>
        <section className="card form-section">
          <h2>Basics</h2>
          <div className="form-grid">
            <Field label="Product code" error={errors.code} hint="Letters, digits, '.', '_' and '-'. Used in links." required>
              <input className="input mono" {...text('code')} required maxLength={50} pattern="[A-Za-z0-9._\-]+" />
            </Field>
            <Field label="Name" error={errors.name} required>
              <input className="input" {...text('name')} required maxLength={200} />
            </Field>
            <Field label="Material" error={errors.material} required>
              <input className="input" {...text('material')} required maxLength={100} list="material-suggestions" />
            </Field>
            <Field label="Description" error={errors.description} wide>
              <textarea className="input" rows={3} maxLength={5000} {...text('description')} />
            </Field>
            <div className="field wide">
              <label className="switch">
                <input type="checkbox" checked={form.active} onChange={(e) => set('active', e.target.checked)} />
                <span>
                  <strong>Active</strong>
                  <span className="muted"> — shown in the public catalogue</span>
                </span>
              </label>
            </div>
          </div>
          <datalist id="material-suggestions">
            {['EN8 Steel', 'SS 304', 'SS 316L', 'Aluminium 6061-T6', 'Brass CW617N', 'Phosphor Bronze', 'PTFE'].map((m) => <option key={m} value={m} />)}
          </datalist>
        </section>

        <section className="card form-section">
          <h2>Datasheet</h2>
          <FileUpload kind="datasheet" label="Datasheet PDF" value={form.datasheetUrl} onChange={(url) => set('datasheetUrl', url)} onPendingChange={onDatasheetPending} />
          {errors.datasheetUrl && <p className="field-error">{errors.datasheetUrl}</p>}
        </section>

        <section className="card form-section">
          <h2>Drawing</h2>
          <FileUpload kind="drawing" label="Drawing file" value={form.drawingUrl} onChange={(url) => set('drawingUrl', url)} onPendingChange={onDrawingPending} />
          {errors.drawingUrl && <p className="field-error">{errors.drawingUrl}</p>}
        </section>

        <div className="form-actions">
          <span className="muted small">{dirty ? 'Unsaved changes' : isNew ? '' : 'All changes saved'}</span>
          <button type="button" className="btn btn-outline" onClick={cancel}>Cancel</button>
          <button type="submit" className="btn" disabled={busy || (!dirty && !isNew)}>
            {busy ? 'Saving…' : isNew ? 'Create product' : 'Save changes'}
          </button>
        </div>
      </form>
    </main>
  )
}

function Field({ label, error, hint, required, wide, children }: {
  label: string
  error?: string
  hint?: string
  required?: boolean
  wide?: boolean
  children: ReactElement<{ id?: string; 'aria-describedby'?: string }>
}) {
  const id = useId()
  const noteId = `${id}-note`
  const note = error ?? hint
  return (
    <div className={wide ? 'field wide' : 'field'}>
      <label className="field-label" htmlFor={id}>
        {label}
        {required && <span className="req"><span aria-hidden="true"> *</span><span className="sr-only"> (required)</span></span>}
      </label>
      {cloneElement(children, { id, 'aria-describedby': note ? noteId : undefined })}
      {note && <span id={noteId} className={error ? 'field-error' : 'field-hint'}>{note}</span>}
    </div>
  )
}
