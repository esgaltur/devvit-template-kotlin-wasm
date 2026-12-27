/**
 * devvit-bridge: the reports of devvit-loader.js. Nobody but the player sees the screen, so the page
 * reports starts, problems and how smoothly it scrolls, and the server writes them to the app's log
 * (`npx devvit logs <subreddit>`). They say what the device is, never whose.
 */

/** The fields a report may have, with the longest text taken over. Numbers are rounded. */
const FIELDS: Record<string, number> = {
  what: 40,
  stage: 40,
  window: 40,
  ms: 40,
  freezeMs: 40,
  message: 800,
  /** The browser's user agent. */
  device: 200,
  /** The graphics chip. */
  graphics: 100,
  /** Reddit's app and its version, e.g. `IOS 2026.50.0.2417036`; empty in a browser. */
  client: 40,
  /** Milliseconds for a fixed piece of work: about 3 on a fast computer, ten times more without the browser's compiler. */
  cpuMs: 40,
};

/** The known fields of a report, cleaned; null for anything that is no report. Numbers keep one decimal below 10. */
export function readBrowserReport(data: unknown): Record<string, string | number> | null {
  if (typeof data !== 'object' || data === null) return null;
  const given = data as Record<string, unknown>;
  const report: Record<string, string | number> = {};
  for (const [field, length] of Object.entries(FIELDS)) {
    const value = given[field];
    if (typeof value === 'number' && Number.isFinite(value)) report[field] = Math.abs(value) < 10 ? Math.round(value * 10) / 10 : Math.round(value);
    else if (typeof value === 'string') report[field] = value.slice(0, length);
  }
  return report;
}

/** Writes a report to the app's log as one line, `From a browser: {...}`, with `extra` first, e.g. the app version. */
export function logBrowserReport(data: unknown, extra: Record<string, string> = {}): void {
  const report = readBrowserReport(data);
  if (report) console.log('From a browser:', JSON.stringify({ ...extra, ...report }));
}
