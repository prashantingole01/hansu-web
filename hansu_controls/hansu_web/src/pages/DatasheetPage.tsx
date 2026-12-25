import type { Product } from '../data/products'
import DetailLayout from './DetailLayout'
import FileViewer, { FileActions, NoFile } from './FileViewer'

export default function DatasheetPage({ product }: { product: Product }) {
  const url = product.datasheetUrl
  return (
    <DetailLayout
      product={product}
      current="datasheet"
      actions={url && <FileActions url={url} code={product.code} what="datasheet" />}
    >
      {product.description && <p className="lead">{product.description}</p>}
      {url ? <FileViewer url={url} title={`Datasheet for ${product.code}`} /> : <NoFile what="datasheet" code={product.code} />}
    </DetailLayout>
  )
}
