import { Link } from '@tanstack/react-router'
import { useId, useState, type FormEvent } from 'react'
import { ApiError, type ContributionAnswerRequest, type ContributionRequestView } from '../api/client'
import { repaymentCycleLabel, repaymentMethodLabel } from '../lib/drawdownForm'
import { ANSWER_CHOICES, EMPTY_ANSWER, answerLabel, blockedMessage, toAnswerRequest, type AnswerForm } from '../lib/contribution'
import { formatDate, formatPercent, formatYen } from '../lib/format'

/**
 * UC-017 steps 2 to 4 with A1 to A3: the drawdown, the amount requested of the user's organization and
 * its contribution room; why the request cannot be answered now (A1); otherwise the answer and the amount,
 * which the backend checks (A2, A3) before the request for approval is drafted (step 5).
 */
export function ContributionRequestDetail({
  view,
  proposing,
  error,
  onPropose,
  onReload,
}: {
  view: ContributionRequestView
  proposing: boolean
  error: unknown
  onPropose: (request: ContributionAnswerRequest) => void
  onReload: () => void
}) {
  return (
    <div className="stack">
      <Terms view={view} />
      {view.blockedReason === null ? (
        <Answer view={view} proposing={proposing} error={error} onPropose={onPropose} onReload={onReload} />
      ) : (
        <Blocked view={view} />
      )}
    </div>
  )
}

/** Step 2. */
function Terms({ view }: { view: ContributionRequestView }) {
  return (
    <section className="outline-card stack" aria-label="拠出の依頼">
      <div className="grid-4">
        <Stat label="ドローダウンの額" value={formatYen(view.amount)} />
        <Stat label="自社への拠出の依頼額" value={formatYen(view.requestedAmount)} />
        <Stat label="自社の拠出の余地" value={formatYen(view.contributionRoom)} />
      </div>
      <p style={{ margin: 0 }}>
        実行日 {formatDate(view.drawdownDate)} ・ 使途 {view.purpose}
      </p>
      <p style={{ margin: 0 }}>
        年利 <span className="numeric">{formatPercent(view.annualInterestRate)}</span> ・ 返済期間{' '}
        <span className="numeric">{view.termMonths}</span> か月 ・ {repaymentMethodLabel(view.repaymentMethod)} ・
        返済サイクル {repaymentCycleLabel(view.repaymentCycle)}
      </p>
      <p className="muted" style={{ margin: 0 }}>
        自社の回答: {answerLabel(view.answer)}
        {view.answeredAmount !== null && (
          <>
            {' '}
            ・ 拠出額 <span className="numeric">{formatYen(view.answeredAmount)}</span>
          </>
        )}
      </p>
    </section>
  )
}

/** A1, and step 6 for an answer in approval. */
function Blocked({ view }: { view: ContributionRequestView }) {
  const reason = view.blockedReason
  if (reason === null) return null
  return (
    <div className="outline-card stack" role="status">
      <p className="title-md" style={{ margin: 0 }}>
        {blockedMessage(reason)}
      </p>
      {reason === 'APPROVAL_IN_PROGRESS' && view.approvalRequestId !== null && (
        <div className="row">
          <Link
            to="/approvals/$requestId"
            params={{ requestId: view.approvalRequestId }}
            className="button button-secondary"
          >
            回答の稟議 #{view.approvalRequestId} を開く
          </Link>
        </div>
      )}
    </div>
  )
}

/** Steps 3, 4 (A2, A3). */
function Answer({
  view,
  proposing,
  error,
  onPropose,
  onReload,
}: {
  view: ContributionRequestView
  proposing: boolean
  error: unknown
  onPropose: (request: ContributionAnswerRequest) => void
  onReload: () => void
}) {
  const headingId = useId()
  const [form, setForm] = useState<AnswerForm>(EMPTY_ANSWER)
  const [localErrors, setLocalErrors] = useState<Record<string, string>>({})

  const apiError = error instanceof ApiError ? error : undefined
  const invalid = apiError?.type === '/problems/invalid-input'
  const conflict = apiError?.type === '/problems/concurrent-change'
  const errors: Record<string, string[]> = {}
  for (const e of invalid ? apiError.errors : []) (errors[e.field] ??= []).push(e.message)
  for (const [field, message] of Object.entries(localErrors)) errors[field] = [message]

  function submit(event: FormEvent) {
    event.preventDefault()
    const result = toAnswerRequest(view, form)
    if ('errors' in result) {
      setLocalErrors(result.errors)
      return
    }
    setLocalErrors({})
    onPropose(result.request)
  }

  return (
    <form className="feature-card stack" onSubmit={submit} noValidate aria-labelledby={headingId}>
      <h2 id={headingId} className="title-lg" style={{ margin: 0 }}>
        回答
      </h2>
      {conflict && (
        <div className="form-error stack" role="alert">
          <span>{apiError.detail}</span>
          <div className="row">
            <button type="button" className="button button-secondary" onClick={onReload}>
              依頼を開き直す
            </button>
          </div>
        </div>
      )}
      {apiError && !invalid && !conflict && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {apiError.detail}
        </p>
      )}
      {error !== null && error !== undefined && !apiError && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {error instanceof Error ? error.message : String(error)}
        </p>
      )}

      <fieldset className="field" style={{ border: 0, padding: 0, margin: 0 }} {...describedBy('contribution-answer', errors.answer)}>
        <legend className="field-label">回答</legend>
        <div className="row">
          {ANSWER_CHOICES.map((choice) => (
            <label key={choice.value} className="row body-sm">
              <input
                type="radio"
                name="contribution-answer"
                value={choice.value}
                checked={form.answer === choice.value}
                onChange={() => setForm((f) => ({ ...f, answer: choice.value }))}
              />
              {choice.label}
            </label>
          ))}
        </div>
        <Messages id="contribution-answer-error" messages={errors.answer} />
      </fieldset>
      <div className="field">
        <label className="field-label" htmlFor="contribution-amount">
          拠出額(円)
        </label>
        <input
          id="contribution-amount"
          className="text-input numeric"
          inputMode="numeric"
          value={form.amount}
          {...describedBy('contribution-amount', errors.amount)}
          onChange={(event) => setForm((f) => ({ ...f, amount: event.target.value }))}
        />
        <Messages id="contribution-amount-error" messages={errors.amount} />
      </div>

      <div className="row">
        <span className="spacer" />
        <button type="submit" className="button button-primary" disabled={proposing}>
          {proposing ? '確かめています…' : '回答の稟議を起案する'}
        </button>
      </div>
    </form>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  const id = useId()
  return (
    <div className="stat-tile" role="group" aria-labelledby={id}>
      <span id={id} className="caption-uppercase muted">
        {label}
      </span>
      <p className="display-sm numeric stat-value" style={{ margin: 0 }}>
        {value}
      </p>
    </div>
  )
}

/** An input with messages to correct is invalid and described by them. */
function describedBy(id: string, messages: string[] | undefined) {
  return messages && messages.length > 0 ? { 'aria-invalid': true, 'aria-describedby': `${id}-error` } : {}
}

function Messages({ id, messages }: { id: string; messages: string[] | undefined }) {
  if (!messages || messages.length === 0) return null
  return (
    <span id={id} className="field-error">
      {messages.map((message) => (
        <span key={message} style={{ display: 'block' }}>
          {message}
        </span>
      ))}
    </span>
  )
}
