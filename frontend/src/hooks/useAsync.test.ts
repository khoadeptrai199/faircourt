import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/errors'
import { afterRefreshFailure, type AsyncState } from './useAsync'

describe('afterRefreshFailure', () => {
  it('replacesTheShownDataWhenTheAnswerSaysAccessEndedOrTheThingIsGone', () => {
    const shown: AsyncState<string> = {
      status: 'success',
      data: 'private board',
    }

    for (const status of [401, 403, 404]) {
      const failure = new ApiError(status, null)

      const next = afterRefreshFailure(shown, failure)

      expect(next.state).toEqual({ status: 'error', error: failure })
      expect(next.refreshError).toBeNull()
    }
  })

  it('keepsTheShownDataForAServerOrNetworkFailure', () => {
    const shown: AsyncState<string> = { status: 'success', data: 'last card' }
    const failure = new ApiError(503, null)

    const next = afterRefreshFailure(shown, failure)

    expect(next.state).toBe(shown)
    expect(next.refreshError).toBe(failure)
  })

  it('keepsTheLastDataAndReportsTheFailureWhenARefreshFailsOnASuccessPage', () => {
    const shown: AsyncState<string> = { status: 'success', data: 'last card' }
    const failure = new Error('network blip')

    const next = afterRefreshFailure(shown, failure)

    expect(next.state).toBe(shown)
    expect(next.refreshError).toBe(failure)
  })

  it('turnsTheFailureIntoTheErrorStateWhenThereIsNoDataToKeep', () => {
    const failure = new Error('down')

    const fromLoading = afterRefreshFailure({ status: 'loading' }, failure)
    const fromEmpty = afterRefreshFailure({ status: 'empty' }, failure)

    expect(fromLoading.state).toEqual({ status: 'error', error: failure })
    expect(fromEmpty.state).toEqual({ status: 'error', error: failure })
    expect(fromEmpty.refreshError).toBeNull()
  })
})
