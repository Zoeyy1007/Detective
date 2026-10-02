"use client";

import Link from "next/link";
import { type FormEvent, useState } from "react";
import { resetPassword } from "../../lib/game-api";

export default function ResetPasswordPage() {
  const [token] = useState(() => typeof window === "undefined"
    ? ""
    : new URLSearchParams(window.location.search).get("token") || "");
  const [password, setPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [error, setError] = useState("");
  const [complete, setComplete] = useState(false);
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setError("");
    if (!token) { setError("This password reset link is incomplete."); return; }
    if (password !== confirmation) { setError("Passwords do not match."); return; }
    setBusy(true);
    try {
      await resetPassword(token, password);
      setComplete(true);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Password could not be reset.");
    } finally {
      setBusy(false);
    }
  }

  return <main className="login-shell player-login-shell">
    <section className="login-window">
      <header><div className="window-mark" aria-hidden="true"><span /><span /><span /></div><p>DETECTIVE / ACCOUNT RECOVERY</p><small>SECURE CASE TERMINAL</small></header>
      <div className="login-body">
        <div className="login-seal">D</div>
        <p className="login-kicker">GREYWICK INVESTIGATIONS</p>
        <h1>{complete ? "Password updated." : "Choose a new password."}</h1>
        {complete
          ? <><p className="login-intro">Your other sessions were signed out. You can now return and sign in.</p><Link className="login-primary" href="/">RETURN TO SIGN IN <b>→</b></Link></>
          : <form onSubmit={submit}>
              <label><span>New password</span><input type="password" autoComplete="new-password" minLength={15} maxLength={128} required value={password} onChange={(event) => setPassword(event.target.value)} /></label>
              <label><span>Confirm password</span><input type="password" autoComplete="new-password" minLength={15} maxLength={128} required value={confirmation} onChange={(event) => setConfirmation(event.target.value)} /></label>
              {error && <p className="login-error" role="alert">{error}</p>}
              <button className="login-primary" disabled={busy}>{busy ? "UPDATING…" : "RESET PASSWORD"}<b>→</b></button>
            </form>}
      </div>
    </section>
  </main>;
}
