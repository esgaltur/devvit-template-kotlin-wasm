/** devvit-bridge, server side, over real HTTP requests. Run with `npm test`. */

import test from 'node:test';
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import { createRequestListener, instantiateKotlinWasm, logBrowserReport, readBrowserReport, RequestError, type Routes } from './index.js';

interface Reply {
  status: number;
  length: string | null;
  body: Record<string, unknown>;
}

async function withRoutes(routes: Routes, run: (post: (path: string, body?: unknown, method?: string) => Promise<Reply>) => Promise<void>) {
  const server = createServer(createRequestListener(routes));
  await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address() as AddressInfo;
  try {
    await run(async (path, body, method = 'POST') => {
      const response = await fetch(`http://127.0.0.1:${port}${path}`, {
        method,
        body: body === undefined ? undefined : typeof body === 'string' ? body : JSON.stringify(body),
      });
      return { status: response.status, length: response.headers.get('content-length'), body: (await response.json()) as Record<string, unknown> };
    });
  } finally {
    server.closeAllConnections();
    await new Promise((resolve) => server.close(resolve));
  }
}

const echo: Routes = { requests: { echo: async (data) => ({ got: data ?? null }) } };

test('a request gets its reply in the envelope', async () => {
  await withRoutes(echo, async (post) => {
    assert.deepEqual((await post('/api/echo', { type: 'echo', data: { level: 'L01' } })).body, { type: 'echo_response', data: { got: { level: 'L01' } } });
    assert.deepEqual((await post('/api/echo', { type: 'echo' })).body, { type: 'echo_response', data: { got: null } });
    assert.deepEqual((await post('/api/echo')).body, { type: 'echo_response', data: { got: null } });
    assert.deepEqual((await post('/api/echo', 5)).body, { type: 'echo_response', data: { got: null } });
  });
});

test('an error says what happened and whether trying again helps', async (t) => {
  const log = t.mock.method(console, 'error', () => {});
  const routes: Routes = {
    requests: {
      locked: async () => Promise.reject(new RequestError('locked', 'Not yet.')),
      busy: async () => Promise.reject(new RequestError('rate_limited', 'Slow down.', true)),
      broken: async () => Promise.reject(new Error('redis at 10.0.0.7 is down')),
    },
    maxBodyBytes: 100,
  };
  await withRoutes(routes, async (post) => {
    assert.deepEqual((await post('/api/locked', {})).body, { type: 'locked_error', code: 'locked', retryable: false, error: 'Not yet.' });
    assert.deepEqual((await post('/api/busy', {})).body, { type: 'busy_error', code: 'rate_limited', retryable: true, error: 'Slow down.' });
    const broken = await post('/api/broken', {});
    assert.deepEqual([broken.status, broken.body.code, broken.body.retryable], [200, 'server_error', true]);
    assert.ok(!String(broken.body.error).includes('10.0.0.7'), 'details stay on the server');
    assert.equal(log.mock.callCount(), 1, 'unexpected errors are logged');
    for (const body of ['{broken', 'x'.repeat(101)]) {
      assert.deepEqual([(await post('/api/locked', body)).body.code, log.mock.callCount()], ['bad_request', 1]);
    }
  });
});

test('only the requests of the table are found', async () => {
  await withRoutes(echo, async (post) => {
    for (const path of ['/api/unknown', '/api/', '/api/echo/x', '/echo', '/api/constructor', '/api/toString', '/api/__proto__', '/api/report']) {
      const reply = await post(path, {});
      assert.deepEqual([reply.status, reply.body], [404, { error: 'Not found' }], path);
    }
    assert.equal((await post('/api/echo', undefined, 'GET')).status, 405);
  });
});

test('a report is handed over and the page hears nothing of trouble', async (t) => {
  const log = t.mock.method(console, 'error', () => {});
  const reports: unknown[] = [];
  let fail: Error | undefined;
  const routes: Routes = {
    ...echo,
    report: async (data) => {
      if (fail) throw fail;
      reports.push(data);
    },
  };
  await withRoutes(routes, async (post) => {
    assert.deepEqual((await post('/api/report', { data: { what: 'start' } })).body, {});
    assert.deepEqual((await post('/api/report', '{broken')).body, {});
    fail = new RequestError('rate_limited', 'Slow down.', true);
    assert.deepEqual((await post('/api/report', { data: {} })).body, {});
    assert.equal(log.mock.callCount(), 0, 'a broken body or a refusal is no problem of the server');
    fail = new Error('Redis is down');
    assert.deepEqual((await post('/api/report', { data: {} })).body, {});
    assert.equal(log.mock.callCount(), 1);
  });
  assert.deepEqual(reports, [{ what: 'start' }]);
});

test('what Reddit calls itself gets the body it expects, with its length', async (t) => {
  const log = t.mock.method(console, 'error', () => {});
  const routes: Routes = {
    ...echo,
    internal: {
      '/internal/menu/new': async () => ({ showToast: 'Made it' }),
      '/internal/broken': async () => Promise.reject(new Error('Reddit is down')),
    },
  };
  await withRoutes(routes, async (post) => {
    assert.deepEqual((await post('/internal/menu/new', {})).body, { showToast: 'Made it' });
    assert.equal((await post('/internal/broken', {})).status, 500);
    assert.equal(log.mock.callCount(), 1);
    // Reddit refuses replies without a length.
    for (const path of ['/internal/menu/new', '/internal/broken', '/api/echo', '/api/unknown']) {
      const reply = await post(path, {});
      assert.equal(reply.length, String(JSON.stringify(reply.body).length), path);
    }
  });
});

test('a report keeps the known fields only, rounded and cut short', () => {
  assert.equal(readBrowserReport(null), null);
  assert.equal(readBrowserReport('start'), null);
  assert.deepEqual(readBrowserReport({}), {});
  assert.deepEqual(
    readBrowserReport({
      what: 'start', ms: 1234.56, freezeMs: Number.NaN, message: 'm'.repeat(900), device: 'd'.repeat(300),
      graphics: 'ANGLE', client: 'IOS 2026.50.0.2417036', cpuMs: 2.94, window: { width: 1 }, userId: 't2_secret',
    }),
    { what: 'start', ms: 1235, message: 'm'.repeat(800), device: 'd'.repeat(200), graphics: 'ANGLE', client: 'IOS 2026.50.0.2417036', cpuMs: 2.9 },
  );
});

test('a report is one line in the log, after what the server adds', (t) => {
  const log = t.mock.method(console, 'log', () => {});
  logBrowserReport({ what: 'start', version: 'forged' }, { version: '1.2.3' });
  logBrowserReport(7);
  assert.deepEqual(log.mock.calls.map((call) => call.arguments), [['From a browser:', '{"version":"1.2.3","what":"start"}']]);
});

test('a Wasm module starts from its bytes', () => {
  // (module (func (export "answer") (result i32) i32.const 42))
  const bytes = Uint8Array.from([
    0x00, 0x61, 0x73, 0x6d, 0x01, 0x00, 0x00, 0x00, 0x01, 0x05, 0x01, 0x60, 0x00, 0x01, 0x7f, 0x03, 0x02, 0x01, 0x00,
    0x07, 0x0a, 0x01, 0x06, 0x61, 0x6e, 0x73, 0x77, 0x65, 0x72, 0x00, 0x00, 0x0a, 0x06, 0x01, 0x04, 0x00, 0x41, 0x2a, 0x0b,
  ]);
  assert.equal(instantiateKotlinWasm<{ answer: () => number }>(bytes, {}).answer(), 42);
});
