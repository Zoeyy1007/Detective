import { GameApiError, sendCharacterMessage } from "../../../lib/game-api";

export async function POST(request: Request) {
  const started = performance.now();
  try {
    const text = await request.text();
    const body = JSON.parse(text) as {
      gameId?: string;
      roleId?: string;
      message?: string;
      presentedEvidenceKey?: string;
    };
    if (!body.gameId || !body.roleId || !body.message?.trim()) {
      return Response.json({ error: "A valid game, role, and message are required." }, { status: 400 });
    }
    const presentedEvidenceKey = typeof body.presentedEvidenceKey === "string"
      ? body.presentedEvidenceKey.trim() || undefined
      : undefined;
    const result = await sendCharacterMessage(
      body.gameId,
      body.roleId,
      body.message.trim(),
      presentedEvidenceKey,
    );
    return Response.json({
      ...result.gameState,
      reply: result.reply,
      demo: result.demo,
      solved: result.solved,
      shouldCompact: false,
      usage: result.usage,
      retrievedEvidenceIds: result.retrievedEvidenceIds,
      telemetry: {
        kind: "chat",
        storyId: result.gameState.storyId,
        roleId: body.roleId,
        model: result.conversation.messages.at(-1)?.model || (result.demo ? "local-demo" : "backend"),
        demo: result.demo,
        providerMs: 0,
        retrievalMs: 0,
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
    const status = error instanceof GameApiError ? error.status : error instanceof SyntaxError ? 400 : 502;
    return Response.json({ error: error instanceof Error ? error.message : "The Java interview service is unavailable." }, { status });
  }
}
