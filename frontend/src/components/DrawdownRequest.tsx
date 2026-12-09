import { Link } from '@tanstack/react-router'
import { useId, useState, type FormEvent, type ReactNode } from 'react'
import { ApiError, type BaseRate, type DrawdownRequest as DrawdownRequestBody, type DrawdownRequestView, type DrawdownResponse } from '../api/client'
import {
  EMPTY_FORM,
  REPAYMENT_METHODS,
  contributionField,
  fieldMessages,
  repaymentCycleLabel,
  specificationOf,
  specifiedTotal,
  toRequest,
  type DrawdownForm,
  type FieldMessages,
  type Specification,
} from '../lib/drawdownForm'
import { parseAmount } from '../lib/formationForm'
import { formatPercent, formatYen } from '../lib/format'
import { DrawdownSummary } from './DrawdownSummary'

/**
 * UC-016 ドローダウンを依頼する, steps 2 to 11: the available amount and each participant's room, the terms of
 * the drawdown, the base rate, and the amounts requested from each participant. Every business rule is the
 * backend's; this component only shows its answer (A1 to A6). Leaving it without confirming discards the input (A7).
 */
export function DrawdownRequest({
  view,
  baseRate,
  baseRateError,
  fetchingBaseRate,
  submitting,
  error,
  requested,
  onBaseRate,
  onSubmit,
  onReload,
}: {
  view: DrawdownRequestView
  baseRate: BaseRate | undefined
  baseRateError: unknown
  fetchingBaseRate: boolean
  submitting: boolean
  error: unknown
  requested: DrawdownResponse | undefined
  onBaseRate: () => void
  onSubmit: (request: DrawdownRequestBody) => void
  onReload: () => void
}) {
  const headingId = useId()
  const [form, setForm] = useState<DrawdownForm>(EMPTY_FORM)
  const [localErrors, setLocalErrors] = useState<FieldMessages>({})
  // A6: the answer that an apportioned amount exceeds a room starts the specification; it lasts until the amount changes.
  const [specification, setSpecification] = useState<Specification | null>(() => specificationOf(error, view))
  const [answer, setAnswer] = useState(error)
  if (error !== answer) {
    setAnswer(error)
    const next = specificationOf(error, view)
    if (next) setSpecification(next)
  }

  if (requested) {
    // Step 11.
    return (
      <div className="dark-card stack" role="status">
        <span className="caption-uppercase">ドローダウンを依頼しました</span>
        <DrawdownSummary drawdown={requested} />
      </div>
    )
  }
  if (view.blockedReason === 'FACILITY_NOT_FIXED') {
    return (
      <div className="outline-card" role="status">
        <p className="title-md" style={{ margin: 0 }}>
          ファシリティが確定していないため、ドローダウンを依頼できません。
        </p>
      </div>
    )
  }
  if (view.blockedReason === 'DRAWDOWN_REQUESTED') {
    // A2.
    return (
      <div className="outline-card stack" role="status">
        <p className="title-md" style={{ margin: 0 }}>
          依頼中のドローダウンがあります。それを実行するか取り消すまで、新しい依頼はできません。
        </p>
        {view.requestedDrawdown && (
          <>
            <DrawdownSummary drawdown={view.requestedDrawdown} />
            {/* UC-018 step 1: the lead executes or cancels the requested drawdown. */}
            <div className="row">
              <Link
                to="/drawdowns/$drawdownId/execution"
                params={{ drawdownId: view.requestedDrawdown.id }}
                className="button button-primary"
              >
                ドローダウンの実行を開く
              </Link>
            </div>
          </>
        )}
      </div>
    )
  }

  const apiError = error instanceof ApiError ? error : undefined
  const invalid = apiError?.type === '/problems/invalid-input'
  const errors: FieldMessages = { ...(invalid ? fieldMessages(apiError.errors) : {}), ...localErrors }
  const exceeded = apiError?.type === '/problems/contribution-room-exceeded'
  // A2 found at step 8, a facility no longer fixed, or another operation first: nothing was recorded.
  const conflict = apiError?.status === 409 && !exceeded

  function submit(event: FormEvent) {
    event.preventDefault()
    const result = toRequest(view, form, specification)
    if ('errors' in result) {
      setLocalErrors(result.errors)
      return
    }
    setLocalErrors({})
    onSubmit(result.request)
  }

  const set = (field: keyof DrawdownForm) => (value: string) => setForm((f) => ({ ...f, [field]: value }))

  return (
    <div className="stack">
      <Capacity view={view} />
      <form className="feature-card stack" onSubmit={submit} noValidate aria-labelledby={headingId}>
        <h2 id={headingId} className="title-lg" style={{ margin: 0 }}>
          依頼の内容
        </h2>
        {conflict && (
          <div className="form-error stack" role="alert">
            <span>{apiError.detail}</span>
            <div className="row">
              <button type="button" className="button button-secondary" onClick={onReload}>
                最新の内容を読み直す
              </button>
            </div>
          </div>
        )}
        {apiError && !invalid && !exceeded && !conflict && (
          <p className="form-error" role="alert" style={{ margin: 0 }}>
            {apiError.detail}
          </p>
        )}
        {error !== null && error !== undefined && !apiError && (
          <p className="form-error" role="alert" style={{ margin: 0 }}>
            {error instanceof Error ? error.message : String(error)}
          </p>
        )}

        <div className="field-row">
          <Field label="引き出す額(円)" id="drawdown-amount" errors={errors.amount}>
            <input
              id="drawdown-amount"
              className="text-input numeric"
              inputMode="numeric"
              value={form.amount}
              {...describedBy('drawdown-amount', errors.amount)}
              onChange={(event) => {
                set('amount')(event.target.value)
                // The excesses of A6 were for the amount sent; another amount is apportioned again (step 9).
                setSpecification(null)
              }}
            />
          </Field>
          <Field label="実行日" id="drawdown-date" errors={errors.drawdownDate}>
            <input
              id="drawdown-date"
              type="date"
              className="text-input"
              value={form.drawdownDate}
              {...describedBy('drawdown-date', errors.drawdownDate)}
              onChange={(event) => set('drawdownDate')(event.target.value)}
            />
          </Field>
          <Field label="返済期間(か月)" id="drawdown-term" errors={errors.termMonths}>
            <input
              id="drawdown-term"
              className="text-input numeric"
              inputMode="numeric"
              value={form.termMonths}
              {...describedBy('drawdown-term', errors.termMonths)}
              onChange={(event) => set('termMonths')(event.target.value)}
            />
          </Field>
        </div>
        <Field label="使途" id="drawdown-purpose" errors={errors.purpose}>
          <input
            id="drawdown-purpose"
            className="text-input"
            value={form.purpose}
            {...describedBy('drawdown-purpose', errors.purpose)}
            onChange={(event) => set('purpose')(event.target.value)}
          />
        </Field>
        <fieldset
          className="field"
          style={{ border: 0, padding: 0, margin: 0 }}
          {...describedBy('drawdown-method', errors.repaymentMethod)}
        >
          <legend className="field-label">返済方法</legend>
          <div className="row">
            {REPAYMENT_METHODS.map((method) => (
              <label key={method.value} className="row body-sm">
                <input
                  type="radio"
                  name="repayment-method"
                  value={method.value}
                  checked={form.repaymentMethod === method.value}
                  onChange={() => set('repaymentMethod')(method.value)}
                />
                {method.label}
              </label>
            ))}
            <span className="muted body-sm">返済サイクル {repaymentCycleLabel('MONTHLY')}</span>
          </div>
          <Messages id="drawdown-method-error" messages={errors.repaymentMethod} />
        </fieldset>

        <div className="field-row">
          <div className="field">
            <span className="field-label">基準金利(年利を決める参考)</span>
            <div className="row">
              <button type="button" className="button button-secondary" disabled={fetchingBaseRate} onClick={onBaseRate}>
                {fetchingBaseRate ? '求めています…' : '基準金利を求める'}
              </button>
              {baseRate && !fetchingBaseRate && (
                <span role="status">
                  基準金利 <strong className="numeric">{formatPercent(baseRate.rate)}</strong>
                </span>
              )}
            </div>
            {baseRateError !== null && baseRateError !== undefined && !fetchingBaseRate && (
              <span className="field-error" role="alert">
                {baseRateError instanceof ApiError && baseRateError.status === 503
                  ? `${baseRateError.detail ?? '基準金利を今は得られません。'} 年利を入力すれば、依頼は続けられます。`
                  : baseRateError instanceof Error
                    ? baseRateError.message
                    : String(baseRateError)}
              </span>
            )}
          </div>
          <Field label="年利(%)" id="drawdown-rate" errors={errors.annualInterestRate}>
            <input
              id="drawdown-rate"
              className="text-input numeric"
              inputMode="decimal"
              value={form.annualInterestRate}
              {...describedBy('drawdown-rate', errors.annualInterestRate)}
              onChange={(event) => set('annualInterestRate')(event.target.value)}
            />
          </Field>
        </div>

        {specification && (
          <Specify
            view={view}
            specification={specification}
            amount={form.amount}
            errors={errors}
            onChange={(organizationId, value) =>
              setSpecification((s) => s && { ...s, amounts: { ...s.amounts, [organizationId]: value } })
            }
          />
        )}

        <div className="row">
          <span className="spacer" />
          <button type="submit" className="button button-primary" disabled={submitting}>
            {submitting ? '確定しています…' : '依頼を確定する'}
          </button>
        </div>
      </form>
    </div>
  )
}

