import { readFile } from "node:fs/promises";
import { resolve } from "node:path";

function percentile(values, fraction) {
  if (!values.length) return 0;
  const sorted = [...values].sort((left, right) => left - right);
  return sorted[Math.min(sorted.length - 1, Math.max(0, Math.ceil(sorted.length * fraction) - 1))];
}

function summarize(document) {
  const events = Array.isArray(document?.events) ? document.events : [];
  const successful = events.filter((event) => event.success);
  const sum = (selector) => successful.reduce((total, event) => total + Number(selector(event) || 0), 0);
  const cacheHits = sum((event) => event.usage?.cacheHitTokens);
  const cacheMisses = sum((event) => event.usage?.cacheMissTokens);
  const cacheInput = cacheHits + cacheMisses;
  const compactedRaw = sum((event) => event.rawCompactedTokens);
  const compactedSummary = sum((event) => event.summaryTokens);
  return {
    storyId: document?.storyId ?? "unknown",
    events: events.length,
    errorRate: events.length ? (events.length - successful.length) / events.length : 0,
    roundTripP50Ms: percentile(successful.map((event) => Number(event.roundTripMs || 0)), 0.5),
    roundTripP95Ms: percentile(successful.map((event) => Number(event.roundTripMs || 0)), 0.95),
    providerP50Ms: percentile(successful.map((event) => Number(event.providerMs || 0)), 0.5),
    averagePromptTokens: successful.length ? sum((event) => event.usage?.promptTokens) / successful.length : 0,
    cacheHitRate: cacheInput ? cacheHits / cacheInput : 0,
    contextTokensAvoided: sum((event) => Math.max(0, Number(event.estimatedUnboundedTokens || 0) - Number(event.estimatedSentTokens || 0))),
    memoryCompressionRatio: compactedRaw ? compactedSummary / compactedRaw : 0,
    averagePayloadKb: successful.length ? sum((event) => Number(event.requestBytes || 0) + Number(event.responseBytes || 0)) / successful.length / 1024 : 0,
  };
}

function percentageDelta(before, after) {
  return before ? (after - before) / before : null;
}

function comparison(baseline, candidate) {
  return {
    roundTripP50: percentageDelta(baseline.roundTripP50Ms, candidate.roundTripP50Ms),
    roundTripP95: percentageDelta(baseline.roundTripP95Ms, candidate.roundTripP95Ms),
    providerP50: percentageDelta(baseline.providerP50Ms, candidate.providerP50Ms),
    averagePromptTokens: percentageDelta(baseline.averagePromptTokens, candidate.averagePromptTokens),
    cacheHitRatePoints: candidate.cacheHitRate - baseline.cacheHitRate,
    averagePayloadKb: percentageDelta(baseline.averagePayloadKb, candidate.averagePayloadKb),
  };
}

const files = process.argv.slice(2);
if (files.length < 1 || files.length > 2) {
  console.error("Usage: npm run metrics:compare -- <metrics.json> [candidate-metrics.json]");
  process.exitCode = 1;
} else {
  const summaries = [];
  for (const file of files) summaries.push(summarize(JSON.parse(await readFile(resolve(file), "utf8"))));
  const output = files.length === 2
    ? { baseline: summaries[0], candidate: summaries[1], delta: comparison(summaries[0], summaries[1]) }
    : summaries[0];
  console.log(JSON.stringify(output, null, 2));
}
