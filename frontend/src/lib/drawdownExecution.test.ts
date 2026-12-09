import { executionView, shortView } from '../test/execution'
import { drawdownExecutionIdOf, respecifyFormOf, shareRatio, toRespecification } from './drawdownExecution'

describe('drawdownExecution', () => {
  it('starts the amounts to specify again from the amounts requested now (UC-018 A2 step 2)', () => {
    expect(respecifyFormOf(shortView())).toEqual({ 1001: '2000000', 1002: '5000000', 1003: '3000000' })
  })

  it('sends every participant’s amount with the version of the drawdown shown (A2 step 3, A7)', () => {
    expect(toRespecification(shortView(), { 1001: '2,000,000', 1002: '6000000', 1003: '' })).toEqual({
      request: {
        version: 3,
        contributions: [
          { organizationId: 1001, requestedAmount: 2_000_000 },
          { organizationId: 1002, requestedAmount: 6_000_000 },
          // An empty amount is sent as missing; the backend asks for it (BR-011 stays with the backend).
          { organizationId: 1003, requestedAmount: null },
        ],
      },
    })
  })

  it('catches an amount that is not a number before it is sent', () => {
    expect(toRespecification(executionView(), { 1001: '2000000', 1002: '五百万', 1003: '3000000' })).toEqual({
      errors: { 'contributions[1002]': ['数値で入力してください。'] },
    })
  })

  it('reads the drawdown a "the answers are complete" notice is about (UC-017 BR-003)', () => {
    expect(drawdownExecutionIdOf('drawdown-execution:1401')).toBe(1401)
    expect(drawdownExecutionIdOf('drawdown:1401')).toBeUndefined()
    expect(drawdownExecutionIdOf(null)).toBeUndefined()
  })

  it('gives each loan share its part of the principal balance (step 8)', () => {
    expect(shareRatio(5_000_000, 10_000_000)).toBe('50.00%')
    expect(shareRatio(1, 3)).toBe('33.33%')
    expect(shareRatio(0, 0)).toBe('—')
  })
})
