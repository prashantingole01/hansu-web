// Company details shown in the site header and footer, and the product range for the home page.
// Static for now. Later in Phase 1 these come from the backend and are edited in the admin panel.

export interface Product {
  name: string
  /** Square product photo in public/products/. */
  image: string
}

export interface ProductGroup {
  /** Short label shown on the home page tab. */
  tab: string
  /** Full name, read out by screen readers for the group's panel. */
  title: string
  products: Product[]
}

export interface Badge {
  src: string
  alt: string
  width: number
  height: number
}

export interface Registration {
  label: string
  value: string
}

export interface Company {
  name: string
  logoSrc: string
  /** Full postal address, one line per entry. */
  address: string[]
  /** Short form for the top bar. */
  shortAddress: string
  /** One line under the name in the footer: what the company makes. */
  tagline: string
  /** Ten-digit Indian mobile numbers, written for reading; links add +91. The first is the main number. */
  phones: string[]
  /** The first is the main address, shown in the top bar. */
  emails: string[]
  /** Without https://. */
  website: string
  isoStandard: string
  isoBadges: Badge[]
  /** Shown in the footer, in this order. */
  registrations: Registration[]
  productGroups: ProductGroup[]
}

export const company: Company = {
  name: 'Hansu Controls',
  logoSrc: '/logo.png', // TODO: replace with a larger or vector (SVG) logo from the client; this one is 122×41
  address: ['Plot W-281, TTC Industrial Area', 'Rabale MIDC, Navi Mumbai 400701', 'Maharashtra, India'],
  shortAddress: 'Rabale MIDC, Navi Mumbai',
  tagline: 'Manufacturer of flameproof, weatherproof and FRP electrical equipment, Navi\u00a0Mumbai.', // non-breaking space keeps "Navi Mumbai" on one line
  phones: ['98215 50302', '98211 85228'],
  emails: ['hansucontrols@gmail.com', 'hansucontrols29@rediffmail.com'],
  website: 'www.hansucontrols.in',
  isoStandard: 'ISO 9001:2015',
  isoBadges: [
    // TODO: cropped from the letterhead image, so low resolution (the ICS UK one is clipped on its right edge).
    // Replace with the official files from the client's ISO certificate.
    { src: '/badges/ukaf.png', alt: 'UKAF accreditation mark', width: 53, height: 62 },
    { src: '/badges/ics-uk.png', alt: 'ICS UK certification mark', width: 68, height: 65 },
  ],
  // Only the numbers buyers' procurement teams ask for. Left off on purpose: SSI Reg. and UAN (both replaced by
  // Udyam) and PAN (the proprietor's personal PAN, already part of the GSTIN).
  registrations: [
    { label: 'GSTIN', value: '27AFZPS4414A1Z8' },
    { label: 'GeM Seller ID', value: '310E200001366004' },
    { label: 'Udyam Reg.', value: 'UDYAM-MH-33-0007589' },
  ],
  // TODO: photos are cut from the client's product sheet (about 60–190px originals, enlarged to 240px squares,
  // some with printed labels). Replace with the client's original product photos.
  // Not shown yet (only dimension drawings exist): WP Start Stop PB Station, FRP PB Station with Ammeter.
  productGroups: [
    {
      tab: 'Flameproof',
      title: 'Flameproof (FLP)',
      products: [
        { name: 'Flameproof Junction Box, 100 mm Dia', image: '/products/flp-junction-box-100mm.webp' },
        { name: 'Flameproof 20W LED Light Fitting', image: '/products/flp-led-light-20w.webp' },
        { name: 'Flameproof 45W LED Light Fitting', image: '/products/flp-led-light-45w.webp' },
        { name: 'Flameproof Break Glass', image: '/products/flp-break-glass.webp' },
        { name: 'Flameproof Socket Outlet', image: '/products/flp-socket-outlet.webp' },
        { name: 'Flameproof Start/Stop Push Button Station', image: '/products/flp-start-stop-pb-station.webp' },
        { name: 'Flameproof Limit Switch', image: '/products/flp-limit-switch.webp' },
      ],
    },
    {
      tab: 'Weatherproof',
      title: 'Weatherproof (WP)',
      products: [
        { name: 'Weatherproof Cast Aluminium (LM-6) Junction Box', image: '/products/wp-junction-box-lm6.webp' },
        { name: 'Weatherproof Socket Outlet', image: '/products/wp-socket-outlet.webp' },
        { name: 'Weatherproof Start/Stop Push Button Station', image: '/products/wp-start-stop-pb-station.webp' },
        { name: 'Weatherproof Isolator', image: '/products/wp-isolator.webp' },
      ],
    },
    {
      tab: 'FRP',
      title: 'FRP (Fibre-Reinforced Plastic)',
      products: [
        { name: 'FRP Start/Stop Push Button Station', image: '/products/frp-start-stop-pb-station.webp' },
        { name: 'FRP Socket Outlet', image: '/products/frp-socket-outlet.webp' },
        { name: 'FRP Junction Box', image: '/products/frp-junction-box.webp' },
      ],
    },
  ],
}

/** Dial link with the India country code, so it also works for callers outside India. */
export const telHref = (phone: string) => `tel:+91${phone.replace(/\D/g, '')}`

/** Google Maps search for the full address. */
export const mapHref = `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(
  [company.name, ...company.address].join(', '),
)}`
