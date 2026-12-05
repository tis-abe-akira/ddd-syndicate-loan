/** Until login (UC-006): the acting user has to be picked first. */
export function SelectUserBand({ what }: { what: string }) {
  return (
    <section className="band">
      <div className="container stack">
        <h1 className="display-md">利用者を選んでください</h1>
        <p className="muted" style={{ margin: 0 }}>
          画面上部で、操作する利用者を選ぶと、{what}を表示します。
        </p>
      </div>
    </section>
  )
}
