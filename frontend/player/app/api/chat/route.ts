import { GameApiError, sendCharacterMessage } from "../../../lib/game-api";

export async function POST(request: Request) {
  const started = performance.now();
  const text = await request.text();
  let body: {
    gameId?: string;
    roleId?: string;
    message?: string;
    presentedEvidenceKey?: string;
    clientTurnId?: string;
  };
  try {
    body = JSON.parse(text) as typeof body;
  } catch {
    return Response.json({ error: "The chat request body must be valid JSON." }, { status: 400 });
  }
  try {
    if (!body.gameId || !body.roleId || !body.message?.trim() || !body.clientTurnId) {
      return Response.json({ error: "A valid game, role, message, and client turn id are required." }, { status: 400 });
    }
    const presentedEvidenceKey = typeof body.presentedEvidenceKey === "string"
      ? body.presentedEvidenceKey.trim() || undefined
      : undefined;
    const result = await sendCharacterMessage(
      body.gameId,
      body.roleId,
      body.message.trim(),
      body.clientTurnId,
      presentedEvidenceKey,
      {
        Cookie: request.headers.get("cookie") || "",
        "X-XSRF-TOKEN": request.headers.get("x-xsrf-token") || "",
      },
    );
    return Response.json({
      ...result.gameState,
      reply: result.reply,
      demo: result.demo,
      solved: result.solved,
      shouldCompact: result.shouldCompact,
      usage: result.usage,
      retrievedEvidenceIds: result.retrievedEvidenceIds,
      turnId: result.turnId,
      clientTurnId: result.clientTurnId,
      replayed: result.replayed,
      telemetry: {
        kind: "chat",
        storyId: result.gameState.storyId,
        storyVersionId: result.gameState.storyVersionId,
        roleId: body.roleId,
        model: result.conversation.messages.at(-1)?.model || (result.demo ? "local-demo" : "backend"),
        demo: result.demo,
        providerMs: result.providerMs,
        retrievalMs: result.retrievalMs,
        requestBytes: new TextEncoder().encode(text).byteLength,
        inputBudget: 0,
        estimatedUnboundedTokens: 0,
        estimatedSentTokens: result.usage.promptTokens,
        compactedMemoryTokens: 0,
        historyMessages: result.conversation.messages.length,
        retrievedSourceCount: result.retrievedEvidenceIds.length,
        serverMs: performance.now() - started,
      },
    });
  } catch (error) {
    const status = error instanceof GameApiError ? error.status : 502;
    return Response.json({
      error: error instanceof Error ? error.message : "The Java interview service is unavailable.",
      code: error instanceof GameApiError ? error.code : undefined,
      turnId: error instanceof GameApiError ? error.turnId : undefined,
    }, { status });
  }
}
