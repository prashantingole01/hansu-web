import { isPdf } from '../data/products'

/** Shows an uploaded file in the page: PDFs in the browser's PDF viewer, images as images. */
export default function FileViewer({ url, title }: { url: string; title: string }) {
  return (
    <section className="card viewer">
      <div className="viewer-canvas">
        {isPdf(url) ? (
          <iframe src={url} title={title} className="file-frame" />
        ) : (
          <img src={url} alt={title} className="file-image" />
        )}
      </div>
    </section>
  )
}

export function NoFile({ what, code }: { what: string; code: string }) {
  return (
    <section className="card empty-state">
      <h2>No {what} yet</h2>
      <p className="muted">A {what} hasn't been uploaded for {code}. Check back later or contact us for a copy.</p>
    </section>
  )
}

/** Download and open-in-new-tab buttons. Downloads are named like "SH-1020-datasheet.pdf". */
export function FileActions({ url, code, what }: { url: string; code: string; what: string }) {
  const ext = url.match(/\.([a-z0-9]+)(?:$|[?#])/i)?.[1] ?? 'pdf'
  return (
    <>
      <a className="btn" href={url} download={`${code}-${what}.${ext}`}>Download</a>
      <a className="btn btn-outline" href={url} target="_blank" rel="noreferrer">Open ↗</a>
    </>
  )
}
