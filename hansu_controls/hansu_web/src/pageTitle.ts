import { useEffect } from 'react'

/** Same as the <title> in index.html, which is what search engines and the first page load see. */
export const HOME_TITLE = 'Hansu Controls | Flameproof, Weatherproof & FRP Electrical Equipment, Navi Mumbai'

/** Sets the browser tab title for a page. The router (router.ts) keeps one HTML page, so each page sets its own. */
export function usePageTitle(title: string) {
  useEffect(() => {
    document.title = title
  }, [title])
}
