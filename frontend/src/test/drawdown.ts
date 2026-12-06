import type { DrawdownRequestView, DrawdownResponse } from '../api/client'

/**
 * UC-016 step 2 for a fixed facility of 100,000,000 yen with a loan of 80,000,000 yen (BR-001, BR-002):
 * みなと信託銀行 50,000,000 − 49,000,000, あおば生命保険 30,000,000 − 15,000,000, さくら銀行 20,000,000 − 16,000,000.
 */
export function drawdownView(overrides: Partial<DrawdownRequestView> = {}): DrawdownRequestView {
  return {
    facilityId: 1301,
    currency: 'JPY',
    commitmentAmount: 100_000_000,
    startDate: '2026-11-02',
    endDate: '2027-03-31',
    availableAmount: 20_000_000,
    participants: [
      { organizationId: 1002, organizationName: 'みなと信託銀行', facilityShare: 50_000_000, loanShare: 49_000_000, contributionRoom: 1_000_000 },
      { organizationId: 1003, organizationName: 'あおば生命保険', facilityShare: 30_000_000, loanShare: 15_000_000, contributionRoom: 15_000_000 },
      { organizationId: 1001, organizationName: 'さくら銀行', facilityShare: 20_000_000, loanShare: 16_000_000, contributionRoom: 4_000_000 },
    ],
    blockedReason: null,
    requestedDrawdown: null,
    ...overrides,
  }
}

/** UC-016 step 11: 10,000,000 yen apportioned 5 : 3 : 2 (BR-005). */
export function requestedDrawdown(): DrawdownResponse {
  return {
    id: 1,
    facilityId: 1301,
    status: 'REQUESTED',
    amount: 10_000_000,
    purpose: '運転資金',
    drawdownDate: '2026-12-14',
    annualInterestRate: 1.25,
    termMonths: 60,
    repaymentMethod: 'EQUAL_INSTALLMENT',
    repaymentCycle: 'MONTHLY',
    contributions: [
      { organizationId: 1002, organizationName: 'みなと信託銀行', requestedAmount: 5_000_000 },
      { organizationId: 1003, organizationName: 'あおば生命保険', requestedAmount: 3_000_000 },
      { organizationId: 1001, organizationName: 'さくら銀行', requestedAmount: 2_000_000 },
    ],
  }
}
