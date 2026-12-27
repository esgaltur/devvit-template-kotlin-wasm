/**
 * devvit-client.js against Reddit's real client library: the script is bundled as for the page and
 * run in a stand-in for the web view, whose `parent` notes the messages meant for Reddit's app.
 * Run with `npm test`.
 */

import test from 'node:test';
import assert from 'node:assert/strict';
import { runInThisContext } from 'node:vm';
import { fileURLToPath } from 'node:url';
import { build } from 'esbuild';

type Message = Record<string, unknown>;
type Listener = (event: { data?: unknown; isTrusted?: boolean; type?: string }) => void;

/** What the page sent to Reddit's app. */
const posted: Message[] = [];
const listeners = new Map<string, Set<Listener>>();
const global = globalThis as Record<string, unknown>;

class FakeMouseEvent {
  readonly target = null;
  constructor(readonly type: string, readonly isTrusted = true) {}
}

Object.assign(global, {
  devvit: {
    context: { postId: 't3_post', subredditId: 't5_sub', userId: 't2_ann' },
    entrypoints: { game: 'https://my-game.devvit.net/index.html' },
    webViewMode: 2, // IMMERSIVE_MODE
    token: 'token',
    share: { userData: 'L03' },
  },
  parent: { postMessage: (message: Message) => posted.push(message) },
  location: { origin: 'https://my-game.devvit.net' },
  window: { getComputedStyle: () => ({ getPropertyValue: () => '' }) },
  MouseEvent: FakeMouseEvent,
  addEventListener: (type: string, listener: Listener) => {
    if (!listeners.has(type)) listeners.set(type, new Set());
    listeners.get(type)!.add(listener);
  },
  removeEventListener: (type: string, listener: Listener) => listeners.get(type)?.delete(listener),
  fetch: async () => ({ ok: false }),
});

function dispatch(type: string, event: object) {
  for (const listener of [...(listeners.get(type) ?? [])]) listener(event as never);
}

/** Answers Reddit's app would give to the last message that asked for one. */
function answer(data: object) {
  const id = posted.findLast((message) => typeof message.id === 'string')?.id;
  dispatch('message', { data: { type: 'devvit-message', data: { id, ...data } } });
}

interface Client {
  showToast(toast: string): void;
  navigateTo(url: string): void;
  navigateToPost(postId: string, options: string): void;
  webViewMode(): string;
  requestExpandedMode(entry: string, options: string): Promise<void>;
  showShareSheet(options: string): Promise<string>;
  shareData(): string | null;
  showLoginPrompt(): void;
  showForm(form: string): Promise<string>;
  canRunAsUser(): Promise<string>;
  purchase(order: string): Promise<string>;
  connectRealtime(channel: string, onMessage: (message: string) => void, onConnect: () => void, onDisconnect: () => void): void;
  disconnectRealtime(channel: string): void;
  isRealtimeConnected(channel: string): boolean;
}

const script = fileURLToPath(new URL('../../../../devvit-bridge/web/devvit-client.ts', import.meta.url));
const bundle = await build({ entryPoints: [script], bundle: true, platform: 'browser', format: 'iife', target: 'es2022', write: false });
runInThisContext(bundle.outputFiles[0]!.text);
const client = global.devvitClient as Client;
const last = () => posted.at(-1)!;

test('toasts, navigation and the login prompt reach Reddit as its own library sends them', () => {
  client.showToast('{"text":"Saved","appearance":"success"}');
  assert.deepEqual(last().showToast, { toast: { text: 'Saved', appearance: 1 } });
  assert.equal(last().type, 'devvit-internal');

  client.navigateTo('https://www.reddit.com/r/games');
  assert.deepEqual(last().navigateToUrl, { url: 'https://www.reddit.com/r/games' });
  client.navigateToPost('t3_other', '{"presentation":"expanded","userData":"L03"}');
  const url = new URL((last().navigateToUrl as { url: string }).url);
  assert.match(url.pathname, /\/comments\/other$/);
  assert.deepEqual(JSON.parse(url.searchParams.get('devvitshare')!), { presentation: 1, userData: 'L03' });

  client.showLoginPrompt();
  assert.deepEqual(last().loginPrompt, {});
  assert.equal(client.webViewMode(), 'expanded');
  assert.equal(client.shareData(), 'L03');
});

