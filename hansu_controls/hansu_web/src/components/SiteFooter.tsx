import { company, mapHref, telHref } from '../data/company'
import { MailIcon, PhoneIcon, PinIcon } from './icons'
import './site.css'

const YEAR = new Date().getFullYear()

export default function SiteFooter() {
  return (
    <footer className="site-footer" id="contact">
      <div className="footer-inner">
        <div className="footer-col footer-brand">
          <img className="footer-logo" src={company.logoSrc} alt={`${company.name} logo`} width={119} height={40} />
          <p className="footer-name">{company.name}</p>
          <p className="footer-tagline">{company.tagline}</p>
        </div>

        <div className="footer-col">
          <h2 className="footer-title">Contact</h2>
          <ul className="footer-list">
            <li>
              <PinIcon />
              <span className="footer-stack">
                <address>
                  {company.address.map((line) => (
                    <span key={line}>{line}</span>
                  ))}
                </address>
                <a className="footer-directions" href={mapHref} target="_blank" rel="noopener noreferrer">
                  Get directions <span aria-hidden="true">→</span>
                </a>
              </span>
            </li>
            <li>
              <PhoneIcon />
              <span className="footer-stack">
                {company.phones.map((phone) => (
                  <a key={phone} className="footer-link" href={telHref(phone)}>+91 {phone}</a>
                ))}
              </span>
            </li>
            <li>
              <MailIcon />
              <span className="footer-stack">
                {company.emails.map((email) => (
                  <a key={email} className="footer-link" href={`mailto:${email}`}>{email}</a>
                ))}
              </span>
            </li>
          </ul>
        </div>

        {/* Registration numbers and ISO certification together: procurement teams look for them side by side. */}
        <div className="footer-col footer-credentials">
          <h2 className="footer-title">Registration &amp; certification</h2>
          <dl className="footer-regs">
            {company.registrations.map((r) => (
              <div key={r.label}>
                <dt>{r.label}</dt>
                <dd>{r.value}</dd>
              </div>
            ))}
          </dl>
          <div className="footer-cert-block">
            <div className="footer-badges">
              {company.isoBadges.map((b) => (
                <img key={b.src} src={b.src} alt={b.alt} width={b.width} height={b.height} />
              ))}
            </div>
            <p className="footer-cert">{company.isoStandard} certified quality management system</p>
          </div>
        </div>
      </div>

      <div className="footer-bottom">
        <p>© {YEAR} {company.name}. All rights reserved.</p>
      </div>
    </footer>
  )
}
