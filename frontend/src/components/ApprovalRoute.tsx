import type { ApprovalStep } from '../api/client'
import { decisionLabel, routeStepLabel } from '../lib/approval'
import { formatDateTime } from '../lib/format'

/** One round of the approval route: each step's user, decision, comment and time (UC-030 BR-004). */
export function ApprovalRoute({ steps, caption }: { steps: ApprovalStep[]; caption?: string }) {
  const hasReport = steps.some((s) => s.kind === 'REPORT')
  return (
    <div className="table-scroll">
      <table className="table">
        {caption && <caption className="caption" style={{ textAlign: 'left' }}>{caption}</caption>}
        <thead>
          <tr>
            <th>段</th>
            <th>利用者</th>
            <th>判断</th>
            <th>コメント</th>
            <th>判断の日時</th>
            {hasReport && <th>報告の確認</th>}
          </tr>
        </thead>
        <tbody>
          {steps.map((step, index) => (
            <tr key={index}>
              <td>{routeStepLabel(step)}</td>
              <td>{step.actorName}</td>
              <td>{decisionLabel(step.decision)}</td>
              <td>{step.comment ?? ''}</td>
              <td className="numeric">{step.decidedAt ? formatDateTime(step.decidedAt) : '—'}</td>
              {hasReport && (
                <td className="numeric">
                  {step.kind !== 'REPORT' || step.decision !== 'NOTIFIED'
                    ? ''
                    : step.confirmedAt
                      ? formatDateTime(step.confirmedAt)
                      : '未確認'}
                </td>
              )}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
