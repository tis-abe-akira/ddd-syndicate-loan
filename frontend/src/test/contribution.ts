import type { ContributionApprovalProposal, ContributionRequestSummary, ContributionRequestView } from '../api/client'

/** UC-017 step 2: a drawdown of 15,000,000 yen asking 6,000,000 yen of みなと信託銀行, whose room is 8,000,000 yen. */
export function contributionView(overrides: Partial<ContributionRequestView> = {}): ContributionRequestView {
  return {
    drawdownId: 1401,
    facilityId: 1301,
    drawdownStatus: 'REQUESTED',
    amount: 15_000_000,
    purpose: '設備資金',
    drawdownDate: '2026-12-15',
    annualInterestRate: 1.25,
    termMonths: 36,
    repaymentMethod: 'BULLET_PAYMENT',
    repaymentCycle: 'MONTHLY',
    organizationId: 1002,
    organizationName: 'みなと信託銀行',
    requestedAmount: 6_000_000,
    contributionRoom: 8_000_000,
    requestRevision: 1,
    answer: 'PENDING',
    answeredAmount: null,
    approvalRequestId: null,
    blockedReason: null,
    ...overrides,
  }
}

/** UC-017 steps 4, 5: an accepted answer and its proposed route, one main-track step with a default user. */
export function contributionProposal(overrides: Partial<ContributionApprovalProposal> = {}): ContributionApprovalProposal {
  return {
    drawdownId: 1401,
    requestRevision: 1,
    answer: 'ACCEPTED',
    amount: 6_000_000,
    routeRuleId: 1503,
    routeRuleVersion: 0,
    title: 'ドローダウン #1401(実行日 2026-12-15)への拠出の回答',
    steps: [
      { kind: 'MAIN', order: 1, positionName: '課長', userId: 1204, candidates: [
        { userId: 1204, name: '高橋 健', positionName: '課長' },
        { userId: 1205, name: '小林 恵', positionName: '課長' },
      ] },
    ],
    ...overrides,
  }
}

/** UC-017 step 1: one request to answer and one whose answer is confirmed. */
export function contributionRequests(): ContributionRequestSummary[] {
  return [
    { drawdownId: 1402, facilityId: 1301, drawdownStatus: 'REQUESTED', amount: 15_000_000, drawdownDate: '2026-12-15',
      requestedAmount: 6_000_000, answer: 'PENDING', answeredAmount: null, approvalRequestId: null, blockedReason: null },
    { drawdownId: 1401, facilityId: 1301, drawdownStatus: 'EXECUTED', amount: 10_000_000, drawdownDate: '2026-11-16',
      requestedAmount: 5_000_000, answer: 'INCREASED', answeredAmount: 6_000_000, approvalRequestId: 9,
      blockedReason: 'DRAWDOWN_EXECUTED' },
  ]
}
