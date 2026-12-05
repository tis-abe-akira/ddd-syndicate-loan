import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { createFileRoute } from '@tanstack/react-router'
import { useState } from 'react'
import { api } from '../api/client'
import { noticesQuery } from '../api/queries'
import { ErrorBand } from '../components/ErrorBand'
import { NoticeBox } from '../components/NoticeBox'
import { SelectUserBand } from '../components/SelectUserBand'
import { useActingUserId } from '../lib/actingUser'

export const Route = createFileRoute('/notices')({ component: NoticesPage })

/** UC-031 お知らせを確認する. */
function NoticesPage() {
  const userId = useActingUserId()
  const queryClient = useQueryClient()
  const [unreadOnly, setUnreadOnly] = useState(false)
  const notices = useQuery({ ...noticesQuery(unreadOnly, userId), enabled: userId !== undefined })
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['notices', userId] })
  const open = useMutation({ mutationFn: api.openNotice, onSuccess: refresh })
  const markAll = useMutation({ mutationFn: api.markAllNoticesRead, onSuccess: refresh })

  if (userId === undefined) return <SelectUserBand what="お知らせ" />
  if (notices.isError) return <ErrorBand error={notices.error} />

  return (
    <>
      <section className="band">
        <div className="container stack">
          <h1 className="display-md">お知らせ</h1>
          <p className="muted" style={{ margin: 0 }}>
            あなた宛ての合議・承認の依頼、差し戻し、否決、報告です。開くと既読になります。
          </p>
        </div>
      </section>
      <section className="band">
        <div className="container">
          {notices.data ? (
            <NoticeBox
              list={notices.data}
              unreadOnly={unreadOnly}
              opened={open.data}
              openError={open.error}
              marking={markAll.isPending}
              onUnreadOnlyChange={setUnreadOnly}
              onOpen={(id) => open.mutate(id)}
              // A2: only the notices delivered up to the list shown are marked read (BR-004).
              onMarkAllRead={() => notices.data && markAll.mutate(notices.data.listedAt)}
            />
          ) : (
            <p className="muted">読み込んでいます…</p>
          )}
        </div>
      </section>
    </>
  )
}