/** Step 2: what the facility can still lend, and how much each participant can still contribute. */
function Capacity({ view }: { view: DrawdownRequestView }) {
  return (
    <section className="outline-card stack" aria-label="利用可能額と拠出の余地">
      <div className="grid-4">
        <Stat label="利用可能額" value={formatYen(view.availableAmount)} />
        <Stat label="コミットメント額" value={formatYen(view.commitmentAmount)} />
      </div>
      <div className="table-scroll">
        <table className="table">
          <thead>
            <tr>
              <th>参加金融機関</th>
              <th className="num">ファシリティの持分</th>
              <th className="num">ローンの持分</th>
              <th className="num">拠出の余地</th>
            </tr>
          </thead>
          <tbody>
            {view.participants.map((participant) => (
              <tr key={participant.organizationId}>
                <td>{participant.organizationName}</td>
                <td className="num">{formatYen(participant.facilityShare)}</td>
                <td className="num">{formatYen(participant.loanShare)}</td>
                <td className="num">{formatYen(participant.contributionRoom)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}

/** A6 steps 1 and 2: the participants beyond their room and by how much, and the amount the lead asks of each. */
function Specify({
  view,
  specification,
  amount,
  errors,
  onChange,
}: {
  view: DrawdownRequestView
  specification: Specification
  amount: string
  errors: FieldMessages
  onChange: (organizationId: number, value: string) => void
}) {
  const headingId = useId()
  const total = specifiedTotal(specification)
  const drawn = parseAmount(amount)
  return (
    <section className="outline-card stack" aria-labelledby={headingId}>
      <h3 id={headingId} className="title-md" style={{ margin: 0 }}>
        拠出の依頼額の指定
      </h3>
      <p role="status" style={{ margin: 0 }}>
        {specification.detail}
      </p>
      {errors.contributions && (
        // A6 step 3: the specified amounts as a whole, e.g. a total that is not the amount drawn.
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {errors.contributions.join(' ')}
        </p>
      )}
      <div className="table-scroll">
        <table className="table">
          <thead>
            <tr>
              <th>参加金融機関</th>
              <th className="num">拠出の余地</th>
              <th className="num">按分した依頼額</th>
              <th className="num">余地を超える額</th>
              <th>拠出の依頼額(円)</th>
            </tr>
          </thead>
          <tbody>
            {view.participants.map((participant) => {
              const excess = specification.excesses.find((e) => e.organizationId === participant.organizationId)
              const field = contributionField(participant.organizationId)
              const id = `contribution-${participant.organizationId}`
              return (
                <tr key={participant.organizationId}>
                  <td>
                    <label htmlFor={id}>{participant.organizationName}</label>
                  </td>
                  <td className="num">{formatYen(participant.contributionRoom)}</td>
                  <td className="num">{excess ? formatYen(excess.requestedAmount) : '—'}</td>
                  <td className="num">{excess ? formatYen(excess.excessAmount) : '—'}</td>
                  <td>
                    <input
                      id={id}
                      className="text-input numeric"
                      inputMode="numeric"
                      value={specification.amounts[participant.organizationId] ?? ''}
                      {...describedBy(id, errors[field])}
                      onChange={(event) => onChange(participant.organizationId, event.target.value)}
                    />
                    <Messages id={`${id}-error`} messages={errors[field]} />
                  </td>
                </tr>
              )
            })}
          </tbody>
          <tfoot>
            <tr>
              <td colSpan={4}>
                指定した依頼額の合計(引き出す額 {drawn === null || drawn === undefined ? '—' : formatYen(drawn)})
              </td>
              <td className="numeric">{total === null ? '—' : formatYen(total)}</td>
            </tr>
          </tfoot>
        </table>
      </div>
    </section>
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

/** Every message for a field, one per line: a date can break more than one condition (A4). */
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
