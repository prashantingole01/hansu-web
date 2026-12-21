import { useState } from 'react'
import { fetchDescriptions, fetchMaterials, fetchProducts } from '../data/products'
import { paths } from '../router'
import { useApi } from '../useApi'
import { LoadError, Loading } from '../components/Status'

/** Longest description shown in the filter dropdown; longer ones are cut with "…" (the full text shows on hover). */
const DESCRIPTION_OPTION_MAX_CHARS = 40

const shorten = (text: string) => {
  const s = text.replace(/\s+/g, ' ').trim() // descriptions may contain line breaks
  return s.length > DESCRIPTION_OPTION_MAX_CHARS ? `${s.slice(0, DESCRIPTION_OPTION_MAX_CHARS - 1).trimEnd()}…` : s
}

export default function CatalogPage() {
  const [material, setMaterial] = useState('')
  const [pickedDescription, setPickedDescription] = useState('')

  const materials = useApi('materials', fetchMaterials)
  const descriptions = useApi(`descriptions|${material}`, (signal) => fetchDescriptions(material, signal))
  // A description that doesn't exist for the chosen material is dropped rather than showing no results.
  const description =
    pickedDescription && !descriptions.loading && descriptions.data && !descriptions.data.includes(pickedDescription)
      ? ''
      : pickedDescription

  const list = useApi(`${material}|${description}`, (signal) => fetchProducts({ material, description }, signal))
  const rows = list.data
  const filtered = Boolean(material || description)

  return (
    <main className="page">
      <header className="page-head">
        <div>
          <p className="eyebrow">Store</p>
          <h1>Product catalogue</h1>
        </div>
        {rows && (
          <p className="muted" aria-live="polite">
            {rows.length} {filtered ? 'matching' : ''} product{rows.length === 1 ? '' : 's'}
          </p>
        )}
      </header>

      <div className="toolbar">
        <select className="input" value={material} onChange={(e) => setMaterial(e.target.value)} aria-label="Filter by material">
          <option value="">All materials</option>
          {materials.data?.map((m) => (
            <option key={m} value={m}>{m}</option>
          ))}
        </select>
        <select className="input" value={description} onChange={(e) => setPickedDescription(e.target.value)} aria-label="Filter by description">
          <option value="">All descriptions</option>
          {descriptions.data?.map((d) => (
            <option key={d} value={d} title={d}>{shorten(d)}</option>
          ))}
        </select>
        {filtered && (
          <button type="button" className="btn-ghost" onClick={() => { setMaterial(''); setPickedDescription('') }}>
            Clear filters
          </button>
        )}
      </div>

      {list.error ? (
        <LoadError error={list.error} onRetry={list.retry} />
      ) : !rows ? (
        <Loading label="Loading products…" />
      ) : (
        <div className={list.loading ? 'table-wrap is-stale' : 'table-wrap'} aria-busy={list.loading}>
          <table className="catalog">
            <thead>
              <tr>
                <th>Product code</th>
                <th>Material</th>
                <th>Description</th>
                <th className="center">Datasheet</th>
                <th className="center">Drawing</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((p) => (
                <tr key={p.code}>
                  <td data-label="Product code"><span className="code">{p.code}</span></td>
                  <td data-label="Material"><span className="tag">{p.material}</span></td>
                  <td data-label="Description">
                    <strong className="name">{p.name}</strong>
                    {p.description && <span className="desc">{p.description}</span>}
                  </td>
                  <td data-label="Datasheet" className="center">
                    <a className="btn" href={paths.datasheet(p.code)}>
                      <DocIcon /> Datasheet
                    </a>
                  </td>
                  <td data-label="Drawing" className="center">
                    <a className="btn btn-outline" href={paths.drawing(p.code)}>
                      <DrawingIcon /> Drawing
                    </a>
                  </td>
                </tr>
              ))}
              {rows.length === 0 && (
                <tr>
                  <td colSpan={5} className="empty">
                    {filtered ? 'No products match these filters.' : 'The catalogue is empty.'}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      )}

      <footer className="page-foot">
        <a href={paths.admin()}>Admin</a>
      </footer>
    </main>
  )
}

function DocIcon() {
  return (
    <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true">
      <path d="M14 3H6a1 1 0 0 0-1 1v16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8z M14 3v5h5 M8 13h8 M8 17h6" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" />
    </svg>
  )
}

function DrawingIcon() {
  return (
    <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true">
      <path d="M3 21h18 M5 17 15 7l2 2L7 19H5z M13 5l2-2 4 4-2 2" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" />
    </svg>
  )
}
