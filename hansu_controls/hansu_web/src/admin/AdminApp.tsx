import { useState, type FormEvent, type ReactNode } from 'react'
import { paths, type AdminRoute } from '../router'
import { usePageTitle } from '../pageTitle'
import { getSignOutNotice, signIn, signOut, useSession } from './api'
import IdleSignOut from './IdleSignOut'
import CatalogueListPage from './CatalogueListPage'
import CatalogueFormPage from './CatalogueFormPage'
import CompanyFormPage from './CompanyFormPage'
import ProductPhotosPage from './ProductPhotosPage'
import ProductPhotoFormPage from './ProductPhotoFormPage'
import ProductGroupFormPage from './ProductGroupFormPage'
import ChangePasswordPage from './ChangePasswordPage'
import ProductListPage from './ProductListPage'
import ProductFormPage from './ProductFormPage'

export default function AdminApp({ route }: { route: AdminRoute }) {
  usePageTitle('Admin | Hansu Controls')
  const session = useSession()
  if (!session) return <LoginPage />

  return (
    <AdminShell username={session.username} route={route}>
      {route.page === 'admin' && <CatalogueListPage />}
      {route.page === 'admin-catalogue-new' && <CatalogueFormPage key="new" id={null} />}
      {route.page === 'admin-catalogue-edit' && <CatalogueFormPage key={route.id} id={route.id} />}
      {route.page === 'admin-company' && <CompanyFormPage />}
      {route.page === 'admin-photos' && <ProductPhotosPage />}
      {route.page === 'admin-photo-new' && <ProductPhotoFormPage key={`new:${route.groupId}`} id={null} groupId={route.groupId} />}
      {route.page === 'admin-photo-edit' && <ProductPhotoFormPage key={route.id} id={route.id} groupId={null} />}
      {route.page === 'admin-tab-new' && <ProductGroupFormPage key="new" id={null} />}
      {route.page === 'admin-tab-edit' && <ProductGroupFormPage key={route.id} id={route.id} />}
      {route.page === 'admin-password' && <ChangePasswordPage username={session.username} />}
      {/* Parked product admin (see CLAUDE.md): reachable by URL only. */}
      {route.page === 'admin-products' && <ProductListPage />}
      {route.page === 'admin-new' && <ProductFormPage key="new" code={null} />}
      {route.page === 'admin-edit' && <ProductFormPage key={route.code} code={route.code} />}
    </AdminShell>
  )
}

function AdminShell({ username, route, children }: { username: string; route: AdminRoute; children: ReactNode }) {
  const section =
    route.page === 'admin' || route.page.startsWith('admin-catalogue')
      ? 'catalogues'
      : route.page === 'admin-company'
        ? 'company'
        : route.page.startsWith('admin-photo') || route.page.startsWith('admin-tab')
          ? 'photos'
          : null
  const current = (s: typeof section) => (s === section ? 'page' : undefined)
  return (
    <>
      <div className="admin-bar">
        <div className="admin-bar-inner">
          <a href={paths.admin()} className="admin-brand">Hansu Controls admin</a>
          <nav className="admin-nav" aria-label="Admin">
            <a href={paths.adminCompany()} className="admin-nav-link" aria-current={current('company')}>Company</a>
            <a href={paths.adminPhotos()} className="admin-nav-link" aria-current={current('photos')}>Products</a>
            <a href={paths.admin()} className="admin-nav-link" aria-current={current('catalogues')}>Catalogues</a>
            <a href={paths.home()} className="admin-nav-link" target="_blank" rel="noreferrer">View website ↗</a>
            <span className="muted">{username}</span>
            <a href={paths.adminPassword()} className="admin-nav-link" aria-current={route.page === 'admin-password' ? 'page' : undefined}>
              Change password
            </a>
            <button type="button" className="link-btn" onClick={signOut}>Sign out</button>
          </nav>
        </div>
      </div>
      <IdleSignOut />
      {children}
    </>
  )
}

function LoginPage() {
  const [username, setUsername] = useState('') // not pre-filled: the page shouldn't hint at the username
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const notice = getSignOutNotice()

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
        <p className="eyebrow">Hansu Controls admin</p>
        <h1>Sign in</h1>
        {error ? <p className="form-alert" role="alert">{error}</p> : notice && <p className="form-note">{notice}</p>}
        <label className="field">
          <span className="field-label">Username</span>
          <input className="input" value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" required autoFocus />
        </label>
        <label className="field">
          <span className="field-label">Password</span>
          <input className="input" type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" required />
        </label>
        <button type="submit" className="btn btn-block" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
        <a className="back" href={paths.home()}>← Back to website</a>
      </form>
    </main>
  )
}
