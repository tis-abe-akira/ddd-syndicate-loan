import type { ApprovalStatus, ApprovalStep, Decision, ApprovalView } from '../api/client'
import { answerLabel } from './contribution'
import { formatDate, formatYen } from './format'

export const STATUS_LABEL: Record<ApprovalStatus, string> = {
  DRAFT: '差し戻し',
  IN_CONSULTATION: '合議中',
  IN_APPROVAL: '承認中',
  APPROVED: '承認済',
  REJECTED: '否決',
}

export const STATUSES = Object.keys(STATUS_LABEL) as ApprovalStatus[]

const DECISION_LABEL: Record<string, string> = {
  PENDING: '判断待ち',
  APPROVED: '承認',
  SENT_BACK: '差し戻し',
  REJECTED: '否決',
  NOTIFIED: '報告済',
  SKIPPED: '飛ばした',
  NOT_REPORTED: '報告されなかった',
}

export function decisionLabel(decision: string): string {
  return DECISION_LABEL[decision] ?? decision
}

export const DECISION_CHOICES: { value: Decision; label: string }[] = [
  { value: 'APPROVE', label: '承認' },
  { value: 'SEND_BACK', label: '差し戻し' },
  { value: 'REJECT', label: '否決' },
]

/** The row label of a step: 合議先, 承認 2 段目(部長), 報告先. */
export function routeStepLabel(step: Pick<ApprovalStep, 'kind' | 'order' | 'positionName'>): string {
  switch (step.kind) {
    case 'CONSULTATION':
      return '合議先'
    case 'MAIN':
      return `承認 ${step.order} 段目${step.positionName ? `(${step.positionName})` : ''}`
    case 'REPORT':
      return '報告先'
  }
}

const SUBJECT_TYPE_LABEL: Record<string, string> = {
  FACILITY_FORMATION: 'ファシリティ組成',
  DRAWDOWN_CONTRIBUTION: 'ドローダウンへの拠出の回答',
}

/** The subject type is the business module's word; the workflow does not interpret it (NFR-010). */
export function subjectTypeLabel(subjectType: string): string {
  return SUBJECT_TYPE_LABEL[subjectType] ?? subjectType
}

/** UC-025, UC-026 A2: why the user cannot decide now. */
export function blockedReasonMessage(reason: NonNullable<ApprovalView['blockedReason']>): string {
  switch (reason) {
    case 'NOT_IN_PROGRESS':
      return '稟議が合議中でも承認中でもないため、判断できません。'
    case 'NOT_ASSIGNED':
      return 'あなたは、今の回の判断する段にいません。'
    case 'NOT_YOUR_TURN':
      return 'あなたの段より前の段が、まだ承認していません。'
    case 'ALREADY_DECIDED':
      return 'あなたの段は、すでに判断しました。'
  }
}

const NOTICE_KIND_LABEL: Record<string, string> = {
  CONSULTATION_REQUESTED: '合議の依頼',
  APPROVAL_REQUESTED: '承認の依頼',
  SENT_BACK: '差し戻し',
  REJECTED: '否決',
  REPORTED: '報告',
  INVITED: '参加の呼びかけ',
  OTHER: 'お知らせ',
}

export function noticeKindLabel(kind: string): string {
  return NOTICE_KIND_LABEL[kind] ?? kind
}

/** UC-031 A5: the approval request a notice is about, from its subject reference (approval-request:{id}). */
export function approvalRequestIdOf(subjectRef: string | null): number | undefined {
  const match = subjectRef === null ? null : /^approval-request:(\d+)$/.exec(subjectRef)
  return match ? Number(match[1]) : undefined
}

const VALUE_LABEL: Record<string, string> = {
  amount: '金額',
  currency: '通貨',
  start_date: '引き出せる期間の開始',
  end_date: '引き出せる期間の終了',
  shares: '持分',
  requested_amount: '依頼額',
  answer: '回答',
  contribution_amount: '拠出額',
}

/**
 * A route attribute or request condition, labelled for people. The workflow does not interpret them (NFR-010);
 * the labels cover the values the facility and loan modules send, and any other value is shown as it is.
 */
export function requestValueLabel(name: string, value: number | string): { label: string; text: string } {
  const label = VALUE_LABEL[name] ?? name
  if (name === 'amount' && typeof value === 'number') return { label, text: formatYen(value) }
  if ((name === 'requested_amount' || name === 'contribution_amount') && typeof value === 'string' && /^\d+$/.test(value)) {
    return { label, text: formatYen(Number(value)) }
  }
  if (name === 'answer' && typeof value === 'string') return { label, text: answerLabel(value) }
  if ((name === 'start_date' || name === 'end_date') && typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return { label, text: formatDate(value) }
  }
  if (name === 'shares' && typeof value === 'string' && /^(\d+=\d+;?)+$/.test(value)) {
    const shares = value.split(';').filter(Boolean).map((pair) => {
      const [org, amount] = pair.split('=')
      return `組織 ${org}: ${formatYen(Number(amount))}`
    })
    return { label, text: shares.join(' / ') }
  }
  return { label, text: String(value) }
}
