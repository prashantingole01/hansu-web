import { useEffect } from 'react'
import SiteFooter from '../components/SiteFooter'
import SiteHeader from '../components/SiteHeader'
import { usePageTitle } from '../pageTitle'
import { paths } from '../router'
import './NotFoundPage.css'

/**
 * Shown for an address that matches no page. The server answers every page address with the site (status 200),
 * so a robots "noindex" tag stops search engines from listing wrong addresses as copies of the site.
 */
export default function NotFoundPage() {
  usePageTitle('Page not found | Hansu Controls')
  useEffect(() => {
    const meta = document.createElement('meta')
    meta.name = 'robots'
    meta.content = 'noindex'
    document.head.appendChild(meta)
    return () => meta.remove()
  }, [])

  return (
    <div className="site-page">
      <SiteHeader />
      <main className="site-main">
        <section className="site-container not-found" aria-labelledby="not-found-heading">
          <p className="not-found-code">404</p>
          <h1 id="not-found-heading">Page not found</h1>
          <p className="not-found-text">The page you're looking for doesn't exist or has moved.</p>
          <div className="not-found-links">
            <a className="not-found-btn not-found-btn-main" href={paths.home()}>Go to the home page</a>
            <a className="not-found-btn" href={paths.catalogues()}>Product catalogues</a>
          </div>
        </section>
      </main>
      <SiteFooter />
    </div>
  )
}
