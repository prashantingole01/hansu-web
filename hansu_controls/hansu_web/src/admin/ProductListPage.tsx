import { useState } from 'react'
import { paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'
import { listProducts } from './api'

type StatusFilter = 'all' | 'active' | 'inactive'

export default function ProductListPage() {
  const { data, error, retry } = useApi('admin-products', listProducts)
  const [query, setQuery] = useState('')
  const [status, setStatus] = useState<StatusFilter>('all')

  const q = query.trim().toLowerCase()
  const rows = (data ?? []).filter(
    (p) =>
      (status === 'all' || (status === 'active') === p.active) &&
      (!q || [p.code, p.name, p.material].some((f) => f.toLowerCase().includes(q))),
  )

  return (
    <main className="page">
      <header className="page-head">
        <div>
          <p className="eyebrow">Admin</p>
          <h1>Products</h1>
        </div>
        <a className="btn" href={paths.adminNew()}>+ New product</a>
      </header>

      <div className="toolbar">
        <input type="search" className="input" placeholder="Search code, name, material…" value={query} onChange={(e) => setQuery(e.target.value)} aria-label="Search products" />
        <select className="input" value={status} onChange={(e) => setStatus(e.target.value as StatusFilter)} aria-label="Filter by status">
          <option value="all">All statuses</option>
          <option value="active">Active</option>
          <option value="inactive">Inactive</option>
        </select>
      </div>

      {error ? (
        <LoadError error={error} onRetry={retry} />
      ) : !data ? (
        <Loading label="Loading products…" />
      ) : (
        <div className="table-wrap">
          <table className="catalog admin-table">
            <thead>
              <tr>
                <th>Product code</th>
                <th>Name</th>
                <th>Material</th>
                <th>Status</th>
                <th className="center">Actions</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((p) => (
                <tr key={p.code}>
                  <td data-label="Product code"><span className="code">{p.code}</span></td>
                  <td data-label="Name"><strong className="name">{p.name}</strong></td>
                  <td data-label="Material"><span className="tag">{p.material}</span></td>
                  <td data-label="Status">
                    <span className={p.active ? 'badge badge-on' : 'badge badge-off'}>{p.active ? 'Active' : 'Inactive'}</span>
                  </td>
                  <td data-label="Actions" className="center actions">
                    <a className="btn btn-outline btn-sm" href={paths.adminEdit(p.code)}>Edit</a>
                    {p.active && (
                      <a className="btn-ghost btn-sm" href={paths.datasheet(p.code)} target="_blank" rel="noreferrer">View ↗</a>
                    )}
                  </td>
                </tr>
              ))}
              {rows.length === 0 && (
                <tr>
                  <td colSpan={5} className="empty">
                    {data.length === 0 ? 'No products yet. Create the first one.' : 'No products match your filters.'}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}
    </main>
  )
}
