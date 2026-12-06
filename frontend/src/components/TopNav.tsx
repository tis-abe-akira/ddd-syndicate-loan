import { useQuery } from '@tanstack/react-query'
import { Link } from '@tanstack/react-router'
import { actingUsersQuery, noticesQuery } from '../api/queries'
import { setActingUserId, useActingUserId } from '../lib/actingUser'
import { ActingUserPicker } from './ActingUserPicker'
import { Wordmark } from './Wordmark'

export function TopNav() {
  const users = useQuery(actingUsersQuery())
  const actingUserId = useActingUserId()
  // UC-031 BR-002: the unread count, so nothing needing action is overlooked.
  const notices = useQuery({ ...noticesQuery(true, actingUserId), enabled: actingUserId !== undefined })
  const unread = notices.data?.unreadCount ?? 0
  return (
    <header className="top-nav">
      <div className="container">
        <Link to="/" className="wordmark" aria-label="シンジケートローン">
          <Wordmark />
        </Link>
        <nav className="nav-links" aria-label="メニュー">
          <Link to="/contributions" className="nav-link">
            拠出の依頼
          </Link>
          <Link to="/approvals" className="nav-link">
            稟議
          </Link>
          <Link to="/notices" className="nav-link">
            お知らせ{unread > 0 && <span className="badge-coral" style={{ marginLeft: 'var(--spacing-xxs)' }}>{unread}</span>}
          </Link>
        </nav>
        <span className="spacer" />
        {users.data && <ActingUserPicker users={users.data} value={actingUserId} onChange={setActingUserId} />}
      </div>
    </header>
  )
}
