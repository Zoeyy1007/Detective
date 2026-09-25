'use client';

import { FormEvent, useCallback, useEffect, useState } from 'react';
import Link from 'next/link';
import {
  backstageApi, currentUser, type AuthUser, type BackstageMetrics, type BackstageUser,
} from '../creator-api';

type Section = 'users' | 'usage';

export default function BackstagePage() {
  const [admin, setAdmin] = useState<AuthUser | null>(null);
  const [users, setUsers] = useState<BackstageUser[]>([]);
  const [metrics, setMetrics] = useState<BackstageMetrics | null>(null);
  const [section, setSection] = useState<Section>('users');
  const [query, setQuery] = useState('');
  const [status, setStatus] = useState('Verifying backstage access…');
  const [busyId, setBusyId] = useState('');
  const [checking, setChecking] = useState(true);

  const loadUsers = useCallback(async (search = '') => {
    const result = await backstageApi.users(search);
    setUsers(result);
    setStatus(`${result.length} account${result.length === 1 ? '' : 's'} shown.`);
  }, []);

  useEffect(() => {
    let cancelled = false;
    currentUser().then(async (current) => {
      if (!current.backstageAdmin) throw new Error('This account does not have backstage access.');
      const [userList, usage] = await Promise.all([backstageApi.users(), backstageApi.metrics()]);
      if (cancelled) return;
      setAdmin(current); setUsers(userList); setMetrics(usage);
      setStatus(`${userList.length} accounts loaded.`);
    }).catch((error: Error) => {
      if (!cancelled) setStatus(error.message);
    }).finally(() => { if (!cancelled) setChecking(false); });
    return () => { cancelled = true; };
  }, []);

  async function search(event: FormEvent) {
    event.preventDefault(); setStatus('Searching accounts…');
    try { await loadUsers(query); }
    catch (error) { setStatus(error instanceof Error ? error.message : 'Could not search accounts.'); }
  }

  async function toggleCreator(user: BackstageUser) {
    const activated = !user.creatorActivated;
    if (!window.confirm(`${activated ? 'Grant' : 'Remove'} creator access for ${user.email}?`)) return;
    setBusyId(user.id); setStatus('Updating creator access…');
    try {
      const updated = await backstageApi.setCreatorAccess(user.id, activated);
      setUsers((current) => current.map((item) => item.id === updated.id ? updated : item));
      setStatus(`Creator access ${activated ? 'granted to' : 'removed from'} ${user.email}.`);
    } catch (error) {
      setStatus(error instanceof Error ? error.message : 'Could not update creator access.');
    } finally { setBusyId(''); }
  }

  if (checking) return <BackstageMessage text="Verifying backstage access…" />;
  if (!admin) return <BackstageMessage text={status} denied />;

  return <main className="backstage-shell">
    <header className="backstage-header">
      <div><p>GREYWICK PLATFORM / CONTROL ROOM</p><h1>Backstage</h1><small>Signed in as {admin.email}</small></div>
      <Link href="/">Return to story workshop</Link>
    </header>
    <nav className="backstage-tabs" aria-label="Backstage sections">
      <button className={section === 'users' ? 'active' : ''} onClick={() => setSection('users')}>User access</button>
      <button className={section === 'usage' ? 'active' : ''} onClick={() => setSection('usage')}>Usage metrics</button>
    </nav>

    {section === 'users' ? <section className="backstage-panel">
      <div className="backstage-panel-heading"><div><p>AUTHORIZATION</p><h2>Creator permissions</h2></div>
        <form onSubmit={search}><input aria-label="Search users" value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search email or name" /><button>Search</button></form>
      </div>
      <div className="backstage-table-wrap"><table><thead><tr><th>User</th><th>Account</th><th>Creator</th><th>Joined</th><th /></tr></thead><tbody>
        {users.map((user) => <tr key={user.id}><td><strong>{user.displayName}</strong><small>{user.email}</small></td><td>{user.accountEnabled ? 'Enabled' : 'Disabled'}</td><td><span className={user.creatorActivated ? 'permission-on' : 'permission-off'}>{user.creatorActivated ? 'Active' : 'Player only'}</span>{user.backstageAdmin && <small>Backstage admin</small>}</td><td>{formatDate(user.createdAt)}</td><td><button disabled={busyId === user.id || user.backstageAdmin} onClick={() => toggleCreator(user)}>{user.creatorActivated ? 'Remove creator' : 'Grant creator'}</button></td></tr>)}
      </tbody></table></div>
    </section> : <UsagePanel metrics={metrics} />}
    <footer className="backstage-status" role="status"><span />{status}</footer>
  </main>;
}

