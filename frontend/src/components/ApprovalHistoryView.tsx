import { Link } from '@tanstack/react-router'
import type { ReactNode } from 'react'
import type { ApprovalHistory } from '../api/client'
import { STATUS_LABEL, requestValueLabel, subjectTypeLabel } from '../lib/approval'
import { formatDateTime } from '../lib/format'
import { ApprovalRoute } from './ApprovalRoute'

/**
 * UC-030 step 4, 5: the request, every round of its route as recorded, and the redraft links.
 * children (the decision or the report confirmation) go between the request and its history.
 */
export function ApprovalHistoryView({ history, children }: { history: ApprovalHistory; children?: ReactNode }) {
  const rounds = [...history.rounds].reverse()
  return (
    <div className="stack">
      <div className="outline-card stack">
        <p className="muted" style={{ margin: 0 }}>
          {subjectTypeLabel(history.subjectType)} ・ 対象 {history.subjectRef} ・ 起案者 {history.drafterName} ・ 申請{' '}
          <span className="numeric">{formatDateTime(history.submittedAt)}</span>
          {history.decidedAt && (
            <>
              {' '}
              ・ 判断 <span className="numeric">{formatDateTime(history.decidedAt)}</span>
            </>
          )}
        </p>
        <p style={{ margin: 0 }}>
          <span className="badge-pill">{STATUS_LABEL[history.status]}</span>{' '}
          {history.round > 1 && <span className="muted">申請 {history.round} 回目</span>}
        </p>
        {history.body && <p style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{history.body}</p>}
        <dl className="body-sm" style={{ margin: 0 }}>
          {[...Object.entries(history.attributes), ...Object.entries(history.conditions)].map(([name, value]) => {
            const { label, text } = requestValueLabel(name, value)
            return (
              <div key={name} className="row">
                <dt className="muted">{label}</dt>
                <dd className="numeric" style={{ margin: 0 }}>
                  {text}
                </dd>
              </div>
            )
          })}
        </dl>
        {(history.redraftedFromId !== null || history.redraftedToId !== null) && (
          <p style={{ margin: 0 }}>
            {history.redraftedFromId !== null && (
              <Link to="/approvals/$requestId" params={{ requestId: history.redraftedFromId }} className="text-link">
                再起案の元の稟議 #{history.redraftedFromId}
              </Link>
            )}
            {history.redraftedToId !== null && (
              <Link to="/approvals/$requestId" params={{ requestId: history.redraftedToId }} className="text-link">
                この稟議の再起案 #{history.redraftedToId}
              </Link>
            )}
          </p>
        )}
      </div>
      {children}
      <h2 className="title-lg" style={{ margin: 0 }}>
        判断の経緯
      </h2>
      {rounds.map((round) => (
        <ApprovalRoute key={round.round} steps={round.steps} caption={`申請 ${round.round} 回目`} />
      ))}
    </div>
  )
}
