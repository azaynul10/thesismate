import { Link, NavLink } from 'react-router-dom';
import { AuthUser } from '../pages/LoginPage';
import NotificationBell from './NotificationBell';

interface Props {
  user: AuthUser | null;
  onLogout: () => void;
}

export default function Navbar({ user, onLogout }: Props) {
  const linkClass = ({ isActive }: { isActive: boolean }) =>
    `nav-link px-3 ${isActive ? 'fw-semibold text-primary' : 'text-secondary'}`;

  return (
    <nav className="navbar navbar-expand bg-white border-bottom" aria-label="Main navigation">
      <div className="container">
        <Link to="/" className="navbar-brand fw-semibold text-dark">
          ThesisMate
        </Link>
        <div className="navbar-nav me-auto">
          {user && (
            <>
              <NavLink to="/supervisors" className={linkClass}>
                Supervisors
              </NavLink>
              <NavLink to="/topics" className={linkClass}>
                Topics
              </NavLink>
            </>
          )}
          {user?.role === 'STUDENT' && (
            <>
              <NavLink to="/groups" end className={linkClass}>
                My Group
              </NavLink>
              <NavLink to="/groups/matches" className={linkClass}>
                Matches
              </NavLink>
              <NavLink to="/feedback" className={linkClass}>
                Feedback
              </NavLink>
              <NavLink to="/groups/supervision" className={linkClass}>
                Supervision
              </NavLink>
              <NavLink to="/reports" className={linkClass}>
                Reports
              </NavLink>
              <NavLink to="/approvals" className={linkClass}>
                Approvals
              </NavLink>
              <NavLink to="/review" className={linkClass}>
                Review
              </NavLink>
              <NavLink to="/releases" className={linkClass}>
                Releases
              </NavLink>
              <NavLink to="/milestones" className={linkClass}>
                Milestones
              </NavLink>
              <NavLink to="/peer-evaluation" className={linkClass}>
                Peer Ratings
              </NavLink>
              <NavLink to="/weekly-reports" className={linkClass}>
                Weekly Reports
              </NavLink>
              <NavLink to="/internship" className={linkClass}>
                Internship
              </NavLink>
              <NavLink to="/topic-check" className={linkClass}>
                Topic Check
              </NavLink>
              <NavLink to="/internship/logbook" className={linkClass}>
                Logbook
              </NavLink>
            </>
          )}
          {user?.role === 'SUPERVISOR' && (
            <>
              <NavLink to="/supervisor/requests" className={linkClass}>
                Requests
              </NavLink>
              <NavLink to="/supervisor/capacity" className={linkClass}>
                My Capacity
              </NavLink>
              <NavLink to="/supervisor/topics" className={linkClass}>
                My Topics
              </NavLink>
              <NavLink to="/supervisor/progress" className={linkClass}>
                Progress
              </NavLink>
              <NavLink to="/supervisor/internships" className={linkClass}>
                Interns
              </NavLink>
              <NavLink to="/supervisor/peer-evaluation" className={linkClass}>
                Peer Ratings
              </NavLink>
              <NavLink to="/review" className={linkClass}>
                Review
              </NavLink>
              <NavLink to="/approvals" className={linkClass}>
                Approvals
              </NavLink>
              <NavLink to="/defense-list" className={linkClass}>
                Defense List
              </NavLink>
              <NavLink to="/releases" className={linkClass}>
                Releases
              </NavLink>
            </>
          )}
          {user?.role === 'CHAIRPERSON' && (
            <>
              <NavLink to="/chairperson/placements" className={linkClass}>
                Placements
              </NavLink>
              <NavLink to="/chairperson/internships" className={linkClass}>
                Intern Results
              </NavLink>
              <NavLink to="/approvals" className={linkClass}>
                Approvals
              </NavLink>
              <NavLink to="/defense-list" className={linkClass}>
                Defense List
              </NavLink>
            </>
          )}
          {user?.role === 'COORDINATOR' && (
            <>
              <NavLink to="/coordinator/student-records" className={linkClass}>
                Student Records
              </NavLink>
              <NavLink to="/coordinator/submission-windows" className={linkClass}>
                Submission Windows
              </NavLink>
              <NavLink to="/coordinator/ratings" className={linkClass}>
                Ratings
              </NavLink>
              <NavLink to="/coordinator/internships" className={linkClass}>
                Intern Results
              </NavLink>
              <NavLink to="/coordinator/supervision-changes" className={linkClass}>
                Supervisor Changes
              </NavLink>
              <NavLink to="/approvals" className={linkClass}>
                Approvals
              </NavLink>
              <NavLink to="/defense-list" className={linkClass}>
                Defense List
              </NavLink>
            </>
          )}
        </div>
        <div className="d-flex align-items-center gap-2">
          {user ? (
            <>
              <NotificationBell />
              <span className="small text-secondary d-none d-sm-inline">
                {user.fullName}
              </span>
              <span className="badge text-bg-light border text-dark">{user.role}</span>
              <button
                type="button"
                className="btn btn-outline-secondary btn-sm"
                onClick={onLogout}
              >
                Sign out
              </button>
            </>
          ) : (
            <Link to="/login" className="btn btn-primary btn-sm">Sign in</Link>
          )}
        </div>
      </div>
    </nav>
  );
}