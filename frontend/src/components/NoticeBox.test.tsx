import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ApiError } from '../api/client'
import { noticeList } from '../test/approvals'
import { renderWithRouter } from '../test/router'
import { NoticeBox } from './NoticeBox'

async function renderBox(props: Partial<Parameters<typeof NoticeBox>[0]> = {}) {
  const handlers = { onUnreadOnlyChange: vi.fn(), onOpen: vi.fn(), onMarkAllRead: vi.fn() }
  await renderWithRouter(
    <NoticeBox list={noticeList()} unreadOnly={false} opened={undefined} openError={null} marking={false} {...handlers} {...props} />,
  )
  return handlers
}

describe('NoticeBox', () => {
  it('lists the notices newest first with the unread ones marked, and the unread count (UC-031 step 2, BR-002)', async () => {
    await renderBox()
    expect(screen.getByText(/未読/, { selector: '.title-md' })).toHaveTextContent('未読 2 件')
    const rows = screen.getAllByRole('row').slice(1)
    expect(rows.map((r) => within(r).getAllByRole('cell')[1]?.textContent)).toEqual([
      '稟議「東都電機工業 ファシリティ組成」の承認の依頼が届きました。',
      'お知らせです。',
      '稟議が承認されました。',
    ])
    expect(within(rows[0]!).getByText('未読')).toBeInTheDocument()
    expect(within(rows[2]!).queryByText('未読')).not.toBeInTheDocument()
    expect(within(rows[0]!).getByText('承認の依頼')).toBeInTheDocument()
    expect(within(rows[0]!).getByText('2026年12月1日 8:30')).toBeInTheDocument()
  })

  it('filters to the unread ones (step 1)', async () => {
    const { onUnreadOnlyChange } = await renderBox()
    await userEvent.click(screen.getByLabelText('未読だけ'))
    expect(onUnreadOnlyChange).toHaveBeenCalledWith(true)
  })

  it('opens a notice (step 3)', async () => {
    const { onOpen } = await renderBox()
    await userEvent.click(within(screen.getByRole('row', { name: 'お知らせです。' })).getByRole('button', { name: '開く' }))
    expect(onOpen).toHaveBeenCalledWith(2)
  })

  it('shows the opened notice and a way to its approval request (step 4, A5)', async () => {
    const opened = { ...noticeList().notices[0]!, readAt: '2026-12-01T09:00:00' }
    await renderBox({ opened })
    const status = screen.getByRole('status')
    expect(status).toHaveTextContent('承認の依頼')
    expect(status).toHaveTextContent('読んだ日時 2026年12月1日 9:00')
    expect(within(status).getByRole('link', { name: '稟議 #7 を開く' })).toHaveAttribute('href', '/approvals/7')
  })

  it('opens the organization’s contribution request from a drawdown notice (UC-017 step 1, #92)', async () => {
    const opened = { id: 4, kind: 'OTHER', message: 'ドローダウンへの拠出の依頼が届きました。', subjectRef: 'drawdown:1401',
      createdAt: '2026-12-01T08:00:00', readAt: '2026-12-01T09:00:00' }
    await renderBox({ opened })
    expect(within(screen.getByRole('status')).getByRole('link', { name: 'ドローダウン #1401 への拠出の依頼を開く' }))
      .toHaveAttribute('href', '/drawdowns/1401/contribution')
  })

  it('opens the drawdown’s execution from the notice that the answers are complete (UC-017 BR-003, UC-018 Trigger)', async () => {
    const opened = { id: 5, kind: 'OTHER', message: 'ドローダウン(実行日 2026-12-14)への拠出の回答がそろいました。',
      subjectRef: 'drawdown-execution:1401', createdAt: '2026-12-02T08:00:00', readAt: '2026-12-02T09:00:00' }
    await renderBox({ opened })
    const status = screen.getByRole('status')
    expect(within(status).getByRole('link', { name: 'ドローダウン #1401 の実行を開く' }))
      .toHaveAttribute('href', '/drawdowns/1401/execution')
    expect(within(status).queryByRole('link', { name: /拠出の依頼を開く/ })).not.toBeInTheDocument()
  })

  it('offers the borrower no way out of the notice that a drawdown was executed (UC-018 step 7, #104)', async () => {
    const opened = { id: 6, kind: 'OTHER',
      message: 'ドローダウン(実行日 2026-12-14)が実行されました。引き出した額は 10,000,000 円です。',
      subjectRef: 'repayment-schedule:1401', createdAt: '2026-12-14T10:05:00', readAt: '2026-12-14T10:10:00' }
    await renderBox({ opened })
    const status = screen.getByRole('status')
    expect(status).toHaveTextContent('ドローダウン(実行日 2026-12-14)が実行されました。引き出した額は 10,000,000 円です。')
    expect(within(status).queryByRole('link')).not.toBeInTheDocument()
  })

  it('offers no way out of a notice about nothing (BR-005)', async () => {
    await renderBox({ opened: noticeList().notices[1] })
    expect(within(screen.getByRole('status')).queryByRole('link')).not.toBeInTheDocument()
  })

  it('says a notice that is not the user’s was not found (A3)', async () => {
    await renderBox({ openError: new ApiError(404, 'お知らせが見つかりません。', '/problems/not-found') })
    expect(screen.getByRole('alert')).toHaveTextContent('お知らせが見つかりません。')
  })

  it('marks every unread notice read, and not when none is unread (A2)', async () => {
    const { onMarkAllRead } = await renderBox()
    await userEvent.click(screen.getByRole('button', { name: 'すべて既読にする' }))
    expect(onMarkAllRead).toHaveBeenCalled()
  })

  it('cannot mark all read when nothing is unread (A2)', async () => {
    await renderBox({ list: noticeList({ unreadCount: 0 }) })
    expect(screen.getByRole('button', { name: 'すべて既読にする' })).toBeDisabled()
  })

  it('says there is no notice (A1)', async () => {
    await renderBox({ list: noticeList({ notices: [], unreadCount: 0 }) })
    expect(screen.getByText('お知らせはありません。')).toBeInTheDocument()
  })

  it('says there is no unread notice when filtering (A1)', async () => {
    await renderBox({ list: noticeList({ notices: [], unreadCount: 0 }), unreadOnly: true })
    expect(screen.getByText('未読のお知らせはありません。')).toBeInTheDocument()
  })
})
