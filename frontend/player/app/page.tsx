"use client";

import { type FormEvent, useEffect, useState } from "react";
import Link from "next/link";
import { ensureVisitor, listGames, login, logout, register, requestPasswordReset, type AuthUser } from "../lib/game-api";
import { initialEvidenceFor, stories, type StoryId } from "../lib/game-data";

type SaveSnapshot = {
  hasSave: boolean;
  evidenceCount: number;
  interviewMessages: number;
  caseSolved: boolean;
  savedAt?: string;
};

const LEGACY_STORY_ONE_KEY = "greywick-case-gr01";
const saveKey = (storyId: StoryId) => `detective-save-${storyId}`;
const gameKey = (storyId: StoryId) => `detective-game-${storyId}`;
const storyDescriptions: Record<StoryId, string> = {
  "the-silent-return": "A librarian is found dead in a locked community garden. Follow financial records, private loyalties, and a trail built to frame the wrong suspect.",
  "the-meridian-echo": "A documentarian dies inside a sealed acoustic booth at an isolated observatory. Reconcile drifting clocks, altered audio, and a fourteen-year-old disappearance.",
};

function parseSave(value: string | null) {
  if (!value) return null;
  try {
    const parsed = JSON.parse(value) as Record<string, unknown>;
    return parsed && typeof parsed === "object" ? parsed : null;
  } catch {
    return null;
  }
}

function messageCount(save: Record<string, unknown> | null) {
  if (!save?.conversations || typeof save.conversations !== "object") return 0;
  return Object.values(save.conversations as Record<string, unknown>).reduce<number>((total, thread) => total + (Array.isArray(thread) ? thread.length : 0), 0);
}

export default function CaseLibrary() {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [checkingAuth, setCheckingAuth] = useState(true);
  const [authOpen, setAuthOpen] = useState(false);
  const [snapshots, setSnapshots] = useState<Partial<Record<StoryId, SaveSnapshot>>>({});

  useEffect(() => {
    ensureVisitor().then(setUser).catch(() => setUser(null)).finally(() => setCheckingAuth(false));
  }, []);

  useEffect(() => {
    if (!user) return;
    let cancelled = false;
    const timer = window.setTimeout(() => {
      void (async () => {
        const games = await listGames();
        const next: Partial<Record<StoryId, SaveSnapshot>> = {};
        await Promise.all(stories.map(async (story) => {
          const current = parseSave(localStorage.getItem(saveKey(story.id)));
          const legacy = story.id === "the-silent-return" ? parseSave(localStorage.getItem(LEGACY_STORY_ONE_KEY)) : null;
          const game = games.find((candidate) => candidate.storyId === story.id && candidate.status !== "ABANDONED") ?? null;
          if (game) localStorage.setItem(gameKey(story.id), game.id);
          const savedAt = game?.updatedAt
            || (typeof current?.savedAt === "string" ? current.savedAt : typeof legacy?.savedAt === "string" ? legacy.savedAt : undefined);
          next[story.id] = {
            hasSave: Boolean(game),
            evidenceCount: game?.unlockedEvidence.length ?? initialEvidenceFor(story.id).length,
            interviewMessages: Math.max(messageCount(current), messageCount(legacy)),
            caseSolved: Boolean(game?.caseSolved),
            savedAt,
          };
        }));
        if (!cancelled) setSnapshots(next);
      })().catch(() => { if (!cancelled) setSnapshots({}); });
    }, 0);
    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [user]);

  if (checkingAuth) return <main className="login-shell"><div className="portal-loading"><span />Opening the case terminal…</div></main>;
  if (!user) return <main className="login-shell"><div className="portal-loading">The case service is unavailable.</div></main>;
  if (authOpen) return <PlayerLogin guest={user.guest} onLogin={(next) => { setUser(next); setAuthOpen(false); }} onCancel={() => setAuthOpen(false)} />;

  return (
    <main className="case-library">
      <header className="library-titlebar">
        <div className="window-mark" aria-hidden="true"><span /><span /><span /></div>
        <div><span>DETECTIVE /</span> CASE TERMINAL</div>
        <p>POSTGRESQL CASE FILES · AUTO-SAVED</p>
        {user.guest
          ? <button className="library-account" onClick={() => setAuthOpen(true)}>{user.displayName}<span>SAVE PROGRESS</span></button>
          : <button className="library-account" title={user.email || undefined} onClick={async () => { await logout(); setUser(await ensureVisitor()); }}>{user.displayName}<span>SIGN OUT</span></button>}
      </header>

      <section className="library-content">
        <div className="library-intro">
          <p>CASE LIBRARY</p>
          <h1>Select an investigation.</h1>
          <span>Each investigation has an isolated Java-owned game session. Evidence progress and case events are persisted in PostgreSQL.</span>
        </div>

        <div className="case-grid">
          {stories.map((story) => {
            const snapshot = snapshots[story.id];
            const initialCount = initialEvidenceFor(story.id).length;
            const evidenceCount = snapshot?.evidenceCount ?? initialCount;
            return (
              <article className="case-card" key={story.id}>
                <div className="case-card-number">CASE {String(story.number).padStart(2, "0")}</div>
                <div className="case-card-heading">
                  <div><p>{story.locationLabel.toUpperCase()} · {story.code}</p><h2>{story.title}</h2></div>
                  <span className={snapshot?.caseSolved ? "closed" : "active"}>{snapshot?.caseSolved ? "SOLVED" : snapshot?.hasSave ? "ACTIVE" : "UNOPENED"}</span>
                </div>
                <p className="case-card-summary">{storyDescriptions[story.id]}</p>
                <dl>
                  <div><dt>Victim</dt><dd>{story.victimName}</dd></div>
                  <div><dt>Location</dt><dd>{story.location}</dd></div>
                  <div><dt>Incident window</dt><dd>{story.window}</dd></div>
                  <div><dt>People to question</dt><dd>{story.roles.length - 1}</dd></div>
                </dl>
                <div className="case-card-progress">
                  <div><span>DISCOVERED RECORDS</span><b>{evidenceCount} / {story.evidence.length}</b></div>
                  <div className="progress-track"><i style={{ width: `${Math.round(evidenceCount / story.evidence.length * 100)}%` }} /></div>
                  {snapshot?.hasSave && <small>{snapshot.interviewMessages} saved dialogue entries{snapshot.savedAt ? ` · saved ${new Date(snapshot.savedAt).toLocaleDateString()}` : ""}</small>}
                </div>
                <Link href={`/case?story=${story.id}`} onClick={() => localStorage.setItem("detective-active-story", story.id)}>
                  {snapshot?.hasSave ? "CONTINUE CASE" : "OPEN CASE"}<span aria-hidden="true">→</span>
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
