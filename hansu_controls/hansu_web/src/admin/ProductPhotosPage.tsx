import { useEffect, useRef, useState } from 'react'
import { paths } from '../router'
import { useApi } from '../useApi'
import { ApiError } from '../data/http'
import { LoadError, Loading } from '../components/Status'
import { deleteGroup, deletePhoto, isFull, listGroups, reorderGroups, reorderPhotos, type AdminGroup, type AdminPhoto } from './api'
import { clearFlash, peekFlash } from './flash'

const errorText = (e: unknown) => (e instanceof Error ? e.message : String(e))
const productCount = (n: number) => `${n} ${n === 1 ? 'product' : 'products'}`

/** Moves one item of a list by delta (-1 up, 1 down). */
function moved<T>(list: T[], index: number, delta: -1 | 1): T[] {
  const next = [...list]
  const [item] = next.splice(index, 1)
  next.splice(index + delta, 0, item)
  return next
}

/** A message about one tab, shown inside that tab's section rather than at the top of the page. */
interface Notice {
  groupId: number
  kind: 'error' | 'done'
  message: string
  /** Offer "Reload the list" (the change failed, so the list may be out of date). */
  reload?: boolean
}

/** The home page's product tabs, each with its products: order, rename, add, edit and delete. */
export default function ProductPhotosPage() {
  const { data, error, retry } = useApi('admin-product-groups', listGroups)
  // The list after this page's own changes (reorder, delete); null until the first one.
  const [local, setLocal] = useState<AdminGroup[] | null>(null)
  const groups = local ?? data?.groups
  const tabsFull = groups !== undefined && data !== undefined && groups.length >= data.maxTabs
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<Notice | null>(null)
  const noticeRef = useRef<HTMLParagraphElement>(null)
  // Page-wide confirmations: a tab deleted, or a save on the previous page.
  const [flash, setFlash] = useState(peekFlash)
  const [announcement, setAnnouncement] = useState('')
  // Order buttons by key ("tab:3:up", "photo:12:down"), so focus can follow a moved row.
  const arrows = useRef(new Map<string, HTMLButtonElement>())
  const focusAfterRender = useRef<string | null>(null)

  useEffect(() => clearFlash(), [])
  useEffect(() => {
    if (!flash) return
    const t = setTimeout(() => setFlash(null), 4000)
    return () => clearTimeout(t)
  }, [flash])
  // Bring a tab's message into view; confirmations fade like the flash.
  useEffect(() => {
    if (!notice) return
    noticeRef.current?.scrollIntoView({ block: 'nearest', behavior: 'smooth' })
    if (notice.kind !== 'done') return
    const t = setTimeout(() => setNotice(null), 4000)
    return () => clearTimeout(t)
  }, [notice])
  useEffect(() => {
    if (!focusAfterRender.current) return
    arrows.current.get(focusAfterRender.current)?.focus()
    focusAfterRender.current = null
  })

  const arrowRef = (key: string) => (el: HTMLButtonElement | null) => {
    if (el) arrows.current.set(key, el)
    else arrows.current.delete(key)
  }

  /** Keeps the same arrow focused, or the other one once the item reaches the top or bottom. */
  function keepFocus(prefix: string, to: number, length: number, delta: -1 | 1) {
    const atEdge = (delta === -1 && to === 0) || (delta === 1 && to === length - 1)
    const dir = atEdge ? (delta === -1 ? 'down' : 'up') : delta === -1 ? 'up' : 'down'
    focusAfterRender.current = `${prefix}:${dir}`
  }

  /** Runs a change to one tab; if it fails, the error shows in that tab's section. */
  async function run(groupId: number, action: () => Promise<void>, failure: string) {
    setBusy(true)
    setNotice(null)
    setFlash(null)
    try {
      await action()
    } catch (e) {
      setNotice({ groupId, kind: 'error', message: `${failure} ${errorText(e)}`, reload: true })
    } finally {
      setBusy(false)
    }
  }

  async function moveGroup(index: number, delta: -1 | 1) {
    if (!groups || busy) return
    const before = groups
    const next = moved(groups, index, delta)
    const group = groups[index]
    keepFocus(`tab:${group.id}`, index + delta, next.length, delta)
    setLocal(next)
    await run(group.id, async () => {
      try {
        setLocal(await reorderGroups(next.map((g) => g.id)))
        setAnnouncement(`Moved the ${group.name} tab to position ${index + delta + 1} of ${next.length}.`)
      } catch (e) {
        setLocal(before)
        throw e
      }
    }, "Couldn't change the order of the tabs.")
  }

  async function movePhoto(group: AdminGroup, index: number, delta: -1 | 1) {
    if (!groups || busy) return
    const before = groups
    const photos = moved(group.photos, index, delta)
    const photo = group.photos[index]
    const withPhotos = (list: AdminGroup[], p: AdminPhoto[]) => list.map((g) => (g.id === group.id ? { ...g, photos: p } : g))
    keepFocus(`photo:${photo.id}`, index + delta, photos.length, delta)
    setLocal(withPhotos(groups, photos))
    await run(group.id, async () => {
      try {
        const saved = await reorderPhotos(group.id, photos.map((p) => p.id))
        setLocal((current) => withPhotos(current ?? before, saved))
        setAnnouncement(`Moved ${photo.name} to position ${index + delta + 1} of ${photos.length} in ${group.name}.`)
      } catch (e) {
        setLocal(before)
        throw e
      }
    }, "Couldn't change the order.")
  }

  async function removeGroup(group: AdminGroup) {
    if (!groups || busy) return
    if (group.photos.length > 0) {
      setFlash(null)
      setNotice({
        groupId: group.id,
        kind: 'error',
        message: `This tab still has ${productCount(group.photos.length)}, so it can't be deleted. Move them to another tab (Edit, then Tab) or delete them first.`,
      })
      return
    }
    if (!window.confirm(`Delete the "${group.name}" tab?`)) return
    await run(group.id, async () => {
      try {
        await deleteGroup(group.id)
      } catch (e) {
        if (!(e instanceof ApiError && e.status === 404)) throw e // 404: already gone
      }
      setLocal(groups.filter((g) => g.id !== group.id))
      setFlash(`Deleted the "${group.name}" tab.`)
    }, `Couldn't delete the "${group.name}" tab.`)
  }

  async function removePhoto(group: AdminGroup, photo: AdminPhoto) {
    if (!groups || busy) return
    if (!window.confirm(`Delete "${photo.name}"?\n\nIt will be removed from the home page and its photo deleted. This can't be undone.`)) return
    await run(group.id, async () => {
      try {
        await deletePhoto(photo.id)
      } catch (e) {
        if (!(e instanceof ApiError && e.status === 404)) throw e // 404: already gone
      }
      setLocal(groups.map((g) => (g.id === group.id ? { ...g, photos: g.photos.filter((p) => p.id !== photo.id) } : g)))
      setNotice({ groupId: group.id, kind: 'done', message: `Deleted "${photo.name}".` })
    }, `Couldn't delete "${photo.name}".`)
  }

  function reload() {
    setLocal(null)
    setNotice(null)
    retry()
  }

  return (
    <main className="page">
      <header className="page-head">
        <div>
          <p className="eyebrow">Admin</p>
          <h1>Products</h1>
          <p className="muted admin-intro">
            The tabs and products under "Our Products" on the home page, in this order. A tab with no products is hidden on the website.
          </p>
        </div>
        {tabsFull ? (
          <button type="button" className="btn" disabled aria-describedby="tabs-full">+ Add tab</button>
        ) : (
          <a className="btn" href={paths.adminTabNew()}>+ Add tab</a>
        )}
      </header>

      {tabsFull && <p id="tabs-full" className="form-note">The home page has {data.maxTabs} tabs, the most it can hold.</p>}
      {flash && <p className="form-flash" role="status">{flash}</p>}
      <p className="sr-only" role="status" aria-live="polite">{announcement}</p>

      {error && !groups ? (
        <LoadError error={error} onRetry={retry} />
      ) : !groups ? (
        <Loading label="Loading products…" />
      ) : groups.length === 0 ? (
        <div className="status empty-catalogues">
          <p>No tabs yet.</p>
          <a className="btn" href={paths.adminTabNew()}>+ Add the first tab</a>
        </div>
      ) : (
        groups.map((group, gi) => (
          <section key={group.id} className="tab-section" aria-labelledby={`tab-heading-${group.id}`}>
            <div className="tab-section-head">
              <div>
                <h2 id={`tab-heading-${group.id}`}>{group.name}</h2>
                <span className="muted small">
                  Tab {gi + 1} of {groups.length} · {productCount(group.photos.length)}
                  {group.photos.length === 0 && ' · hidden on the website'}
                </span>
              </div>
              <div className="tab-section-actions">
                <button
                  type="button"
                  className="btn btn-outline btn-sm order-btn"
                  ref={arrowRef(`tab:${group.id}:up`)}
                  onClick={() => moveGroup(gi, -1)}
                  disabled={gi === 0}
                  aria-label={`Move the ${group.name} tab left`}
                  title="Move tab left"
                >
                  ←
                </button>
                <button
                  type="button"
                  className="btn btn-outline btn-sm order-btn"
                  ref={arrowRef(`tab:${group.id}:down`)}
                  onClick={() => moveGroup(gi, 1)}
                  disabled={gi === groups.length - 1}
                  aria-label={`Move the ${group.name} tab right`}
                  title="Move tab right"
                >
                  →
                </button>
                <a className="btn btn-outline btn-sm" href={paths.adminTabEdit(group.id)} aria-label={`Rename the ${group.name} tab`}>Rename</a>
                <button type="button" className="btn-ghost btn-sm btn-danger" onClick={() => removeGroup(group)} aria-label={`Delete the ${group.name} tab`}>
                  Delete tab
                </button>
                {isFull(group) ? (
                  <button type="button" className="btn btn-sm" disabled aria-label={`Add a product to ${group.name}`} aria-describedby={`tab-full-${group.id}`}>
                    + Add product
                  </button>
                ) : (
                  <a className="btn btn-sm" href={paths.adminPhotoNew(group.id)} aria-label={`Add a product to ${group.name}`}>+ Add product</a>
                )}
              </div>
            </div>

            {isFull(group) && <p id={`tab-full-${group.id}`} className="form-note tab-notice">This tab is full.</p>}

            {notice?.groupId === group.id && (
              <p
                ref={noticeRef}
                className={notice.kind === 'error' ? 'form-alert tab-notice' : 'form-flash tab-notice'}
                role={notice.kind === 'error' ? 'alert' : 'status'}
              >
                {notice.message}
                {notice.reload && (
                  <>
                    {' '}
                    <button type="button" className="link-btn" onClick={reload}>Reload the list</button>
                  </>
                )}
              </p>
            )}

            {group.photos.length === 0 ? (
              <p className="status tab-empty">No products in this tab yet.</p>
            ) : (
              <div className="table-wrap">
                <table className="catalog admin-table catalogue-admin-table photo-admin-table">
                  <thead>
                    <tr>
                      <th className="position">#</th>
                      <th>Photo</th>
                      <th>Product</th>
                      <th>Order</th>
                      <th className="center">Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {group.photos.map((p, i) => (
                      <tr key={p.id}>
                        <td className="position" data-label="Position">{i + 1}</td>
                        <td className="photo-cell" data-label="Photo">
                          <img className="photo-thumb" src={p.imageUrl} alt="" width={56} height={56} loading="lazy" />
                        </td>
                        <td data-label="Product"><strong className="name">{p.name}</strong></td>
                        <td data-label="Order" className="order-cell">
                          <button
                            type="button"
                            className="btn btn-outline btn-sm order-btn"
                            ref={arrowRef(`photo:${p.id}:up`)}
                            onClick={() => movePhoto(group, i, -1)}
                            disabled={i === 0}
                            aria-label={`Move ${p.name} up`}
                          >
                            ↑
                          </button>
                          <button
                            type="button"
                            className="btn btn-outline btn-sm order-btn"
                            ref={arrowRef(`photo:${p.id}:down`)}
                            onClick={() => movePhoto(group, i, 1)}
                            disabled={i === group.photos.length - 1}
                            aria-label={`Move ${p.name} down`}
                          >
                            ↓
                          </button>
                        </td>
                        <td data-label="Actions" className="center actions">
                          <a className="btn btn-outline btn-sm" href={paths.adminPhotoEdit(p.id)} aria-label={`Edit ${p.name}`}>Edit</a>
                          <button type="button" className="btn-ghost btn-sm btn-danger" onClick={() => removePhoto(group, p)} aria-label={`Delete ${p.name}`}>
                            Delete
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        ))
      )}
    </main>
  )
}
