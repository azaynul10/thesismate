import { useEffect, useState } from 'react';
import { Routes, Route } from 'react-router-dom';
import { api } from './api/client';
import Navbar from './components/Navbar';
import AcceptanceTestsPage from './pages/AcceptanceTestsPage';
import AnalyticsPage from './pages/AnalyticsPage';
import ApprovalsPage from './pages/ApprovalsPage';
import DefenseListPage from './pages/DefenseListPage';
import ChairpersonPlacementsPage from './pages/ChairpersonPlacementsPage';
import CoordinatorChangesPage from './pages/CoordinatorChangesPage';
import CoordinatorRatingsPage from './pages/CoordinatorRatingsPage';
import DemosPage from './pages/DemosPage';
import EvaluationPanelsPage from './pages/EvaluationPanelsPage';
import EvaluationsPage from './pages/EvaluationsPage';
import FeedbackPage from './pages/FeedbackPage';
import GroupEvaluationPage from './pages/GroupEvaluationPage';
import GroupsPage from './pages/GroupsPage';
import HomePage from './pages/HomePage';
import IndustryPortalPage from './pages/IndustryPortalPage';
import InternshipResultsPage from './pages/InternshipResultsPage';
import LogbookPage from './pages/LogbookPage';
import PeerEvaluationPage from './pages/PeerEvaluationPage';
import SupervisorInternshipsPage from './pages/SupervisorInternshipsPage';
import SupervisorMeetingsPage from './pages/SupervisorMeetingsPage';
import SupervisorPeerEvaluationPage from './pages/SupervisorPeerEvaluationPage';
import LoginPage, { AuthUser } from './pages/LoginPage';
import MatchesPage from './pages/MatchesPage';
import MeetingsPage from './pages/MeetingsPage';
import MilestonesPage from './pages/MilestonesPage';
import MyCapacityPage from './pages/MyCapacityPage';
import MyTopicPostsPage from './pages/MyTopicPostsPage';
import NotificationsPage from './pages/NotificationsPage';
import PlacementPage from './pages/PlacementPage';
import ReleasesPage from './pages/ReleasesPage';
import ReportsPage from './pages/ReportsPage';
import ReviewPage from './pages/ReviewPage';
import StudentRecordsPage from './pages/StudentRecordsPage';
import SubmissionWindowsPage from './pages/SubmissionWindowsPage';
import SupervisionPage from './pages/SupervisionPage';
import SupervisorDirectoryPage from './pages/SupervisorDirectoryPage';
import SupervisorRatingsPage from './pages/SupervisorRatingsPage';
import SupervisorProgressPage from './pages/SupervisorProgressPage';
import SupervisorRequestsPage from './pages/SupervisorRequestsPage';
import TopicBoardPage from './pages/TopicBoardPage';
import TopicSimilarityPage from './pages/TopicSimilarityPage';
import WeeklyReportsPage from './pages/WeeklyReportsPage';

export default function App() {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [authChecked, setAuthChecked] = useState(false);

  useEffect(() => {
    api<AuthUser>('/auth/me')
      .then(setUser)
      .catch(() => setUser(null))
      .finally(() => setAuthChecked(true));
  }, []);

  async function handleLogout() {
    try {
      await api<void>('/auth/logout', { method: 'POST' });
    } finally {
      setUser(null);
    }
  }

  return (
    <>
      <Navbar user={user} onLogout={handleLogout} />
      <main className="container py-4" style={{ maxWidth: '960px' }}>
        <Routes>
          <Route path="/" element={<HomePage user={user} />} />
          <Route path="/login" element={<LoginPage onLogin={setUser} />} />
          <Route
            path="/supervisors"
            element={<SupervisorDirectoryPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/topics"
            element={<TopicBoardPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/topic-check"
            element={<TopicSimilarityPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/supervisor/topics"
            element={<MyTopicPostsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/internship"
            element={<PlacementPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/chairperson/placements"
            element={<ChairpersonPlacementsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/groups/matches"
            element={<MatchesPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/feedback"
            element={<FeedbackPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/ratings/:supervisorId"
            element={<SupervisorRatingsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/ratings"
            element={<CoordinatorRatingsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/groups"
            element={<GroupsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/reports"
            element={<ReportsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/review"
            element={<ReviewPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/releases"
            element={<ReleasesPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/meetings"
            element={<MeetingsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/supervisor/meetings"
            element={<SupervisorMeetingsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/evaluation"
            element={<GroupEvaluationPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/evaluations"
            element={<EvaluationsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/evaluation-panels"
            element={<EvaluationPanelsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/acceptance-tests"
            element={<AcceptanceTestsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/demos"
            element={<DemosPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/analytics"
            element={<AnalyticsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/supervisor/capacity"
            element={<MyCapacityPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/student-records"
            element={<StudentRecordsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/submission-windows"
            element={<SubmissionWindowsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/groups/supervision"
            element={<SupervisionPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/supervisor/requests"
            element={<SupervisorRequestsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/supervision-changes"
            element={<CoordinatorChangesPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/milestones"
            element={<MilestonesPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/weekly-reports"
            element={<WeeklyReportsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/supervisor/progress"
            element={<SupervisorProgressPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/approvals"
            element={<ApprovalsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/defense-list"
            element={<DefenseListPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/internship/logbook"
            element={<LogbookPage user={user} authChecked={authChecked} />}
          />
          <Route path="/industry/:token" element={<IndustryPortalPage />} />
          <Route
            path="/supervisor/internships"
            element={<SupervisorInternshipsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/coordinator/internships"
            element={<InternshipResultsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/chairperson/internships"
            element={<InternshipResultsPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/peer-evaluation"
            element={<PeerEvaluationPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/supervisor/peer-evaluation"
            element={<SupervisorPeerEvaluationPage user={user} authChecked={authChecked} />}
          />
          <Route
            path="/notifications"
            element={<NotificationsPage user={user} authChecked={authChecked} />}
          />
        </Routes>
      </main>
    </>
  );
}