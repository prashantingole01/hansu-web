import { useEffect, useRef, useState } from 'react'
import { paths } from '../router'
import { useApi } from '../useApi'
import { ApiError } from '../data/http'
import { formatSize } from '../data/catalogues'
import { LoadError, Loading } from '../components/Status'
import { deleteCatalogue, listCatalogues, reorderCatalogues, type AdminCatalogue } from './api'
import { clearFlash, peekFlash } from './flash'

const errorText = (e: unknown) => (e instanceof Error ? e.message : String(e))

/** Admin home: every catalogue in website order, with up/down, Edit and Delete. Adding is off once the list is full. */
export default function CatalogueListPage() {
  const { data, error, retry } = useApi('admin-catalogues', listCatalogues)
  // The list after this page's own changes (reorder, delete); null until the first one.
  const [local, setLocal] = useState<AdminCatalogue[] | null>(null)
  const rows = local ?? data?.catalogues
  const full = rows !== undefined && data !== undefined && rows.length >= data.maxCatalogues
  const [busy, setBusy] = useState(false)
  const [alert, setAlert] = useState<string | null>(null)
  const [flash, setFlash] = useState(peekFlash)
  const [announcement, setAnnouncement] = useState('')
  const arrows = useRef(new Map<string, HTMLButtonElement>())
  const focusAfterRender = useRef<string | null>(null)

  useEffect(() => clearFlash(), [])
  useEffect(() => {
    if (!flash) return
    const t = setTimeout(() => setFlash(null), 4000)
    return () => clearTimeout(t)
  }, [flash])
  // Moving a row re-renders the table; put focus back on the moved row's arrow.
  useEffect(() => {
    if (!focusAfterRender.current) return
    arrows.current.get(focusAfterRender.current)?.focus()
    focusAfterRender.current = null
  })

  async function move(index: number, delta: -1 | 1) {
    if (!rows || busy) return
    const before = rows
    const next = [...rows]
    const [item] = next.splice(index, 1)
    const to = index + delta
    next.splice(to, 0, item)

    // Keep the same arrow focused, or the other one once the row reaches the top or bottom.
    const atEdge = (delta === -1 && to === 0) || (delta === 1 && to === next.length - 1)
    focusAfterRender.current = `${item.id}:${atEdge ? (delta === -1 ? 'down' : 'up') : delta === -1 ? 'up' : 'down'}`
    setLocal(next)
    setBusy(true)
    setAlert(null)
    setFlash(null)
    try {
      setLocal(await reorderCatalogues(next.map((c) => c.id)))
      setAnnouncement(`Moved ${item.title} to position ${to + 1} of ${next.length}.`)
    } catch (e) {
      setLocal(before)
      setAlert(`Couldn't change the order. ${errorText(e)}`)
    } finally {
      setBusy(false)
    }
  }

  async function remove(c: AdminCatalogue) {
    if (!rows || busy) return
    if (!window.confirm(`Delete "${c.title}"?\n\nIt will be removed from the website and its PDF deleted. This can't be undone.`)) return
    setBusy(true)
    setAlert(null)
    try {
      await deleteCatalogue(c.id)
      setLocal(rows.filter((r) => r.id !== c.id))
      setFlash(`Deleted "${c.title}".`)
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        setLocal(rows.filter((r) => r.id !== c.id)) // already gone
      } else {
        setAlert(`Couldn't delete "${c.title}". ${errorText(e)}`)
      }
    } finally {
      setBusy(false)
    }
  }

  function reload() {
    setLocal(null)
    setAlert(null)
    retry()
  }

  return (
    <main className="page">
      <header className="page-head">
        <div>
          <p className="eyebrow">Admin</p>
          <h1>Catalogues</h1>
          <p className="muted admin-intro">Shown on the website's Catalogues page in this order. New catalogues are added at the bottom.</p>
        </div>
        {full ? (
          <button type="button" className="btn" disabled aria-describedby="catalogues-full">+ Add catalogue</button>
        ) : (
          <a className="btn" href={paths.adminCatalogueNew()}>+ Add catalogue</a>
        )}
      </header>

      {full && <p id="catalogues-full" className="form-note">The list is full.</p>}
      {flash && <p className="form-flash" role="status">{flash}</p>}
      {alert && (
        <p className="form-alert" role="alert">
          {alert}{' '}
          <button type="button" className="link-btn" onClick={reload}>Reload the list</button>
        </p>
      )}
      <p className="sr-only" role="status" aria-live="polite">{announcement}</p>

      {error && !rows ? (
        <LoadError error={error} onRetry={retry} />
      ) : !rows ? (
        <Loading label="Loading catalogues…" />
      ) : rows.length === 0 ? (
        <div className="status empty-catalogues">
          <p>No catalogues yet.</p>
          <a className="btn" href={paths.adminCatalogueNew()}>+ Add the first catalogue</a>
        </div>
      ) : (
        <div className="table-wrap">
          <table className="catalog admin-table catalogue-admin-table">
            <thead>
              <tr>
                <th className="position">#</th>
                <th>Catalogue</th>
                <th>Order</th>
                <th className="center">Actions</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((c, i) => (
                <tr key={c.id}>
                  <td className="position" data-label="Position">{i + 1}</td>
                  <td data-label="Catalogue">
                    <strong className="name">{c.title}</strong>
                    <span className="desc">PDF · {formatSize(c.sizeBytes)}</span>
                  </td>
                  <td data-label="Order" className="order-cell">
                    <button
                      type="button"
                      className="btn btn-outline btn-sm order-btn"
                      ref={(el) => { if (el) arrows.current.set(`${c.id}:up`, el); else arrows.current.delete(`${c.id}:up`) }}
                      onClick={() => move(i, -1)}
                      disabled={i === 0}
                      aria-label={`Move ${c.title} up`}
                    >
                      ↑
                    </button>
                    <button
                      type="button"
                      className="btn btn-outline btn-sm order-btn"
                      ref={(el) => { if (el) arrows.current.set(`${c.id}:down`, el); else arrows.current.delete(`${c.id}:down`) }}
                      onClick={() => move(i, 1)}
                      disabled={i === rows.length - 1}
                      aria-label={`Move ${c.title} down`}
                    >
                      ↓
                    </button>
                  </td>
                  <td data-label="Actions" className="center actions">
                    <a className="btn btn-outline btn-sm" href={paths.adminCatalogueEdit(c.id)} aria-label={`Edit ${c.title}`}>Edit</a>
                    <a className="btn-ghost btn-sm" href={c.publicUrl} target="_blank" rel="noreferrer" aria-label={`View ${c.title} PDF (opens in a new tab)`}>View ↗</a>
                    <button type="button" className="btn-ghost btn-sm btn-danger" onClick={() => remove(c)} aria-label={`Delete ${c.title}`}>Delete</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </main>
  )
}
