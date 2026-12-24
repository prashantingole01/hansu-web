import { useEffect, useState, type MouseEvent } from 'react'
import { company, mapHref, telHref } from '../data/company'
import { paths } from '../router'
import { CheckBadgeIcon, CloseIcon, MailIcon, MenuIcon, PhoneIcon, PinIcon } from './icons'
import './site.css'

/** Main menu. About Us joins here when that Phase 1 page is built. */
const NAV = [
  { key: 'home', label: 'Home', href: paths.home() },
  { key: 'catalogues', label: 'Catalogues', href: paths.catalogues() },
] as const

type NavKey = (typeof NAV)[number]['key']

/** Scrolls to the footer's contact details. A plain #contact link would be read as a page route by the hash router. */
function goToContact(e: MouseEvent) {
  e.preventDefault()
  const smooth = !window.matchMedia('(prefers-reduced-motion: reduce)').matches
  document.getElementById('contact')?.scrollIntoView({ behavior: smooth ? 'smooth' : 'auto', block: 'start' })
}

export default function SiteHeader({ current }: { current?: NavKey }) {
  const [menuOpen, setMenuOpen] = useState(false)
  const [mainPhone] = company.phones
  const [mainEmail] = company.emails

  useEffect(() => {
    if (!menuOpen) return
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMenuOpen(false)
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [menuOpen])

  const navLinks = (
    <>
      {NAV.map((item) => (
        <a
          key={item.key}
          className="nav-link"
          href={item.href}
          aria-current={item.key === current ? 'page' : undefined}
          onClick={() => setMenuOpen(false)}
        >
          {item.label}
        </a>
      ))}
      <a
        className="nav-link"
        href="#contact"
        onClick={(e) => {
          setMenuOpen(false)
          goToContact(e)
        }}
      >
        Contact
      </a>
    </>
  )

  return (
    <>
      <div className="topbar">
        <div className="topbar-inner">
          <ul className="topbar-contact">
            <li>
              <a href={telHref(mainPhone)} aria-label={`Call ${mainPhone}`}>
                <PhoneIcon size={14} />
                <span className="tb-full">{mainPhone}</span>
                <span className="tb-short">Call</span>
              </a>
            </li>
            <li>
              <a href={`mailto:${mainEmail}`} aria-label={`Email ${mainEmail}`}>
                <MailIcon size={14} />
                <span className="tb-full">{mainEmail}</span>
                <span className="tb-short">Email</span>
              </a>
            </li>
            <li>
              <a href={mapHref} target="_blank" rel="noopener noreferrer" aria-label={`Map: ${company.address.join(', ')}`}>
                <PinIcon size={14} />
                <span className="tb-full">{company.shortAddress}</span>
                <span className="tb-short">Map</span>
              </a>
            </li>
          </ul>
          <p className="topbar-cert">
            <CheckBadgeIcon size={14} />
            {company.isoStandard} Certified
            <span className="topbar-gem">· GeM Seller</span>
          </p>
        </div>
      </div>

      <header className="site-header">
        <div className="site-header-inner">
          <a className="brand" href={paths.home()} onClick={() => setMenuOpen(false)}>
            <img className="brand-logo" src={company.logoSrc} alt="" width={119} height={40} />
            <span className="brand-name">{company.name}</span>
          </a>

          <nav className="site-nav" aria-label="Main">
            {navLinks}
          </nav>

          <button
            type="button"
            className="menu-btn"
            aria-expanded={menuOpen}
            aria-controls="mobile-menu"
            onClick={() => setMenuOpen((open) => !open)}
          >
            {menuOpen ? <CloseIcon size={22} /> : <MenuIcon size={22} />}
            <span className="sr-only">{menuOpen ? 'Close menu' : 'Open menu'}</span>
          </button>
        </div>

        {menuOpen && (
          <nav id="mobile-menu" className="mobile-menu" aria-label="Main">
            {navLinks}
          </nav>
        )}
      </header>
    </>
  )
}
