import type { Product } from '../data/products'
import DetailLayout from './DetailLayout'
import FileViewer, { FileActions, NoFile } from './FileViewer'

export default function DrawingPage({ product }: { product: Product }) {
  const url = product.drawingUrl
  return (
    <DetailLayout
      product={product}
      current="drawing"
      actions={url && <FileActions url={url} code={product.code} what="drawing" />}
    >
      {url ? <FileViewer url={url} title={`Drawing for ${product.code}`} /> : <NoFile what="drawing" code={product.code} />}
    </DetailLayout>
  )
}
