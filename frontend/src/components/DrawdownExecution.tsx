import { Link } from '@tanstack/react-router'
import { useId, useState, type FormEvent } from 'react'
import {
  ApiError,
  type DrawdownCancellationRequest,
  type DrawdownExecutionRequest,
  type DrawdownExecutionView,
  type RespecificationRequest,
} from '../api/client'
import { answerLabel } from '../lib/contribution'
import { contributionField, fieldMessages, repaymentCycleLabel, repaymentMethodLabel, type FieldMessages } from '../lib/drawdownForm'
import { executionBlockedMessage, respecifyFormOf, toRespecification, type RespecifyForm } from '../lib/drawdownExecution'
import { formatDate, formatDateTime, formatPercent, formatYen } from '../lib/format'
import { LoanSharePie } from './LoanSharePie'
import { RepaymentScheduleTable } from './RepaymentScheduleTable'

/**
 * What this visit did last: shown once, above the drawdown as it now stands. UNCHANGED: the amounts specified again
 * were the amounts requested now, so nothing changed (BR-011).
 */
export type ExecutionOutcome = 'EXECUTED' | 'CANCELLED' | 'RESPECIFIED' | 'UNCHANGED'

/**
 * UC-018 ドローダウンを実行する: each participant's confirmed contribution and their total (step 2), executing
 * (steps 3 to 7) and the loan's share pie and repayment schedule afterwards (step 8), specifying the requested amounts
 * again (A1, A2), cancelling (A3, A5, A6, A10), and why the drawdown cannot be executed now (A1, A4, A5, A9, A10).
 * Every business rule is the backend's; this component only shows its answer. Leaving without confirming changes
 * nothing (A8).
 */
export function DrawdownExecution({
  view,
  busy,
  error,
  outcome,
  onExecute,
  onCancel,
  onRespecify,
  onReload,
}: {
  view: DrawdownExecutionView
  busy: boolean
  error: unknown
  outcome: ExecutionOutcome | undefined
  onExecute: (request: DrawdownExecutionRequest) => void
  onCancel: (request: DrawdownCancellationRequest) => void
  onRespecify: (request: RespecificationRequest) => void
  onReload: () => void
}) {
  const [confirmingCancel, setConfirmingCancel] = useState(false)
  const apiError = error instanceof ApiError ? error : undefined
  const invalid = apiError?.type === '/problems/invalid-input'
  const requested = view.status === 'REQUESTED'
  const blocked = executionBlockedMessage(view)

  return (
    <div className="stack">
      {outcome && <Outcome outcome={outcome} />}
      {apiError && !invalid && (
        // A7 (409 concurrent-change) starts again from step 2; a rule (409 business-rule) may also be the answer
        // to a drawdown that changed meanwhile, so both offer to read it again.
        <div className="form-error stack" role="alert">
          <span>{apiError.detail ?? `操作できませんでした(${apiError.status})。`}</span>
          {apiError.status === 409 && (
            <div className="row">
              <button type="button" className="button button-secondary" onClick={onReload}>
                最新の内容を読み直す
              </button>
            </div>
          )}
        </div>
      )}
      {error !== null && error !== undefined && !apiError && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {error instanceof Error ? error.message : String(error)}
        </p>
      )}

      <Terms view={view} />
      <Contributions view={view} />

      {blocked && view.status !== 'EXECUTED' && (
        <div className="outline-card" role="status">
          <p className="title-md" style={{ margin: 0 }}>
            {blocked}
          </p>
        </div>
      )}

      {requested && view.respecifiable && !confirmingCancel && (
        // A1 step 2, A2 (BR-011): the backend says when the amounts may be specified again.
        <Respecify
          key={view.version}
          view={view}
          busy={busy}
          errors={invalid ? fieldMessages(apiError.errors) : {}}
          onRespecify={onRespecify}
        />
      )}

      {requested && (
        <div className="row">
          {view.blockedReason === null && (
            // Step 3.
            <button
              type="button"
              className="button button-primary"
              disabled={busy}
              onClick={() => onExecute({ version: view.version, loanVersion: view.loanVersion })}
            >
              {busy ? '実行しています…' : '実行を確定する'}
            </button>
          )}
          {!confirmingCancel && (
            // A6 before executing; the only way left in A3, A5, A9 and A10.
            <button
              type="button"
              className="button button-secondary"
              disabled={busy}
              onClick={() => setConfirmingCancel(true)}
            >
              ドローダウンを取り消す
            </button>
          )}
          <span className="spacer" />
          {/* A8: closes the screen and changes nothing. */}
          <Link to="/facilities/$facilityId/drawdown" params={{ facilityId: view.facilityId }} className="button button-text">
            実行をやめる
          </Link>
        </div>
      )}

      {requested && confirmingCancel && (
        // A3, A5 step 2, A6, A10 step 2: the lead confirms the cancellation.
        <div className="outline-card stack" role="group" aria-label="取り消しの確定">
          <p style={{ margin: 0 }}>
            ドローダウンを取り消すと、元に戻せません。各参加金融機関にお知らせが届きます。
          </p>
          <div className="row">
            <button
              type="button"
              className="button button-primary"
              disabled={busy}
              onClick={() => onCancel({ version: view.version })}
            >
              {busy ? '取り消しています…' : '取り消しを確定する'}
            </button>
            <button type="button" className="button button-secondary" disabled={busy} onClick={() => setConfirmingCancel(false)}>
              取り消さない
            </button>
          </div>
        </div>
      )}

      {view.status === 'EXECUTED' && (
        // Step 8.
        <>
          <section className="outline-card stack" aria-label="ローンのシェアパイ">
            <div className="row">
              <h2 className="title-lg" style={{ margin: 0 }}>
                ローンのシェアパイ
              </h2>
              <span className="spacer" />
              {view.executedAt && (
                <span className="muted body-sm">
                  実行した日時 <span className="numeric">{formatDateTime(view.executedAt)}</span>
                </span>
              )}
            </div>
            <LoanSharePie shares={view.loanShares} principalBalance={view.principalBalance} />
          </section>
          <section className="outline-card stack" aria-label="返済予定表">
            <h2 className="title-lg" style={{ margin: 0 }}>
              返済予定表
            </h2>
            <RepaymentScheduleTable schedule={view.schedule} />
          </section>
        </>
      )}
    </div>
  )
}

