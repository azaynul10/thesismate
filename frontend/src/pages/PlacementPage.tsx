import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Company, NewCompany, Placement, PlacementInput, placementsApi } from '../api/placements';
import PlacementDetails from '../components/PlacementDetails';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const EMPTY_COMPANY: NewCompany = { name: '', website: '', address: '', industry: '', description: '' };

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function PlacementPage({ user, authChecked }: Props) {
  const [companies, setCompanies] = useState<Company[]>([]);
  const [applications, setApplications] = useState<Placement[]>([]);
  const [proposeNew, setProposeNew] = useState(false);
  const [companyId, setCompanyId] = useState('');
  const [company, setCompany] = useState<NewCompany>(EMPTY_COMPANY);
  const [jobRole, setJobRole] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [supName, setSupName] = useState('');
  const [supTitle, setSupTitle] = useState('');
  const [supEmail, setSupEmail] = useState('');
  const [supPhone, setSupPhone] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const isStudent = user?.role === 'STUDENT';

  const load = useCallback(async () => {
    try {
      const [list, mine] = await Promise.all([placementsApi.companies(), placementsApi.mine()]);
      setCompanies(list);
      setApplications(mine);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isStudent) void load();
  }, [isStudent, load]);

  const active = applications.find((a) => a.status === 'PENDING' || a.status === 'APPROVED');

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const input: PlacementInput = {
      companyId: proposeNew || !companyId ? null : Number(companyId),
      newCompany: proposeNew ? company : null,
      jobRole,
      startDate,
      endDate,
      industrySupervisorName: supName,
      industrySupervisorTitle: supTitle,
      industrySupervisorEmail: supEmail,
      industrySupervisorPhone: supPhone,
    };
    setBusy(true);
    setError(null);
    setNotice(null);
    setFieldErrors({});
    try {
      await placementsApi.submit(input);
      setNotice('Application submitted. The Chairperson will review it.');
      await load();
    } catch (err) {
      setError(messageOf(err));
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
    } finally {
      setBusy(false);
    }
  }

  async function handleWithdraw(p: Placement) {
    if (!window.confirm('Withdraw this application?')) return;
    setBusy(true);
    setError(null);
    try {
      await placementsApi.withdraw(p.id);
      setNotice('Application withdrawn.');
      await load();
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isStudent) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Internship placement</h1>
        <p className="text-secondary mb-0">This page is for internship students. Your role is {user.role}.</p>
      </div>
    );
  }

  const err = (name: string) => fieldErrors[name] ?? fieldErrors[`newCompany.${name}`];
  const cls = (name: string) => `form-control ${err(name) ? 'is-invalid' : ''}`;

  return (
    <div className="d-flex flex-column gap-4">
      <div>
        <h1 className="h3 mb-1">Internship placement</h1>
        <p className="text-secondary mb-0">
          Choose a company from the department list or propose a new one. The Chairperson approves the placement
          and assigns your internal supervisor.
        </p>
      </div>

      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : (
        <>
          {applications.map((p) => (
            <article key={p.id} className="tm-card p-4">
              <PlacementDetails p={p} />
              {p.status === 'PENDING' && (
                <button type="button" className="btn btn-outline-danger btn-sm mt-3" disabled={busy}
                        onClick={() => void handleWithdraw(p)}>
                  Withdraw
                </button>
              )}
            </article>
          ))}

          {!active && (
            <form onSubmit={(e) => void handleSubmit(e)} className="tm-card p-4" noValidate>
              <h2 className="h5 mb-3">New application</h2>

              <fieldset className="mb-3">
                <legend className="form-label fs-6">Company</legend>
                <div className="form-check form-check-inline">
                  <input id="pl-from-list" type="radio" className="form-check-input" checked={!proposeNew}
                         onChange={() => setProposeNew(false)} />
                  <label htmlFor="pl-from-list" className="form-check-label">From the approved list</label>
                </div>
                <div className="form-check form-check-inline">
                  <input id="pl-propose" type="radio" className="form-check-input" checked={proposeNew}
                         onChange={() => setProposeNew(true)} />
                  <label htmlFor="pl-propose" className="form-check-label">Propose a new company</label>
                </div>
              </fieldset>

              {!proposeNew ? (
                <div className="mb-3">
                  <label htmlFor="pl-company" className="form-label">Approved company</label>
                  <select id="pl-company" className="form-select" value={companyId}
                          onChange={(e) => setCompanyId(e.target.value)}>
                    <option value="">Select a company...</option>
                    {companies.map((c) => (
                      <option key={c.id} value={c.id}>{c.name}{c.industry ? ` (${c.industry})` : ''}</option>
                    ))}
                  </select>
                </div>
              ) : (
                <div className="row g-3 mb-3">
                  <div className="col-md-6">
                    <label htmlFor="pl-c-name" className="form-label">Company name</label>
                    <input id="pl-c-name" className={cls('name')} value={company.name}
                           onChange={(e) => setCompany({ ...company, name: e.target.value })} />
                    <div className="invalid-feedback">{err('name')}</div>
                  </div>
                  <div className="col-md-6">
                    <label htmlFor="pl-c-industry" className="form-label">Industry</label>
                    <input id="pl-c-industry" className={cls('industry')} value={company.industry}
                           onChange={(e) => setCompany({ ...company, industry: e.target.value })} />
                    <div className="invalid-feedback">{err('industry')}</div>
                  </div>
                  <div className="col-md-6">
                    <label htmlFor="pl-c-address" className="form-label">Address</label>
                    <input id="pl-c-address" className={cls('address')} value={company.address}
                           onChange={(e) => setCompany({ ...company, address: e.target.value })} />
                    <div className="invalid-feedback">{err('address')}</div>
                  </div>
                  <div className="col-md-6">
                    <label htmlFor="pl-c-website" className="form-label">Website (optional)</label>
                    <input id="pl-c-website" className="form-control" value={company.website}
                           onChange={(e) => setCompany({ ...company, website: e.target.value })} />
                  </div>
                  <div className="col-12">
                    <label htmlFor="pl-c-desc" className="form-label">What the company does</label>
                    <textarea id="pl-c-desc" rows={3} className={cls('description')} value={company.description}
                              onChange={(e) => setCompany({ ...company, description: e.target.value })} />
                    <div className="invalid-feedback">{err('description')}</div>
                  </div>
                </div>
              )}

              <div className="row g-3">
                <div className="col-md-6">
                  <label htmlFor="pl-role" className="form-label">Internship role</label>
                  <input id="pl-role" className={cls('jobRole')} placeholder="e.g. Backend developer intern"
                         value={jobRole} onChange={(e) => setJobRole(e.target.value)} />
                  <div className="invalid-feedback">{err('jobRole')}</div>
                </div>
                <div className="col-md-3">
                  <label htmlFor="pl-start" className="form-label">Start date</label>
                  <input id="pl-start" type="date" className={cls('startDate')} value={startDate}
                         onChange={(e) => setStartDate(e.target.value)} />
                  <div className="invalid-feedback">{err('startDate')}</div>
                </div>
                <div className="col-md-3">
                  <label htmlFor="pl-end" className="form-label">End date</label>
                  <input id="pl-end" type="date" className={cls('endDate')} value={endDate}
                         onChange={(e) => setEndDate(e.target.value)} />
                  <div className="invalid-feedback">{err('endDate')}</div>
                </div>
                <div className="col-md-6">
                  <label htmlFor="pl-sup-name" className="form-label">Industry supervisor name</label>
                  <input id="pl-sup-name" className={cls('industrySupervisorName')} value={supName}
                         onChange={(e) => setSupName(e.target.value)} />
                  <div className="invalid-feedback">{err('industrySupervisorName')}</div>
                </div>
                <div className="col-md-6">
                  <label htmlFor="pl-sup-title" className="form-label">Designation (optional)</label>
                  <input id="pl-sup-title" className="form-control" value={supTitle}
                         onChange={(e) => setSupTitle(e.target.value)} />
                </div>
                <div className="col-md-6">
                  <label htmlFor="pl-sup-email" className="form-label">Industry supervisor email</label>
                  <input id="pl-sup-email" type="email" className={cls('industrySupervisorEmail')} value={supEmail}
                         onChange={(e) => setSupEmail(e.target.value)} />
                  <div className="invalid-feedback">{err('industrySupervisorEmail')}</div>
                </div>
                <div className="col-md-6">
                  <label htmlFor="pl-sup-phone" className="form-label">Phone (optional)</label>
                  <input id="pl-sup-phone" className="form-control" value={supPhone}
                         onChange={(e) => setSupPhone(e.target.value)} />
                </div>
              </div>

              <button type="submit" className="btn btn-primary mt-3" disabled={busy}>
                Submit application
              </button>
            </form>
          )}
        </>
      )}
    </div>
  );
}
