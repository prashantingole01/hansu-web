// Company details that are NOT edited from admin: they stay fixed here. The admin panel edits only the header
// details (logo, name, address, phone numbers, emails) and the home page photos; those come from /api/site
// (see data/site.ts).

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

export const fixedCompany = {
  /** One line under the name in the footer: what the company makes. */
  tagline: 'Manufacturer of flameproof, weatherproof and FRP electrical equipment, Navi\u00a0Mumbai.', // non-breaking space keeps "Navi Mumbai" on one line
  isoStandard: 'ISO 9001:2015',
  isoBadges: [
    // TODO: cropped from the letterhead image, so low resolution (the ICS UK one is clipped on its right edge).
    // Replace with the official files from the client's ISO certificate.
    { src: '/badges/ukaf.png', alt: 'UKAF accreditation mark', width: 53, height: 62 },
    { src: '/badges/ics-uk.png', alt: 'ICS UK certification mark', width: 68, height: 65 },
  ] satisfies Badge[],
  // Only the numbers buyers' procurement teams ask for. Left off on purpose: SSI Reg. and UAN (both replaced by
  // Udyam) and PAN (the proprietor's personal PAN, already part of the GSTIN).
  registrations: [
    { label: 'GSTIN', value: '27AFZPS4414A1Z8' },
    { label: 'GeM Seller ID', value: '310E200001366004' },
    { label: 'Udyam Reg.', value: 'UDYAM-MH-33-0007589' },
  ] satisfies Registration[],
}
