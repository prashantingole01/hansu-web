// Small line icons for the public site. They inherit the text colour.

interface Props {
  size?: number
}

function Icon({ size = 16, d }: Props & { d: string }) {
  return (
    <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" focusable="false">
      <path d={d} fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

export const PhoneIcon = (p: Props) => (
  <Icon
    {...p}
    d="M5 4h3l2 5-2.5 1.5a11 11 0 0 0 6 6L15 14l5 2v3a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z"
  />
)

export const MailIcon = (p: Props) => <Icon {...p} d="M4 6h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z M3.5 7l8.5 6 8.5-6" />

export const PinIcon = (p: Props) => <Icon {...p} d="M12 21s-7-6.2-7-11a7 7 0 0 1 14 0c0 4.8-7 11-7 11z M12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z" />

export const CheckBadgeIcon = (p: Props) => <Icon {...p} d="M12 3l2.4 1.8 3-.2.9 2.9 2.4 1.8-1 2.8 1 2.8-2.4 1.8-.9 2.9-3-.2L12 21l-2.4-1.8-3 .2-.9-2.9-2.4-1.8 1-2.8-1-2.8 2.4-1.8.9-2.9 3 .2z M8.5 12l2.5 2.5 4.5-5" />

export const FileIcon = (p: Props) => (
  <Icon {...p} d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z M14 3v5h5 M9 13h6 M9 17h4" />
)

/** Arrow out of a box: opens in a new tab. */
export const ExternalIcon = (p: Props) => <Icon {...p} d="M14 4h6v6 M20 4l-9 9 M18 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4" />

export const DownloadIcon = (p: Props) => <Icon {...p} d="M12 4v11 M7 10l5 5 5-5 M5 20h14" />

export const MenuIcon = (p: Props) => <Icon {...p} d="M4 7h16 M4 12h16 M4 17h16" />

export const CloseIcon = (p: Props) => <Icon {...p} d="M6 6l12 12 M18 6L6 18" />
