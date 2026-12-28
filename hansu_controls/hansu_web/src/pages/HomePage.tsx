import { useEffect, useRef, useState, type KeyboardEvent } from 'react'
import SiteFooter from '../components/SiteFooter'
import SiteHeader from '../components/SiteHeader'
import { isRateLimited } from '../data/http'
import { useSite } from '../data/site'
import { HOME_TITLE, usePageTitle } from '../pageTitle'
import './HomePage.css'

const tabId = (i: number) => `product-tab-${i}`
const panelId = (i: number) => `product-panel-${i}`

/** Caption without the group word the tab already shows: "Flameproof Junction Box" reads "Junction Box" under the
    Flameproof tab. Names that don't start with the group word are shown as they are. */
function caption(name: string, tab: string) {
  const prefix = `${tab} `
  return name.toLowerCase().startsWith(prefix.toLowerCase()) ? name.slice(prefix.length) : name
}

export default function HomePage() {
  usePageTitle(HOME_TITLE)
  const { site, error, retry } = useSite()
  const groups = site?.productGroups ?? []
  const [chosen, setActive] = useState(0)
  // Stays valid if the admin removed tabs since the last visit.
  const active = Math.min(chosen, Math.max(groups.length - 1, 0))
  const tabRefs = useRef<(HTMLButtonElement | null)[]>([])
  const tabListRef = useRef<HTMLDivElement>(null)
  // On phones the tabs scroll sideways; a fade marks each edge that has more tabs past it.
  const [more, setMore] = useState({ left: false, right: false })

  useEffect(() => {
    const list = tabListRef.current
    if (!list) return
    const update = () => {
      const left = list.scrollLeft > 1
      const right = list.scrollLeft + list.clientWidth < list.scrollWidth - 1
      setMore((m) => (m.left === left && m.right === right ? m : { left, right }))
    }
    update()
    list.addEventListener('scroll', update, { passive: true })
    // The tabs' widths change with the window and once the web font loads.
    const resize = new ResizeObserver(update)
    resize.observe(list)
    for (const tab of list.children) resize.observe(tab)
    return () => {
      list.removeEventListener('scroll', update)
      resize.disconnect()
    }
  }, [site])

  // Arrow keys, Home and End move between tabs (WAI-ARIA tabs pattern); Tab then moves into the open panel.
  function onTabKeyDown(e: KeyboardEvent<HTMLButtonElement>) {
    const last = groups.length - 1
    const moves: Record<string, number> = {
      ArrowRight: active === last ? 0 : active + 1,
      ArrowLeft: active === 0 ? last : active - 1,
      Home: 0,
      End: last,
    }
    const next = moves[e.key]
    if (next === undefined) return
    e.preventDefault()
    setActive(next)
    tabRefs.current[next]?.focus()
  }

  return (
    <div className="site-page">
      <SiteHeader current="home" />

      <main className="site-main">
        <section className="products" aria-labelledby="products-heading">
          <header className="site-container site-page-head">
            <h1 id="products-heading">Our Products</h1>
            <div
              ref={tabListRef}
              className="product-tabs"
              role="tablist"
              aria-label="Product categories"
              data-more-left={more.left || undefined}
              data-more-right={more.right || undefined}
            >
              {groups.map((group, i) => (
                <button
                  key={group.id}
                  ref={(el) => {
                    tabRefs.current[i] = el
                  }}
                  type="button"
                  role="tab"
                  id={tabId(i)}
                  className="product-tab"
                  aria-selected={i === active}
                  aria-controls={panelId(i)}
                  tabIndex={i === active ? 0 : -1}
                  onClick={() => setActive(i)}
                  onKeyDown={onTabKeyDown}
                >
                  {group.name}
                </button>
              ))}
            </div>
          </header>

          {/* Every panel stays in the page (closed ones are hidden), so search engines still see all products. */}
          <div className="site-container product-panels">
            {error && !site && (
              <div className="products-status" role="alert">
                <p>{isRateLimited(error) ? error.message : "We couldn't load the products just now."}</p>
                <button type="button" className="products-retry" onClick={retry}>Try again</button>
              </div>
            )}
            {!error && !site && <p className="products-status" role="status">Loading products…</p>}
            {groups.map((group, i) => (
              <div
                key={group.id}
                id={panelId(i)}
                role="tabpanel"
                aria-labelledby={tabId(i)}
                tabIndex={0}
                hidden={i !== active}
                className="product-panel"
              >
                <ul className="product-grid">
                  {group.photos.map((product) => (
                    <li key={product.id}>
                      <figure className="product-card">
                        {/* Full name in the alt text, so Google Images and screen readers still get it. */}
                        <img className="product-img" src={product.imageUrl} alt={product.name} width={240} height={240} loading="lazy" />
                        <figcaption>{caption(product.name, group.name)}</figcaption>
                      </figure>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </section>
      </main>

      <SiteFooter />
    </div>
  )
}
