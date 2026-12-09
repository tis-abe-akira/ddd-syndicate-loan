import type { DrawdownExecutionView } from '../api/client'
import { shareRatio } from '../lib/drawdownExecution'
import { formatYen } from '../lib/format'

/**
 * UC-018 step 8: the loan's share pie (ADR-001), each participant's part of the principal balance, and the balance
 * itself (the total of the shares). The figures carry the values; the bar beside each only shows the split.
 */
export function LoanSharePie({
  shares,
  principalBalance,
}: {
  shares: DrawdownExecutionView['loanShares']
  principalBalance: number
}) {
  return (
    <div className="table-scroll">
      <table className="table">
        <thead>
          <tr>
            <th>参加金融機関</th>
            <th className="num">ローンの持分</th>
            <th className="num">比率</th>
            <th aria-hidden="true" />
          </tr>
        </thead>
        <tbody>
          {shares.map((share) => (
            <tr key={share.organizationId}>
              <td>{share.organizationName}</td>
              <td className="num">{formatYen(share.amount)}</td>
              <td className="num">{shareRatio(share.amount, principalBalance)}</td>
              <td aria-hidden="true">
                <div className="share-bar">
                  <div
                    className="share-bar-fill"
                    style={{ width: principalBalance === 0 ? 0 : `${(share.amount / principalBalance) * 100}%` }}
                  />
                </div>
              </td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <td>元本の残高</td>
            <td className="num">{formatYen(principalBalance)}</td>
            <td colSpan={2} />
          </tr>
        </tfoot>
      </table>
    </div>
  )
}