test('the large view opens only in answer to a click of the player', async () => {
  const before = posted.length;
  const opening = client.requestExpandedMode('game', '{"title":"Level 3"}');
  dispatch('click', new FakeMouseEvent('click', false)); // Made up by a script: not counted.
  dispatch('click', new FakeMouseEvent('click'));
  await opening;
  const mode = posted.slice(before).find((message) => message.immersiveMode);
  assert.deepEqual(mode?.immersiveMode, { entryUrl: 'https://my-game.devvit.net/index.html', immersiveMode: 2, title: 'Level 3' });

  // Just after a click, as when Compose reacts to the pointer before the browser's click event.
  await client.requestExpandedMode('game', '{}');
  await assert.rejects(client.requestExpandedMode('missing', '{}'), /no entrypoint named "missing"/);
});

test('a click that never comes is an error after a second', async () => {
  await new Promise((resolve) => setTimeout(resolve, 1100));
  await assert.rejects(client.requestExpandedMode('game', '{}'), /only in answer to a click/);
});

test('forms come back with their values by name', async () => {
  const form = JSON.stringify({ title: 'Name it', fields: [{ type: 'string', name: 'name', label: 'Name' }, { type: 'boolean', name: 'public', label: 'Public' }] });
  const showing = client.showForm(form);
  // Reddit's library turns the fields into those of Reddit's apps, which name them fieldId.
  const sent = last().showForm as { form: { title: string; fields: { fieldId: string }[] } };
  assert.equal(sent.form.title, 'Name it');
  assert.deepEqual(sent.form.fields.map((field) => field.fieldId), ['name', 'public']);
  answer({ formSubmitted: { results: { name: { fieldType: 0, stringValue: 'Wheel' }, public: { fieldType: 3, boolValue: true } } } });
  assert.deepEqual(JSON.parse(await showing), { action: 'SUBMITTED', values: { name: 'Wheel', public: true } });

  const cancelling = client.showForm(form);
  answer({});
  assert.deepEqual(JSON.parse(await cancelling), { action: 'CANCELED' });
});

test('a purchase waits for the result of the order', async () => {
  const buying = client.purchase('{"skus":["hint"],"metadata":{"level":"L03"}}');
  const order = last().createOrder as { skus: string[]; metadata: object };
  assert.deepEqual([order.skus, order.metadata], [['hint'], { level: 'L03' }]);
  answer({ orderResult: { status: 1, orderId: 'o1' } });
  assert.deepEqual(JSON.parse(await buying), { status: 1, orderId: 'o1' });
});

test('permissions are asked for only after a click; without a permission state Reddit says yes', async () => {
  dispatch('click', new FakeMouseEvent('click'));
  assert.equal(await client.canRunAsUser(), 'true');
});

test('sharing sends the link of the post with the data for the game', async () => {
  await client.showShareSheet('{"data":"L03","text":"Beat this"}');
  const share = last().share as { url: string; userData: string; text: string };
  assert.deepEqual([share.userData, share.text], ['L03', 'Beat this']);
  assert.match(share.url, /\/comments\/post/);
});

test('realtime messages of the channel arrive as JSON texts', () => {
  const events: string[] = [];
  client.connectRealtime('game', (message) => events.push(`message ${message}`), () => events.push('connected'), () => events.push('disconnected'));
  assert.deepEqual(last().realtime, { subscriptionIds: ['game'] });
  const event = (status: number, msg?: unknown) => ({ realtimeEvent: { status, event: { channel: 'app:game', data: msg === undefined ? undefined : { msg } } } });
  dispatch('message', { data: { type: 'devvit-message', data: event(0) } });
  dispatch('message', { data: { type: 'devvit-message', data: event(2, { x: 1 }) } });
  dispatch('message', { data: { type: 'devvit-message', data: { realtimeEvent: { status: 2, event: { channel: 'app:other', data: { msg: 1 } } } } } });
  assert.equal(client.isRealtimeConnected('game'), true);
  client.disconnectRealtime('game');
  assert.deepEqual(events, ['connected', 'message {"x":1}', 'disconnected']);
  assert.equal(client.isRealtimeConnected('game'), false);
});
