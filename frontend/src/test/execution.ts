import type { DrawdownExecutionView } from '../api/client'

/**
 * UC-018 step 2 for a drawdown of 10,000,000 yen on facility 1301, on its drawdown date, every answer confirmed:
 * みなと信託銀行 5,000,000 (room 1,000,000 left after it), あおば生命保険 3,000,000, さくら銀行 (the lead) 2,000,000.
 * The facility has no loan yet.
 */
export function executionView(overrides: Partial<DrawdownExecutionView> = {}): DrawdownExecutionView {
  return {
    drawdownId: 1401,
    facilityId: 1301,
    currency: 'JPY',
    status: 'REQUESTED',
    version: 3,
    executedAt: null,
    amount: 10_000_000,
    purpose: '運転資金',
    drawdownDate: '2026-12-14',
    annualInterestRate: 1.2,
    termMonths: 3,
    repaymentMethod: 'EQUAL_INSTALLMENT',
    repaymentCycle: 'MONTHLY',
    contributions: [
      { organizationId: 1001, organizationName: 'さくら銀行', requestedAmount: 2_000_000, requestRevision: 1,
        answer: 'ACCEPTED', confirmedAmount: 2_000_000, contributionRoom: 20_000_000, approvalStalled: false },
      { organizationId: 1002, organizationName: 'みなと信託銀行', requestedAmount: 5_000_000, requestRevision: 1,
        answer: 'ACCEPTED', confirmedAmount: 5_000_000, contributionRoom: 6_000_000, approvalStalled: false },
      { organizationId: 1003, organizationName: 'あおば生命保険', requestedAmount: 3_000_000, requestRevision: 1,
        answer: 'ACCEPTED', confirmedAmount: 3_000_000, contributionRoom: 30_000_000, approvalStalled: false },
    ],
    confirmedTotal: 10_000_000,
    difference: 0,
    blockedReason: null,
    respecifiable: false,
    loanVersion: null,
    loanShares: [],
    principalBalance: 0,
    schedule: [],
    ...overrides,
  }
}

/** A2: あおば生命保険 declined, so the confirmed total falls 3,000,000 yen short. */
export function shortView(): DrawdownExecutionView {
  const view = executionView()
  return {
    ...view,
    contributions: view.contributions.map((c) =>
      c.organizationId === 1003 ? { ...c, answer: 'DECLINED' as const, confirmedAmount: 0 } : c,
    ),
    confirmedTotal: 7_000_000,
    difference: -3_000_000,
    blockedReason: 'AMOUNT_MISMATCH',
    respecifiable: true,
  }
}

/**
 * A1: みなと信託銀行 is confirmed; あおば生命保険's answer is not, its approval having been rejected or sent back, so the
 * requested amounts may be specified again (BR-011).
 */
export function stuckView(): DrawdownExecutionView {
  const view = executionView()
  return {
    ...view,
    contributions: view.contributions.map((c) =>
      c.organizationId === 1003 ? { ...c, answer: 'PENDING' as const, confirmedAmount: null, approvalStalled: true } : c,
    ),
    confirmedTotal: 7_000_000,
    difference: null,
    blockedReason: 'UNCONFIRMED_ANSWERS',
    respecifiable: true,
  }
}

/**
 * Step 8: executed; the loan holds 10,000,000 yen (さくら銀行 2,000,000, みなと信託銀行 5,000,000,
 * あおば生命保険 3,000,000) and the schedule has three equal installments at 1.2% a year.
 */
export function executedView(): DrawdownExecutionView {
  return executionView({
    status: 'EXECUTED',
    version: 4,
    executedAt: '2026-12-14T10:05:00',
    blockedReason: 'DRAWDOWN_EXECUTED',
    loanVersion: 0,
    loanShares: [
      { organizationId: 1001, organizationName: 'さくら銀行', amount: 2_000_000 },
      { organizationId: 1002, organizationName: 'みなと信託銀行', amount: 5_000_000 },
      { organizationId: 1003, organizationName: 'あおば生命保険', amount: 3_000_000 },
    ],
    principalBalance: 10_000_000,
    schedule: [
      { installmentNo: 1, dueDate: '2027-01-14', principal: 3_330_003, interest: 10_000, payment: 3_340_003 },
      { installmentNo: 2, dueDate: '2027-02-15', principal: 3_333_334, interest: 6_669, payment: 3_340_003 },
      { installmentNo: 3, dueDate: '2027-03-15', principal: 3_336_663, interest: 3_336, payment: 3_339_999 },
    ],
  })
}
