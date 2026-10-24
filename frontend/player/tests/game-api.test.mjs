import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import ts from "typescript";

const moduleUrl = (source) => "data:text/javascript;base64," + Buffer.from(ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext },
}).outputText).toString("base64");

async function api() {
  const data = moduleUrl(await readFile(new URL("../lib/game-data.ts", import.meta.url), "utf8"));
  const source = (await readFile(new URL("../lib/game-api.ts", import.meta.url), "utf8"))
    .replace('from "./game-data"', 'from "' + data + '"');
  return import(moduleUrl(source + "\n// " + crypto.randomUUID()));
}

const detail = {
  id: "story-uuid", slug: "new-third-case", number: 3, code: "CASE-3", title: "Third Case",
  versionId: "version-1", version: 1, introMarkdown: "Version one introduction",
  initialCharacterKey: "witness", totalEvidence: 8,
  characters: [{ key: "witness", name: "Witness", type: "WITNESS", openingMessage: "Hello." }],
};
const game = {
  id: "owned-game", storyId: detail.slug, storyVersionId: detail.versionId,
  storyVersion: 1, status: "ACTIVE", unlockedEvidence: ["initial"],
};
const summary = { ...detail, initialEvidenceCount: 1, characterCount: 1 };

function server(t, handler) {
  const calls = [];
  t.mock.method(globalThis, "fetch", async (url, init = {}) => {
    const path = new URL(url).pathname;
    calls.push({ path, ...init });
    return handler(path, init);
  });
  return calls;
}

test("loads a newly published case with an arbitrary slug from the backend", async (t) => {
  server(t, (path) => {
    assert.equal(path, "/api/stories");
    return Response.json([summary]);
  });
  const client = await api();
  const stories = await client.listStories();
  assert.equal(stories[0].slug, "new-third-case");
});

test("resumes the game's pinned version without requesting the latest publication", async (t) => {
  const calls = server(t, (path) => {
    if (path === "/api/games") return Response.json([game]);
    if (path === "/api/games/owned-game/story") return Response.json(detail);
    if (path === "/api/games/owned-game/evidence") return Response.json([{ evidenceId: "initial", title: "Initial report" }]);
    if (path === "/api/games/owned-game/conversations") return Response.json([]);
    assert.fail("Unexpected request: " + path);
  });
  const client = await api();
  const result = await client.loadPlayableCase(detail.slug, game.id);
  assert.equal(result.story.versionId, "version-1");
  assert.equal(result.story.introMarkdown, "Version one introduction");
  assert.deepEqual(result.evidence.map((item) => item.evidenceId), ["initial"]);
  assert.equal(calls.filter((call) => call.method === "POST").length, 0);
});

test("creates a game for a new case and ignores a cached game absent from the account", async (t) => {
  const calls = server(t, (path, init) => {
    if (path === "/api/games" && init.method !== "POST") return Response.json([]);
    if (path === "/api/auth/csrf") return Response.json({ token: "csrf-token" });
    if (path === "/api/games" && init.method === "POST") {
      assert.equal(JSON.parse(init.body).storyId, detail.slug);
      assert.equal(init.headers["X-XSRF-TOKEN"], "csrf-token");
      assert.equal(init.credentials, "include");
      return Response.json(game);
    }
    if (path === "/api/games/owned-game/story") return Response.json(detail);
    if (path === "/api/games/owned-game/evidence" || path === "/api/games/owned-game/conversations") return Response.json([]);
    assert.fail("Unexpected request: " + path);
  });
  const client = await api();
  const result = await client.loadPlayableCase(detail.slug, "another-account-game");
  assert.equal(result.game.id, game.id);
  assert.equal(calls.filter((call) => call.method === "POST").length, 1);
  assert.ok(calls.every((call) => !call.path.includes("another-account-game")));
});

test("game discovery failures surface without creating another game", async (t) => {
  const calls = server(t, () => Response.json({ message: "Database unavailable" }, { status: 503 }));
  const client = await api();
  await assert.rejects(client.loadPlayableCase(detail.slug), /Database unavailable/);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].method, undefined);
});

test("initializes a visitor with cookie credentials and a CSRF token", async (t) => {
  server(t, (path, init) => {
    assert.equal(init.credentials, "include");
    if (path === "/api/auth/me") return Response.json({}, { status: 401 });
    if (path === "/api/auth/csrf") return Response.json({ token: "csrf-token" });
    assert.equal(path, "/api/auth/visitor");
    assert.equal(init.headers["X-XSRF-TOKEN"], "csrf-token");
    return Response.json({ userId: "guest-id", guest: true });
  });
  const client = await api();
  assert.equal((await client.ensureVisitor()).guest, true);
});
