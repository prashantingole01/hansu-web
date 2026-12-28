import SiteFooter from '../components/SiteFooter'
import SiteHeader from '../components/SiteHeader'
import { DownloadIcon, ExternalIcon, FileIcon } from '../components/icons'
import { downloadName, fetchCatalogues, formatSize } from '../data/catalogues'
import { isRateLimited } from '../data/http'
import { usePageTitle } from '../pageTitle'
import { useApi } from '../useApi'
import './CataloguesPage.css'

export default function CataloguesPage() {
  usePageTitle('Product Catalogues | Hansu Controls')
  const { data: catalogues, error, retry } = useApi('catalogues', fetchCatalogues)

  return (
    <div className="site-page">
      <SiteHeader current="catalogues" />

      <main className="site-main">
        <section aria-labelledby="catalogues-heading">
          <header className="site-container site-page-head">
            <h1 id="catalogues-heading">Product Catalogues</h1>
          </header>

          <div className="site-container catalogue-body">
            {error && !catalogues ? (
              <div className="catalogue-empty" role="alert">
                <p>{isRateLimited(error) ? error.message : "We couldn't load the catalogues just now."}</p>
                <button type="button" className="catalogue-btn" onClick={retry}>Try again</button>
              </div>
            ) : !catalogues ? (
              <p className="catalogue-empty" role="status">Loading catalogues…</p>
            ) : catalogues.length === 0 ? (
              <p className="catalogue-empty">Catalogues will be available here soon.</p>
            ) : (
              <ul className="catalogue-list">
                {catalogues.map((c) => {
                  const size = formatSize(c.sizeBytes)
                  return (
                    <li key={c.id} className="catalogue-row">
                      <span className="catalogue-icon" aria-hidden="true">
                        <FileIcon size={22} />
                      </span>
                      <div className="catalogue-text">
                        <span className="catalogue-title">{c.title}</span>
                        <span className="catalogue-meta">PDF · {size}</span>
                      </div>
                      <div className="catalogue-actions">
                        <a
                          className="catalogue-btn"
                          href={c.fileUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          aria-label={`View ${c.title} (opens in a new tab)`}
                        >
                          <ExternalIcon />
                          View
                        </a>
                        <a
                          className="catalogue-btn catalogue-btn-download"
                          href={c.fileUrl}
                          download={downloadName(c.title)}
                          aria-label={`Download ${c.title}, PDF, ${size}`}
                        >
                          <DownloadIcon />
                          Download
                        </a>
                      </div>
                    </li>
                  )
                })}
              </ul>
            )}
          </div>
        </section>
      </main>

      <SiteFooter />
    </div>
  )
}
