import type { DrawdownExecutionView } from '../api/client'
import { formatDate, formatYen } from '../lib/format'

/** UC-018 step 8 (BR-005 to BR-008): each installment's due date, principal, interest and payment, and their totals. */
export function RepaymentScheduleTable({ schedule }: { schedule: DrawdownExecutionView['schedule'] }) {
  const total = (pick: (installment: DrawdownExecutionView['schedule'][number]) => number) =>
    schedule.reduce((sum, installment) => sum + pick(installment), 0)
  return (
    <div className="table-scroll">
      <table className="table">
        <thead>
          <tr>
            <th className="num">回</th>
            <th>返済日</th>
            <th className="num">元本</th>
            <th className="num">利息</th>
            <th className="num">支払額</th>
          </tr>
        </thead>
        <tbody>
          {schedule.map((installment) => (
            <tr key={installment.installmentNo}>
              <td className="num">{installment.installmentNo}</td>
              <td>{formatDate(installment.dueDate)}</td>
              <td className="num">{formatYen(installment.principal)}</td>
              <td className="num">{formatYen(installment.interest)}</td>
              <td className="num">{formatYen(installment.payment)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr>
            <td colSpan={2}>合計</td>
            <td className="num">{formatYen(total((i) => i.principal))}</td>
            <td className="num">{formatYen(total((i) => i.interest))}</td>
            <td className="num">{formatYen(total((i) => i.payment))}</td>
          </tr>
        </tfoot>
      </table>
    </div>
  )
}
