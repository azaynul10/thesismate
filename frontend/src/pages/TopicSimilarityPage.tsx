import { FormEvent, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { TRACK_LABELS } from '../api/groups';
import {
  LEVEL_CLASS,
  RegisteredTopic,
  SOURCE_LABEL,
  SimilarityResult,
  similarityApi,
} from '../api/similarity';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

// F14: a student types a title and abstract, sees the most similar existing topics (TF-IDF cosine similarity),
// and may register the topic for the group. A similar topic is a warning for human review, never a block.
export default function TopicSimilarityPage({ user, authChecked }: Props) {
  const [title, setTitle] = useState('');
  const [abstractText, setAbstractText] = useState('');
  const [result, setResult] = useState<SimilarityResult | null>(null);
  const [mine, setMine] = useState<RegisteredTopic | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const isStudent = user?.role === 'STUDENT';

  useEffect(() => {
    if (!isStudent) return;
    similarityApi
      .mine()
      .then((t) => setMine(t ?? null))
      .catch(() => setMine(null));
  }, [isStudent]);

  if (!authChecked) return null;
  if (!isStudent) return <Navigate to="/login" replace />;

  async function check(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      setResult(await similarityApi.check({ title, abstractText }));
    } catch (err) {
      setResult(null);
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  async function register() {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await similarityApi.register({ title, abstractText });
      setMine(saved.topic);
      setResult(saved.similarity);
      setNotice('Topic registered for your group.');
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  function loadMine() {
    if (!mine) return;
    setTitle(mine.title);
    setAbstractText(mine.abstractText);
    setResult(null);
  }

  return (
    <div>
      <h1 className="h3 mb-1">Research topic similarity check</h1>
      <p className="text-secondary">
        Compare your title and abstract with topics that already exist. The list is a warning for you and your
        supervisor to review. It is not plagiarism detection and it never blocks you.
      </p>

      {error && <div className="alert alert-danger">{error}</div>}
      {notice && <div className="alert alert-success">{notice}</div>}

      {mine && (
        <div className="card mb-3">
          <div className="card-body d-flex justify-content-between align-items-start gap-3">
            <div>
              <div className="small text-secondary">Your group&apos;s registered topic</div>
              <div className="fw-semibold">{mine.title}</div>
            </div>
            <button type="button" className="btn btn-outline-secondary btn-sm" onClick={loadMine}>
              Load into the form
            </button>
          </div>
        </div>
      )}

      <form onSubmit={check} className="card card-body mb-3">
        <div className="mb-3">
          <label htmlFor="topic-title" className="form-label">Title</label>
          <input
            id="topic-title"
            className="form-control"
            maxLength={200}
            value={title}
            onChange={(e) => setTitle(e.target.value)}
            required
          />
        </div>
        <div className="mb-3">
          <label htmlFor="topic-abstract" className="form-label">Abstract</label>
          <textarea
            id="topic-abstract"
            className="form-control"
            rows={6}
            maxLength={3000}
            value={abstractText}
            onChange={(e) => setAbstractText(e.target.value)}
            required
          />
          <div className="form-text">At least 30 characters.</div>
        </div>
        <div className="d-flex gap-2">
          <button type="submit" className="btn btn-primary" disabled={busy}>
            Check similarity
          </button>
          <button type="button" className="btn btn-outline-primary" disabled={busy} onClick={register}>
            Register as my group&apos;s topic
          </button>
        </div>
      </form>

      {result && (
        <div>
          {result.warning ? (
            <div className="alert alert-warning">
              Similar topics were found. Please review them with your supervisor before you continue.
            </div>
          ) : (
            <div className="alert alert-success">No similar topic found among {result.comparedWith} compared.</div>
          )}
          {result.matches.map((m, i) => (
            <div className="card mb-2" key={`${m.source}-${i}`}>
              <div className="card-body">
                <div className="d-flex justify-content-between align-items-start gap-2">
                  <div>
                    <div className="fw-semibold">{m.title}</div>
                    <div className="small text-secondary">
                      {SOURCE_LABEL[m.source]} · {TRACK_LABELS[m.track]} · {m.semester}
                    </div>
                  </div>
                  <span className={`badge ${LEVEL_CLASS[m.level]}`}>
                    {m.scorePercent}% {m.level.toLowerCase()}
                  </span>
                </div>
                <p className="mb-0 mt-2 small">{m.excerpt}</p>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
