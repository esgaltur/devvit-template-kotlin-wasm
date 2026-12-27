/**
 * devvit-bridge: the HTTP routes of a Devvit Web server for a game that talks through `DevvitApi`
 * (Kotlin) and starts with `devvit-loader.js`.
 *
 *   POST /api/<request>   the game's requests, answered in the envelope of `messages.ts`
 *   POST /api/report      problems and measurements from devvit-loader.js
 *   POST <path>           what Reddit calls itself: menu items, triggers, forms (`devvit.json`)
 *
 * Needs nothing of the Devvit runtime, so it can be tested over plain HTTP.
 */

import type { IncomingMessage, ServerResponse } from 'node:http';
import { RequestError } from './errors.js';
import type { ErrorReply, RequestEnvelope, ResponseReply } from './messages.js';

/** Returns the reply's `data`, or throws a `RequestError`. */
export type RequestHandler = (data: unknown) => Promise<object>;

export interface Routes {
  /** The game's requests by name, `POST /api/<name>`. */
  requests: Record<string, RequestHandler>;
  /** Takes the `data` of a report from devvit-loader.js, see `logBrowserReport`. The page hears nothing of errors. */
  report?: (data: unknown) => Promise<void>;
  /** What Reddit calls itself, by path; each returns the body Reddit expects, e.g. a `UiResponse` for a menu item. */
  internal?: Record<string, () => Promise<object>>;
  /** Largest request body; 16 KB unless set. */
  maxBodyBytes?: number;
}

/** Text for the player when a handler fails unexpectedly. */
const SERVER_ERROR = 'Reddit could not do that right now.';

export function createRequestListener(routes: Routes): (req: IncomingMessage, res: ServerResponse) => Promise<void> {
  const maxBodyBytes = routes.maxBodyBytes ?? 16 * 1024;
  return async (req, res) => {
    const path = new URL(req.url ?? '/', 'http://localhost').pathname;
    if (req.method !== 'POST') return sendJson(res, 405, { error: 'Method not allowed' });

    const internal = own(routes.internal, path);
    if (internal) {
      try {
        return sendJson(res, 200, await internal());
      } catch (error) {
        console.error(`${path} failed:`, error);
        return sendJson(res, 500, { error: 'Internal error' });
      }
    }

    if (path === '/api/report' && routes.report) {
      try {
        const body = (await readJson(req, maxBodyBytes)) as Partial<RequestEnvelope> | null;
        await routes.report(body?.data);
      } catch (error) {
        if (!(error instanceof RequestError)) console.error('Could not take a report:', error);
      }
      return sendJson(res, 200, {});
    }

    const type = path.startsWith('/api/') ? path.slice('/api/'.length) : '';
    const handler = own(routes.requests, type);
    if (!handler) return sendJson(res, 404, { error: 'Not found' });
    try {
      const body = (await readJson(req, maxBodyBytes)) as Partial<RequestEnvelope> | null;
      const reply: ResponseReply = { type: `${type}_response`, data: await handler(body?.data) };
      sendJson(res, 200, reply);
    } catch (error) {
      sendJson(res, 200, errorReply(type, error));
    }
  };
}

/** Only what the table itself holds: `/api/constructor` must not find `Object.prototype.constructor`. */
function own<T>(table: Record<string, T> | undefined, key: string): T | undefined {
  return table && Object.hasOwn(table, key) ? table[key] : undefined;
}

function errorReply(type: string, error: unknown): ErrorReply {
  if (!(error instanceof RequestError)) console.error(`Request ${type} failed:`, error);
  const known = error instanceof RequestError ? error : new RequestError('server_error', SERVER_ERROR, true);
  return { type: `${type}_error`, code: known.code, retryable: known.retryable, error: known.message };
}

async function readJson(req: IncomingMessage, maxBytes: number): Promise<unknown> {
  const chunks: Buffer[] = [];
  let size = 0;
  for await (const chunk of req as AsyncIterable<Buffer | string>) {
    const bytes = Buffer.from(chunk);
    size += bytes.length;
    if (size > maxBytes) throw new RequestError('bad_request', 'Request is too large.');
    chunks.push(bytes);
  }
  if (size === 0) return null;
  try {
    return JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    throw new RequestError('bad_request', 'Invalid request payload.');
  }
}

/** Reddit refuses `/internal/` replies without a Content-Length. */
function sendJson(res: ServerResponse, status: number, body: object): void {
  const json = Buffer.from(JSON.stringify(body), 'utf8');
  res.writeHead(status, { 'Content-Type': 'application/json', 'Content-Length': json.length });
  res.end(json);
}
