import { useEffect, useRef, useState, type FormEvent } from 'react'
import { navigate, paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'
import Field from './Field'
import FileUpload from './FileUpload'
import { createPhoto, FieldErrors, getPhoto, isFull, listGroups, updatePhoto, type AdminGroup, type AdminPhoto } from './api'
import { flashOnNextPage } from './flash'

/** Add a product to a tab (id null, groupId the tab) or edit one (id set): its name and photo. Its tab can't change, and a full tab takes no new products. */
export default function ProductPhotoFormPage({ id, groupId }: { id: number | null; groupId: number | null }) {
  const { data, error, loading, retry } = useApi(`admin-product-photo:${id ?? 'new'}`, async (signal) => {
    const [list, photo] = await Promise.all([listGroups(signal), id === null ? Promise.resolve(null) : getPhoto(id, signal)])
    return { groups: list.groups, maxTabs: list.maxTabs, photo }
  })

  if (error) return <main className="page"><LoadError error={error} onRetry={retry} /></main>
  if (loading || !data) return <main className="page"><Loading label="Loading…" /></main>
  if (id !== null && data.photo === null) {
    return (
      <main className="page">
        <a className="back" href={paths.adminPhotos()}>← All products</a>
        <h1>Product not found</h1>
        <p className="muted">It may have been deleted.</p>
      </main>
    )
  }
  if (data.groups.length === 0) {
    return (
      <main className="page">
        <a className="back" href={paths.adminPhotos()}>← All products</a>
        <h1>Add a tab first</h1>
        <p className="muted">Every product belongs to a tab on the home page.</p>
        <a className="btn" href={paths.adminTabNew()}>+ Add tab</a>
      </main>
    )
  }
  if (id === null && data.groups.every(isFull)) {
    const roomForTab = data.groups.length < data.maxTabs
    return (
      <main className="page">
        <a className="back" href={paths.adminPhotos()}>← All products</a>
        <h1>Every tab is full</h1>
        <p className="muted">
          A tab can hold {data.groups[0].maxPhotos} products. Delete a product to make room{roomForTab ? ', or add a new tab' : ''}.
        </p>
        {roomForTab && <a className="btn" href={paths.adminTabNew()}>+ Add tab</a>}
      </main>
    )
  }
  return <PhotoForm groups={data.groups} initial={data.photo} groupId={groupId} />
}

function PhotoForm({ groups, initial, groupId }: { groups: AdminGroup[]; initial: AdminPhoto | null; groupId: number | null }) {
  const isNew = initial === null
  // A new product starts in the tab it was added from, or else the first tab with room.
  const asked = isNew ? groups.find((g) => g.id === groupId) : undefined
  const startGroup = initial?.groupId ?? (asked && !isFull(asked) ? asked.id : groups.find((g) => !isFull(g))!.id)
  const [group, setGroup] = useState(startGroup)
  const [name, setName] = useState(initial?.name ?? '')
  const [imageUrl, setImageUrl] = useState(initial?.imageUrl ?? '')
  const [pendingUpload, setPendingUpload] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [alert, setAlert] = useState<string | null>(asked && isFull(asked) ? `The ${asked.name} tab is full, so another tab is chosen below.` : null)
  const [busy, setBusy] = useState(false)
  const topRef = useRef<HTMLDivElement>(null)

  const groupName = groups.find((g) => g.id === group)?.name ?? ''
  const dirty = group !== startGroup || name !== (initial?.name ?? '') || imageUrl !== (initial?.imageUrl ?? '') || pendingUpload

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
    if (!name.trim()) found.name = 'Enter the product name.'
    if (pendingUpload) found.imageUrl = "You chose a photo but haven't uploaded it. Click Upload, or Clear it."
    else if (!imageUrl) found.imageUrl = 'Upload the product photo.'
    setErrors(found)
    if (Object.keys(found).length > 0) {
      showAlert('Some fields need fixing. They are highlighted below.')
      return
    }

    setBusy(true)
    try {
      const body = { groupId: group, name: name.trim(), imageUrl }
      const saved = isNew ? await createPhoto(body) : await updatePhoto(initial.id, body)
      flashOnNextPage(isNew ? `Added "${saved.name}" to ${groupName}.` : `Saved "${saved.name}".`)
      navigate(paths.adminPhotos())
    } catch (err) {
      if (err instanceof FieldErrors) {
        setErrors(err.errors)
        showAlert(err.errors.imageUrl ?? err.errors.groupId ?? 'Some fields need fixing. They are highlighted below.')
      } else {
        showAlert(err instanceof Error ? err.message : String(err))
      }
      setBusy(false)
    }
  }

  function cancel() {
    if (dirty && !window.confirm('Discard unsaved changes?')) return
    navigate(paths.adminPhotos())
  }

  return (
    <main className="page">
      <div ref={topRef} />
      <a className="back" href={paths.adminPhotos()}>← All products</a>

      <header className="page-head">
        <div>
          <p className="eyebrow">{isNew ? 'New product' : 'Edit product'}</p>
          <h1>{isNew ? `Add a product to ${groupName}` : initial.name}</h1>
        </div>
      </header>

      {alert && <p className="form-alert" role="alert">{alert}</p>}

      <form className="admin-form photo-form" onSubmit={submit} noValidate>
        <section className="card form-section">
          <div className="form-grid">
            {isNew ? (
              <Field label="Tab" error={errors.groupId} hint="The home page tab it is shown under." required>
                <select className="input" value={group} onChange={(e) => setGroup(Number(e.target.value))} aria-invalid={errors.groupId ? true : undefined}>
                  {groups.map((g) => (
                    <option key={g.id} value={g.id} disabled={isFull(g)}>{isFull(g) ? `${g.name} (full)` : g.name}</option>
                  ))}
                </select>
              </Field>
            ) : (
              <Field label="Tab" error={errors.groupId} hint="The home page tab it is shown under.">
                <output className="field-static">{groupName}</output>
              </Field>
            )}
            <Field
              label="Product name"
              error={errors.name}
              hint={`Shown under the photo. If it starts with the tab name (e.g. "${groupName} Junction Box"), that word is left out under the photo, since the tab already says it.`}
              required
              wide
            >
              <input className="input" value={name} onChange={(e) => setName(e.target.value)} maxLength={200} required aria-invalid={errors.name ? true : undefined} />
            </Field>
            <div className="field wide">
              <span className="field-label">
                Photo
                <span className="req"><span aria-hidden="true"> *</span><span className="sr-only"> (required)</span></span>
              </span>
              <FileUpload
                kind="product_photo"
                label="Product photo"
                value={imageUrl}
                onChange={setImageUrl}
                onPendingChange={setPendingUpload}
                hint="The website fits each photo into a square without cropping, so a square photo on a plain white background looks best."
              />
              {errors.imageUrl && <p className="field-error" role="alert">{errors.imageUrl}</p>}
            </div>
          </div>
        </section>

        <div className="form-actions">
          <span className="muted small">{dirty ? 'Unsaved changes' : ''}</span>
          <button type="button" className="btn btn-outline" onClick={cancel}>Cancel</button>
          <button type="submit" className="btn" disabled={busy || (!isNew && !dirty)}>
            {busy ? 'Saving…' : isNew ? 'Add product' : 'Save changes'}
          </button>
        </div>
      </form>
    </main>
  )
}
