import type { RecordedRepayment, RepaymentRecordingView } from '../api/client'

/**
 * UC-019 step 2 for the loan of facility 1301 (deal 1201) on 2026-12-03, after the Share Pie example ② (EX-21):
 * みなと信託銀行 49,000,000, あおば生命保険 15,000,000, さくら銀行 (the lead) 16,000,000. Two rows are due and unpaid:
 * the first row of drawdown 1401 and the second row of drawdown 1402, which is due today.
 */
export function recordingView(overrides: Partial<RepaymentRecordingView> = {}): RepaymentRecordingView {
  return {
    facilityId: 1301,
    dealId: 1201,
    currency: 'JPY',
    today: '2026-12-03',
    loanStatus: 'ACTIVE',
    loanVersion: 2,
    loanShares: [
      { organizationId: 1001, organizationName: 'さくら銀行', amount: 16_000_000 },
      { organizationId: 1002, organizationName: 'みなと信託銀行', amount: 49_000_000 },
      { organizationId: 1003, organizationName: 'あおば生命保険', amount: 15_000_000 },
    ],
    principalBalance: 80_000_000,
    items: [
      { scheduleItemId: 1441, drawdownId: 1401, drawdownDate: '2026-10-05', installmentNo: 1, dueDate: '2026-11-05',
        principal: 20_000_000, interest: 1_000_001, payment: 21_000_001 },
      { scheduleItemId: 1452, drawdownId: 1402, drawdownDate: '2026-11-03', installmentNo: 2, dueDate: '2026-12-03',
        principal: 1_000_000, interest: 1_000, payment: 1_001_000 },
    ],
    ...overrides,
  }
}

/** Step 9 after recording row 1441: the principal and the interest apportioned by the loan's share pie (EX-21, EX-23). */
export function recordedRepayment(): RecordedRepayment {
  return {
    repaymentId: 1481,
    scheduleItemId: 1441,
    drawdownId: 1401,
    installmentNo: 1,
    dueDate: '2026-11-05',
    receivedOn: '2026-12-03',
    principal: 20_000_000,
    interest: 1_000_001,
    recordedBy: 1101,
    recordedAt: '2026-12-03T10:05:00',
    distributions: [
      { organizationId: 1001, organizationName: 'さくら銀行', principal: 4_000_000, interest: 200_000 },
      { organizationId: 1002, organizationName: 'みなと信託銀行', principal: 12_250_000, interest: 612_501 },
      { organizationId: 1003, organizationName: 'あおば生命保険', principal: 3_750_000, interest: 187_500 },
    ],
  }
}

/** The loan as it stands after row 1441: each share less its principal, the balance less 20,000,000. */
export function recordingAfter(): RepaymentRecordingView {
  const view = recordingView()
  return {
    ...view,
    loanVersion: 3,
    loanShares: [
      { organizationId: 1001, organizationName: 'さくら銀行', amount: 12_000_000 },
      { organizationId: 1002, organizationName: 'みなと信託銀行', amount: 36_750_000 },
      { organizationId: 1003, organizationName: 'あおば生命保険', amount: 11_250_000 },
    ],
    principalBalance: 60_000_000,
    items: view.items.slice(1),
  }
}
