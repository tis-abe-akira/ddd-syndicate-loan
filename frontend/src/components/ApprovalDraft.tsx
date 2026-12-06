import { useState, type FormEvent, type ReactNode } from 'react'
import { ApiError } from '../api/client'
import { initialDraft, keptSteps, stepLabel, type ApprovalDraftForm, type RouteProposal } from '../lib/approvalDraft'
import { fieldErrors } from '../lib/formationForm'

/** UC-024 A5: the fields of the drafted route itself (title, steps, steps[i]). */
const isRouteField = (field: string) => field === 'title' || field === 'steps' || /^steps\[\d+\]$/.test(field)

/**
 * UC-024 steps 4 to 6, the same for every business use case that drafts a request (UC-015, UC-017):
 * the drafter reviews the proposed route, picks a user for every empty step, edits the title and body,
 * and submits. What the request is about is built by the business module and only described here (note);
 * the business use case turns the drafted form into its own request (toApprovalRequest, draftedRoute).
 */
export function ApprovalDraft({
  heading,
  note,
  proposal,
  submitting,
  error,
  onSubmit,
  onCancel,
}: {
  heading: string
  note: ReactNode
  proposal: RouteProposal
  submitting: boolean
  error: unknown
  onSubmit: (form: ApprovalDraftForm) => void
  onCancel: () => void
}) {
  const [form, setForm] = useState<ApprovalDraftForm>(() => initialDraft(proposal))

  const apiError = error instanceof ApiError ? error : undefined
  const invalid = apiError?.type === '/problems/invalid-input'
  const errors = invalid ? fieldErrors(apiError.errors) : {}
  const otherErrors = invalid ? apiError.errors.filter((e) => !isRouteField(e.field)) : []
  // The backend numbers the sent steps; map them back onto the rows still shown.
  const kept = keptSteps(form)
  const errorOf = (row: ApprovalDraftForm['steps'][number]) => errors[`steps[${kept.indexOf(row)}]`]

  function submit(event: FormEvent) {
    event.preventDefault()
    onSubmit(form)
  }

  const update = (index: number, change: Partial<ApprovalDraftForm['steps'][number]>) =>
    setForm((f) => ({ ...f, steps: f.steps.map((s, i) => (i === index ? { ...s, ...change } : s)) }))

  return (
    <form className="outline-card stack" onSubmit={submit} noValidate>
      <h2 className="title-lg" style={{ margin: 0 }}>
        {heading}
      </h2>
      <div className="muted">{note}</div>
      {apiError && !invalid && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {apiError.detail}
        </p>
      )}
      {otherErrors.length > 0 && (
        // The business module checks its content again on submit; what to correct there is not on this form.
        <div className="form-error stack" role="alert">
          {otherErrors.map((e) => (
            <span key={`${e.field}-${e.message}`}>{e.message}</span>
          ))}
        </div>
      )}
      {errors.steps && <p className="field-error">{errors.steps}</p>}

      <div className="field">
        <label className="field-label" htmlFor="approval-title">
          件名
        </label>
        <input
          id="approval-title"
          className="text-input"
          value={form.title}
          aria-invalid={errors.title ? true : undefined}
          onChange={(event) => setForm((f) => ({ ...f, title: event.target.value }))}
        />
        {errors.title && <span className="field-error">{errors.title}</span>}
      </div>
      <div className="field">
        <label className="field-label" htmlFor="approval-body">
          本文
        </label>
        <textarea
          id="approval-body"
          className="text-input approval-body"
          value={form.body}
          onChange={(event) => setForm((f) => ({ ...f, body: event.target.value }))}
        />
      </div>

      <div className="table-scroll">
        <table className="table">
          <thead>
            <tr>
              <th>段</th>
              <th>利用者</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {form.steps.map((row, index) =>
              row.removed ? null : (
                <tr key={index}>
                  <td>
                    <label htmlFor={`approval-step-${index}`}>{stepLabel(row.step)}</label>
                  </td>
                  <td>
                    <select
                      id={`approval-step-${index}`}
                      className="text-input"
                      value={row.userId ?? ''}
                      aria-invalid={errorOf(row) ? true : undefined}
                      onChange={(event) =>
                        update(index, { userId: event.target.value === '' ? null : Number(event.target.value) })
                      }
                    >
                      <option value="">選んでください</option>
                      {row.step.candidates.map((c) => (
                        <option key={c.userId} value={c.userId}>
                          {c.name}
                          {c.positionName ? `(${c.positionName})` : ''}
                        </option>
                      ))}
                    </select>
                    {errorOf(row) && <span className="field-error">{errorOf(row)}</span>}
                  </td>
                  <td>
                    {row.step.kind !== 'MAIN' && (
                      <button type="button" className="button button-text" onClick={() => update(index, { removed: true })}>
                        外す
                      </button>
                    )}
                  </td>
                </tr>
              ),
            )}
          </tbody>
        </table>
      </div>

      <div className="row">
        <button type="button" className="button button-secondary" onClick={onCancel}>
          起案をやめる
        </button>
        <span className="spacer" />
        <button type="submit" className="button button-primary" disabled={submitting}>
          {submitting ? '申請しています…' : '稟議を申請する'}
        </button>
      </div>
    </form>
  )
}
