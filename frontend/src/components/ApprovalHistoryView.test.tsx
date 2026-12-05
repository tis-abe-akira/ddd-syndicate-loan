import { screen, within } from '@testing-library/react'
import { approvalHistory } from '../test/approvals'
import { renderWithRouter } from '../test/router'
import { ApprovalHistoryView } from './ApprovalHistoryView'

describe('ApprovalHistoryView', () => {
  it('shows every round as recorded, newest first, with the report of a sent-back round not reported (UC-030 BR-004)', async () => {
    await renderWithRouter(<ApprovalHistoryView history={approvalHistory()} />)
    const tables = screen.getAllByRole('table')
    expect(within(tables[0]!).getByText('申請 2 回目')).toBeInTheDocument()
    const round1 = tables[1]!
    expect(within(round1).getByText('申請 1 回目')).toBeInTheDocument()
    const sentBack = within(round1).getByRole('row', { name: /承認 1 段目/ })
    expect(within(sentBack).getByText('差し戻し')).toBeInTheDocument()
    expect(within(sentBack).getByText('根拠を足してください')).toBeInTheDocument()
    expect(within(sentBack).getByText('2026年11月29日 15:00')).toBeInTheDocument()
    expect(within(round1).getByText('報告されなかった')).toBeInTheDocument()
    expect(screen.getByText('1,200,000,000 円')).toBeInTheDocument()
  })

  it('shows whether each reportee confirmed the report (UC-030 BR-004, UC-027)', async () => {
    const history = approvalHistory({
      status: 'APPROVED', round: 1,
      rounds: [{ round: 1, steps: [
        { kind: 'REPORT', order: null, positionName: null, actorId: 1102, actorName: '鈴木 一郎', decision: 'NOTIFIED',
          comment: null, decidedAt: '2026-12-01T09:00:00', confirmedAt: '2026-12-01T10:15:00' },
        { kind: 'REPORT', order: null, positionName: null, actorId: 1103, actorName: '高橋 健', decision: 'NOTIFIED',
          comment: null, decidedAt: '2026-12-01T09:00:00', confirmedAt: null },
      ] }],
    })
    await renderWithRouter(<ApprovalHistoryView history={history} />)
    expect(within(screen.getByRole('row', { name: /鈴木 一郎/ })).getByText('2026年12月1日 10:15')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /高橋 健/ })).getByText('未確認')).toBeInTheDocument()
  })

  it('links the redraft when the user may inquire it (UC-030 BR-005)', async () => {
    await renderWithRouter(<ApprovalHistoryView history={approvalHistory({ status: 'REJECTED', redraftedToId: 9 })} />)
    expect(screen.getByRole('link', { name: 'この稟議の再起案 #9' })).toHaveAttribute('href', '/approvals/9')
  })
})
