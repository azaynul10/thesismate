import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, useLocation } from 'react-router-dom';
import { api } from '../api/client';
import { Track, groupsApi } from '../api/groups';
import { AuthUser } from '../pages/LoginPage';
import NotificationBell from './NotificationBell';

interface Props {
  user: AuthUser | null;
  onLogout: () => void;
}

interface MenuItem {
  to: string;
  label: string;
  /** Match the exact path only, for a link whose path is also the start of another link. */
  end?: boolean;
}

interface MenuGroup {
  label: string;
  items: MenuItem[];
}

function isActivePath(pathname: string, item: MenuItem): boolean {
  if (item.end) return pathname === item.to;
  return pathname === item.to || pathname.startsWith(`${item.to}/`);
}

// One drop-down: closes on a click outside, on Escape and when the page changes.
function NavMenu({ group }: { group: MenuGroup }) {
  const { pathname } = useLocation();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const active = group.items.some((item) => isActivePath(pathname, item));

  useEffect(() => {
    setOpen(false);
  }, [pathname]);

  useEffect(() => {
    if (!open) return undefined;
    function onClick(e: MouseEvent) {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    }
    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') setOpen(false);
    }
    document.addEventListener('mousedown', onClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onClick);
      document.removeEventListener('keydown', onKey);
    };
  }, [open]);

  if (group.items.length === 1) {
    const only = group.items[0];
    return (
      <NavLink
        to={only.to}
        end={only.end}
        className={({ isActive }) => `nav-link px-3 ${isActive ? 'fw-semibold text-primary' : 'text-secondary'}`}
      >
        {only.label}
      </NavLink>
    );
  }

  return (
    <div className="nav-item dropdown" ref={ref}>
      <button
        type="button"
        className={`nav-link px-3 btn btn-link text-decoration-none dropdown-toggle ${
          active ? 'fw-semibold text-primary' : 'text-secondary'
        }`}
        aria-haspopup="true"
        aria-expanded={open}
        onClick={() => setOpen((o) => !o)}
      >
        {group.label}
      </button>
      <ul className={`dropdown-menu${open ? ' show' : ''}`}>
        {group.items.map((item) => (
          <li key={item.to}>
            <NavLink
              to={item.to}
              end={item.end}
              className={({ isActive }) => `dropdown-item${isActive ? ' active' : ''}`}
            >
              {item.label}
            </NavLink>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** What the menus depend on besides the role: a student's group, a supervisor's supported tracks. */
interface MenuContext {
  group: { track: Track; memberCount: number } | null;
  tracks: Track[];
}

const TRACKS_SEMESTER = 'Spring 2027';

const SUPERVISOR_DIRECTORY: MenuItem = { to: '/supervisors', label: 'Supervisors' };

function studentMenus(group: MenuContext['group']): MenuGroup[] {
  if (!group) {
    return [
      { label: 'Explore', items: [SUPERVISOR_DIRECTORY, { to: '/topics', label: 'Topics' }] },
      { label: 'My Group', items: [{ to: '/groups', label: 'My Group', end: true }] },
    ];
  }
  if (group.track === 'INTERNSHIP') {
    // Internship groups are placed by the chairperson (F21): no topics, matching, weekly reports or releases
    return [
      {
        label: 'Group',
        items: [
          { to: '/groups', label: 'My Group', end: true },
          { to: '/groups/supervision', label: 'Supervision' },
          { to: '/meetings', label: 'Meetings' },
          { to: '/feedback', label: 'Feedback' },
        ],
      },
      {
        label: 'Internship',
        items: [
          { to: '/internship', label: 'Placement', end: true },
          { to: '/internship/logbook', label: 'Logbook' },
        ],
      },
      {
        label: 'Reports',
        items: [
          { to: '/reports', label: 'Reports' },
          { to: '/review', label: 'Review' },
          { to: '/approvals', label: 'Approvals' },
          { to: '/evaluation', label: 'Evaluation' },
        ],
      },
      { label: 'Milestones', items: [{ to: '/milestones', label: 'Milestones' }] },
    ];
  }
  const reports: MenuItem[] = [
    { to: '/reports', label: 'Reports' },
    { to: '/review', label: 'Review' },
    { to: '/approvals', label: 'Approvals' },
    { to: '/evaluation', label: 'Evaluation' },
  ];
  if (group.track === 'PROJECT') {
    reports.push({ to: '/releases', label: 'Releases' });
    reports.push({ to: '/acceptance-tests', label: 'Acceptance Tests' });
  }
  const progress: MenuItem[] = [
    { to: '/milestones', label: 'Milestones' },
    { to: '/weekly-reports', label: 'Weekly Reports' },
  ];
  // peer ratings only exist for groups of two or more
  if (group.memberCount >= 2) progress.push({ to: '/peer-evaluation', label: 'Peer Ratings' });
  return [
    {
      label: 'Explore',
      items: [SUPERVISOR_DIRECTORY, { to: '/topics', label: 'Topics' }, { to: '/topic-check', label: 'Topic Check' }],
    },
    {
      label: 'Group',
      items: [
        { to: '/groups', label: 'My Group', end: true },
        { to: '/groups/matches', label: 'Matches' },
        { to: '/groups/supervision', label: 'Supervision' },
        { to: '/meetings', label: 'Meetings' },
        { to: '/feedback', label: 'Feedback' },
      ],
    },
    { label: 'Reports', items: reports },
    { label: 'Progress', items: progress },
  ];
}

function supervisorMenus(tracks: Track[]): MenuGroup[] {
  const research = tracks.includes('THESIS') || tracks.includes('PROJECT');
  const supervision: MenuItem[] = [
    { to: '/supervisor/requests', label: 'Requests' },
    { to: '/supervisor/capacity', label: 'My Capacity' },
    { to: '/supervisor/meetings', label: 'Meetings' },
  ];
  // topic posts exist for thesis topics and project ideas only
  if (research) supervision.push({ to: '/supervisor/topics', label: 'My Topics' });
  const students: MenuItem[] = [];
  if (research) {
    students.push({ to: '/supervisor/progress', label: 'Progress' });
    students.push({ to: '/supervisor/peer-evaluation', label: 'Peer Ratings' });
  }
  if (tracks.includes('INTERNSHIP')) students.push({ to: '/supervisor/internships', label: 'Interns' });
  const reports: MenuItem[] = [
    { to: '/review', label: 'Review' },
    { to: '/approvals', label: 'Approvals' },
    { to: '/defense-list', label: 'Defense List' },
    { to: '/evaluations', label: 'Evaluations' },
  ];
  if (tracks.includes('PROJECT')) reports.push({ to: '/releases', label: 'Releases' });
  // also for supervisors of other tracks: they can sit on the evaluation panel of a project group
  reports.push({ to: '/demos', label: 'Demos' });
  const menus: MenuGroup[] = [{ label: 'Supervision', items: supervision }];
  if (students.length > 0) menus.push({ label: 'Students', items: students });
  menus.push({ label: 'Reports', items: reports });
  return menus;
}

function menusFor(role: AuthUser['role'], ctx: MenuContext): MenuGroup[] {
  switch (role) {
    case 'STUDENT':
      return studentMenus(ctx.group);
    case 'SUPERVISOR':
      return supervisorMenus(ctx.tracks);
    case 'CHAIRPERSON':
      return [
        {
          label: 'Internships',
          items: [
            { to: '/chairperson/placements', label: 'Placements' },
            { to: '/chairperson/internships', label: 'Intern Results' },
          ],
        },
        {
          label: 'Reports',
          items: [
            { to: '/approvals', label: 'Approvals' },
            { to: '/defense-list', label: 'Defense List' },
            { to: '/evaluations', label: 'Evaluations' },
            { to: '/demos', label: 'Demos' },
          ],
        },
      ];
    case 'COORDINATOR':
      return [
        {
          label: 'Setup',
          items: [
            { to: '/coordinator/student-records', label: 'Student Records' },
            { to: '/coordinator/submission-windows', label: 'Submission Windows' },
          ],
        },
        {
          label: 'Oversight',
          items: [
            { to: '/coordinator/analytics', label: 'Analytics' },
            SUPERVISOR_DIRECTORY,
            { to: '/coordinator/ratings', label: 'Ratings' },
            { to: '/coordinator/supervision-changes', label: 'Supervisor Changes' },
            { to: '/coordinator/internships', label: 'Intern Results' },
          ],
        },
        {
          label: 'Reports',
          items: [
            { to: '/approvals', label: 'Approvals' },
            { to: '/defense-list', label: 'Defense List' },
            { to: '/coordinator/evaluation-panels', label: 'Evaluation Panels' },
          ],
        },
      ];
    case 'EVALUATOR':
      return [{ label: 'Evaluations', items: [{ to: '/evaluations', label: 'Evaluations' }, { to: '/demos', label: 'Demos' }] }];
    default:
      return [];
  }
}

export default function Navbar({ user, onLogout }: Props) {
  const { pathname } = useLocation();
  const [ctx, setCtx] = useState<MenuContext>({ group: null, tracks: [] });
  const role = user?.role;
  const userId = user?.id;

  // The student's group and the supervisor's tracks decide which links make sense. Reloaded on page change,
  // so creating a group or changing tracks shows up straight away.
  useEffect(() => {
    let cancelled = false;
    async function load() {
      try {
        if (role === 'STUDENT') {
          const g = await groupsApi.myGroup();
          if (!cancelled) setCtx({ group: { track: g.track, memberCount: g.members.length }, tracks: [] });
        } else if (role === 'SUPERVISOR') {
          // the endpoint needs a semester; the supported tracks belong to the profile and are the same in every one
          const c = await api<{ tracks: Track[] }>(
            `/supervisor/me/capacity?semester=${encodeURIComponent(TRACKS_SEMESTER)}`,
          );
          if (!cancelled) setCtx({ group: null, tracks: c.tracks ?? [] });
        } else if (!cancelled) {
          setCtx({ group: null, tracks: [] });
        }
      } catch {
        // no group yet (404) or no supervisor profile yet: show the basic menus
        if (!cancelled) setCtx({ group: null, tracks: [] });
      }
    }
    void load();
    return () => {
      cancelled = true;
    };
  }, [role, userId, pathname]);

  return (
    <nav className="navbar navbar-expand bg-white border-bottom" aria-label="Main navigation">
      <div className="container">
        <Link to="/" className="navbar-brand fw-semibold text-dark">
          ThesisMate
        </Link>
        <div className="navbar-nav me-auto">
          {user && menusFor(user.role, ctx).map((group) => <NavMenu key={group.label} group={group} />)}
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
