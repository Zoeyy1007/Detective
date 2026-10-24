"use client";

import { type FormEvent, useEffect, useState } from "react";
import Link from "next/link";
import { ensureVisitor, listGames, listStories, login, logout, register, requestPasswordReset, type AuthUser, type GameState } from "../lib/game-api";
import type { StorySummary } from "../lib/game-data";

export default function CaseLibrary() {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [checkingAuth, setCheckingAuth] = useState(true);
  const [authOpen, setAuthOpen] = useState(false);
  const [stories, setStories] = useState<StorySummary[]>([]);
  const [games, setGames] = useState<GameState[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let cancelled = false;
    ensureVisitor().then((next) => { if (!cancelled) setUser(next); })
      .catch((reason) => { if (!cancelled) setError(reason instanceof Error ? reason.message : "The case service is unavailable."); })
      .finally(() => { if (!cancelled) setCheckingAuth(false); });
    return () => { cancelled = true; };
  }, [reload]);

  useEffect(() => {
    if (!user) return;
    let cancelled = false;
    Promise.all([listStories(), listGames()]).then(([published, ownedGames]) => {
      if (cancelled) return;
      setStories(published);
      setGames(ownedGames);
      setError("");
    }).catch((reason) => {
      if (!cancelled) setError(reason instanceof Error ? reason.message : "Could not load published cases.");
    }).finally(() => { if (!cancelled) setLoading(false); });
    return () => { cancelled = true; };
  }, [user, reload]);

  if (checkingAuth) return <main className="login-shell"><div className="portal-loading"><span />Opening the case terminal…</div></main>;
  if (!user) return <main className="login-shell"><div className="portal-loading" role="alert">{error || "The case service is unavailable."}<button onClick={() => { setCheckingAuth(true); setReload((value) => value + 1); }}>Retry</button></div></main>;
  if (authOpen) return <PlayerLogin guest={user.guest} onLogin={(next) => { setLoading(true); setGames([]); setUser(next); setAuthOpen(false); }} onCancel={() => setAuthOpen(false)} />;

  return (
    <main className="case-library">
      <header className="library-titlebar">
        <div className="window-mark" aria-hidden="true"><span /><span /><span /></div>
        <div><span>DETECTIVE /</span> CASE TERMINAL</div>
        <p>POSTGRESQL CASE FILES · AUTO-SAVED</p>
        {user.guest
          ? <button className="library-account" onClick={() => setAuthOpen(true)}>{user.displayName}<span>SAVE PROGRESS</span></button>
          : <button className="library-account" title={user.email || undefined} onClick={async () => {
            try { await logout(); setLoading(true); setGames([]); setUser(await ensureVisitor()); }
            catch (reason) { setError(reason instanceof Error ? reason.message : "Could not sign out."); }
          }}>{user.displayName}<span>SIGN OUT</span></button>}
      </header>

      <section className="library-content">
        <div className="library-intro">
          <p>CASE LIBRARY</p>
          <h1>Select an investigation.</h1>
          <span>Choose a published case. Your evidence and interviews are saved as you investigate.</span>
        </div>
        {loading && <p role="status">Loading published cases…</p>}
        {error && <p role="alert">{error} <button onClick={() => { setLoading(true); setReload((value) => value + 1); }}>Retry</button></p>}
        {!loading && !error && !stories.length && <p>No published cases are available yet.</p>}
        <div className="case-grid">
          {!loading && stories.map((story) => {
            const game = games.find((candidate) => candidate.storyId === story.slug && candidate.status !== "ABANDONED");
            const evidenceCount = game?.unlockedEvidence.length ?? story.initialEvidenceCount;
            const total = game?.totalEvidence ?? story.totalEvidence;
            return (
              <article className="case-card" key={story.id}>
                <div className="case-card-number">CASE {String(story.number).padStart(2, "0")}</div>
                <div className="case-card-heading">
                  <div><p>{story.locationLabel?.toUpperCase()} · {story.code}</p><h2>{story.title}</h2></div>
                  <span className={game?.caseSolved ? "closed" : "active"}>{game?.caseSolved ? "SOLVED" : game ? "ACTIVE" : "UNOPENED"}</span>
                </div>
                <p className="case-card-summary">{story.description}</p>
                <dl>
                  <div><dt>Victim</dt><dd>{story.victimName || "—"}</dd></div>
                  <div><dt>Location</dt><dd>{story.incidentLocation || "—"}</dd></div>
                  <div><dt>Incident window</dt><dd>{story.incidentWindow || "—"}</dd></div>
                  <div><dt>People to question</dt><dd>{story.characterCount}</dd></div>
                </dl>
                <div className="case-card-progress">
                  <div><span>DISCOVERED RECORDS</span><b>{evidenceCount} / {total}</b></div>
                  <div className="progress-track"><i style={{ width: `${total ? Math.round(evidenceCount / total * 100) : 0}%` }} /></div>
                  {game && <small>Saved {new Date(game.updatedAt).toLocaleDateString()}</small>}
                </div>
                <Link href={`/case?story=${encodeURIComponent(story.slug)}${game ? `&game=${encodeURIComponent(game.id)}` : ""}`}>
                  {game ? "CONTINUE CASE" : "OPEN CASE"}<span aria-hidden="true">→</span>
                </Link>
              </article>
            );
          })}
        </div>
        <footer className="library-footer">Game progress, evidence, facts, events, and interviews are stored by the Java backend. Investigator notes remain device-local.</footer>
      </section>
    </main>
  );
}

