'use client';

import { FormEvent, useEffect, useState } from 'react';
import { CreatorDashboard } from './creator-dashboard';
import { clearAuthToken, currentUser, getAuthToken, login, type AuthUser } from './creator-api';

const playerUrl = process.env.NEXT_PUBLIC_PLAYER_URL || 'http://localhost:3000';

export default function Home() {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [checking, setChecking] = useState(true);

  useEffect(() => {
    if (!getAuthToken()) { queueMicrotask(() => setChecking(false)); return; }
    currentUser().then((current) => {
      if (!current.creatorActivated) clearAuthToken();
      else setUser(current);
    }).catch(clearAuthToken).finally(() => setChecking(false));
  }, []);

  if (checking) return <PortalLoading label="Opening the story workshop…" />;
  if (!user) return <CreatorLogin onLogin={setUser} />;
  return <CreatorDashboard user={user} onLogout={() => setUser(null)} />;
}

function CreatorLogin({ onLogin }: { onLogin: (user: AuthUser) => void }) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError('');
    try { onLogin(await login(email, password)); }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Could not sign in.'); }
    finally { setBusy(false); }
  }

  return <main className="login-shell creator-login-shell">
    <section className="login-window">
      <header><div className="window-mark"><span /><span /><span /></div><p>DETECTIVE / CREATOR ACCESS</p><small>SECURE STORY WORKSHOP</small></header>
      <div className="login-body">
        <div className="login-brand"><span>G</span><div><p>GREYWICK PLATFORM</p><h1>Creator sign in</h1></div></div>
        <p className="login-intro">Enter an account with creator access to author cases and save them to PostgreSQL.</p>
        <form onSubmit={submit}>
          <label><span>Email address</span><input type="email" autoComplete="email" required value={email} onChange={(event) => setEmail(event.target.value)} placeholder="creator@example.com" /></label>
          <label><span>Password</span><input type="password" autoComplete="current-password" required value={password} onChange={(event) => setPassword(event.target.value)} placeholder="Your password" /></label>
          {error && <p className="login-error" role="alert">{error}</p>}
          <button className="login-primary" disabled={busy}>{busy ? 'VERIFYING…' : 'ENTER STORY WORKSHOP'}<b>→</b></button>
        </form>
        <a className="portal-switch" href={playerUrl}>Return to player login</a>
      </div>
      <footer><span><i /> JAVA API</span><span>ACCOUNT-OWNED STORIES</span></footer>
    </section>
  </main>;
}

function PortalLoading({ label }: { label: string }) {
  return <main className="login-shell"><div className="portal-loading"><span className="spinner" />{label}</div></main>;
}
