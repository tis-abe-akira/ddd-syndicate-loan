import { useState, type FormEvent } from 'react'
import { ApiError, type ApprovalView, type Decision, type DecisionRequest } from '../api/client'
import { DECISION_CHOICES, STATUS_LABEL, blockedReasonMessage } from '../lib/approval'
import { fieldErrors } from '../lib/formationForm'

/**
 * UC-025 稟議に合議する / UC-026 稟議を承認する, steps 3 to 8: approve, send back or reject with a comment.
 * The backend checks every rule; this panel shows its answer (A2, A5, A6).
 */
export function DecisionPanel({
  view,
  submitting,
  error,
  decided,
  onDecide,
  onReload,
}: {
  view: ApprovalView
  submitting: boolean
  error: unknown
  decided: ApprovalView | undefined
  onDecide: (request: DecisionRequest) => void
  onReload: () => void
}) {
  const [decision, setDecision] = useState<Decision | undefined>(undefined)
  const [comment, setComment] = useState('')

  if (decided) {
    return (
      <div className="dark-card stack" role="status">
        <span className="caption-uppercase">判断を記録しました</span>
        <p className="display-sm" style={{ margin: 0 }}>
          稟議は{STATUS_LABEL[decided.status]}です。
        </p>
      </div>
    )
  }
  if (view.blockedReason !== null) {
    // A2: the reportee, the drafter, a later step, or a step already decided.
    return view.blockedReason === 'NOT_ASSIGNED' ? null : (
      <div className="outline-card" role="status">
        <p className="muted" style={{ margin: 0 }}>
          {blockedReasonMessage(view.blockedReason)}
        </p>
      </div>
    )
  }

  const apiError = error instanceof ApiError ? error : undefined
  const invalid = apiError?.type === '/problems/invalid-input'
  const errors = invalid ? fieldErrors(apiError.errors) : {}
  const changed = apiError?.type === '/problems/concurrent-change'

  function submit(event: FormEvent) {
    event.preventDefault()
    if (decision) onDecide({ decision, comment: comment.trim() === '' ? null : comment, viewedVersion: view.version })
  }

  return (
    <form className="outline-card stack" onSubmit={submit} noValidate>
      <h2 className="title-lg" style={{ margin: 0 }}>
        {view.status === 'IN_CONSULTATION' ? '合議する' : '承認する'}
      </h2>
      {apiError && !invalid && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {apiError.detail}
        </p>
      )}
      {changed ? (
        <div className="row">
          <button type="button" className="button button-secondary" onClick={onReload}>
            開き直す
          </button>
        </div>
      ) : (
        <>
          <fieldset className="field" style={{ border: 0, padding: 0, margin: 0 }}>
            <legend className="field-label">判断</legend>
            <div className="row">
              {DECISION_CHOICES.map((choice) => (
                <label key={choice.value} className="row body-sm">
                  <input
                    type="radio"
                    name="decision"
                    value={choice.value}
                    checked={decision === choice.value}
                    onChange={() => setDecision(choice.value)}
                  />
                  {choice.label}
                </label>
              ))}
            </div>
          </fieldset>
          <div className="field">
            <label className="field-label" htmlFor="decision-comment">
              コメント(差し戻しと否決では必須)
            </label>
            <textarea
              id="decision-comment"
              className="text-input approval-body"
              value={comment}
              aria-invalid={errors.comment ? true : undefined}
              onChange={(event) => setComment(event.target.value)}
            />
            {errors.comment && <span className="field-error">{errors.comment}</span>}
          </div>
          <div className="row">
            <span className="spacer" />
            <button type="submit" className="button button-primary" disabled={submitting || decision === undefined}>
              {submitting ? '記録しています…' : '判断を確定する'}
            </button>
          </div>
        </>
      )}
    </form>
  )
}
