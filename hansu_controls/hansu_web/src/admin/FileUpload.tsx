import { useEffect, useRef, useState } from 'react'
import { isPdf } from '../data/products'
import { FieldErrors, isUploadedUrl, UPLOAD_LIMITS, uploadFile, type FileKind } from './api'

const IMAGES = { mime: ['image/png', 'image/jpeg', 'image/webp'], label: 'PNG, JPEG or WebP' }

const ACCEPT: Record<FileKind, { mime: string[]; label: string }> = {
  catalogue: { mime: ['application/pdf'], label: 'PDF' },
  logo: IMAGES,
  product_photo: IMAGES,
  datasheet: { mime: ['application/pdf'], label: 'PDF' },
  drawing: { mime: ['application/pdf', 'image/png', 'image/jpeg', 'image/webp'], label: 'PDF, PNG, JPEG or WebP' },
}

interface Props {
  kind: FileKind
  /** Current file URL, or '' for none. */
  value: string
  onChange: (url: string) => void
  /** Told whether a file is chosen but not uploaded yet, so the form can stop a save that would lose it. */
  onPendingChange: (pending: boolean) => void
  /** Accessible name for the Browse button, e.g. "Datasheet PDF". */
  label: string
  /** Extra advice after the accepted types and size limit, e.g. what shape of photo works best. */
  hint?: string
}

/** Kinds that are always pictures: the current file is shown as a small preview. */
const isImageKind = (kind: FileKind) => kind === 'logo' || kind === 'product_photo'

/** Browse for a file, then Upload it. Shows the current file with View and Remove. */
export default function FileUpload({ kind, value, onChange, onPendingChange, label, hint }: Props) {
  const inputRef = useRef<HTMLInputElement>(null)
  const abortRef = useRef<AbortController | null>(null)
  const [selected, setSelected] = useState<File | null>(null)
  const [progress, setProgress] = useState<number | null>(null)
  const [error, setError] = useState<string | null>(null)
  // Original names of files uploaded in this session, keyed by URL.
  const [names, setNames] = useState<Record<string, string>>({})
  const accept = ACCEPT[kind]
  const limit = UPLOAD_LIMITS[kind]
  const uploading = progress !== null

  useEffect(() => onPendingChange(selected !== null), [selected, onPendingChange])
  useEffect(() => () => abortRef.current?.abort(), [])

  function choose(file: File | undefined) {
    setError(null)
    if (!file) return
    if (!accept.mime.includes(file.type)) {
      setError(`Choose a ${accept.label} file.`)
      return
    }
    if (file.size > limit) {
      setError(`That file is ${formatSize(file.size)}. The limit is ${formatSize(limit)}.`)
      return
    }
    setSelected(file)
  }

  async function upload() {
    if (!selected) return
    const ctrl = new AbortController()
    abortRef.current = ctrl
    setError(null)
    setProgress(0)
    try {
      const saved = await uploadFile(kind, selected, setProgress, ctrl.signal)
      setNames((n) => ({ ...n, [saved.url]: saved.originalName }))
      setSelected(null)
      onChange(saved.url)
    } catch (e) {
      if (e instanceof DOMException && e.name === 'AbortError') return
      setError(e instanceof FieldErrors ? (e.errors.file ?? e.message) : e instanceof Error ? e.message : String(e))
    } finally {
      setProgress(null)
      abortRef.current = null
    }
  }

  const currentName = !value
    ? null
    : (names[value] ??
      (isUploadedUrl(value) ? `Uploaded ${isPdf(value) ? 'PDF' : 'image'}` : isImageKind(kind) ? `Current ${label.toLowerCase()}` : value))

  return (
    <div className="file-upload">
      {value && (
        <div className="file-card">
          {isImageKind(kind) ? (
            <img className="file-thumb" src={value} alt="" />
          ) : (
            <span className="file-icon" aria-hidden="true">{isPdf(value) ? 'PDF' : 'IMG'}</span>
          )}
          <div className="file-main">
            <span className="file-name">{currentName}</span>
            <a href={value} target="_blank" rel="noreferrer" className="small">View file ↗</a>
          </div>
          <button type="button" className="btn-ghost btn-sm" onClick={() => onChange('')} disabled={uploading}>
            Remove
          </button>
        </div>
      )}

      <div className="upload-row">
        <input
          ref={inputRef}
          type="file"
          accept={accept.mime.join(',')}
          hidden
          onChange={(e) => {
            choose(e.target.files?.[0])
            e.target.value = '' // lets the same file be chosen again
          }}
        />
        <button type="button" className="btn btn-outline" onClick={() => inputRef.current?.click()} disabled={uploading} aria-label={`Browse for ${label}`}>
          Browse…
        </button>
        <span className={selected ? 'upload-filename' : 'upload-filename muted'}>
          {selected ? `${selected.name} (${formatSize(selected.size)})` : value ? 'Choose a file to replace it' : 'No file chosen'}
        </span>
        {selected && !uploading && (
          <button type="button" className="btn-ghost btn-sm" onClick={() => setSelected(null)}>Clear</button>
        )}
        <button type="button" className="btn" onClick={upload} disabled={!selected || uploading}>
          {uploading ? `Uploading… ${Math.round((progress ?? 0) * 100)}%` : 'Upload'}
        </button>
      </div>

      {uploading && (
        <div className="upload-progress">
          <progress max={1} value={progress ?? 0} aria-label={`${label} upload progress`} />
          <button type="button" className="btn-ghost btn-sm" onClick={() => abortRef.current?.abort()}>Cancel</button>
        </div>
      )}
      {error && <span className="field-error" role="alert">{error}</span>}
      {selected && !uploading && !error && <span className="field-hint">Click Upload to attach this file.</span>}
      {!selected && !error && (
        <span className="field-hint">
          {accept.label}, up to {formatSize(limit)}.{hint ? ` ${hint}` : ''}
        </span>
      )}
    </div>
  )
}

function formatSize(bytes: number) {
  if (bytes < 1024 * 1024) return `${Math.ceil(bytes / 1024)} KB`
  const mb = bytes / 1024 / 1024
  return `${Number.isInteger(mb) ? mb : mb.toFixed(1)} MB`
}
