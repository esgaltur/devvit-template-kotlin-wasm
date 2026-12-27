/**
 * What the server answers:
 *
 *   POST /api/taps                    the taps of everyone in this post
 *   POST /api/add-taps                adds some, `{ count }`
 *   POST /api/report                  starts and problems, from devvit-loader.js, for the app's log
 *   POST /internal/on/menu/new-post   Reddit: a moderator chose the menu item of devvit.json
 *   POST /internal/on/app/install     Reddit: the app was installed
 *
 * The game's side of the first two is TapCounter.kt. Change both together.
 */

import { createRequestListener, logBrowserReport, RequestError } from '../../devvit-bridge/server/index.js';

/** The game sends at most this many at once (`MAX_PER_REQUEST` in TapCounter.kt). */
const MAX_TAPS = 50;

export interface Deps {
  /** What this uses of Devvit's Redis. */
  redis: {
    get(key: string): Promise<string | undefined>;
    incrBy(key: string, value: number): Promise<number>;
  };
  /** The post that the current request comes from. */
  postId: () => string | undefined;
  /** Creates a post with the game and returns its address. */
  createPost: () => Promise<string>;
}

export function createListener({ redis, postId, createPost }: Deps) {
  const key = () => {
    const post = postId();
    if (!post) throw new RequestError('no_post', 'Open the game in a post.');
    return `taps:${post}`;
  };
  return createRequestListener({
    requests: {
      taps: async () => ({ total: Number((await redis.get(key())) ?? 0) }),
      'add-taps': async (data) => {
        // Anybody can send anything here, so check it.
        const count = (data as { count?: unknown } | null | undefined)?.count;
        if (typeof count !== 'number' || !Number.isInteger(count) || count < 1 || count > MAX_TAPS) {
          throw new RequestError('bad_request', 'That is not a number of taps.');
        }
        return { total: await redis.incrBy(key(), count) };
      },
    },
    report: async (data) => logBrowserReport(data),
    internal: {
      '/internal/on/menu/new-post': async () => ({ showToast: 'Post created!', navigateTo: await createPost() }),
      '/internal/on/app/install': async () => {
        await createPost();
        return {};
      },
    },
  });
}
