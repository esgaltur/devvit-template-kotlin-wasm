/** Runs Gradle on any system: `node scripts/gradle.mjs <task>...` */

import { spawn } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

export const root = join(dirname(fileURLToPath(import.meta.url)), '..');

/** Resolves when Gradle has finished well, and ends the script when it has not. */
export function gradle(...args) {
  const wrapper = process.platform === 'win32' ? '.\\gradlew.bat' : './gradlew';
  // Gradle stops watching (--continuous) when its input ends, so that stays open.
  const child = spawn([wrapper, ...args].join(' '), { cwd: root, shell: true, stdio: ['pipe', 'inherit', 'inherit'] });
  return new Promise((resolve) => {
    child.on('exit', (code) => (code === 0 ? resolve() : process.exit(code ?? 1)));
  });
}

if (process.argv[1] === fileURLToPath(import.meta.url)) await gradle(...process.argv.slice(2), '--console=plain');
