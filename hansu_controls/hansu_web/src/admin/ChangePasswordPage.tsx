import { useRef, useState, type FormEvent } from 'react'
import Field from './Field'
import { changePassword, FieldErrors } from './api'

/** Must match PasswordRules in the backend, which also refuses common passwords (only it has the list). */
const MIN_LENGTH = 12
const MAX_LENGTH = 64
const COMPANY_NAME = 'hansu'

/** The signed-in admin changes their own password. They stay signed in afterwards. */
export default function ChangePasswordPage({ username }: { username: string }) {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [show, setShow] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [alert, setAlert] = useState<string | null>(null)
  const [flash, setFlash] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const currentRef = useRef<HTMLInputElement>(null)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setAlert(null)
    setFlash(null)
    const found: Record<string, string> = {}
    if (!current) found.currentPassword = 'Enter your current password.'
    if (next.length < MIN_LENGTH) found.newPassword = `Use at least ${MIN_LENGTH} characters (you have ${next.length}). A few words with spaces works well.`
    else if (next.length > MAX_LENGTH) found.newPassword = `Use at most ${MAX_LENGTH} characters.`
    else if (next === current) found.newPassword = 'Choose a password different from the current one.'
    else if (next.toLowerCase().includes(username.toLowerCase())) found.newPassword = 'The password must not contain the username.'
    else if (next.toLowerCase().includes(COMPANY_NAME)) found.newPassword = 'The password must not contain the company name.'
    if (!found.newPassword && confirm !== next) found.confirm = "This doesn't match the new password."
    setErrors(found)
    if (Object.keys(found).length > 0) return

    setBusy(true)
    try {
      await changePassword(current, next)
      setCurrent('')
      setNext('')
      setConfirm('')
      setShow(false)
      setFlash('Password changed. Use the new password the next time you sign in, on any device.')
    } catch (err) {
      if (err instanceof FieldErrors) {
        setErrors(Object.fromEntries(Object.entries(err.errors).map(([k, v]) => [k, `${v.charAt(0).toUpperCase()}${v.slice(1).replace(/\.?$/, '.')}`])))
        if (err.errors.currentPassword) currentRef.current?.focus()
      } else {
        setAlert(err instanceof Error ? err.message : String(err))
      }
    } finally {
      setBusy(false)
    }
  }

  const type = show ? 'text' : 'password'

  return (
    <main className="page">
      <header className="page-head">
        <div>
          <p className="eyebrow">Admin · {username}</p>
          <h1>Change password</h1>
          <p className="muted admin-intro">For signing in to this admin panel.</p>
        </div>
      </header>

      {flash && <p className="form-flash" role="status">{flash}</p>}
      {alert && <p className="form-alert" role="alert">{alert}</p>}

      <form className="admin-form password-form" onSubmit={submit} noValidate>
        {/* Lets password managers file the new password under the right account. */}
        <input type="text" name="username" value={username} autoComplete="username" readOnly hidden />
        <section className="card form-section">
          <div className="form-grid">
            <Field label="Current password" error={errors.currentPassword} required wide>
              <input
                ref={currentRef}
                className="input"
                type={type}
                value={current}
                onChange={(e) => setCurrent(e.target.value)}
                autoComplete="current-password"
                required
                aria-invalid={errors.currentPassword ? true : undefined}
              />
            </Field>
            <Field
              label="New password"
              error={errors.newPassword}
              hint={`At least ${MIN_LENGTH} characters, without the username or the company name. Length matters more than symbols: a short sentence you can remember is ideal.`}
              required
              wide
            >
              <input
                className="input"
                type={type}
                value={next}
                onChange={(e) => setNext(e.target.value)}
                autoComplete="new-password"
                maxLength={MAX_LENGTH}
                required
                aria-invalid={errors.newPassword ? true : undefined}
              />
            </Field>
            <Field label="New password again" error={errors.confirm} required wide>
              <input
                className="input"
                type={type}
                value={confirm}
                onChange={(e) => setConfirm(e.target.value)}
                autoComplete="new-password"
                maxLength={MAX_LENGTH}
                required
                aria-invalid={errors.confirm ? true : undefined}
              />
            </Field>
            <label className="show-password">
              <input type="checkbox" checked={show} onChange={(e) => setShow(e.target.checked)} /> Show passwords
            </label>
          </div>
        </section>

        <div className="form-actions">
          <button type="submit" className="btn" disabled={busy || !current || !next || !confirm}>
            {busy ? 'Changing…' : 'Change password'}
          </button>
        </div>
      </form>
    </main>
  )
}
