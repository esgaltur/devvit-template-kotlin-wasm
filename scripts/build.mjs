/**
 * Builds what Reddit gets: `webroot/` (the splash page and the game) and `dist/server/index.cjs`.
 * With --watch it builds again after every change, with a larger, faster built version of the game.
 */

import { context } from 'esbuild';
import { copyFileSync, mkdirSync, watch } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { gradle, root } from './gradle.mjs';

const watching = process.argv.includes('--watch');
const client = join(root, 'src', 'client');
const webroot = join(root, 'webroot');

function copyPages() {
  mkdirSync(webroot, { recursive: true });
  for (const file of ['splash.html', 'splash.css']) copyFileSync(join(client, file), join(webroot, file));
  // Loads the game and shows how far it is.
  copyFileSync(fileURLToPath(import.meta.resolve('devvit-kotlin-bridge/loader')), join(webroot, 'devvit-loader.js'));
}

const browser = { bundle: true, platform: 'browser', target: 'es2022', format: 'iife', minify: !watching, logLevel: 'info' };
const bundles = await Promise.all([
  context({
    entryPoints: [join(root, 'src', 'server', 'index.ts')],
    outfile: join(root, 'dist', 'server', 'index.cjs'),
    bundle: true, platform: 'node', target: 'node22', format: 'cjs', logLevel: 'info',
  }),
  context({ ...browser, entryPoints: [join(client, 'splash.ts')], outfile: join(webroot, 'splash.js') }),
  // Reddit's client library, opened to Kotlin.
  context({ ...browser, entryPoints: ['devvit-kotlin-bridge/client'], outfile: join(webroot, 'devvit-client.js') }),
]);

copyPages();
await Promise.all(bundles.map((bundle) => bundle.rebuild()));
if (watching) {
  watch(client, copyPages);
  await Promise.all(bundles.map((bundle) => bundle.watch()));
  await gradle(':game:webrootDevelopment', '--continuous', '--console=plain');
} else {
  await gradle(':game:webroot', '--console=plain', '--quiet');
  await Promise.all(bundles.map((bundle) => bundle.dispose()));
}
