import { fixedCompany } from '../data/company'
import { displayPhone, mapHref, telHref, useSite } from '../data/site'
import { MailIcon, PhoneIcon, PinIcon } from './icons'
import './site.css'

const YEAR = new Date().getFullYear()

export default function SiteFooter() {
  // Empty until /api/site answers (one request, shared with the header and home page).
  const company = useSite().site?.company

  return (
    <footer className="site-footer" id="contact">
      <div className="footer-inner">
        <div className="footer-col footer-brand">
          {company && (
            <>
              <img className="footer-logo" src={company.logoUrl} alt={`${company.name} logo`} height={40} />
              <p className="footer-name">{company.name}</p>
            </>
          )}
          <p className="footer-tagline">{fixedCompany.tagline}</p>
        </div>

        <div className="footer-col">
          <h2 className="footer-title">Contact</h2>
          {company && (
            <ul className="footer-list">
              <li>
                <PinIcon />
                <span className="footer-stack">
                  <address>
                    {company.address.map((line, i) => (
                      <span key={i}>{line}</span>
                    ))}
                  </address>
                  <a className="footer-directions" href={mapHref(company)} target="_blank" rel="noopener noreferrer">
                    Get directions <span aria-hidden="true">→</span>
                  </a>
                </span>
              </li>
              <li>
                <PhoneIcon />
                <span className="footer-stack">
                  {company.phones.map((phone, i) => (
                    <a key={i} className="footer-link" href={telHref(phone)}>{displayPhone(phone)}</a>
                  ))}
                </span>
              </li>
              <li>
                <MailIcon />
                <span className="footer-stack">
                  {company.emails.map((email, i) => (
                    <a key={i} className="footer-link" href={`mailto:${email}`}>{email}</a>
                  ))}
                </span>
              </li>
            </ul>
          )}
        </div>

        {/* Registration numbers and ISO certification together: procurement teams look for them side by side. */}
        <div className="footer-col footer-credentials">
          <h2 className="footer-title">Registration &amp; certification</h2>
          <dl className="footer-regs">
            {fixedCompany.registrations.map((r) => (
              <div key={r.label}>
                <dt>{r.label}</dt>
                <dd>{r.value}</dd>
              </div>
            ))}
          </dl>
          <div className="footer-cert-block">
            <div className="footer-badges">
              {fixedCompany.isoBadges.map((b) => (
                <img key={b.src} src={b.src} alt={b.alt} width={b.width} height={b.height} />
              ))}
            </div>
            <p className="footer-cert">{fixedCompany.isoStandard} certified quality management system</p>
          </div>
        </div>
      </div>

      <div className="footer-bottom">
        {company && <p>© {YEAR} {company.name}. All rights reserved.</p>}
      </div>
    </footer>
  )
}
