# devvit-bridge

Everything a Kotlin/Wasm game needs to run inside a Reddit post (Devvit Web). Reddit's developer kit,
`@devvit/web`, exists for JavaScript and TypeScript only; this is the piece between it and Kotlin.
It knows nothing of the game that uses it.

| Part | Runs | Files | Does |
|------|------|-------|------|
| Kotlin | in the post (wasmJs); its common code also on the JVM | `src/` | `DevvitApi`: requests to the app's own server, with timeouts and retries. `DevvitClient`: Reddit's features, such as toasts, forms, navigation, the large view, sharing, login, payments. `DevvitRealtime`: Reddit's realtime channels as a `Flow`. `DevvitContext`: where the game runs and for whom. `DeviceStorage`: data on the device, kept apart per player. `DevvitLoader`: start signals and reports |
| Client script | in the post | `web/devvit-client.ts` | Opens Reddit's own client library to Kotlin, so every feature behaves exactly as in Reddit's TypeScript |
| Page script | in the post | `web/devvit-loader.js` | Loads the game behind a loading screen with a progress bar. Asks again for files that do not arrive, checks for WebGL, keeps Kotlin's coroutines going where Reddit's apps take the messages a page posts to itself, keeps Compose away from the Cache API (which embedded pages may block), notices lost graphics and a picture that stopped after an error, and reports starts, slow starts, problems, scrolling and the speed of the device |
| Server | on Reddit's servers (Node) | `server/` | Answers the game's requests in the same message format, turns errors into answers the game understands, writes the page's reports to the app's log, and starts Kotlin/Wasm modules on the server |

## What of Reddit's kit is covered

| `@devvit/web/client` | Kotlin |
|----------------------|--------|
| `context` | `DevvitContext`: `postId`, `subredditId`, `subredditName`, `userId`, `username`, `appSlug`, `appVersion`, `commentId`, `postAuthorId`, `postData`, `nativeClient`, `nativeClientVersion`, `text(name)` |
| `fetch` to `/api/...` | `DevvitApi` with `DevvitWebView.transport` |
| `showToast` | `DevvitClient.showToast(text, appearance)` |
| `navigateTo`, `navigateToPost` | `DevvitClient.navigateTo(url)`, `navigateToPost(postId, expanded, title, path, userData)` |
| `getWebViewMode`, `requestExpandedMode`, `exitExpandedMode` | `DevvitClient.webViewMode`, `requestExpandedMode(entry, title)`, `exitExpandedMode()` |
| `showShareSheet`, `getShareData` | `DevvitClient.showShareSheet(data, title, text, postId)`, `shareData` |
| `showLoginPrompt` | `DevvitClient.showLoginPrompt()` |
| `showForm` | `DevvitClient.showForm(DevvitForm)` with every field type: text, paragraph, number, toggle, select, image, group |
| `canRunAsUser` | `DevvitClient.canRunAsUser()` |
| `purchase` (`@devvit/payments`) | `DevvitClient.purchase(skus, metadata)` |
| `connectRealtime`, `disconnectRealtime`, `isRealtimeConnected` | `DevvitRealtime.events(channel)`, `messages(channel)`, `isConnected(channel)` |

