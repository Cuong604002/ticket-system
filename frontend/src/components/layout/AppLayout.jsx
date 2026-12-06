import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { Icon } from '../common/Icon.jsx'
import '../../App.css'

const navigation = [
  { to: '/', label: 'Dashboard', icon: 'grid', end: true },
  { to: '/tickets', label: 'Tickets', icon: 'ticket' },
  { to: '/pending-review', label: 'Pending Review', icon: 'inbox' },
  { to: '/ticket-detail', label: 'Ticket Detail', icon: 'file' },
]
const pageTitles = { '/': 'Dashboard', '/tickets': 'Tickets', '/pending-review': 'Pending Review', '/ticket-detail': 'Ticket Detail' }

export default function AppLayout() {
  const { pathname } = useLocation()
  const title = pageTitles[pathname] ?? 'Ticket Management'
  return <div className="app-shell">
    <aside className="sidebar">
      <div className="brand"><div className="brand-mark"><Icon name="ticket" /></div><div><div className="brand-name">TicketFlow</div><div className="brand-caption">Operations workspace</div></div></div>
      <div className="nav-label">Workspace</div>
      <nav className="nav-list" aria-label="Main navigation">{navigation.map((item) => <NavLink key={item.to} to={item.to} end={item.end} className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}><Icon name={item.icon} /><span>{item.label}</span></NavLink>)}</nav>
      <div className="sidebar-bottom"><strong>AI Ticket Classification</strong>Internal service desk</div>
    </aside>
    <div className="main-area"><header className="topbar"><div className="breadcrumb">Workspace <span aria-hidden="true"> / </span> <strong>{title}</strong></div><div className="topbar-actions"><button className="icon-button" type="button" aria-label="Notifications"><Icon name="bell" /></button><div className="avatar" aria-label="User profile">OP</div></div></header><main className="page-content"><Outlet /></main></div>
  </div>
}
