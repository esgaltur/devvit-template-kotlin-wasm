/** The server over real HTTP, with a Redis in memory. */

import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import test, { after } from 'node:test';
import { createListener } from './routes.js';

const stored = new Map<string, number>();
let postId: string | undefined = 't3_one';
const server = createServer(createListener({
  redis: {
    get: async (key) => stored.get(key)?.toString(),
    incrBy: async (key, value) => {
      stored.set(key, (stored.get(key) ?? 0) + value);
      return stored.get(key)!;
    },
  },
  postId: () => postId,
  createPost: async () => 'https://www.reddit.com/r/test/comments/new',
}));
await new Promise<void>((resolve) => server.listen(0, '127.0.0.1', resolve));
after(() => server.close());

async function post(path: string, data?: unknown): Promise<Record<string, unknown>> {
  const url = `http://127.0.0.1:${(server.address() as AddressInfo).port}${path}`;
  const response = await fetch(url, { method: 'POST', body: JSON.stringify({ data }) });
  return (await response.json()) as Record<string, unknown>;
}

test('every post counts its own taps', async () => {
  assert.deepEqual(await post('/api/taps'), { type: 'taps_response', data: { total: 0 } });
  await post('/api/add-taps', { count: 3 });
  assert.deepEqual(await post('/api/add-taps', { count: 4 }), { type: 'add-taps_response', data: { total: 7 } });
  postId = 't3_two';
  assert.deepEqual((await post('/api/taps')).data, { total: 0 });
  postId = 't3_one';
  assert.deepEqual((await post('/api/taps')).data, { total: 7 });
});

test('nonsense is refused', async () => {
  for (const data of [undefined, null, {}, { count: 0 }, { count: -5 }, { count: 1.5 }, { count: 51 }, { count: '3' }]) {
    assert.equal((await post('/api/add-taps', data)).code, 'bad_request', JSON.stringify(data));
  }
  postId = undefined;
  assert.equal((await post('/api/taps')).code, 'no_post');
  postId = 't3_one';
});

test('a moderator can make a post', async () => {
  assert.equal((await post('/internal/on/menu/new-post')).navigateTo, 'https://www.reddit.com/r/test/comments/new');
});
