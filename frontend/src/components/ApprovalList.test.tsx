import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderWithRouter } from '../test/router'
import { ApprovalList } from './ApprovalList'

const assigned = [
  { requestId: 7, title: '東都電機工業 ファシリティ組成', status: 'IN_APPROVAL' as const, kind: 'MAIN' as const,
    submittedAt: '2026-11-30T09:00:00' },
]
const requests = [
  { id: 7, title: '東都電機工業 ファシリティ組成', subjectType: 'FACILITY_FORMATION', status: 'IN_APPROVAL' as const,
    drafterId: 1101, drafterName: '佐藤 花子', submittedAt: '2026-11-30T09:00:00', decidedAt: null },
  { id: 5, title: '北洋物産 ファシリティ組成', subjectType: 'FACILITY_FORMATION', status: 'APPROVED' as const,
    drafterId: 1101, drafterName: '佐藤 花子', submittedAt: '2026-11-20T09:00:00', decidedAt: '2026-11-21T15:00:00' },
]

describe('ApprovalList', () => {
  it('lists the requests waiting for the user’s decision (UC-025, UC-026 step 1)', async () => {
    await renderWithRouter(<ApprovalList assigned={assigned} requests={requests} status={undefined} onStatusChange={vi.fn()} />)
    const table = screen.getByRole('region', { name: 'あなたの判断を待っている稟議' })
    expect(within(table).getByRole('link', { name: '東都電機工業 ファシリティ組成' })).toHaveAttribute('href', '/approvals/7')
    expect(within(table).getByText('承認者')).toBeInTheDocument()
  })

  it('lists the requests the user is involved in, with status and times (UC-030 step 2)', async () => {
    await renderWithRouter(<ApprovalList assigned={[]} requests={requests} status={undefined} onStatusChange={vi.fn()} />)
    const table = screen.getByRole('region', { name: '関わった稟議' })
    const row = within(table).getByRole('row', { name: /北洋物産/ })
    expect(within(row).getByText('承認済')).toBeInTheDocument()
    expect(within(row).getByText('ファシリティ組成')).toBeInTheDocument()
    expect(within(row).getByText('2026年11月21日 15:00')).toBeInTheDocument()
    expect(screen.getByText('判断を待っている稟議はありません。')).toBeInTheDocument()
  })

  it('filters by status (UC-030 step 1, BR-003)', async () => {
    const onStatusChange = vi.fn()
    await renderWithRouter(<ApprovalList assigned={[]} requests={requests} status={undefined} onStatusChange={onStatusChange} />)
    await userEvent.selectOptions(screen.getByLabelText('状態'), '承認済')
    expect(onStatusChange).toHaveBeenCalledWith('APPROVED')
  })

  it('says there is nothing to inquire (UC-030 A1)', async () => {
    await renderWithRouter(<ApprovalList assigned={[]} requests={[]} status="REJECTED" onStatusChange={vi.fn()} />)
    expect(screen.getByText('照会できる稟議はありません。')).toBeInTheDocument()
  })

  it('narrows the involved requests by subject type (UC-030 BR-003)', async () => {
    const mixed = [...requests, { id: 9, title: '借り手審査の稟議', subjectType: 'BORROWER_REVIEW', status: 'IN_APPROVAL' as const,
      drafterId: 1101, drafterName: '佐藤 花子', submittedAt: '2026-11-10T09:00:00', decidedAt: null }]
    await renderWithRouter(<ApprovalList assigned={[]} requests={mixed} status={undefined} onStatusChange={vi.fn()} />)
    const table = screen.getByRole('region', { name: '関わった稟議' })
    await userEvent.selectOptions(within(table).getByLabelText('稟議の種類'), 'ファシリティ組成')
    expect(within(table).getAllByRole('link').map((l) => l.textContent)).toEqual([
      '東都電機工業 ファシリティ組成',
      '北洋物産 ファシリティ組成',
    ])
    await userEvent.selectOptions(within(table).getByLabelText('稟議の種類'), 'すべて')
    expect(within(table).getAllByRole('link')).toHaveLength(3)
  })
})
