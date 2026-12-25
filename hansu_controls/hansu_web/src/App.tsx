import { fetchProduct } from './data/products'
import { isAdminRoute, paths, useRoute } from './router'
import { useApi } from './useApi'
import CatalogPage from './pages/CatalogPage'
import HomePage from './pages/HomePage'
import CataloguesPage from './pages/CataloguesPage'
import NotFoundPage from './pages/NotFoundPage'
import AdminApp from './admin/AdminApp'
import DatasheetPage from './pages/DatasheetPage'
import DrawingPage from './pages/DrawingPage'
import { NotFound } from './pages/DetailLayout'
import { LoadError, Loading } from './components/Status'
import './App.css'

function App() {
  const route = useRoute()
  if (route.page === 'home') return <HomePage />
  if (route.page === 'catalogues') return <CataloguesPage />
  if (route.page === 'catalog') return <CatalogPage />
  if (route.page === 'not-found') return <NotFoundPage />
  if (isAdminRoute(route)) return <AdminApp route={route} />
  return <ProductPage code={route.code} view={route.page} />
}

/** Loads one product, then shows its datasheet or drawing. Switching tabs keeps the loaded product. */
function ProductPage({ code, view }: { code: string; view: 'datasheet' | 'drawing' }) {
  const { data: product, error, loading, retry } = useApi(code, (signal) => fetchProduct(code, signal))

  if (error) {
    return (
      <main className="page">
        <a className="back" href={paths.catalog()}>← Back to catalogue</a>
        <LoadError error={error} onRetry={retry} />
      </main>
    )
  }
  // While loading, `product` may still hold the previous code's data, so wait for this one.
  if (loading || product === undefined || (product && product.code !== code)) {
    return (
      <main className="page">
        <Loading label="Loading product…" />
      </main>
    )
  }
  if (product === null) return <NotFound code={code} />

  return view === 'datasheet' ? <DatasheetPage product={product} /> : <DrawingPage product={product} />
}

export default App
