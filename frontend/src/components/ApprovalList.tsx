import { Link } from '@tanstack/react-router'
import { useState } from 'react'
import type { ApprovalStatus, ApprovalSummary, AssignedApproval } from '../api/client'
import { STATUSES, STATUS_LABEL, subjectTypeLabel } from '../lib/approval'
import { formatDateTime } from '../lib/format'

/**
 * UC-025, UC-026 step 1: the requests waiting for this user's decision, and
 * UC-030 step 1, 2: the requests of the user's organization the user is involved in, newest submission first.
 */
export function ApprovalList({
  assigned,
  requests,
  status,
  onStatusChange,
}: {
  assigned: AssignedApproval[]
  requests: ApprovalSummary[]
  status: ApprovalStatus | undefined
  onStatusChange: (status: ApprovalStatus | undefined) => void
}) {
  // UC-030 BR-003: the subject types are the business's words, so the choices are the types of the listed requests.
  const [subjectType, setSubjectType] = useState('')
  const subjectTypes = [...new Set(requests.map((r) => r.subjectType))].sort()
  const shown = subjectType === '' ? requests : requests.filter((r) => r.subjectType === subjectType)
  return (
    <div className="stack">
      <section className="stack" aria-labelledby="assigned-heading">
        <h2 id="assigned-heading" className="title-lg" style={{ margin: 0 }}>
          あなたの判断を待っている稟議
        </h2>
        {assigned.length === 0 ? (
          <p className="muted" style={{ margin: 0 }}>
            判断を待っている稟議はありません。
          </p>
        ) : (
          <div className="table-scroll">
            <table className="table">
              <thead>
                <tr>
                  <th>件名</th>
                  <th>あなたの段</th>
                  <th>状態</th>
                  <th>申請の日時</th>
                </tr>
              </thead>
              <tbody>
                {assigned.map((a) => (
                  <tr key={a.requestId}>
                    <td>
                      <Link to="/approvals/$requestId" params={{ requestId: a.requestId }} className="text-link">
                        {a.title}
                      </Link>
                    </td>
                    <td>{a.kind === 'CONSULTATION' ? '合議先' : '承認者'}</td>
                    <td>{STATUS_LABEL[a.status]}</td>
                    <td className="numeric">{formatDateTime(a.submittedAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      <section className="stack" aria-labelledby="involved-heading">
        <div className="row">
          <h2 id="involved-heading" className="title-lg" style={{ margin: 0 }}>
            関わった稟議
          </h2>
          <span className="spacer" />
          <label className="row body-sm" htmlFor="approval-status">
            状態
          </label>
          <select
            id="approval-status"
            className="text-input"
            style={{ width: 'auto' }}
            value={status ?? ''}
            onChange={(event) => onStatusChange(event.target.value === '' ? undefined : (event.target.value as ApprovalStatus))}
          >
            <option value="">すべて</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {STATUS_LABEL[s]}
              </option>
            ))}
          </select>
          <label className="row body-sm" htmlFor="approval-subject-type">
            稟議の種類
          </label>
          <select
            id="approval-subject-type"
            className="text-input"
            style={{ width: 'auto' }}
            value={subjectType}
            onChange={(event) => setSubjectType(event.target.value)}
          >
            <option value="">すべて</option>
            {subjectTypes.map((t) => (
              <option key={t} value={t}>
                {subjectTypeLabel(t)}
              </option>
            ))}
          </select>
        </div>
        {shown.length === 0 ? (
          <p className="muted" style={{ margin: 0 }}>
            照会できる稟議はありません。
          </p>
        ) : (
          <div className="table-scroll">
            <table className="table">
              <thead>
                <tr>
                  <th>件名</th>
                  <th>稟議の種類</th>
                  <th>状態</th>
                  <th>起案者</th>
                  <th>申請の日時</th>
                  <th>判断の日時</th>
                </tr>
              </thead>
              <tbody>
                {shown.map((r) => (
                  <tr key={r.id}>
                    <td>
                      <Link to="/approvals/$requestId" params={{ requestId: r.id }} className="text-link">
                        {r.title}
                      </Link>
                    </td>
                    <td>{subjectTypeLabel(r.subjectType)}</td>
                    <td>{STATUS_LABEL[r.status]}</td>
                    <td>{r.drafterName}</td>
                    <td className="numeric">{formatDateTime(r.submittedAt)}</td>
                    <td className="numeric">{r.decidedAt ? formatDateTime(r.decidedAt) : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  )
}
