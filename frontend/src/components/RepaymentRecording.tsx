import { Link } from '@tanstack/react-router'
import { useId, useState, type FormEvent, type ReactNode } from 'react'
import { ApiError, type RecordedRepayment, type RepaymentRecordingView, type RepaymentRequest } from '../api/client'
import { fieldMessages, type FieldMessages } from '../lib/drawdownForm'
import { formatDate, formatDateTime, formatYen } from '../lib/format'
import { distributionTotals, loanStatusLabel, repaymentFormOf, toRepaymentRequest, type RepaymentForm } from '../lib/repayment'
import { LoanSharePie } from './LoanSharePie'

/**
 * UC-019 返済の入金を記録する: the oldest due, unpaid row of each drawdown (step 2, BR-008, A1) with the loan's share
 * pie, status and principal balance (step 2), the row, date received and amount the lead enters (step 3), confirming
 * (step 4), and each participant's principal and interest with the loan's share pie after the repayment (step 9).
 * Every business rule is the backend's; this component only shows its answer: the fields to correct (A3), a rule
 * (A2, A6, A7), a concurrent change (A4). Leaving without confirming discards the input (A5).
 */
export function RepaymentRecording({
  view,
  recorded,
  busy,
  error,
  onRecord,
  onReload,
}: {
  view: RepaymentRecordingView
  recorded: RecordedRepayment | undefined
  busy: boolean
  error: unknown
  onRecord: (request: RepaymentRequest) => void
  onReload: () => void
}) {
  const apiError = error instanceof ApiError ? error : undefined
  const invalid = apiError?.type === '/problems/invalid-input'

  return (
    <div className="stack">
      {recorded && <Recorded repayment={recorded} view={view} />}
      {apiError && !invalid && (
        // A4 (409 concurrent-change), A6 and A7 continue at step 2; a rule (409 business-rule) may also be the answer
        // to a loan that changed meanwhile, so both offer to read it again.
        <div className="form-error stack" role="alert">
          <span>{apiError.detail ?? `記録できませんでした(${apiError.status})。`}</span>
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

      {view.items.length === 0 ? (
        // A1.
        <div className="outline-card stack" role="status">
          <p className="title-md" style={{ margin: 0 }}>
            記録する行がありません。返済日が来ていて、入金を記録していない返済予定表の行はありません。
          </p>
          <div className="row">
            <BackLink view={view}>融資案件のファシリティに戻る</BackLink>
          </div>
        </div>
      ) : (
        <RecordForm view={view} busy={busy} errors={invalid ? fieldMessages(apiError.errors) : {}} onRecord={onRecord} />
      )}

      {view.loanStatus !== null && (
        <section className="outline-card stack" aria-label="ローンのシェアパイ">
          <div className="row">
            <h2 className="title-lg" style={{ margin: 0 }}>
              {recorded ? '入金後のローンのシェアパイ' : 'ローンのシェアパイ'}
            </h2>
            <span className="spacer" />
            <span className="muted body-sm">ローンの状態</span>
            <span className="badge-pill">{loanStatusLabel(view.loanStatus)}</span>
          </div>
          <LoanSharePie shares={view.loanShares} principalBalance={view.principalBalance} />
        </section>
      )}
    </div>
  )
}

/** A5: closes the screen and changes nothing. */
function BackLink({ view, children }: { view: RepaymentRecordingView; children: ReactNode }) {
  return (
    <Link to="/deals/$dealId/facility" params={{ dealId: view.dealId }} className="button button-text">
      {children}
    </Link>
  )
}

/** Step 9: the repayment recorded and each participant's principal and interest. */
function Recorded({ repayment, view }: { repayment: RecordedRepayment; view: RepaymentRecordingView }) {
  const headingId = useId()
  const totals = distributionTotals(repayment.distributions)
  return (
    <>
      <div className="dark-card stack" role="status">
        <p className="title-md" style={{ margin: 0 }}>
          ドローダウン #{repayment.drawdownId} 第 {repayment.installmentNo} 回(返済日 {formatDate(repayment.dueDate)})の入金{' '}
          {formatYen(repayment.principal + repayment.interest)} を記録しました。
          {view.loanStatus === 'COMPLETED' && 'ローンは完済済みになりました。'}
        </p>
        <p className="body-sm" style={{ margin: 0 }}>
          入金日 {formatDate(repayment.receivedOn)} ・ 記録した日時{' '}
          <span className="numeric">{formatDateTime(repayment.recordedAt)}</span>
        </p>
      </div>
      <section className="outline-card stack" aria-labelledby={headingId}>
        <h2 id={headingId} className="title-lg" style={{ margin: 0 }}>
          各参加金融機関への配分
        </h2>
        <div className="table-scroll">
          <table className="table">
            <thead>
              <tr>
                <th>参加金融機関</th>
                <th className="num">元本</th>
                <th className="num">利息</th>
              </tr>
            </thead>
            <tbody>
              {repayment.distributions.map((distribution) => (
                <tr key={distribution.organizationId}>
                  <td>{distribution.organizationName}</td>
                  <td className="num">{formatYen(distribution.principal)}</td>
                  <td className="num">{formatYen(distribution.interest)}</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <td>合計</td>
                <td className="num">{formatYen(totals.principal)}</td>
                <td className="num">{formatYen(totals.interest)}</td>
              </tr>
            </tfoot>
          </table>
        </div>
      </section>
    </>
  )
}

/** Steps 2 to 4: the rows to record, the row chosen, the date received and the amount. */
function RecordForm({
  view,
  busy,
  errors: answer,
  onRecord,
}: {
  view: RepaymentRecordingView
  busy: boolean
  errors: FieldMessages
  onRecord: (request: RepaymentRequest) => void
}) {
  const headingId = useId()
  const [form, setForm] = useState<RepaymentForm>(() => repaymentFormOf(view))
  const [localErrors, setLocalErrors] = useState<FieldMessages>({})
  const errors: FieldMessages = { ...answer, ...localErrors }

  function submit(event: FormEvent) {
    event.preventDefault()
    const result = toRepaymentRequest(view, form)
    if ('errors' in result) {
      setLocalErrors(result.errors)
      return
    }
    setLocalErrors({})
    onRecord(result.request)
  }

  return (
    <form className="feature-card stack" onSubmit={submit} noValidate aria-labelledby={headingId}>
      <h2 id={headingId} className="title-lg" style={{ margin: 0 }}>
        入金の記録
      </h2>
      <fieldset
        className="field"
        style={{ border: 0, padding: 0, margin: 0 }}
        {...describedBy('repayment-item', errors.scheduleItemId)}
      >
        <legend className="field-label">入金を記録する返済予定表の行(ドローダウンごとに、返済日の最も古い行)</legend>
        <div className="table-scroll">
          <table className="table">
            <thead>
              <tr>
                <th>選ぶ</th>
                <th>ドローダウン</th>
                <th>実行日</th>
                <th className="num">回</th>
                <th>返済日</th>
                <th className="num">元本</th>
                <th className="num">利息</th>
                <th className="num">返済額</th>
              </tr>
            </thead>
            <tbody>
              {view.items.map((item) => {
                const id = `repayment-item-${item.scheduleItemId}`
                return (
                  <tr key={item.scheduleItemId}>
                    <td>
                      <input
                        id={id}
                        type="radio"
                        name="repayment-item"
                        value={item.scheduleItemId}
                        checked={form.scheduleItemId === item.scheduleItemId}
                        aria-label={`ドローダウン #${item.drawdownId} 第 ${item.installmentNo} 回(返済日 ${formatDate(item.dueDate)})`}
                        onChange={() => setForm((f) => ({ ...f, scheduleItemId: item.scheduleItemId }))}
                      />
                    </td>
                    <td className="numeric">#{item.drawdownId}</td>
                    <td>{formatDate(item.drawdownDate)}</td>
                    <td className="num">{item.installmentNo}</td>
                    <td>{formatDate(item.dueDate)}</td>
                    <td className="num">{formatYen(item.principal)}</td>
                    <td className="num">{formatYen(item.interest)}</td>
                    <td className="num">{formatYen(item.payment)}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
        <Messages id="repayment-item-error" messages={errors.scheduleItemId} />
      </fieldset>
      <div className="field-row">
        <Field label="入金日" id="repayment-received-on" errors={errors.receivedOn}>
          <input
            id="repayment-received-on"
            type="date"
            className="text-input"
            value={form.receivedOn}
            {...describedBy('repayment-received-on', errors.receivedOn)}
            onChange={(event) => setForm((f) => ({ ...f, receivedOn: event.target.value }))}
          />
        </Field>
        <Field label="入金額(円)" id="repayment-amount" errors={errors.amount}>
          <input
            id="repayment-amount"
            className="text-input numeric"
            inputMode="numeric"
            value={form.amount}
            {...describedBy('repayment-amount', errors.amount)}
            onChange={(event) => setForm((f) => ({ ...f, amount: event.target.value }))}
          />
        </Field>
      </div>
      <p className="muted body-sm" style={{ margin: 0 }}>
        入金は返済予定表の行ごとに記録します。入金額は、選んだ行の返済額(元本と利息の合計)です。一部入金と超過の入金、
        返済日前の繰上返済は扱いません。元本と利息は、入金時点のローンのシェアパイで按分します。
      </p>
      <div className="row">
        <button type="submit" className="button button-primary" disabled={busy}>
          {busy ? '記録しています…' : '入金の記録を確定する'}
        </button>
        <span className="spacer" />
        <BackLink view={view}>記録をやめる</BackLink>
      </div>
    </form>
  )
}

function Field({ label, errors, id, children }: { label: string; errors?: string[]; id: string; children: ReactNode }) {
  return (
    <div className="field">
      <label className="field-label" htmlFor={id}>
        {label}
      </label>
      {children}
      <Messages id={`${id}-error`} messages={errors} />
    </div>
  )
}

/** An input with messages to correct is invalid and described by them. */
function describedBy(id: string, messages: string[] | undefined) {
  return messages && messages.length > 0 ? { 'aria-invalid': true, 'aria-describedby': `${id}-error` } : {}
}

/** Every message for a field, one per line: a date can break more than one condition (A3). */
function Messages({ id, messages }: { id?: string; messages: string[] | undefined }) {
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