function PlayerLogin({ guest, onLogin, onCancel }: { guest: boolean; onLogin: (user: AuthUser) => void; onCancel: () => void }) {
  const [registering, setRegistering] = useState(false);
  const [forgotten, setForgotten] = useState(false);
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState("");
  const creatorUrl = process.env.NEXT_PUBLIC_CREATOR_URL || "http://localhost:3001";

  async function submit(event: FormEvent) {
    event.preventDefault(); setBusy(true); setError("");
    try {
      if (forgotten) {
        await requestPasswordReset(email);
        setNotice("If that account exists, a password reset link has been sent.");
        return;
      }
      if (registering && password !== confirmPassword) throw new Error("Passwords do not match.");
      onLogin(registering
        ? await register(email, displayName, password)
        : await login(email, password));
    }
    catch (reason) { setError(reason instanceof Error ? reason.message : registering ? "Could not create account." : "Could not sign in."); }
    finally { setBusy(false); }
  }

  function switchMode() {
    setRegistering((current) => !current);
    setForgotten(false);
    setPassword("");
    setConfirmPassword("");
    setError("");
  }

  return <main className="login-shell player-login-shell">
    <section className="login-window">
      <header><div className="window-mark" aria-hidden="true"><span /><span /><span /></div><p>DETECTIVE / PLAYER ACCESS</p><small>SECURE CASE TERMINAL</small></header>
      <div className="login-body">
        <div className="login-seal">D</div>
        <p className="login-kicker">GREYWICK INVESTIGATIONS</p>
        <h1>{forgotten ? "Recover your account." : registering ? "Protect your case files." : "Return to your cases."}</h1>
        <p className="login-intro">{forgotten
          ? "Enter your email address and we will send a one-time reset link."
          : registering
            ? "Create an account without losing the investigation in this browser."
            : guest ? "Sign in to an existing account. Guest case files are not merged into it." : "Sign in to access your investigations."}</p>
        <form onSubmit={submit}>
          {registering && !forgotten && <label><span>Display name</span><input type="text" autoComplete="name" maxLength={160} required value={displayName} onChange={(event) => setDisplayName(event.target.value)} placeholder="Detective name" /></label>}
          <label><span>Email address</span><input type="email" autoComplete="email" required value={email} onChange={(event) => setEmail(event.target.value)} placeholder="detective@example.com" /></label>
          {!forgotten && <label><span>Password</span><input type="password" autoComplete={registering ? "new-password" : "current-password"} minLength={registering ? 15 : undefined} maxLength={128} required value={password} onChange={(event) => setPassword(event.target.value)} placeholder="Your password" /></label>}
          {registering && !forgotten && <label><span>Confirm password</span><input type="password" autoComplete="new-password" minLength={15} maxLength={128} required value={confirmPassword} onChange={(event) => setConfirmPassword(event.target.value)} placeholder="Repeat your password" /></label>}
          {error && <p className="login-error" role="alert">{error}</p>}
          {notice && <p className="login-intro" role="status">{notice}</p>}
          <button className="login-primary" disabled={busy}>{busy ? "VERIFYING…" : forgotten ? "SEND RESET LINK" : registering ? "CREATE ACCOUNT" : "LOGIN"}<b>→</b></button>
        </form>
        {!forgotten && <button className="login-mode-switch" type="button" onClick={switchMode}>
          {registering ? "Already have an account? Sign in" : "New detective? Create an account"}
        </button>}
        {!registering && <button className="login-mode-switch" type="button" onClick={() => { setForgotten((value) => !value); setError(""); setNotice(""); }}>{forgotten ? "Back to sign in" : "Forgot password?"}</button>}
        <button className="login-mode-switch" type="button" onClick={onCancel}>Continue as guest</button>
        <a className="creator-login-link" href={creatorUrl}>Creator login</a>
      </div>
      <footer><span><i /> JAVA API</span><span>POSTGRESQL PERSISTENCE</span></footer>
    </section>
  </main>;
}
