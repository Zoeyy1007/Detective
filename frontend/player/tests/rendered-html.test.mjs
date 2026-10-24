import assert from "node:assert/strict";
import { readFile, readdir } from "node:fs/promises";
import test from "node:test";

async function worker() {
  const workerUrl = new URL("../dist/server/index.js", import.meta.url);
  workerUrl.searchParams.set("test", `${process.pid}-${Date.now()}-${Math.random()}`);
  return (await import(workerUrl.href)).default;
}

const env = { ASSETS: { fetch: async () => new Response("Not found", { status: 404 }) } };
const context = { waitUntil() {}, passThroughOnException() {} };
test("server-renders the authenticated application shell", async () => {
  const app = await worker();
  const response = await app.fetch(new Request("http://localhost/", { headers: { accept: "text/html" } }), env, context);
  assert.equal(response.status, 200);
  const html = await response.text();
  assert.match(html, /<title>Detective Case Terminal<\/title>/i);
  assert.match(html, /Opening the case terminal/);

  const caseResponse = await app.fetch(new Request("http://localhost/case?story=the-silent-return", { headers: { accept: "text/html" } }), env, context);
  assert.equal(caseResponse.status, 200);
  const caseHtml = await caseResponse.text();
  assert.match(caseHtml, /THE SILENT RETURN/);
  assert.match(caseHtml, /FOUND EVIDENCE/);
  assert.match(caseHtml, /Case Assistant/);
  assert.doesNotMatch(`${html}${caseHtml}`, /codex-preview|SkeletonPreview|react-loading-skeleton/);
});

test("keeps source story packages isolated while exposing only client-safe metadata", async () => {
  const [general, storyOneFacts, storyTwoFacts, storyOneManifestText, storyTwoManifestText, casePage, generator, generatedStoryData] = await Promise.all([
    readFile(new URL("../../../backend/src/main/resources/story-packages/agents/GAME_INSTRUCTIONS.md", import.meta.url), "utf8"),
    readFile(new URL("../../../backend/src/main/resources/story-packages/stories/the_silent_return/PUBLIC_FACTS.md", import.meta.url), "utf8"),
    readFile(new URL("../../../backend/src/main/resources/story-packages/stories/the_meridian_echo/PUBLIC_FACTS.md", import.meta.url), "utf8"),
    readFile(new URL("../../../backend/src/main/resources/story-packages/stories/the_silent_return/manifest.json", import.meta.url), "utf8"),
    readFile(new URL("../../../backend/src/main/resources/story-packages/stories/the_meridian_echo/manifest.json", import.meta.url), "utf8"),
    readFile(new URL("../app/case/page.tsx", import.meta.url), "utf8"),
    readFile(new URL("../scripts/generate-case-data.mjs", import.meta.url), "utf8"),
    readFile(new URL("../lib/generated-story-data.ts", import.meta.url), "utf8"),
  ]);
  const storyOne = JSON.parse(storyOneManifestText);
  const storyTwo = JSON.parse(storyTwoManifestText);
  for (const [folder, manifest] of [["the_silent_return", storyOne], ["the_meridian_echo", storyTwo]]) {
    const roles = (await readdir(new URL(`../../../backend/src/main/resources/story-packages/stories/${folder}/roles/`, import.meta.url))).filter((name) => name.endsWith(".md")).map((name) => name.replace(/\.md$/, "")).sort();
    const evidence = (await readdir(new URL(`../../../backend/src/main/resources/story-packages/evidence/${folder}/`, import.meta.url))).filter((name) => /^\d{2}-.+\.md$/.test(name) && !name.startsWith("00-")).map((name) => name.replace(/\.md$/, "")).sort();
    assert.deepEqual(roles, manifest.roles.map((item) => item.id).sort());
    assert.deepEqual(evidence, manifest.evidence.map((item) => item.id).sort());
  }
  assert.equal(storyOne.roles.length, 9);
  assert.equal(storyTwo.roles.length, 11);
  assert.doesNotMatch(general, /Greywick|Mia Calder|Pelagos|Mara Ellison|Tessa Ward|Celia Voss/);
  assert.match(storyOneFacts, /NC 4BG-118/);
  assert.match(storyTwoFacts, /6 minutes 40 seconds fast/);
  assert.doesNotMatch(generatedStoryData, /culpritRoleId|confessionVerbs|demoReply|promptMarkdown/);
  assert.doesNotMatch(generator, /GAME_INSTRUCTIONS|generated-agent-prompts|generated-story-secrets|generated-evidence-content/);
  assert.match(casePage, /getConversations/);
  assert.match(casePage, /importConversations/);
});

test("delegates game state, chat, prompt construction, and conversation memory to Java", async () => {
  const [casePage, gameApi, chatRoute, envExample, loginPage] = await Promise.all([
    readFile(new URL("../app/case/page.tsx", import.meta.url), "utf8"),
    readFile(new URL("../lib/game-api.ts", import.meta.url), "utf8"),
    readFile(new URL("../app/api/chat/route.ts", import.meta.url), "utf8"),
    readFile(new URL("../.env.example", import.meta.url), "utf8"),
    readFile(new URL("../app/page.tsx", import.meta.url), "utf8"),
  ]);
  assert.match(casePage, /createGame/);
  assert.match(casePage, /applyGameCommand/);
  assert.match(gameApi, /\/api\/games/);
  assert.match(gameApi, /characters\/\$\{encodeURIComponent\(characterId\)\}\/messages/);
  assert.match(chatRoute, /sendCharacterMessage/);
  assert.match(casePage, /crypto\.randomUUID\(\)/);
  assert.match(chatRoute, /clientTurnId/);
  assert.match(gameApi, /clientTurnId/);
  assert.match(gameApi, /\/api\/auth\/register/);
  assert.match(loginPage, /Create an account/);
  assert.match(gameApi, /\/api\/auth\/visitor/);
  assert.match(gameApi, /credentials: "include"/);
  assert.match(gameApi, /X-XSRF-TOKEN/);
  assert.match(gameApi, /request<GameState\[]>\("\/api\/games"\)/);
  assert.match(casePage, /pendingTurn/);
  assert.match(casePage, /getDialogueTurnStatus/);
  assert.doesNotMatch(gameApi, /localStorage\.setItem\(tokenKey/);
  assert.match(chatRoute, /request\.headers\.get\("cookie"\)/);
  assert.match(chatRoute, /shouldCompact: result\.shouldCompact/);
  assert.doesNotMatch(gameApi, /clientTurnId\?: string/);
  assert.doesNotMatch(`${casePage}${chatRoute}${envExample}`, /OPENAI_API_KEY|LLM_API_KEY|generated-agent-prompts|promptMarkdown/);
  assert.doesNotMatch(`${casePage}${chatRoute}`, /progressToken|signProgress|verifyProgress/);
});
