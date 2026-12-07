import type { DrawdownExecutionView, RespecificationRequest } from '../api/client'
import type { FieldMessages } from './drawdownForm'
import { parseAmount } from './formationForm'
import { formatDate, formatYen } from './format'

/**
 * UC-018 step 4 (A1, A2, A4, A5) and the states after it: why the drawdown cannot be executed now,
 * with what the actor needs to see (the participants not confirmed, the amount short or over, the drawdown date).
 * Null when it can be executed. The backend decides; this only words its answer.
 */
export function executionBlockedMessage(view: DrawdownExecutionView): string | null {
  switch (view.blockedReason) {
    case null:
      return null
    case 'DRAWDOWN_EXECUTED':
      return 'ドローダウンは実行済みです。'
    case 'DRAWDOWN_CANCELLED':
      return 'ドローダウンは取り消し済みです。実行も、依頼額の指定し直しもできません。'
    case 'PAST_DRAWDOWN_DATE':
      return `実行日(${formatDate(view.drawdownDate)})を過ぎたため、実行できません。取り消すだけです。`
    case 'UNCONFIRMED_ANSWERS':
      return `拠出の回答が確定していない参加金融機関があります: ${view.contributions
        .filter((contribution) => contribution.answer === 'PENDING')
        .map((contribution) => contribution.organizationName)
        .join('、')}`
    case 'AMOUNT_MISMATCH': {
      const difference = view.difference ?? 0
      return difference < 0
        ? `確定した拠出額の合計が、引き出す額に ${formatYen(-difference)} 足りません。依頼額を指定し直すか、ドローダウンを取り消してください。`
        : `確定した拠出額の合計が、引き出す額を ${formatYen(difference)} 超えています。依頼額を指定し直すか、ドローダウンを取り消してください。`
    }
    case 'BEFORE_DRAWDOWN_DATE':
      return `実行日(${formatDate(view.drawdownDate)})より前のため、まだ実行できません。実行日の当日に実行できます。`
  }
}

/**
 * What the lead types in A2 step 2: each participant's requested amount, as text until it is sent,
 * so a half-typed number is never rounded or lost. Starts from the amounts requested now.
 */
export type RespecifyForm = Record<number, string>

export function respecifyFormOf(view: Pick<DrawdownExecutionView, 'contributions'>): RespecifyForm {
  return Object.fromEntries(view.contributions.map((c) => [c.organizationId, String(c.requestedAmount)]))
}

/**
 * Builds the request of A2 step 3. Text that is not a number is caught here, before it is sent;
 * BR-011 (each room, the total) stays with the backend, which reports the fields to correct.
 */
export function toRespecification(
  view: Pick<DrawdownExecutionView, 'version' | 'contributions'>,
  form: RespecifyForm,
): { request: RespecificationRequest } | { errors: FieldMessages } {
  const errors: FieldMessages = {}
  const contributions = view.contributions.map((contribution) => {
    const amount = parseAmount(form[contribution.organizationId] ?? '')
    if (amount === undefined) errors[`contributions[${contribution.organizationId}]`] = ['数値で入力してください。']
    return { organizationId: contribution.organizationId, requestedAmount: amount ?? null }
  })
  if (Object.keys(errors).length > 0) return { errors }
  return { request: { version: view.version, contributions } }
}

/** UC-017 BR-003 / UC-018 Trigger: the drawdown a "the answers are complete" notice is about (drawdown-execution:{id}). */
export function drawdownExecutionIdOf(subjectRef: string | null): number | undefined {
  const match = subjectRef === null ? null : /^drawdown-execution:(\d+)$/.exec(subjectRef)
  return match ? Number(match[1]) : undefined
}

/** Step 8: a participant's part of the loan's principal balance, in percent with two decimals. */
export function shareRatio(amount: number, principalBalance: number): string {
  return principalBalance === 0 ? '—' : `${((amount / principalBalance) * 100).toFixed(2)}%`
}
