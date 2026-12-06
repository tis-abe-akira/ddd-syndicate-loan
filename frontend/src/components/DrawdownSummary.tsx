import type { RequestedDrawdown } from '../api/client'
import { repaymentCycleLabel, repaymentMethodLabel } from '../lib/drawdownForm'
import { formatDate, formatPercent, formatYen } from '../lib/format'

type Drawdown = Pick<
  RequestedDrawdown,
  'amount' | 'purpose' | 'drawdownDate' | 'annualInterestRate' | 'termMonths' | 'repaymentMethod' | 'repaymentCycle' | 'contributions'
>

/** UC-016 step 11 and A2: a requested drawdown, its terms, and the amount requested from each participant. */
export function DrawdownSummary({ drawdown }: { drawdown: Drawdown }) {
  return (
    <>
      <p className="display-sm numeric" style={{ margin: 0 }}>
        {formatYen(drawdown.amount)}
      </p>
      <p style={{ margin: 0 }}>
        実行日 {formatDate(drawdown.drawdownDate)} ・ 使途 {drawdown.purpose}
      </p>
      <p style={{ margin: 0 }}>
        年利 <span className="numeric">{formatPercent(drawdown.annualInterestRate)}</span> ・ 返済期間{' '}
        <span className="numeric">{drawdown.termMonths}</span> か月 ・ {repaymentMethodLabel(drawdown.repaymentMethod)} ・ 返済サイクル{' '}
        {repaymentCycleLabel(drawdown.repaymentCycle)}
      </p>
      <div className="table-scroll">
        <table className="table">
          <thead>
            <tr>
              <th>参加金融機関</th>
              <th className="num">拠出の依頼額</th>
            </tr>
          </thead>
          <tbody>
            {drawdown.contributions.map((contribution) => (
              <tr key={contribution.organizationId}>
                <td>{contribution.organizationName}</td>
                <td className="num">{formatYen(contribution.requestedAmount)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}
