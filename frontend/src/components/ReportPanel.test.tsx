import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { reportView } from '../test/approvals'
import { ReportPanel } from './ReportPanel'

describe('ReportPanel', () => {
  it('lets the reportee confirm the report (UC-027 steps 2, 3)', async () => {
    const onConfirm = vi.fn()
    render(<ReportPanel report={reportView()} confirming={false} error={null} confirmed={undefined} reportee onConfirm={onConfirm} />)
    await userEvent.click(screen.getByRole('button', { name: '報告を確認した' }))
    expect(onConfirm).toHaveBeenCalled()
  })

  it('shows when the report was confirmed (step 5)', () => {
    const confirmed = { report: reportView({ confirmable: false, confirmedAt: '2026-12-01T09:05:00' }), alreadyConfirmed: false }
    render(<ReportPanel report={reportView()} confirming={false} error={null} confirmed={confirmed} reportee onConfirm={vi.fn()} />)
    expect(screen.getByRole('status')).toHaveTextContent('確認した日時 2026年12月1日 9:05')
    expect(screen.queryByText('この報告は、すでに確認されていました。')).not.toBeInTheDocument()
  })

  it('shows the time of a report already confirmed, with no way to confirm again (A3, BR-003)', () => {
    render(<ReportPanel report={reportView({ confirmable: false, confirmedAt: '2026-11-30T10:00:00' })} confirming={false}
      error={null} confirmed={undefined} reportee onConfirm={vi.fn()} />)
    expect(screen.getByRole('status')).toHaveTextContent('2026年11月30日 10:00')
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('says the report had been confirmed by another operation, keeping that time (A5)', () => {
    const confirmed = { report: reportView({ confirmable: false, confirmedAt: '2026-12-01T08:59:00' }), alreadyConfirmed: true }
    render(<ReportPanel report={reportView()} confirming={false} error={null} confirmed={confirmed} reportee onConfirm={vi.fn()} />)
    expect(screen.getByRole('status')).toHaveTextContent('2026年12月1日 8:59')
    expect(screen.getByRole('status')).toHaveTextContent('この報告は、すでに確認されていました。')
  })

  it('tells a reportee there is no report to confirm (A2)', () => {
    render(<ReportPanel report={reportView({ confirmable: false, status: 'IN_APPROVAL' })}
      confirming={false} error={null} confirmed={undefined} reportee onConfirm={vi.fn()} />)
    expect(screen.getByRole('status')).toHaveTextContent('確認する報告はありません')
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
  })

  it('shows nothing to a user who is not a reportee of the request', () => {
    const { container } = render(<ReportPanel report={reportView({ confirmable: false, status: 'IN_APPROVAL' })}
      confirming={false} error={null} confirmed={undefined} reportee={false} onConfirm={vi.fn()} />)
    expect(container).toBeEmptyDOMElement()
  })

  it('shows why the report could not be confirmed (A2 at confirming)', () => {
    render(<ReportPanel report={reportView()} confirming={false}
      error={new ApiError(409, '稟議 7 に、確認する報告がありません。', '/problems/report-not-confirmable')}
      confirmed={undefined} reportee onConfirm={vi.fn()} />)
    expect(screen.getByRole('alert')).toHaveTextContent('確認する報告がありません')
  })
})
