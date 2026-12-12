import type { components } from './schema.gen'
import { actingUserId } from '../lib/actingUser'

type Schemas = components['schemas']

export type FormationView = Schemas['FormationView']
export type Investor = Schemas['Investor']
export type FacilitySummary = Schemas['FacilitySummary']
export type FormFacilityRequest = Schemas['FormFacilityRequest']
export type FacilityResponse = Schemas['FacilityResponse']
export type ActiveUser = Schemas['ActiveUser']
export type BlockedReason = NonNullable<FormationView['blockedReason']>
export type FormationApprovalProposal = Schemas['FormationApprovalProposalResponse']
export type ProposedApprovalStep = Schemas['ProposedStepResponse']
export type FormationApprovalRequest = Schemas['FormationApprovalRequest']
export type FormationApprovalResponse = Schemas['FormationApprovalResponse']
export type Notice = Schemas['NoticeResponse']
export type NoticeList = Schemas['NoticeListResponse']
export type ApprovalSummary = Schemas['ApprovalSummaryResponse']
export type AssignedApproval = Schemas['AssignedApprovalResponse']
export type ApprovalHistory = Schemas['ApprovalHistoryResponse']
export type ApprovalStep = Schemas['ApprovalStepResponse']
export type ApprovalView = Schemas['ApprovalViewResponse']
export type ApprovalStatus = ApprovalView['status']
export type DecisionRequest = Schemas['DecisionRequest']
export type Decision = DecisionRequest['decision']
export type ReportView = Schemas['ReportViewResponse']
export type ReportConfirmation = Schemas['ReportConfirmationResponse']
export type DrawdownRequestView = Schemas['DrawdownRequestView']
export type DrawdownParticipant = Schemas['Participant']
export type RequestedDrawdown = Schemas['RequestedDrawdown']
export type DrawdownRequest = Schemas['DrawdownRequest']
export type DrawdownResponse = Schemas['DrawdownResponse']
export type BaseRate = Schemas['BaseRateResponse']
export type ContributionRequestSummary = Schemas['ContributionRequestSummary']
export type ContributionRequestView = Schemas['ContributionRequestView']
export type ContributionAnswer = ContributionRequestView['answer']
export type ContributionBlockedReason = NonNullable<ContributionRequestView['blockedReason']>
export type ContributionAnswerRequest = Schemas['ContributionAnswerRequest']
export type ContributionApprovalProposal = Schemas['ContributionApprovalProposalResponse']
export type ContributionApprovalRequest = Schemas['ContributionApprovalRequest']
export type ContributionApprovalResponse = Schemas['ContributionApprovalResponse']
export type DrawdownExecutionView = Schemas['DrawdownExecutionView']
export type AnsweredContribution = Schemas['AnsweredContribution']
export type ExecutionBlockedReason = NonNullable<DrawdownExecutionView['blockedReason']>
export type DrawdownExecutionRequest = Schemas['DrawdownExecutionRequest']
export type DrawdownCancellationRequest = Schemas['DrawdownCancellationRequest']
export type RespecificationRequest = Schemas['RespecificationRequest']
export type RepaymentRecordingView = Schemas['RepaymentRecordingView']
export type DueItem = Schemas['DueItem']
export type LoanStatus = NonNullable<RepaymentRecordingView['loanStatus']>
export type RepaymentRequest = Schemas['RepaymentRequest']
export type RecordedRepaymentView = Schemas['RecordedRepaymentView']
export type RecordedRepayment = Schemas['RecordedRepayment']
export type RepaymentDistribution = Schemas['Distribution']

/** A field the backend asks to correct (UC-015 A5). */
export type FieldError = { field: string; message: string }

/** UC-016 A6: a participant whose apportioned amount exceeds its contribution room, and by how much. */
export type ContributionExcess = {
  organizationId: number
  requestedAmount: number
  contributionRoom: number
  excessAmount: number
}

/**
 * An error response from the backend, carrying its RFC 9457 problem detail.
 * type is the problem type (e.g. /problems/invalid-input), errors the fields to correct,
 * excesses the participants beyond their contribution room (/problems/contribution-room-exceeded).
 */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly detail: string | undefined,
    readonly type: string | undefined,
    readonly errors: FieldError[] = [],
    readonly excesses: ContributionExcess[] = [],
  ) {
    super(detail ?? `request failed with status ${status}`)
  }
}

/** The header the development backend reads the acting user from (until login, UC-006). */
export const ACTING_USER_HEADER = 'X-Acting-User'

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const userId = actingUserId()
  const response = await fetch(path, {
    ...init,
    headers: {
      Accept: 'application/json',
      ...(init?.body ? { 'Content-Type': 'application/json' } : {}),
      ...(userId === undefined ? {} : { [ACTING_USER_HEADER]: String(userId) }),
    },
  })
  if (!response.ok) {
    const problem = (await response.json().catch(() => undefined)) as
      | { detail?: string; type?: string; errors?: FieldError[]; excesses?: ContributionExcess[] }
      | undefined
    throw new ApiError(response.status, problem?.detail, problem?.type, problem?.errors ?? [], problem?.excesses ?? [])
  }
  return (await response.json()) as T
}

