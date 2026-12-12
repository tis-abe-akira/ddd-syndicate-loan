import { recordedRepayment, recordingView } from '../test/repayment'
import { distributionTotals, loanStatusLabel, repaymentFormOf, toRepaymentRequest } from './repayment'

describe('repayment', () => {
  it('starts with no row chosen, the date received today and no amount (UC-019 step 3)', () => {
    expect(repaymentFormOf(recordingView())).toEqual({ scheduleItemId: null, receivedOn: '2026-12-03', amount: '' })
  })

  it('sends the row, the date and the amount with the version of the loan shown (step 4, A4)', () => {
    expect(
      toRepaymentRequest(recordingView(), { scheduleItemId: 1441, receivedOn: '2026-11-30', amount: '21,000,001' }),
    ).toEqual({ request: { loanVersion: 2, scheduleItemId: 1441, receivedOn: '2026-11-30', amount: 21_000_001 } })
  })

  it('sends what is missing as missing, for the backend to ask for', () => {
    expect(toRepaymentRequest(recordingView({ loanVersion: null }), { scheduleItemId: null, receivedOn: '', amount: '' }))
      .toEqual({ request: { loanVersion: null, scheduleItemId: null, receivedOn: null, amount: null } })
  })

  it('sends an amount that is not the row’s as it is: BR-001 stays with the backend (A2)', () => {
    expect(
      toRepaymentRequest(recordingView(), { scheduleItemId: 1441, receivedOn: '2026-12-03', amount: '21000000.5' }),
    ).toEqual({ request: { loanVersion: 2, scheduleItemId: 1441, receivedOn: '2026-12-03', amount: 21_000_000.5 } })
  })

  it('catches an amount that is not a number before it is sent', () => {
    expect(toRepaymentRequest(recordingView(), { scheduleItemId: 1441, receivedOn: '2026-12-03', amount: '二千百万' }))
      .toEqual({ errors: { amount: ['数値で入力してください。'] } })
  })

  it('adds the distributions up to the row’s principal and interest (step 9, NFR-001)', () => {
    expect(distributionTotals(recordedRepayment().distributions)).toEqual({ principal: 20_000_000, interest: 1_000_001 })
    expect(distributionTotals([])).toEqual({ principal: 0, interest: 0 })
  })

  it('names the loan’s status (BR-006)', () => {
    expect(loanStatusLabel('ACTIVE')).toBe('返済中')
    expect(loanStatusLabel('OVERDUE')).toBe('遅延中')
    expect(loanStatusLabel('COMPLETED')).toBe('完済済み')
  })
})