function Outcome({ outcome }: { outcome: ExecutionOutcome }) {
  const message = {
    EXECUTED: 'ドローダウンを実行しました。借り手と各参加金融機関にお知らせを届けました。',
    CANCELLED: 'ドローダウンを取り消しました。各参加金融機関にお知らせを届けました。',
    RESPECIFIED:
      '拠出の依頼額を指定し直しました。依頼額を変えた参加金融機関の回答は未回答に戻り、拠出の依頼を届けました。',
    UNCHANGED: '依頼額を変えた参加金融機関がないため、何も変えていません。',
  }[outcome]
  return (
    <div className="dark-card" role="status">
      <p className="title-md" style={{ margin: 0 }}>
        {message}
      </p>
    </div>
  )
}

/** The drawdown being executed. */
function Terms({ view }: { view: DrawdownExecutionView }) {
  return (
    <section className="feature-card stack" aria-label="ドローダウンの条件">
      <span className="caption-uppercase muted">引き出す額</span>
      <p className="display-sm numeric" style={{ margin: 0 }}>
        {formatYen(view.amount)}
      </p>
      <p style={{ margin: 0 }}>
        実行日 {formatDate(view.drawdownDate)} ・ 使途 {view.purpose}
      </p>
      <p style={{ margin: 0 }}>
        年利 <span className="numeric">{formatPercent(view.annualInterestRate)}</span> ・ 返済期間{' '}
        <span className="numeric">{view.termMonths}</span> か月 ・ {repaymentMethodLabel(view.repaymentMethod)} ・ 返済サイクル{' '}
        {repaymentCycleLabel(view.repaymentCycle)}
      </p>
    </section>
  )
}

