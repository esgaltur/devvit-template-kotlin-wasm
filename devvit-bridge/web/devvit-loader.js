// devvit-bridge: start-up of a web page with a Kotlin/Wasm game in a Reddit post. Loads the game,
// shows how far it is, says so when something goes wrong, also later on, and reports starts and
// problems to the app's server (POST /api/report). A file of its own because embedding pages may
// forbid inline scripts. The page and its settings are described in devvit-bridge/README.md:
//
//   <script src="devvit-loader.js" data-script="composeApp.js" data-name="mygame"></script>
//
// The game (DevvitLoader in Kotlin) sends "game-step" while it starts and "game-ready" when its first
// screen is drawn, and draws a new picture for every "game-redraw".
(() => {
    const config = document.currentScript?.dataset ?? {};
    const SCRIPT = config.script ?? 'composeApp.js'; // Kotlin's start script of the game
    const FILES = Number(config.files ?? 3); // that script and its .wasm files
    const RETRIES = 2;
    const SLOW_AFTER_MS = 15000;
    const SLOW_REPORT_MS = 20000;
    // A file that has not begun to arrive by then is asked for again. Inside Reddit's apps a request
    // sometimes gets no answer at all, and without a limit the game would wait for it forever.
    const NO_ANSWER_MS = 15000;
    const REDRAWS = 8;
    const SLOW_FRAME_MS = 50;
    const MEASURED_SCROLLING_MS = 5000;

    const NO_GRAPHICS = 'The game needs 3D graphics (WebGL), and this browser has them switched off. ' +
        'Turn on hardware acceleration in its settings, or try another browser or the Reddit app.';
    const STOPPED = config.stopped ?? 'Something went wrong and the game has stopped.';

    const status = document.getElementById('status');
    const bar = document.getElementById('bar');
    const retry = document.getElementById('retry');
    const screen = document.getElementById('loading');
    const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
    let stage = 'downloading'; // then 'starting', then 'playing'
    let failed = false;

    function say(text, isError) {
        status.textContent = text;
        status.className = isError ? 'error' : '';
        retry.hidden = false;
    }

    // Problems and measurements go to the app's log on Reddit (`npx devvit logs`): nobody but the player
    // sees the screen. They say what the device is, but not whose.
    let freezes = []; // Times in which the page could not react: [start, duration]. Not known in Safari.
    let graphics = '';
    let cpuMs = -1; // See measureSpeed().
    let graphicsLost = 0;
    // Reddit's app and its version, such as "IOS 2026.50.0.2417036"; empty in a browser.
    const app = globalThis.devvit?.context?.client;
    const build = app?.version;
    const client = !app ? '' : build ? `${app.name} ${build.yyyy}.${build.release}.${build.attempt}.${build.number}` : String(app.name);
    const reported = new Set();
    function report(what, message) {
        if (!globalThis.devvit || reported.has(what)) return;
        reported.add(what);
        const data = {
            what, stage, message: String(message ?? ''), ms: performance.now(),
            freezeMs: Math.max(0, ...freezes.map(([, duration]) => duration)),
            window: `${innerWidth}x${innerHeight}@${devicePixelRatio}`, device: navigator.userAgent, graphics, client, cpuMs,
        };
        fetch('/api/report', {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ data }), keepalive: true,
        }).catch(() => {});
    }
    if (globalThis.PerformanceObserver?.supportedEntryTypes?.includes('longtask')) {
        new PerformanceObserver((list) => {
            for (const task of list.getEntries()) freezes.push([Math.round(task.startTime), Math.round(task.duration)]);
            freezes = freezes.sort((a, b) => b[1] - a[1]).slice(0, 3);
        }).observe({ type: 'longtask', buffered: true });
    }

    // How far the start got, and when. Somewhere in between a start can stop without any error.
    const steps = [];
    let frames = 0;
    let lastError = '';
    let ownMessagesLost = false; // See "dispatchCoroutine" below.
    function step(name) {
        if (stage !== 'playing') steps.push(`${name} ${Math.round(performance.now())}`);
    }
    const progress = () => `${stage} after ${Math.round(performance.now())} ms; ${steps.join(', ')}; ${frames} frames` +
        `${document.hidden ? ', hidden' : ''}${graphicsLost ? `, graphics lost ${graphicsLost}x` : ''}` +
        `${ownMessagesLost ? ', own messages lost' : ''}${lastError && `; ${lastError}`}`;
    document.addEventListener('game-step', (event) => step(event.detail));
    // Reports of the game itself (DevvitLoader.report in Kotlin).
    document.addEventListener('game-report', (event) => report(String(event.detail?.what ?? 'game'), event.detail?.message));
    // The browser may take the graphics away from a page, on phones when memory runs short. Then nothing
    // is drawn any more, while everything else goes on. The events do not bubble, but they pass the document.
    document.addEventListener('webglcontextlost', () => {
        graphicsLost++;
        step('graphics lost');
        report('graphics lost', progress());
    }, true);
    document.addEventListener('webglcontextrestored', () => step('graphics back'), true);
    requestAnimationFrame(function count() {
        frames++;
        if (stage !== 'playing') requestAnimationFrame(count);
    });
    const consoleError = console.error;
    console.error = (...args) => {
        lastError = args.join(' ').slice(0, 200);
        consoleError.apply(console, args);
    };
    for (const name of ['instantiateStreaming', 'instantiate']) {
        const original = globalThis.WebAssembly?.[name];
        if (!original) continue;
        WebAssembly[name] = async (...args) => {
            const result = await original.apply(WebAssembly, args);
            step('compiled');
            return result;
        };
    }

    // A player who gives up on a frozen page closes it before it can report anything. So the page
    // notes every second how far it is, and the next start reports a note that was left behind.
    const note = {
        key: `${config.name ?? 'devvit-game'}.start`,
        write: () => { try { localStorage.setItem(note.key, progress()); } catch { /* No storage. */ } },
        take: () => { try { const text = localStorage.getItem(note.key); localStorage.removeItem(note.key); return text; } catch { return null; } },
    };
    const graphicsWork = hasGraphics(); // Also names the graphics chip for the reports.
    const unfinished = note.take();
    if (unfinished) report('earlier start not finished', unfinished);
    note.write();
    const noting = setInterval(note.write, 1000);

    document.addEventListener('game-ready', () => {
        step('ready');
        stage = 'playing';
        screen.remove();
        clearInterval(noting);
        note.take();
        const loaded = performance.getEntriesByType('resource').reduce((sum, file) => sum + (file.transferSize ?? 0), 0);
        report('start', `${progress()}; ${Math.round(loaded / 1024)} KB; freezes ${JSON.stringify(freezes)}`);
    });

    // Whether the menu scrolls smoothly: the time between two pictures during the first seconds of it.
    const scrolling = { until: 0, last: 0, total: 0, frames: 0, slow: 0, worst: 0 };
    function measureFrame(now) {
        const took = now - scrolling.last;
        if (scrolling.last) {
            scrolling.total += took;
            scrolling.frames++;
            if (took > SLOW_FRAME_MS) scrolling.slow++;
            scrolling.worst = Math.max(scrolling.worst, took);
        }
        const goesOn = now < scrolling.until;
        scrolling.last = goesOn ? now : 0;
        if (goesOn) requestAnimationFrame(measureFrame);
        if (scrolling.total > MEASURED_SCROLLING_MS) reportScrolling();
    }
    function reportScrolling() {
        const { total, frames, slow, worst } = scrolling;
        if (frames < 30) return;
        report('scrolling', `${frames} frames in ${Math.round(total)} ms, ${slow} over ${SLOW_FRAME_MS} ms, worst ${Math.round(worst)} ms`);
    }
    for (const type of ['wheel', 'touchmove']) {
        addEventListener(type, () => {
            if (stage !== 'playing' || reported.has('scrolling')) return;
            const resting = scrolling.until < performance.now();
            scrolling.until = performance.now() + 250;
            if (resting && !scrolling.last) requestAnimationFrame(measureFrame);
        }, { capture: true, passive: true });
    }
    addEventListener('pagehide', reportScrolling);

    function fail(error) {
        if (failed) return;
        failed = true;
        report('start failed', `${progress()}; ${error?.stack ?? error ?? 'no WebGL or no download'}`);
        // Kotlin/Wasm needs WebAssembly GC and exception handling (current Chrome, Firefox, Safari 18.2+).
        const unsupported = typeof WebAssembly !== 'object' ||
            error instanceof WebAssembly.CompileError || error instanceof WebAssembly.LinkError;
        bar.parentElement.hidden = true;
        if (error === NO_GRAPHICS) return say(NO_GRAPHICS, true);
        say(unsupported
            ? 'This browser is too old for the game. Please update it, or the Reddit app, and try again.'
            : 'The game could not be loaded. Check your connection and try again.', true);
    }

    // One error while drawing can freeze the picture for good, although the game itself goes on and
    // knows nothing of it. Other errors are harmless, and some come from Reddit's own scripts. So
    // after an error the game has to redraw, and this counts what reaches the graphics chip.
    let checking = false;
    async function onError(error) {
        if (stage !== 'playing') return fail(error);
        report('error', error?.stack ?? error);
        if (checking) return;
        checking = true;
        let drawn = 0;
        const restore = [];
        for (const { prototype } of [globalThis.WebGLRenderingContext, globalThis.WebGL2RenderingContext].filter(Boolean)) {
            for (const name of ['clear', 'drawArrays', 'drawElements']) {
                const original = prototype[name];
                prototype[name] = function (...args) {
                    original.apply(this, args);
                    drawn++;
                };
                restore.push(() => { prototype[name] = original; });
            }
        }
        for (let i = 0; i < REDRAWS; i++) {
            if (i === REDRAWS / 2) drawn = 0; // What was under way may still have got through.
            document.dispatchEvent(new Event('game-redraw'));
            await wait(250);
        }
        for (const undo of restore) undo();
        checking = false;
        if (drawn > 0 || document.hidden) return;
        report('game stopped', error?.stack ?? error);
        bar.parentElement.hidden = true;
        say(STOPPED, true);
        document.body.appendChild(screen);
    }

    retry.addEventListener('click', () => location.reload());
    setTimeout(() => {
        if (stage !== 'playing' && !failed) say('Still loading. This can take a while on a slow connection.', false);
    }, SLOW_AFTER_MS);
    // Players give up on a slow start before it can say anything, so it is reported while it still goes on.
    setTimeout(() => {
        if (stage !== 'playing' && !failed) report('slow start', progress());
    }, SLOW_REPORT_MS);

    // Compose Resources keeps fonts and levels in the Cache API when there is one. Browsers may refuse
    // or stall it inside an embedded page, and a refusal there stops the whole game at "Loading
    // levels...". Without it the files come straight from the network and the normal browser cache.
    Object.defineProperty(globalThis, 'caches', { value: undefined, configurable: true });

    // A lost connection often comes back within a second or two, so the game's files are asked for again,
    // also when no answer begins within NO_ANSWER_MS. Requests to the server (POST) are left alone: the
    // game repeats them itself where that is safe.
    const originalFetch = globalThis.fetch;
    globalThis.fetch = async (input, init) => {
        const method = (init?.method ?? input?.method ?? 'GET').toUpperCase();
        const isFile = method === 'GET' && !init?.signal;
        const isWasm = /\.wasm(\?|$)/.test(String(input?.url ?? input));
        for (let attempt = 0; ; attempt++) {
            const last = !isFile || attempt >= RETRIES;
            const limit = isFile ? new AbortController() : null;
            const timer = limit && setTimeout(() => limit.abort(new Error(`No answer within ${NO_ANSWER_MS} ms`)), NO_ANSWER_MS);
            try {
                const response = await originalFetch(input, limit ? { ...init, signal: limit.signal } : init);
                // A missing file stays missing; trouble of the server or the network may pass.
                const passing = isWasm || response.status >= 500 || response.status === 408 || response.status === 429;
                if (response.ok || !passing || last) return response;
            } catch (error) {
                if (last) throw error;
            } finally {
                clearTimeout(timer);
            }
            if (isFile) step(`again ${String(input?.url ?? input).split('/').pop().slice(0, 40)}`);
            await wait(1000 * (attempt + 1));
        }
    };

    let loaded = 0;
    function fileArrived() {
        loaded = Math.min(loaded + 1, FILES);
        bar.style.transform = `translateX(${(92 * loaded) / FILES - 92}%)`;
        if (loaded === FILES && stage === 'downloading') {
            stage = 'starting';
            step('downloaded');
            note.write();
            if (!failed) status.textContent = 'Starting...';
        }
    }
    if (typeof PerformanceObserver === 'function') {
        new PerformanceObserver((list) => {
            for (const entry of list.getEntries()) {
                // Failed downloads are listed too, with no size.
                if (/\.wasm(\?|$)/.test(entry.name) && entry.encodedBodySize > 0) fileArrived();
            }
        }).observe({ type: 'resource', buffered: true });
    }

    function loadGame(attempt) {
        const script = document.createElement('script');
        script.src = SCRIPT;
        script.onload = fileArrived;
        script.onerror = async () => {
            script.remove();
            if (attempt >= RETRIES) return fail();
            await wait(1000 * (attempt + 1));
            loadGame(attempt + 1);
        };
        document.body.appendChild(script);
    }

    /**
     * Time for a fixed piece of work, so that reports can tell a slow device or a slowed-down browser from
     * a slow game: about 3 ms on a fast computer, ten times as much where the browser runs scripts without
     * its compiler, as Edge does under "Enhance your security on the web" for sites one rarely visits.
     */
    function measureSpeed() {
        const start = performance.now();
        let sum = 0;
        for (let i = 0; i < 1_000_000; i++) sum = (sum * 31 + i) % 1_000_003;
        cpuMs = Math.round((performance.now() - start) * 10) / 10;
        return sum;
    }

    /** The game draws with WebGL only, and without it would wait forever. */
    function hasGraphics() {
        const canvas = document.createElement('canvas');
        const gl = canvas.getContext('webgl2') ?? canvas.getContext('webgl');
        const names = gl?.getExtension('WEBGL_debug_renderer_info');
        graphics = String(gl?.getParameter(names?.UNMASKED_RENDERER_WEBGL ?? gl.RENDERER) ?? 'none');
        gl?.getExtension('WEBGL_lose_context')?.loseContext(); // Frees it for the game.
        return gl !== null;
    }

    // Kotlin's coroutines (Dispatchers.Main) go on with a long queue of work by posting the message
    // "dispatchCoroutine" to their own window, after every 16 pieces of work. In Reddit's apps the page
    // is not inside a frame, and what it posts to itself goes to the app: that is how a page talks to
    // Reddit there. The message then never comes back, and the game stops for good before its first
    // picture, without any error. So the message goes to its listener here, through a channel of its own.
    const coroutines = { name: 'dispatchCoroutine', listeners: [], channel: new MessageChannel() };
    const addListener = window.addEventListener;
    window.addEventListener = function (type, listener, options) {
        if (this === window && type === 'message' && typeof listener === 'function' && String(listener).includes(coroutines.name)) {
            coroutines.listeners.push(listener);
        }
        return addListener.call(this, type, listener, options);
    };
    coroutines.channel.port1.onmessage = () => {
        for (const listener of coroutines.listeners) listener.call(window, { source: window, data: coroutines.name, stopPropagation() {} });
    };
    let postMessage = window.postMessage;
    function post(message, ...rest) {
        if (message === coroutines.name && coroutines.listeners.length > 0) return coroutines.channel.port2.postMessage(0);
        return postMessage.call(this, message, ...rest);
    }
    try {
        // Also when the app puts its own postMessage in place later on.
        Object.defineProperty(window, 'postMessage', { configurable: true, enumerable: true, get: () => post, set: (value) => { postMessage = value; } });
    } catch {
        window.postMessage = post;
    }
    // Whether this page gets back what it posts to itself, for the reports.
    const check = `${coroutines.name}-check`;
    let checked = false;
    addListener.call(window, 'message', (event) => { if (event.data === check) checked = true; });
    postMessage.call(window, check, '*');
    setTimeout(() => { ownMessagesLost = !checked; }, 500); // In a browser it takes a few milliseconds.

    if (typeof WebAssembly !== 'object') return fail();
    if (!graphicsWork) return fail(NO_GRAPHICS);
    addEventListener('unhandledrejection', (event) => onError(event.reason));
    addEventListener('error', (event) => { if (event.error) onError(event.error); });
    loadGame(0);
    setTimeout(measureSpeed, 0); // While the game downloads.
})();
