import { queryOptions } from '@tanstack/react-query'
import { api } from './client'

export const actingUsersQuery = () =>
  queryOptions({ queryKey: ['acting-users'], queryFn: api.actingUsers, staleTime: Infinity })

/** UC-015 step 2. The acting user is part of the key: another user sees another answer (NFR-007). */
export const facilityFormationQuery = (dealId: number, userId: number | undefined) =>
  queryOptions({
    queryKey: ['facility-formation', dealId, userId],
    queryFn: () => api.facilityFormation(dealId),
    retry: false,
  })

/** UC-015 step 7 (UC-024 step 4): the proposed route of the formation request. Fetched when drafting starts. */
export const formationApprovalProposalQuery = (dealId: number, userId: number | undefined) =>
  queryOptions({
    queryKey: ['formation-approval-proposal', dealId, userId],
    queryFn: () => api.formationApprovalProposal(dealId),
    retry: false,
    staleTime: 0,
  })

/** UC-031 step 2. Listing never marks a notice read (BR-003). */
export const noticesQuery = (unreadOnly: boolean, userId: number | undefined) =>
  queryOptions({ queryKey: ['notices', userId, unreadOnly], queryFn: () => api.notices(unreadOnly), retry: false })

/** UC-030 step 2. */
export const approvalRequestsQuery = (status: Parameters<typeof api.approvalRequests>[0], userId: number | undefined) =>
  queryOptions({ queryKey: ['approval-requests', userId, status ?? 'ALL'], queryFn: () => api.approvalRequests(status), retry: false })

/** UC-025, UC-026 step 1. */
export const assignedApprovalsQuery = (userId: number | undefined) =>
  queryOptions({ queryKey: ['approval-requests', userId, 'assigned'], queryFn: api.assignedApprovals, retry: false })

/** UC-030 step 4. */
export const approvalHistoryQuery = (requestId: number, userId: number | undefined) =>
  queryOptions({ queryKey: ['approval-request', requestId, userId, 'history'], queryFn: () => api.approvalHistory(requestId), retry: false })

/** UC-025, UC-026 step 2: blockedReason says whether this user may decide now. */
export const approvalViewQuery = (requestId: number, userId: number | undefined) =>
  queryOptions({ queryKey: ['approval-request', requestId, userId, 'view'], queryFn: () => api.approvalView(requestId), retry: false })

/** UC-027 step 2: confirmable says whether this user has a report to confirm. */
export const reportQuery = (requestId: number, userId: number | undefined) =>
  queryOptions({ queryKey: ['approval-request', requestId, userId, 'report'], queryFn: () => api.report(requestId), retry: false })

/** UC-016 step 2 (and A2): the available amount, each participant's room, and whether a request is possible now. */
export const drawdownRequestQuery = (facilityId: number, userId: number | undefined) =>
  queryOptions({
    queryKey: ['drawdown-request', facilityId, userId],
    queryFn: () => api.drawdownRequest(facilityId),
    retry: false,
  })

/** UC-017 step 1 (#92): the contribution requests sent to the acting user's organization. */
export const contributionRequestsQuery = (userId: number | undefined) =>
  queryOptions({ queryKey: ['contribution-requests', userId], queryFn: api.contributionRequests, retry: false })

/** UC-017 step 2 (and A1): the drawdown, the amount requested of the user's organization, its room. */
export const contributionRequestQuery = (drawdownId: number, userId: number | undefined) =>
  queryOptions({
    queryKey: ['contribution-request', drawdownId, userId],
    queryFn: () => api.contributionRequest(drawdownId),
    retry: false,
  })

/** UC-018 step 2 (and A1 to A5, step 8 once executed): the confirmed contributions, their total, why not now. */
export const drawdownExecutionQuery = (drawdownId: number, userId: number | undefined) =>
  queryOptions({
    queryKey: ['drawdown-execution', drawdownId, userId],
    queryFn: () => api.drawdownExecution(drawdownId),
    retry: false,
  })

/** UC-019 step 2 (and A1): the oldest due, unpaid row of each drawdown by due date (BR-008), and the loan's share pie. */
export const repaymentRecordingQuery = (facilityId: number, userId: number | undefined) =>
  queryOptions({
    queryKey: ['repayment-recording', facilityId, userId],
    queryFn: () => api.repaymentRecording(facilityId),
    retry: false,
  })