export const api = {
  actingUsers: () => request<ActiveUser[]>('/api/dev/acting-users'),
  facilityFormation: (dealId: number) => request<FormationView>(`/api/deals/${dealId}/facility-formation`),
  formFacility: (dealId: number, body: FormFacilityRequest) =>
    request<FacilityResponse>(`/api/deals/${dealId}/facility`, { method: 'PUT', body: JSON.stringify(body) }),
  formationApprovalProposal: (dealId: number) =>
    request<FormationApprovalProposal>(`/api/deals/${dealId}/facility/approval-proposal`),
  submitFormationApproval: (dealId: number, body: FormationApprovalRequest) =>
    request<FormationApprovalResponse>(`/api/deals/${dealId}/facility/approval-request`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  // UC-031
  notices: (unreadOnly: boolean) => request<NoticeList>(`/api/notices?unreadOnly=${unreadOnly}`),
  openNotice: (noticeId: number) => request<Notice>(`/api/notices/${noticeId}/open`, { method: 'POST' }),
  markAllNoticesRead: (listedAt: string) =>
    request<NoticeList>('/api/notices/read-all', { method: 'POST', body: JSON.stringify({ listedAt }) }),
  // UC-030
  approvalRequests: (status: ApprovalStatus | undefined) =>
    request<ApprovalSummary[]>(`/api/approval-requests${status ? `?status=${status}` : ''}`),
  approvalHistory: (requestId: number) => request<ApprovalHistory>(`/api/approval-requests/${requestId}/history`),
  // UC-025, UC-026
  assignedApprovals: () => request<AssignedApproval[]>('/api/approval-requests/assigned'),
  approvalView: (requestId: number) => request<ApprovalView>(`/api/approval-requests/${requestId}`),
  decide: (requestId: number, body: DecisionRequest) =>
    request<ApprovalView>(`/api/approval-requests/${requestId}/decisions`, { method: 'POST', body: JSON.stringify(body) }),
  // UC-027
  report: (requestId: number) => request<ReportView>(`/api/approval-requests/${requestId}/report`),
  confirmReport: (requestId: number) =>
    request<ReportConfirmation>(`/api/approval-requests/${requestId}/report/confirmation`, { method: 'POST' }),
  // UC-016
  drawdownRequest: (facilityId: number) => request<DrawdownRequestView>(`/api/facilities/${facilityId}/drawdown-request`),
  baseRate: (facilityId: number) => request<BaseRate>(`/api/facilities/${facilityId}/base-rate`),
  requestDrawdown: (facilityId: number, body: DrawdownRequest) =>
    request<DrawdownResponse>(`/api/facilities/${facilityId}/drawdowns`, { method: 'POST', body: JSON.stringify(body) }),
  // UC-017
  contributionRequests: () => request<ContributionRequestSummary[]>('/api/drawdown-contributions'),
  contributionRequest: (drawdownId: number) => request<ContributionRequestView>(`/api/drawdowns/${drawdownId}/contribution`),
  proposeContributionApproval: (drawdownId: number, body: ContributionAnswerRequest) =>
    request<ContributionApprovalProposal>(`/api/drawdowns/${drawdownId}/contribution/approval-proposal`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  submitContributionApproval: (drawdownId: number, body: ContributionApprovalRequest) =>
    request<ContributionApprovalResponse>(`/api/drawdowns/${drawdownId}/contribution/approval-request`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  // UC-018
  drawdownExecution: (drawdownId: number) => request<DrawdownExecutionView>(`/api/drawdowns/${drawdownId}/execution`),
  executeDrawdown: (drawdownId: number, body: DrawdownExecutionRequest) =>
    request<DrawdownExecutionView>(`/api/drawdowns/${drawdownId}/execution`, { method: 'POST', body: JSON.stringify(body) }),
  cancelDrawdown: (drawdownId: number, body: DrawdownCancellationRequest) =>
    request<DrawdownExecutionView>(`/api/drawdowns/${drawdownId}/cancellation`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  respecifyDrawdown: (drawdownId: number, body: RespecificationRequest) =>
    request<DrawdownExecutionView>(`/api/drawdowns/${drawdownId}/respecification`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),
  // UC-019
  repaymentRecording: (facilityId: number) => request<RepaymentRecordingView>(`/api/facilities/${facilityId}/repayment`),
  recordRepayment: (facilityId: number, body: RepaymentRequest) =>
    request<RecordedRepaymentView>(`/api/facilities/${facilityId}/repayment`, { method: 'POST', body: JSON.stringify(body) }),
}
