import { useCallback, useEffect, useRef, useState } from 'react'
import { ApiError } from '../api/errors'

// Page-state for one fetch (blueprint section 16; AD-08). Render it with an exhaustive switch on status.
export type AsyncState<T> =
  | { status: 'loading' }
  | { status: 'empty' }
  | { status: 'success'; data: T }
  | { status: 'error'; error: unknown }

// A failed `refresh()` while the page already shows data keeps that data (the state stays `success`) and reports the
// failure separately; in every other state the failure is the page's error as before.
export function afterRefreshFailure<T>(
  previous: AsyncState<T>,
  error: unknown,
): { state: AsyncState<T>; refreshError: unknown } {
  // Keep the last data only for a passing failure (network, 5xx). An answer that says the caller lost access or the
  // thing is gone (401, 403, 404) must replace the page, so the login / expired / forbidden / not-found view shows
  // and no private data stays on screen after the session ended.
  const finalAnswer =
    error instanceof ApiError && [401, 403, 404].includes(error.status)
  if (previous.status === 'success' && !finalAnswer) {
    return { state: previous, refreshError: error }
  }
  return { state: { status: 'error', error }, refreshError: null }
}

// `load` must be stable for the same inputs (wrap it in useCallback); a new `load` starts a new fetch.
// `isEmpty` marks a successful answer that has nothing to show.
// `reload()` goes back to `loading`; `refresh()` re-fetches without it (polling), the answer replaces the state.
// `refreshError` is set when a `refresh()` failed but the last data is kept; the next good answer clears it.
export function useAsync<T>(
  load: (signal: AbortSignal) => Promise<T>,
  isEmpty?: (data: T) => boolean,
): AsyncState<T> & {
  reload: () => void
  refresh: () => void
  refreshError: unknown
} {
  const [state, setState] = useState<AsyncState<T>>({ status: 'loading' })
  const [refreshError, setRefreshError] = useState<unknown>(null)
  const [attempt, setAttempt] = useState(0)
  const loadRef = useRef(load)
  const isEmptyRef = useRef(isEmpty)
  const refreshing = useRef<AbortController | null>(null)
  const stateRef = useRef<AsyncState<T>>(state)

  useEffect(() => {
    loadRef.current = load
    isEmptyRef.current = isEmpty
  })

  const put = useCallback((next: AsyncState<T>) => {
    stateRef.current = next
    setState(next)
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    refreshing.current?.abort()
    put({ status: 'loading' })
    setRefreshError(null)
    load(controller.signal).then(
      (data) => {
        if (controller.signal.aborted) return
        put(isEmpty?.(data) ? { status: 'empty' } : { status: 'success', data })
      },
      (error: unknown) => {
        if (controller.signal.aborted) return
        put({ status: 'error', error })
      },
    )
    // Abort on unmount or when inputs change, so a late answer never overwrites a newer one.
    return () => {
      controller.abort()
      refreshing.current?.abort()
    }
    // isEmpty is read only when an answer arrives; on purpose it does not restart the fetch.
  }, [load, attempt, put])

  const reload = useCallback(() => setAttempt((n) => n + 1), [])

  const refresh = useCallback(() => {
    refreshing.current?.abort()
    const controller = new AbortController()
    refreshing.current = controller
    loadRef.current(controller.signal).then(
      (data) => {
        if (controller.signal.aborted) return
        setRefreshError(null)
        put(
          isEmptyRef.current?.(data)
            ? { status: 'empty' }
            : { status: 'success', data },
        )
      },
      (error: unknown) => {
        if (controller.signal.aborted) return
        const next = afterRefreshFailure(stateRef.current, error)
        setRefreshError(next.refreshError)
        put(next.state)
      },
    )
  }, [put])

  return { ...state, reload, refresh, refreshError }
}
