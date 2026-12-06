import { Link } from '@tanstack/react-router'
import type { ContributionRequestSummary } from '../api/client'
import { answerLabel, stateLabel } from '../lib/contribution'
import { formatDate, formatYen } from '../lib/format'

/**
 * UC-017 step 1 (#92): the contribution requests sent to the acting user's organization, newest drawdown first.
 * Investors and the lead bank alike start answering here.
 */
export function ContributionRequestList({ requests }: { requests: ContributionRequestSummary[] }) {
  if (requests.length === 0) {
    return (
      <p className="muted" style={{ margin: 0 }}>
        自社に届いている拠出の依頼はありません。
      </p>
    )
  }
  return (
    <div className="table-scroll">
      <table className="table">
        <thead>
          <tr>
            <th>ドローダウン</th>
            <th>実行日</th>
            <th className="num">引き出す額</th>
            <th className="num">自社への依頼額</th>
            <th>回答</th>
            <th>状況</th>
          </tr>
        </thead>
        <tbody>
          {requests.map((request) => (
            <tr key={request.drawdownId}>
              <td>
                <Link
                  to="/drawdowns/$drawdownId/contribution"
                  params={{ drawdownId: request.drawdownId }}
                  className="text-link"
                >
                  ドローダウン #{request.drawdownId}
                </Link>
              </td>
              <td>{formatDate(request.drawdownDate)}</td>
              <td className="num">{formatYen(request.amount)}</td>
              <td className="num">{formatYen(request.requestedAmount)}</td>
              <td>
                {answerLabel(request.answer)}
                {request.answeredAmount !== null && (
                  <span className="numeric"> {formatYen(request.answeredAmount)}</span>
                )}
              </td>
              <td>
                {request.blockedReason === null ? (
                  <span className="badge-pill">{stateLabel(null)}</span>
                ) : (
                  stateLabel(request.blockedReason)
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
