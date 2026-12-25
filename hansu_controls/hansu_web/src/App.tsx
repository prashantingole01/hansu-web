import { isAdminRoute, useRoute } from './router'
import HomePage from './pages/HomePage'
import CataloguesPage from './pages/CataloguesPage'
import NotFoundPage from './pages/NotFoundPage'
import AdminApp from './admin/AdminApp'
import './App.css'

function App() {
  const route = useRoute()
  if (route.page === 'home') return <HomePage />
  if (route.page === 'catalogues') return <CataloguesPage />
  if (isAdminRoute(route)) return <AdminApp route={route} />
  return <NotFoundPage />
}

export default App
