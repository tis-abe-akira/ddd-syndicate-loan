import { ApiError, type ContributionExcess, type DrawdownRequest, type DrawdownRequestView, type FieldError } from '../api/client'
import { parseAmount } from './formationForm'

/** UC-016 BR-008: the repayment methods, as the backend names them. */
export const REPAYMENT_METHODS = [
  { value: 'EQUAL_INSTALLMENT', label: '元利均等返済' },
  { value: 'BULLET_PAYMENT', label: 'バレット返済' },
] as const

const REPAYMENT_CYCLE_LABEL: Record<string, string> = { MONTHLY: '毎月' }

export function repaymentMethodLabel(value: string): string {
  return REPAYMENT_METHODS.find((method) => method.value === value)?.label ?? value
}

export function repaymentCycleLabel(value: string): string {
  return REPAYMENT_CYCLE_LABEL[value] ?? value
}

/**
 * What the lead bank's user types in UC-016 steps 3 and 6. Numbers stay text until they are sent,
 * so a half-typed number is never rounded or lost.
 */
export type DrawdownForm = {
  amount: string
  purpose: string
  drawdownDate: string
  termMonths: string
  repaymentMethod: string
  annualInterestRate: string
}

export const EMPTY_FORM: DrawdownForm = {
  amount: '',
  purpose: '',
  drawdownDate: '',
  termMonths: '',
  repaymentMethod: '',
  annualInterestRate: '',
}

/**
 * A6: the backend's answer that an apportioned amount exceeds a participant's contribution room,
 * and the amounts the lead specifies instead, by participant.
 */
export type Specification = { detail: string; excesses: ContributionExcess[]; amounts: Record<number, string> }

/** Field name -> messages, keyed as the backend names fields (amount, contributions[4002], ...). */
export type FieldMessages = Record<string, string[]>

export const contributionField = (organizationId: number) => `contributions[${organizationId}]`

/** A6 step 1: the answer that starts the specification, with an empty amount for every participant. */
export function specificationOf(error: unknown, view: DrawdownRequestView): Specification | null {
  if (!(error instanceof ApiError) || error.type !== '/problems/contribution-room-exceeded') return null
  return {
    detail: error.detail ?? '',
    excesses: error.excesses,
    amounts: Object.fromEntries(view.participants.map((p) => [p.organizationId, ''])),
  }
}

const DECIMAL = /^-?\d+(\.\d+)?$/
const INTEGER = /^-?\d+$/

/** A typed number: null when empty, a number when it reads as one, undefined when it does not. */
function parse(text: string, pattern: RegExp): number | null | undefined {
  const trimmed = text.trim()
  if (trimmed === '') return null
  return pattern.test(trimmed) ? Number(trimmed) : undefined
}

/**
 * Builds the request of step 7. Text that is not a number is caught here, before it is sent; every
 * business rule (A3 to A6) stays with the backend, which reports the fields to correct.
 * With a specification (A6 step 2), it sends the amount the lead specified for every participant.
 */
export function toRequest(
  view: DrawdownRequestView,
  form: DrawdownForm,
  specification: Specification | null,
): { request: DrawdownRequest } | { errors: FieldMessages } {
  const errors: FieldMessages = {}
  const amount = parseAmount(form.amount)
  if (amount === undefined) errors.amount = ['数値で入力してください。']
  // The API takes whole months; a fraction is stopped here rather than cut off on the way.
  const termMonths = parse(form.termMonths, INTEGER)
  if (termMonths === undefined) errors.termMonths = ['整数で入力してください。']
  const annualInterestRate = parse(form.annualInterestRate, DECIMAL)
  if (annualInterestRate === undefined) errors.annualInterestRate = ['数値で入力してください。']
  const contributions = specification
    ? view.participants.map((participant) => {
        const specified = parseAmount(specification.amounts[participant.organizationId] ?? '')
        if (specified === undefined) errors[contributionField(participant.organizationId)] = ['数値で入力してください。']
        return { organizationId: participant.organizationId, amount: specified ?? null }
      })
    : null
  if (Object.keys(errors).length > 0) return { errors }
  return {
    request: {
      amount: amount ?? null,
      purpose: form.purpose === '' ? null : form.purpose,
      drawdownDate: form.drawdownDate === '' ? null : form.drawdownDate,
      termMonths: termMonths ?? null,
      repaymentMethod: form.repaymentMethod === '' ? null : form.repaymentMethod,
      annualInterestRate: annualInterestRate ?? null,
      contributions,
    },
  }
}

/** Every message for a field, so a date that breaks two conditions (A4) shows both. */
export function fieldMessages(errors: FieldError[]): FieldMessages {
  const messages: FieldMessages = {}
  for (const error of errors) (messages[error.field] ??= []).push(error.message)
  return messages
}

/** A6: the total of the specified amounts; null while some amount does not read as a number. */
export function specifiedTotal(specification: Specification): number | null {
  const amounts = Object.values(specification.amounts).map(parseAmount)
  if (amounts.some((a) => a === undefined)) return null
  return amounts.reduce<number>((sum, a) => sum + (a ?? 0), 0)
}