Not covered: `getAdPayload` (promoted posts) and the deprecated `addWebViewModeListener`. The server's
kit (`@devvit/web/server`: Redis, Reddit's API, the scheduler, `realtime.send`) stays TypeScript, with
`server/` for the routes between it and the game.

## Messages to the server

The game sends `POST /api/<request>` with `{"type":"<request>","data":...}`. The server answers
with HTTP 200 and either `{"type":"<request>_response","data":...}` or
`{"type":"<request>_error","code":"...","retryable":false,"error":"..."}`.

- `code` is for the game, for example `signed_out`. `error` is a text for the player.
- `retryable` says whether the same request may succeed later. An error that does not say counts as
  retryable, so nothing is given up because of it.
- Both sides ignore fields they do not know, so either can add some without breaking the other.

Reddit's own script in the post signs every request to the page's origin, so the server knows
the post and the player (`context` of `@devvit/web/server`). The game sends neither, and the server
should not believe the game when it does.

`DevvitEnvelope.kt` and `server/messages.ts` describe the format; change both together.

## Using it in a game

### Build

```kotlin
// settings.gradle.kts
include(":devvit-bridge")

// build.gradle.kts of the game
commonMain.dependencies { implementation(project(":devvit-bridge")) }
// The page script goes next to index.html.
wasmJsMain { resources.srcDir(rootProject.layout.projectDirectory.dir("devvit-bridge/web")) }
```

Bundle the client script with Reddit's library next to `index.html`, for example with esbuild
(here: `scripts/build.mjs`; `@devvit/web` must be a dependency of the npm project):

```js
await build({ entryPoints: ['devvit-bridge/web/devvit-client.ts'], outfile: 'webroot/devvit-client.js',
  bundle: true, platform: 'browser', format: 'iife', minify: true });
```

### The page

```html
<script src="devvit-client.js"></script>
<script src="devvit-loader.js" data-script="game.js" data-name="mygame"
        data-stopped="Something went wrong and the game has stopped. Your progress is safe."></script>
```

`index.html` also needs these elements: `#loading`, the loading screen, which is removed once the game
is ready; `#status` for a line of text; `#bar`, the progress bar, inside a track element that is hidden
when the start fails; and `#retry`, a hidden button for loading again. The game draws into an element
of its own (`#game`), because Compose removes everything else from the one it gets.

| Setting | Default | Meaning |
|---------|---------|---------|
| `data-script` | `game.js` | Kotlin's start script (webpack's `outputFileName`) |
| `data-files` | `3` | Downloads that fill the progress bar: the script and its `.wasm` files |
| `data-name` | `devvit-game` | Prefix of the note in `localStorage` that lets the next start report one that never finished |
| `data-stopped` | a general text | What the player reads when the game stopped drawing |

### Start

```kotlin
fun main() {
    DevvitLoader.step("running")
    val storage = DeviceStorage.forPlayer("mygame") // per player and subreddit, see below
    ComposeViewport(document.getElementById("game")!!) {
        LaunchedEffect(Unit) { DevvitLoader.step("drawing") }
        MyGame(storage, onFirstScreen = DevvitLoader::ready)

        // After an error the page asks for new pictures to see whether drawing still works.
        var redraws by remember { mutableIntStateOf(0) }
        LaunchedEffect(Unit) { DevvitLoader.onRedrawRequest { redraws++ } }
        Canvas(Modifier.size(1.dp).graphicsLayer()) { drawRect(Color.Transparent, alpha = redraws % 2f) }
    }
}
```

`DevvitLoader.step` marks how far the start got, `DevvitLoader.report(what, message)` sends a report of
the game's own, such as a file that was missing.

### Requests to the server

```kotlin
@Serializable data class Init(val name: String)
@Serializable data class Save(val level: String, val stars: Int)
@Serializable data class Saved(val total: Int)

suspend fun talk() {
    if (!DevvitWebView.isAvailable) return // a plain browser tab: there is no server
    val api = DevvitApi(DevvitWebView.transport) // three attempts of 10 s
    when (val reply = api.call<Init>("init")) {
        is DevvitReply.Ok -> println("Hello ${reply.data.name}")
        is DevvitReply.Error -> println(reply.message) // reply.code, reply.retryable
        null -> println("Reddit did not answer")
    }
    api.call<Save, Saved>("save", Save("L01", 3))
}
```

`DevvitApi` takes any `DevvitTransport`, so the game's own code can be tested on the JVM with a fake
server (see `DevvitApiTest` and `TapCounterTest`).

### Reddit's features

