import { ApiError, type ReportConfirmation, type ReportView } from '../api/client'
import { formatDateTime } from '../lib/format'

/**
 * UC-027 稟議の報告を確認する, steps 2 to 5: the reportee confirms the report of an approved request.
 * Shown only to a reportee who has, or had, a report to confirm (A2 shows nothing).
 */
export function ReportPanel({
  report,
  confirming,
  error,
  confirmed,
  onConfirm,
}: {
  report: ReportView
  confirming: boolean
  error: unknown
  confirmed: ReportConfirmation | undefined
  onConfirm: () => void
}) {
  const confirmedAt = confirmed?.report.confirmedAt ?? report.confirmedAt
  if (confirmedAt) {
    // step 5, A3, A5
    return (
      <div className="dark-card stack" role="status">
        <span className="caption-uppercase">報告を確認しました</span>
        <p style={{ margin: 0 }}>
          確認した日時 <span className="numeric">{formatDateTime(confirmedAt)}</span>
        </p>
        {confirmed?.alreadyConfirmed && (
          <p style={{ margin: 0 }}>この報告は、すでに確認されていました。</p>
        )}
      </div>
    )
  }
  if (!report.confirmable) return null
  return (
    <div className="outline-card stack">
      <h2 className="title-lg" style={{ margin: 0 }}>
        報告を確認する
      </h2>
      <p className="muted" style={{ margin: 0 }}>
        この稟議は最終決裁で承認されました。内容と判断の経緯を読んだら、確認してください。
      </p>
      {error instanceof ApiError && (
        <p className="form-error" role="alert" style={{ margin: 0 }}>
          {error.detail}
        </p>
      )}
      <div className="row">
        <span className="spacer" />
        <button type="button" className="button button-primary" disabled={confirming} onClick={onConfirm}>
          {confirming ? '記録しています…' : '報告を確認した'}
        </button>
      </div>
    </div>
  )
}