function UsagePanel({ metrics }: { metrics: BackstageMetrics | null }) {
  if (!metrics) return <section className="backstage-panel"><p>Usage metrics are unavailable.</p></section>;
  const summary = metrics.summary;
  const totalTokens = summary.promptTokens + summary.completionTokens;
  const cacheRate = summary.promptTokens ? summary.cachedInputTokens / summary.promptTokens : 0;
  return <section className="backstage-panel">
    <div className="backstage-panel-heading"><div><p>OPERATIONS</p><h2>Model usage</h2></div><small>Server metadata only · no dialogue content</small></div>
    <div className="backstage-metric-cards">
      <Metric label="Games" value={summary.games.toLocaleString()} />
      <Metric label="Dialogue calls" value={summary.dialogueCalls.toLocaleString()} />
      <Metric label="Total tokens" value={totalTokens.toLocaleString()} detail={`${summary.promptTokens.toLocaleString()} input · ${summary.completionTokens.toLocaleString()} output`} />
      <Metric label="Cache hit rate" value={`${(cacheRate * 100).toFixed(1)}%`} detail={`${summary.cachedInputTokens.toLocaleString()} cached`} />
      <Metric label="Average latency" value={formatMs(summary.averageAttemptMs)} detail={`Provider ${formatMs(summary.averageProviderMs)}`} />
      <Metric label="Failed attempts" value={summary.failedAttempts.toLocaleString()} />
    </div>
    <h3 className="backstage-table-title">Recent games</h3>
    <div className="backstage-table-wrap"><table><thead><tr><th>Game</th><th>Player</th><th>Calls</th><th>Tokens</th><th>Cached</th><th>Latency</th><th>Failures</th></tr></thead><tbody>
      {metrics.games.map((game) => <tr key={game.gameId}><td><strong>{game.storyTitle}</strong><small>{formatDate(game.startedAt)} · {game.status.toLowerCase()}</small></td><td>{game.playerEmail}</td><td>{game.dialogueCalls.toLocaleString()}</td><td>{(game.promptTokens + game.completionTokens).toLocaleString()}</td><td>{game.cachedInputTokens.toLocaleString()}</td><td>{formatMs(game.averageAttemptMs)}</td><td>{game.failedAttempts || '—'}</td></tr>)}
      {!metrics.games.length && <tr><td colSpan={7}>No games have been recorded.</td></tr>}
    </tbody></table></div>
    <h3 className="backstage-table-title">Recent dialogue attempts</h3>
    <div className="backstage-table-wrap"><table><thead><tr><th>Dialogue</th><th>Player</th><th>Status</th><th>Model</th><th>Tokens</th><th>Cached</th><th>Latency</th></tr></thead><tbody>
      {metrics.dialogues.map((dialogue) => <tr key={`${dialogue.turnId}-${dialogue.startedAt}`}><td><strong>{dialogue.characterName}</strong><small>{dialogue.storyTitle} · {formatDate(dialogue.startedAt)}</small></td><td>{dialogue.playerEmail}</td><td><span className={dialogue.status === 'COMPLETED' ? 'permission-on' : 'permission-off'}>{dialogue.status.toLowerCase()}</span></td><td>{dialogue.model || '—'}</td><td>{(dialogue.promptTokens + dialogue.completionTokens).toLocaleString()}<small>{dialogue.promptTokens.toLocaleString()} in · {dialogue.completionTokens.toLocaleString()} out</small></td><td>{dialogue.cachedInputTokens.toLocaleString()}</td><td>{formatMs(dialogue.attemptMs)}<small>Provider {formatMs(dialogue.providerMs)} · retrieval {formatMs(dialogue.retrievalMs)}</small></td></tr>)}
      {!metrics.dialogues.length && <tr><td colSpan={7}>No dialogue attempts have been recorded.</td></tr>}
    </tbody></table></div>
  </section>;
}

function Metric({ label, value, detail }: { label: string; value: string; detail?: string }) {
  return <article><span>{label}</span><b>{value}</b><small>{detail || '—'}</small></article>;
}

function BackstageMessage({ text, denied = false }: { text: string; denied?: boolean }) {
  return <main className="login-shell"><section className="backstage-message"><p>{denied ? 'ACCESS DENIED' : 'BACKSTAGE'}</p><h1>{text}</h1><Link href="/">Return to creator sign in</Link></section></main>;
}

function formatDate(value: string) {
  return new Date(value).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

function formatMs(value: number | null) {
  return value === null ? '—' : `${Math.round(value).toLocaleString()} ms`;
}