```kotlin
if (DevvitClient.isAvailable) { // inside a post, with devvit-client.js
    DevvitClient.showToast("Saved!", ToastAppearance.Success)
    DevvitClient.showLoginPrompt()

    val answer = DevvitClient.showForm(
        DevvitForm(
            title = "Name your machine",
            fields = listOf(
                DevvitFormField.Text("name", "Name", required = true),
                DevvitFormField.Toggle("public", "Show it to others"),
            ),
        ),
    )
    if (answer is DevvitFormResult.Submitted) println(answer.text("name"))

    DevvitClient.showShareSheet(data = "L03", text = "Can you solve this?")
}
```

Outside a post each call throws `DevvitUnavailableException`. Reddit opens and closes the large view
and asks for permissions only in answer to a click or tap of the player: call `requestExpandedMode`,
`exitExpandedMode` and `canRunAsUser` from `onClick`. Compose reacts to the pointer being released,
just before the browser's `click`; the client script waits for that click, up to a second.

### Realtime

```kotlin
// devvit.json: "permissions": { "realtime": true }; the server sends with realtime.send(channel, message).
DevvitRealtime.messages("scores").collect { message -> // letters, digits and _ only
    println(message) // a JsonElement
}
```

Collecting connects, cancelling disconnects. `events(channel)` also says when the connection comes and goes.

### Data on the device

`DeviceStorage.forPlayer(app)` keeps texts in the browser's `localStorage` under `<app>.<subreddit>.<player>.`,
or `<app>.local.` in a plain browser tab. Reddit's address for the game contains neither subreddit nor
player, so without that, players sharing a device would see each other's data. Embedded pages may be
refused storage; then what was written is kept for the session. Inside Reddit the address also
contains the app version, so **the data is gone after every update**: it can only ever be a copy, for
a quick start or for results the server has not confirmed yet.

### Server

```ts
import { context, createServer, getServerPort } from '@devvit/web/server';
import { createRequestListener, logBrowserReport, RequestError } from '../devvit-bridge/server/index.js';

const listener = createRequestListener({
  requests: {
    init: async () => ({ name: context.username ?? 'guest' }),
    save: async (data) => {
      if (!context.userId) throw new RequestError('signed_out', 'Log in to save.'); // final
      return { total: 3 };
    },
  },
  report: async (data) => logBrowserReport(data, { version: '1.0.0' }),
  internal: { '/internal/menu/create-post': async () => ({ showToast: 'Post created' }) },
});
createServer(listener).listen(getServerPort());
```

- A `RequestError` reaches the game as its `code`, message and `retryable` (false unless given). Any
  other error reaches it as a retryable `server_error`, without details, and is logged.
- Request names are found only in the given table, so `/api/constructor` is no request.
- Bodies over 16 KB (`maxBodyBytes`) and broken JSON are answered with `bad_request`.
- Every reply states its length, which Reddit requires of `/internal/` replies.
- `/api/report` always answers `{}`, so a page never waits for it. Anybody can send reports, so
  limit them per player before you log them.

## The page's script in detail

- **Files that do not arrive.** Inside Reddit's apps a request sometimes gets no answer at all. A
  file (any `GET`) that has not begun to arrive within 15 s is asked for again, up to twice; so is one
  that failed or got an answer that may change (5xx, 408, 429). `.wasm` files are asked for again after
  any failed answer. Requests to the server (`POST`) are left alone; `DevvitApi` repeats them itself.
- **Messages a page posts to itself.** Kotlin's coroutines (`Dispatchers.Main`) go on with a long
  queue of work by posting `dispatchCoroutine` to their own window. In Reddit's apps the page is not
  inside a frame, and what it posts to itself goes to the app, so that message never comes back and
  the game stops before its first picture, without an error. The script hands it to the coroutines'
  listener through a `MessageChannel` of its own, also when the app puts its own `postMessage` in
  place later. A start report says `own messages lost` when the page does not get its messages back.
- **Graphics.** Without WebGL the player is told so at once. When the browser takes the graphics away
  from the page, as phones do when memory runs short, that is reported.
- **A picture that stopped.** One error while drawing can freeze the picture for good. After an
  error the script asks the game for new pictures and counts what reaches the graphics chip; when
  nothing does, the player is told, and their progress is safe.
