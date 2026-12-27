/**
 * devvit-bridge: Reddit's client library for the web view (`@devvit/web/client`), opened to Kotlin as
 * `globalThis.devvitClient`, which `DevvitClient.kt` and `DevvitRealtime.kt` call. Bundled to
 * `devvit-client.js` (scripts/build.mjs) and loaded before the game.
 *
 * Values pass as JSON texts in the shapes of Reddit's own types (see `DevvitEffects.kt`), so Kotlin needs
 * nothing of JavaScript objects. Results are texts too, or promises of texts.
 */

import {
  canRunAsUser, connectRealtime, disconnectRealtime, exitExpandedMode, getShareData, getWebViewMode, isRealtimeConnected,
  navigateTo, navigateToPost, purchase, requestExpandedMode, showForm, showLoginPrompt, showShareSheet, showToast,
} from '@devvit/web/client';

type PostId = Parameters<typeof navigateToPost>[0];
type Form = Parameters<typeof showForm>[0];

/** How long a click of the player counts as the answer to which a call comes. */
const CLICK_MS = 1000;

/** The last click or tap of the player; Reddit's checks need the event itself. */
let lastClick: { event: MouseEvent; at: number } | undefined;
addEventListener('click', (event) => {
  if (event.isTrusted) lastClick = { event, at: performance.now() };
}, { capture: true, passive: true });

/**
 * Runs `action` with the player's click. Reddit opens and closes the large view and asks for
 * permissions only in answer to one, and checks for a real `click` event. Compose reacts to the
 * pointer being released, which comes just before the browser's `click`; so a click from just now
 * counts, the current one does, and otherwise the next one within a second.
 */
function withClick<T>(action: (click: MouseEvent) => T): Promise<T> {
  const current = (globalThis as { event?: Event }).event;
  const recent = lastClick && performance.now() - lastClick.at < CLICK_MS ? lastClick.event : undefined;
  const click = current instanceof MouseEvent && current.type === 'click' && current.isTrusted ? current : recent;
  if (click) return new Promise((resolve) => resolve(action(click)));
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      removeEventListener('click', onClick, true);
      reject(new Error('Reddit allows this only in answer to a click or tap of the player'));
    }, CLICK_MS);
    function onClick(event: MouseEvent) {
      if (!event.isTrusted) return;
      clearTimeout(timer);
      removeEventListener('click', onClick, true);
      try {
        resolve(action(event));
      } catch (error) {
        reject(error);
      }
    }
    addEventListener('click', onClick, true);
  });
}

const json = (text: string): unknown => JSON.parse(text);

const client = Object.freeze({
  /** Changes when the functions below change in a way Kotlin notices. */
  version: 1,
  showToast: (toast: string) => showToast(json(toast) as Parameters<typeof showToast>[0] & object),
  navigateTo: (url: string) => navigateTo(url),
  navigateToPost: (postId: string, options: string) =>
    navigateToPost(postId as PostId, json(options) as Parameters<typeof navigateToPost>[1]),
  webViewMode: () => getWebViewMode(),
  requestExpandedMode: (entry: string, options: string) =>
    withClick((click) => requestExpandedMode(click, entry, json(options) as Parameters<typeof requestExpandedMode>[2])),
  exitExpandedMode: () => withClick((click) => exitExpandedMode(click)),
  showShareSheet: async (options: string) => {
    await showShareSheet(json(options) as Parameters<typeof showShareSheet>[0]);
    return '';
  },
  shareData: () => getShareData() ?? null,
  showLoginPrompt: () => showLoginPrompt(),
  showForm: async (form: string) => JSON.stringify(await showForm(json(form) as Form)),
  canRunAsUser: async () => String(await withClick((click) => canRunAsUser(click))),
  purchase: async (order: string) => {
    const { skus, metadata } = json(order) as { skus: string[]; metadata?: Record<string, string> };
    return JSON.stringify(await purchase(skus, metadata));
  },
  connectRealtime: (channel: string, onMessage: (message: string) => void, onConnect: () => void, onDisconnect: () => void) => {
    connectRealtime({ channel, onMessage: (message) => onMessage(JSON.stringify(message)), onConnect: () => onConnect(), onDisconnect: () => onDisconnect() });
  },
  disconnectRealtime: (channel: string) => disconnectRealtime(channel),
  isRealtimeConnected: (channel: string) => isRealtimeConnected(channel),
});

Object.defineProperty(globalThis, 'devvitClient', { value: client, enumerable: false, configurable: false });
