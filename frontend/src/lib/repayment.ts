import type { LoanStatus, RepaymentDistribution, RepaymentRecordingView, RepaymentRequest } from '../api/client'
import type { FieldMessages } from './drawdownForm'
import { parseAmount } from './formationForm'

const LOAN_STATUS_LABEL: Record<LoanStatus, string> = {
  DRAFT: 'DRAFT',
  ACTIVE: '返済中',
  OVERDUE: '遅延中',
  COMPLETED: '完済済み',
}

/** UC-019 BR-006: the loan's status in the actor's terms. */
export function loanStatusLabel(status: LoanStatus): string {
  return LOAN_STATUS_LABEL[status]
}

/**
 * What the lead types in step 3: the row chosen, the date received and the amount, as text until it is sent, so a
 * half-typed number is never rounded or lost. The date starts at the business date the backend says is today.
 */
export type RepaymentForm = { scheduleItemId: number | null; receivedOn: string; amount: string }

export function repaymentFormOf(view: Pick<RepaymentRecordingView, 'today'>): RepaymentForm {
  return { scheduleItemId: null, receivedOn: view.today, amount: '' }
}

/**
 * Builds the request of step 4. Text that is not a number is caught here, before it is sent; every business rule
 * (BR-001 to BR-003, BR-008) stays with the backend, which reports the fields to correct or the rule.
 */
export function toRepaymentRequest(
  view: Pick<RepaymentRecordingView, 'loanVersion'>,
  form: RepaymentForm,
): { request: RepaymentRequest } | { errors: FieldMessages } {
  const amount = parseAmount(form.amount)
  if (amount === undefined) return { errors: { amount: ['数値で入力してください。'] } }
  return {
    request: {
      loanVersion: view.loanVersion,
      scheduleItemId: form.scheduleItemId,
      receivedOn: form.receivedOn === '' ? null : form.receivedOn,
      amount,
    },
  }
}

/** Step 9: the totals of the distributions, which are the row's principal and interest to the yen (NFR-001). */
export function distributionTotals(distributions: RepaymentDistribution[]): { principal: number; interest: number } {
  return distributions.reduce(
    (total, d) => ({ principal: total.principal + d.principal, interest: total.interest + d.interest }),
    { principal: 0, interest: 0 },
  )
}
