import type {
  ContributionAnswer,
  ContributionAnswerRequest,
  ContributionBlockedReason,
  ContributionRequestView,
} from '../api/client'
import { parseAmount } from './formationForm'

/** UC-017 step 3: the answers a participant chooses from, as the backend names them. */
export const ANSWER_CHOICES = [
  { value: 'ACCEPTED', label: '応諾' },
  { value: 'DECLINED', label: '辞退' },
  { value: 'INCREASED', label: '増額' },
] as const

const ANSWER_LABEL: Record<ContributionAnswer, string> = {
  PENDING: '未回答',
  ACCEPTED: '応諾',
  DECLINED: '辞退',
  INCREASED: '増額',
}

export function answerLabel(answer: string): string {
  return ANSWER_LABEL[answer as ContributionAnswer] ?? answer
}

/** UC-017 A1 (step 6 for an answer in approval): why the request cannot be answered now. */
export function blockedMessage(reason: ContributionBlockedReason): string {
  switch (reason) {
    case 'DRAWDOWN_CANCELLED':
      return 'ドローダウンが取り消されたため、拠出を回答できません。'
    case 'DRAWDOWN_EXECUTED':
      return 'ドローダウンが実行されたため、拠出を回答できません。'
    case 'ANSWER_CONFIRMED':
      return '自社の回答は確定しています。確定した回答は変えられません。'
    case 'APPROVAL_IN_PROGRESS':
      return '自社の回答は稟議にかかっています。稟議の承認を待つ未回答のままです。'
  }
}

/** The short state of a request in the list (step 1). */
export function stateLabel(reason: ContributionBlockedReason | null): string {
  switch (reason) {
    case null:
      return '回答できます'
    case 'DRAWDOWN_CANCELLED':
      return '取り消し済み'
    case 'DRAWDOWN_EXECUTED':
      return '実行済み'
    case 'ANSWER_CONFIRMED':
      return '回答は確定'
    case 'APPROVAL_IN_PROGRESS':
      return '稟議中'
  }
}

/**
 * What the participant types in step 3. The amount stays text until it is sent,
 * so a half-typed number is never rounded or lost.
 */
export type AnswerForm = { answer: string; amount: string }

export const EMPTY_ANSWER: AnswerForm = { answer: '', amount: '' }

/**
 * Builds the request of step 4. Text that is not a number is caught here, before it is sent;
 * every business rule (BR-001, BR-002) stays with the backend, which reports the fields to correct.
 */
export function toAnswerRequest(
  view: Pick<ContributionRequestView, 'requestRevision'>,
  form: AnswerForm,
): { request: ContributionAnswerRequest } | { errors: Record<string, string> } {
  const amount = parseAmount(form.amount)
  if (amount === undefined) return { errors: { amount: '数値で入力してください。' } }
  return {
    request: {
      requestRevision: view.requestRevision,
      answer: form.answer === '' ? null : form.answer,
      amount,
    },
  }
}

/** UC-031 A5: the drawdown a notice is about (UC-016, UC-017), from its subject reference (drawdown:{id}). */
export function drawdownIdOf(subjectRef: string | null): number | undefined {
  const match = subjectRef === null ? null : /^drawdown:(\d+)$/.exec(subjectRef)
  return match ? Number(match[1]) : undefined
}
