/**
 * The post in the feed. It stays small, so that the game (several MB) loads only when somebody
 * presses Play; Reddit then opens the `game` entrypoint of devvit.json in a large view.
 */

import { requestExpandedMode } from '@devvit/web/client';

const onReddit = 'devvit' in globalThis;

document.getElementById('play')?.addEventListener('click', (event) => {
  if (onReddit) requestExpandedMode(event, 'game');
  else location.href = 'index.html';
});