- **Starts that never finish.** The page notes every second how far it is. A player who gives up on a
  frozen page closes it before it can say anything, so the next start reports the note. A start that
  takes over 20 s is reported while it still goes on.

## Reading the reports

`logBrowserReport` writes one line per report: `From a browser: {...}`. Read them with
`npx devvit logs r/<subreddit> --since 1d --show-timestamps`.

| `what` | Meaning |
|--------|---------|
| `start` | The game's first screen is drawn. `message` lists when each step was reached in ms since the page opened (`downloaded`, `compiled`, the game's own steps, `ready`; `again <file>` for a file asked for again), frames drawn, size of the downloads and the three longest freezes |
| `slow start` | 20 s have passed without the first screen; `message` as for `start`, so far |
| `earlier start not finished` | The player closed the page before the first screen; `message` shows the last step it reached |
| `graphics lost` | The browser took the graphics away |
| `scrolling` | Frames during the first five seconds of scrolling; more than one in 60 over 50 ms is visible |
| `start failed`, `error`, `game stopped` | What went wrong, with the error |
| anything else | Sent by the game with `DevvitLoader.report` |

| Field | Meaning |
|-------|---------|
| `stage` | `downloading`, `starting` or `playing` |
| `ms` | Milliseconds since the page opened |
| `freezeMs` | The longest time the page could not react (not known in Safari) |
| `window` | Width x height @ pixel ratio |
| `device` | The browser's user agent |
| `graphics` | The graphics chip |
| `client` | Reddit's app and its version, such as `IOS 2026.50.0.2417036`; empty in a browser |
| `cpuMs` | Milliseconds for a fixed piece of work: about 3 on a fast computer. Ten times more means a slow device, or a browser that runs scripts without its compiler, as Edge does with "Enhance your security on the web" for sites one rarely visits. That makes a Kotlin/Wasm game about three times slower |

Nothing in a report says who sent it.

## Kotlin code on the server

The server can run the game's own Kotlin code, such as its rules, so that they exist once and a
result from the game can be checked by playing it again. In short:

1. A Gradle module with `wasmJs { nodejs(); binaries.executable() }` and `@JsExport` functions that
   take and return plain values (strings, numbers), for example JSON texts.
2. A task that copies `<name>.wasm`, `<name>.import-object.mjs` and `<name>.js-builtins.mjs` from
   `compileProductionExecutableKotlinWasmJsOptimize`.
3. A start file that esbuild bundles with `loader: { '.wasm': 'binary' }`, since Kotlin's own one reads
   the `.wasm` from disk, which a one-file server bundle cannot:

   ```js
   import { instantiateKotlinWasm } from '../devvit-bridge/server/kotlin.ts';
   import { importObject } from './build/module/rules.import-object.mjs';
   import bytes from './build/module/rules.wasm';

   export const instantiateRules = () => instantiateKotlinWasm(bytes, importObject);
   ```

Starting takes about 50 ms, so do it on first use rather than when the server starts.

## Limits

- Made for Compose Multiplatform for the web. The page script depends on how Compose loads its files
  (three downloads, the Cache API), so test it again after each Compose update.
- What Reddit's apps do with a feature can only be seen inside Reddit. The tests check that Kotlin
  reaches Reddit's library with the right values, and that the library sends what Reddit's apps read.
- It is a folder, not a published package. To use it elsewhere, copy the folder and
  the versions it uses from `gradle/libs.versions.toml` (Kotlin, kotlinx-serialization,
  kotlinx-coroutines, kotlinx-browser), and add `@devvit/web` and esbuild to the npm project.

## Tests

- `./gradlew :devvit-bridge:jvmTest :devvit-bridge:wasmJsTest`: messages, retries and timeouts, forms,
  orders, device storage; in Wasm also Reddit's context and every call into the client script,
  realtime callbacks included.
- `npm test` runs `server/bridge.test.ts` (routes over real HTTP, errors, reports, starting Wasm) and
  `web/devvit-client.test.ts`, which runs the client script with Reddit's real library and checks the
  messages it sends to Reddit's app.
