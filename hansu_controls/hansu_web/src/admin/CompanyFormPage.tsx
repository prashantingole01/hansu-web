import { useEffect, useRef, useState, type FormEvent } from 'react'
import { paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'
import Field from './Field'
import FileUpload from './FileUpload'
import { FieldErrors, getCompany, updateCompany, type AdminCompany, type CompanyRequest } from './api'

/** Same rule as the backend (SiteDtos.PHONE): 10 digits, or a landline's 0 plus 10 digits; spaces and hyphens allowed. */
const PHONE = /^(?:0[ -]*)?(?:[0-9][ -]*){9}[0-9]$/
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/** The website's header details: logo, name, address, phone numbers and emails. */
export default function CompanyFormPage() {
  const { data, error, loading, retry } = useApi('admin-company', getCompany)

  if (error) return <main className="page"><LoadError error={error} onRetry={retry} /></main>
  if (loading || !data) return <main className="page"><Loading label="Loading company details…" /></main>
  return <CompanyForm initial={data} />
}

interface FormState {
  name: string
  logoUrl: string
  /** Textareas: one entry per line. */
  address: string
  shortAddress: string
  phones: string
  emails: string
}

const toForm = (c: AdminCompany): FormState => ({
  name: c.name,
  logoUrl: c.logoUrl,
  address: c.address.join('\n'),
  shortAddress: c.shortAddress,
  phones: c.phones.join('\n'),
  emails: c.emails.join('\n'),
})

const lines = (text: string) => text.split('\n').map((l) => l.trim()).filter(Boolean)

const toRequest = (f: FormState): CompanyRequest => ({
  name: f.name.trim(),
  logoUrl: f.logoUrl,
  address: lines(f.address),
  shortAddress: f.shortAddress.trim(),
  phones: lines(f.phones),
  emails: lines(f.emails),
})

/** Checks a list field: at least one line, at most `max`, each passing `valid`. Returns an error message or null. */
function checkLines(values: string[], what: { one: string; many: string; max: number }, valid?: (v: string) => string | null) {
  if (values.length === 0) return `Enter at least one ${what.one}.`
  if (values.length > what.max) return `Enter at most ${what.max} ${what.many} (you have ${values.length}).`
  for (const [i, v] of values.entries()) {
    const problem = valid?.(v)
    if (problem) return values.length > 1 ? `Line ${i + 1} ("${v}"): ${problem}` : problem
  }
  return null
}

/** API errors come per line, e.g. "phones[1]"; show them on the field, naming the line. */
function fromApiErrors(errors: Record<string, string>): Record<string, string> {
  const out: Record<string, string> = {}
  for (const [key, message] of Object.entries(errors)) {
    const m = key.match(/^(\w+)\[(\d+)\]$/)
    const field = m ? m[1] : key
    out[field] ??= m ? `Line ${Number(m[2]) + 1} ${message}.` : `${message.charAt(0).toUpperCase()}${message.slice(1)}.`
  }
  return out
}

function CompanyForm({ initial }: { initial: AdminCompany }) {
  const [saved, setSaved] = useState(() => toForm(initial))
  const [form, setForm] = useState(saved)
  const [pendingUpload, setPendingUpload] = useState(false)
  // Changing it remounts the logo upload, dropping a file chosen but not uploaded.
  const [uploadKey, setUploadKey] = useState(0)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [alert, setAlert] = useState<string | null>(null)
  const [flash, setFlash] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const topRef = useRef<HTMLDivElement>(null)

  const dirty = JSON.stringify(toRequest(form)) !== JSON.stringify(toRequest(saved)) || pendingUpload
  const set = <K extends keyof FormState>(key: K, value: FormState[K]) => {
    setForm((f) => ({ ...f, [key]: value }))
    setFlash(null)
  }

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
    setFlash(null)
    const body = toRequest(form)
    const found: Record<string, string> = {}
    if (!body.name) found.name = 'Enter the company name.'
    if (pendingUpload) found.logoUrl = "You chose a logo but haven't uploaded it. Click Upload, or Clear it."
    else if (!body.logoUrl) found.logoUrl = 'Upload the logo.'
    const address = checkLines(body.address, { one: 'line', many: 'lines', max: 5 }, (v) => (v.length > 100 ? 'is longer than 100 characters.' : null))
    if (address) found.address = address
    if (!body.shortAddress) found.shortAddress = 'Enter a short address for the top bar.'
    const phones = checkLines(body.phones, { one: 'phone number', many: 'phone numbers', max: 4 }, (v) =>
      PHONE.test(v) ? null : 'needs 10 digits, without +91, e.g. 98215 50302. A landline starts with 0, e.g. 022 2769 1234.',
    )
    if (phones) found.phones = phones
    const emails = checkLines(body.emails, { one: 'email address', many: 'email addresses', max: 4 }, (v) =>
      EMAIL.test(v) ? null : "isn't an email address, e.g. name@example.com.",
    )
    if (emails) found.emails = emails
    setErrors(found)
    if (Object.keys(found).length > 0) {
      showAlert('Some fields need fixing. They are highlighted below.')
      return
    }

    setBusy(true)
    try {
      const next = toForm(await updateCompany(body))
      setSaved(next)
      setForm(next)
      setFlash('Saved. The website shows the new details from its next page load.')
    } catch (err) {
      if (err instanceof FieldErrors) {
        setErrors(fromApiErrors(err.errors))
        showAlert(err.errors.logoUrl ?? 'Some fields need fixing. They are highlighted below.')
      } else {
        showAlert(err instanceof Error ? err.message : String(err))
      }
    } finally {
      setBusy(false)
    }
  }

  function discard() {
    if (!window.confirm('Discard your changes?')) return
    setForm(saved)
    setUploadKey((k) => k + 1)
    setErrors({})
    setAlert(null)
  }

  return (
    <main className="page">
      <div ref={topRef} />
      <header className="page-head">
        <div>
          <p className="eyebrow">Admin</p>
          <h1>Company details</h1>
          <p className="muted admin-intro">Shown in the website's top bar, header and footer, on every page.</p>
        </div>
        <a className="btn btn-outline" href={paths.home()} target="_blank" rel="noreferrer">View website ↗</a>
      </header>

      {flash && <p className="form-flash" role="status">{flash}</p>}
      {alert && <p className="form-alert" role="alert">{alert}</p>}

      <form className="admin-form company-form" onSubmit={submit} noValidate>
        <section className="card form-section">
          <div className="form-grid">
            <Field label="Company name" error={errors.name} hint="Next to the logo in the header, and in the footer." required wide>
              <input className="input" value={form.name} onChange={(e) => set('name', e.target.value)} maxLength={100} required aria-invalid={errors.name ? true : undefined} />
            </Field>
            <div className="field wide">
              <span className="field-label">
                Logo
                <span className="req"><span aria-hidden="true"> *</span><span className="sr-only"> (required)</span></span>
              </span>
              <FileUpload
                key={uploadKey}
                kind="logo"
                label="Logo"
                value={form.logoUrl}
                onChange={(url) => set('logoUrl', url)}
                onPendingChange={setPendingUpload}
                hint="Shown 40 pixels high, so a wide logo on a white or transparent background works best."
              />
              {errors.logoUrl && <p className="field-error" role="alert">{errors.logoUrl}</p>}
            </div>
          </div>
        </section>

        <section className="card form-section">
          <h2>Address</h2>
          <div className="form-grid">
            <Field label="Full address" error={errors.address} hint="One line per row, as on a letter. Up to 5 lines. Shown in the footer and used for the map link." required wide>
              <textarea className="input" rows={4} value={form.address} onChange={(e) => set('address', e.target.value)} required aria-invalid={errors.address ? true : undefined} />
            </Field>
            <Field label="Short address" error={errors.shortAddress} hint="For the top bar, e.g. Rabale MIDC, Navi Mumbai." required wide>
              <input className="input" value={form.shortAddress} onChange={(e) => set('shortAddress', e.target.value)} maxLength={60} required aria-invalid={errors.shortAddress ? true : undefined} />
            </Field>
          </div>
        </section>

        <section className="card form-section">
          <h2>Phone and email</h2>
          <div className="form-grid">
            <Field label="Phone numbers" error={errors.phones} hint="One per line, up to 4, without +91 (the website adds it). The first is shown in the top bar." required>
              <textarea className="input" rows={3} value={form.phones} onChange={(e) => set('phones', e.target.value)} required aria-invalid={errors.phones ? true : undefined} />
            </Field>
            <Field label="Email addresses" error={errors.emails} hint="One per line, up to 4. The first is shown in the top bar." required>
              <textarea className="input" rows={3} value={form.emails} onChange={(e) => set('emails', e.target.value)} required aria-invalid={errors.emails ? true : undefined} />
            </Field>
          </div>
        </section>

        <div className="form-actions">
          <span className="muted small">{dirty ? 'Unsaved changes' : ''}</span>
          <button type="button" className="btn btn-outline" onClick={discard} disabled={!dirty || busy}>Discard changes</button>
          <button type="submit" className="btn" disabled={busy || !dirty}>{busy ? 'Saving…' : 'Save changes'}</button>
        </div>
      </form>
    </main>
  )
}
