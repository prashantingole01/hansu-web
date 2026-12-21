import { useCallback, useEffect, useRef, useState } from 'react'

interface State<T> {
  key: string
  data?: T
  error?: Error
}

export interface ApiResult<T> {
  /** Latest data received; kept while a newer request is loading so lists don't flash empty. */
  data: T | undefined
  error: Error | undefined
  loading: boolean
  retry: () => void
}

/**
 * Runs `load` whenever `key` changes, aborting the previous request.
 * `key` must change whenever the inputs of `load` change.
 */
export function useApi<T>(key: string, load: (signal: AbortSignal) => Promise<T>): ApiResult<T> {
  const [attempt, setAttempt] = useState(0)
  const [state, setState] = useState<State<T>>({ key: '' })
  const requestKey = `${key}#${attempt}`

  // Always call the latest `load` without making it an effect dependency.
  const loadRef = useRef(load)
  useEffect(() => {
    loadRef.current = load
  })

  useEffect(() => {
    const ctrl = new AbortController()
    loadRef.current(ctrl.signal).then(
      (data) => setState({ key: requestKey, data }),
      (error: unknown) => {
        if (ctrl.signal.aborted) return
        setState((prev) => ({
          key: requestKey,
          data: prev.data,
          error: error instanceof Error ? error : new Error(String(error)),
        }))
      },
    )
    return () => ctrl.abort()
  }, [requestKey])

  const retry = useCallback(() => setAttempt((a) => a + 1), [])
  const current = state.key === requestKey

  return {
    data: state.data,
    error: current ? state.error : undefined,
    loading: !current,
    retry,
  }
}