/** Step 2: each participant's confirmed contribution, and their total against the amount drawn. */
function Contributions({ view }: { view: DrawdownExecutionView }) {
  const headingId = useId()
  return (
    <section className="outline-card stack" aria-labelledby={headingId}>
      <h2 id={headingId} className="title-lg" style={{ margin: 0 }}>
        確定した拠出額
      </h2>
      <div className="table-scroll">
        <table className="table">
          <thead>
            <tr>
              <th>参加金融機関</th>
              <th className="num">拠出の依頼額</th>
              <th>回答</th>
              <th className="num">確定した拠出額</th>
            </tr>
          </thead>
          <tbody>
            {view.contributions.map((contribution) => (
              <tr key={contribution.organizationId}>
                <td>{contribution.organizationName}</td>
                <td className="num">{formatYen(contribution.requestedAmount)}</td>
                <td>
                  {answerLabel(contribution.answer)}
                  {contribution.approvalStalled && '(回答の稟議が否決か差し戻し)'}
                </td>
                <td className="num">
                  {contribution.confirmedAmount === null ? '—' : formatYen(contribution.confirmedAmount)}
                </td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <td colSpan={3}>確定した拠出額の合計(引き出す額 {formatYen(view.amount)})</td>
              <td className="num">{formatYen(view.confirmedTotal)}</td>
            </tr>
          </tfoot>
        </table>
      </div>
    </section>
  )
}

/** A1 step 2, A2 steps 1 to 3: the requested amounts specified again, each up to the participant's room (BR-011). */
function Respecify({
  view,
  busy,
  errors: answer,
  onRespecify,
}: {
  view: DrawdownExecutionView
  busy: boolean
  errors: FieldMessages
  onRespecify: (request: RespecificationRequest) => void
}) {
  const headingId = useId()
  const [form, setForm] = useState<RespecifyForm>(() => respecifyFormOf(view))
  const [localErrors, setLocalErrors] = useState<FieldMessages>({})
  const errors: FieldMessages = { ...answer, ...localErrors }

  function submit(event: FormEvent) {
    event.preventDefault()
    const result = toRespecification(view, form)
    if ('errors' in result) {
      setLocalErrors(result.errors)
      return
    }
    setLocalErrors({})
    onRespecify(result.request)
  }

  return (
    <form className="feature-card stack" onSubmit={submit} noValidate aria-labelledby={headingId}>
      <h2 id={headingId} className="title-lg" style={{ margin: 0 }}>
        拠出の依頼額の指定し直し
      </h2>
      <p className="muted" style={{ margin: 0 }}>
        依頼額を変えない参加金融機関は、確定した拠出額で数えます(回答が確定していなければ、今の依頼額で数えます)。
        今の依頼額と同じ額は、変えない扱いです。依頼額を変えた参加金融機関の回答は未回答に戻り、拠出の依頼が届きます。
      </p>
      {errors.contributions && (
        // A2 step 3: the amounts as a whole, e.g. a total that is not the amount drawn.
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {errors.contributions.join(' ')}
        </p>
      )}
      <div className="table-scroll">
        <table className="table">
          <thead>
            <tr>
              <th>参加金融機関</th>
              <th className="num">確定した拠出額</th>
              <th className="num">拠出の余地</th>
              <th>拠出の依頼額(円)</th>
            </tr>
          </thead>
          <tbody>
            {view.contributions.map((contribution) => {
              const id = `respecify-${contribution.organizationId}`
              const messages = errors[contributionField(contribution.organizationId)]
              return (
                <tr key={contribution.organizationId}>
                  <td>
                    <label htmlFor={id}>{contribution.organizationName}</label>
                  </td>
                  <td className="num">
                    {contribution.confirmedAmount === null ? '—' : formatYen(contribution.confirmedAmount)}
                  </td>
                  <td className="num">{formatYen(contribution.contributionRoom)}</td>
                  <td>
                    <input
                      id={id}
                      className="text-input numeric"
                      inputMode="numeric"
                      value={form[contribution.organizationId] ?? ''}
                      {...(messages ? { 'aria-invalid': true, 'aria-describedby': `${id}-error` } : {})}
                      onChange={(event) =>
                        setForm((f) => ({ ...f, [contribution.organizationId]: event.target.value }))
                      }
                    />
                    {messages && (
                      <span id={`${id}-error`} className="field-error">
                        {messages.join(' ')}
                      </span>
                    )}
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
      <div className="row">
        <span className="spacer" />
        <button type="submit" className="button button-primary" disabled={busy}>
          {busy ? '指定し直しています…' : '依頼額を指定し直す'}
        </button>
      </div>
    </form>
  )
}
