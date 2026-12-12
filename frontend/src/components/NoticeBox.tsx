import { Link } from '@tanstack/react-router'
import { ApiError, type Notice, type NoticeList } from '../api/client'
import { approvalRequestIdOf, noticeKindLabel } from '../lib/approval'
import { drawdownIdOf } from '../lib/contribution'
import { drawdownExecutionIdOf } from '../lib/drawdownExecution'
import { formatDateTime } from '../lib/format'

/**
 * UC-031 お知らせを確認する: the user's notices newest first (step 2), one opened (step 4),
 * and marking every unread notice delivered up to the list read (A2).
 */
export function NoticeBox({
  list,
  unreadOnly,
  opened,
  openError,
  marking,
  onUnreadOnlyChange,
  onOpen,
  onMarkAllRead,
}: {
  list: NoticeList
  unreadOnly: boolean
  opened: Notice | undefined
  openError: unknown
  marking: boolean
  onUnreadOnlyChange: (unreadOnly: boolean) => void
  onOpen: (noticeId: number) => void
  onMarkAllRead: () => void
}) {
  return (
    <div className="stack">
      <div className="row">
        <span className="title-md">
          未読 <span className="numeric">{list.unreadCount}</span> 件
        </span>
        <label className="row body-sm">
          <input type="checkbox" checked={unreadOnly} onChange={(event) => onUnreadOnlyChange(event.target.checked)} />
          未読だけ
        </label>
        <span className="spacer" />
        <button
          type="button"
          className="button button-secondary"
          disabled={marking || list.unreadCount === 0}
          onClick={onMarkAllRead}
        >
          すべて既読にする
        </button>
      </div>

      {openError instanceof ApiError && openError.status === 404 && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          お知らせが見つかりません。
        </p>
      )}
      {opened && <OpenedNotice notice={opened} />}

      {list.notices.length === 0 ? (
        <p className="muted" style={{ margin: 0 }}>
          {unreadOnly ? '未読のお知らせはありません。' : 'お知らせはありません。'}
        </p>
      ) : (
        <div className="table-scroll">
          <table className="table">
            <thead>
              <tr>
                <th>種類</th>
                <th>本文</th>
                <th>届いた日時</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {list.notices.map((notice) => (
                <tr key={notice.id} aria-label={notice.message}>
                  <td>
                    {notice.readAt === null ? (
                      <span className="badge-coral">未読</span>
                    ) : null}{' '}
                    {noticeKindLabel(notice.kind)}
                  </td>
                  <td>{notice.message}</td>
                  <td className="numeric">{formatDateTime(notice.createdAt)}</td>
                  <td>
                    <button type="button" className="button button-text" onClick={() => onOpen(notice.id)}>
                      開く
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

/**
 * UC-031 step 4, A5: the kind, the message, when it arrived, and the request it is about. A notice about nothing the
 * user can open has no way out (BR-005), such as the borrower's notice that a drawdown was executed
 * (repayment-schedule:{id}, UC-018 step 7): the borrower's screen of the repayment schedule (UC-008) is not built (#104).
 */
function OpenedNotice({ notice }: { notice: Notice }) {
  const requestId = approvalRequestIdOf(notice.subjectRef)
  const drawdownId = drawdownIdOf(notice.subjectRef)
  const executionId = drawdownExecutionIdOf(notice.subjectRef)
  return (
    <div className="outline-card stack" role="status">
      <span className="caption-uppercase">{noticeKindLabel(notice.kind)}</span>
      <p className="title-md" style={{ margin: 0 }}>
        {notice.message}
      </p>
      <p className="muted" style={{ margin: 0 }}>
        届いた日時 <span className="numeric">{formatDateTime(notice.createdAt)}</span>
        {notice.readAt && (
          <>
            {' '}
            ・ 読んだ日時 <span className="numeric">{formatDateTime(notice.readAt)}</span>
          </>
        )}
      </p>
      {requestId !== undefined && (
        <div className="row">
          <Link to="/approvals/$requestId" params={{ requestId }} className="button button-primary">
            稟議 #{requestId} を開く
          </Link>
        </div>
      )}
      {drawdownId !== undefined && (
        // UC-017 step 1 (#92): a drawdown notice opens the organization's own contribution request.
        <div className="row">
          <Link to="/drawdowns/$drawdownId/contribution" params={{ drawdownId }} className="button button-primary">
            ドローダウン #{drawdownId} への拠出の依頼を開く
          </Link>
        </div>
      )}
      {executionId !== undefined && (
        // UC-017 BR-003, UC-018 Trigger: the answers are complete; the lead opens the drawdown's execution.
        <div className="row">
          <Link to="/drawdowns/$drawdownId/execution" params={{ drawdownId: executionId }} className="button button-primary">
            ドローダウン #{executionId} の実行を開く
          </Link>
        </div>
      )}
    </div>
  )
}
