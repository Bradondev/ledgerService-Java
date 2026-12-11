// Two-tone page heading ("Manage" / "your accounts") shared by every page, with optional
// leading element (e.g. a back button) and actions on the right.
export function PageTitle({ title, subtitle, lead, className, children }: {
  title: React.ReactNode
  subtitle: React.ReactNode
  lead?: React.ReactNode
  className?: string
  children?: React.ReactNode
}) {
  return (
    <div className={`page-head${className ? ` ${className}` : ''}`}>
      <div className="title-row">
        {lead}
        <h1 className="two-tone">{title}<br /><span>{subtitle}</span></h1>
      </div>
      {children && <div className="row page-actions">{children}</div>}
    </div>
  )
}
