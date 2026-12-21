import type { ReactNode } from 'react'
import type { Product } from '../data/products'
import { paths } from '../router'

interface Props {
  product: Product
  current: 'datasheet' | 'drawing'
  actions?: ReactNode
  children: ReactNode
}

/** Shared header for the datasheet and drawing pages: back link, product summary, tab switch. */
export default function DetailLayout({ product, current, actions, children }: Props) {
  return (
    <main className="page">
      <a className="back" href={paths.catalog()}>← Back to catalogue</a>

      <header className="page-head">
        <div>
          <p className="eyebrow">{current === 'datasheet' ? 'Datasheet' : 'Drawing'}</p>
          <h1>{product.name}</h1>
          <p className="meta">
            <span className="code">{product.code}</span>
            <span className="tag">{product.material}</span>
          </p>
        </div>
        <div className="head-actions">{actions}</div>
      </header>

      <nav className="tabs" aria-label="Product documents">
        <a className={current === 'datasheet' ? 'tab active' : 'tab'} href={paths.datasheet(product.code)} aria-current={current === 'datasheet' ? 'page' : undefined}>
          Datasheet
        </a>
        <a className={current === 'drawing' ? 'tab active' : 'tab'} href={paths.drawing(product.code)} aria-current={current === 'drawing' ? 'page' : undefined}>
          Drawing
        </a>
      </nav>

      {children}
    </main>
  )
}

export function NotFound({ code }: { code: string }) {
  return (
    <main className="page">
      <a className="back" href={paths.catalog()}>← Back to catalogue</a>
      <h1>Product not found</h1>
      <p className="muted">No product with code <span className="code">{code}</span> exists in the catalogue.</p>
    </main>
  )
}
