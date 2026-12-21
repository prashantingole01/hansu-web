import { useState, type FormEvent, type ReactNode } from 'react'
import { paths } from '../router'
import { signIn, signOut, useSession } from './api'
import ProductListPage from './ProductListPage'
import ProductFormPage from './ProductFormPage'

type AdminRoute = { page: 'admin' } | { page: 'admin-new' } | { page: 'admin-edit'; code: string }

export default function AdminApp({ route }: { route: AdminRoute }) {
  const session = useSession()
  if (!session) return <LoginPage />

  return (
    <AdminShell username={session.username}>
      {route.page === 'admin' && <ProductListPage />}
      {route.page === 'admin-new' && <ProductFormPage key="new" code={null} />}
      {route.page === 'admin-edit' && <ProductFormPage key={route.code} code={route.code} />}
    </AdminShell>
  )
}

function AdminShell({ username, children }: { username: string; children: ReactNode }) {
  return (
    <>
      <div className="admin-bar">
        <div className="admin-bar-inner">
          <a href={paths.admin()} className="admin-brand">Store admin</a>
          <nav className="admin-nav">
            <a href={paths.catalog()}>View catalogue</a>
            <span className="muted">{username}</span>
            <button type="button" className="link-btn" onClick={signOut}>Sign out</button>
          </nav>
        </div>
      </div>
      {children}
    </>
  )
}

function LoginPage() {
  const [username, setUsername] = useState('admin')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      await signIn(username, password)
    } catch (err) {
      setError(err instanceof Error ? err.message : String(err))
      setBusy(false)
    }
  }

  return (
    <main className="page login-page">
      <form className="card login-card" onSubmit={submit}>
        <p className="eyebrow">Store admin</p>
        <h1>Sign in</h1>
        {error && <p className="form-alert" role="alert">{error}</p>}
        <label className="field">
          <span className="field-label">Username</span>
          <input className="input" value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" required />
        </label>
        <label className="field">
          <span className="field-label">Password</span>
          <input className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" required autoFocus />
        </label>
        <button type="submit" className="btn btn-block" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
        <a className="back" href={paths.catalog()}>← Back to catalogue</a>
      </form>
    </main>
  )
}
