/** The Devvit server's entry point. The routes are in routes.ts, which needs nothing of Reddit and so can be tested. */

import { context, createServer, getServerPort, reddit, redis } from '@devvit/web/server';
import { createListener } from './routes.js';

const listener = createListener({
  redis,
  // Reddit says which post a request comes from. Never take that from the game.
  postId: () => context.postId,
  createPost: async () => {
    const post = await reddit.submitCustomPost({ title: 'Keep the ball up!', entry: 'default' });
    return post.url;
  },
});

createServer(listener).listen(getServerPort());
