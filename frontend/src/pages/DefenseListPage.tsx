import { FormEvent, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { approvalsApi, DefenseApproval } from '../api/approvals';
import { ApiError } from '../api/client';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

// F13: a supervisor submits the groups approved for the final defense. The server refuses the list when it is
// later than 14 days before the FINAL report deadline. The coordinator and chairperson can read all lists.
export default function DefenseListPage({ user, authChecked }: Props) {
  const [list, setList] = useState<DefenseApproval[]>([]);
  const [groupIds, setGroupIds] = useState('');
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const role = user?.role;
  const allowed = role === 'SUPERVISOR' || role === 'COORDINATOR' || role === 'CHAIRPERSON';

  useEffect(() => {
    if (authChecked && allowed) {
      approvalsApi
        .defenseList()
        .then(setList)
        .catch((e) => setError(e instanceof ApiError ? e.message : 'Something went wrong'));
    }
  }, [authChecked, allowed]);

  if (!authChecked) return null;
  if (!user || !allowed) return <Navigate to="/login" replace />;

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError('');
    setMessage('');
    const ids = groupIds
      .split(',')
      .map((s) => s.trim())
      .filter((s) => s.length > 0)
      .map(Number);
    if (ids.length === 0 || ids.some((n) => !Number.isInteger(n) || n < 1)) {
      setError('Enter group ids as numbers separated by commas, for example 1, 2');
      return;
    }
    try {
      setList(await approvalsApi.submitDefenseList(ids));
      setGroupIds('');
      setMessage('Defense list saved.');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Something went wrong');
    }
  }

  return (
    <>
      <h1 className="h3 mb-3">Final defense list</h1>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {message && <div className="alert alert-success" role="status">{message}</div>}

      {role === 'SUPERVISOR' && (
        <form className="card card-body mb-4" onSubmit={submit}>
          <p className="small text-secondary">
            List the groups you approve for the final defense. This must be done at least two weeks before the
            report deadline of the FINAL phase.
          </p>
          <div className="input-group">
            <input
              className="form-control"
              placeholder="Group ids, for example 1, 2"
              aria-label="Group ids"
              value={groupIds}
              onChange={(e) => setGroupIds(e.target.value)}
              required
            />
            <button className="btn btn-primary" type="submit">Submit list</button>
          </div>
        </form>
      )}

      {list.length === 0 && <p className="text-secondary">No groups on the list yet.</p>}
      {list.length > 0 && (
        <table className="table">
          <thead>
            <tr>
              <th>Group</th>
              <th>Track</th>
              <th>Semester</th>
              <th>Supervisor</th>
              <th>Submitted</th>
            </tr>
          </thead>
          <tbody>
            {list.map((a) => (
              <tr key={a.id}>
                <td>{a.groupId}</td>
                <td>{a.track}</td>
                <td>{a.semester}</td>
                <td>{a.supervisorName}</td>
                <td>{new Date(a.submittedAt).toLocaleString()}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}
