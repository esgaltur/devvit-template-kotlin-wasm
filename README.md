# Devvit template for Kotlin/Wasm

A starter for games on Reddit written in **Kotlin** with **Compose Multiplatform**, compiled to WebAssembly.
It runs inside a Reddit post through [Devvit Web](https://developers.reddit.com/docs/).

![The post in the feed, and the game after Play](docs/screenshot.png)

The example is a small game: tap to keep the ball up, and the taps of everyone in the post are counted together.
It shows drawing and animation with Compose, requests to a server, and saving with Redis.

This is a community project. It is not made or endorsed by Reddit or JetBrains.

## Getting started

You need [Node.js](https://nodejs.org) 22.13 or newer, a JDK 17 or newer to start Gradle (it downloads JDK 21 for the
build if that is missing), and a Reddit account.

1. Copy this repository (**Use this template** on GitHub) and run `npm install`.
2. Choose a name of your own, 3 to 20 characters (small letters, digits and hyphens, a letter first), and put it in `devvit.json` and
   `package.json` in place of `kotlin-wasm-game`.
3. `npm run login`, then `npx devvit upload` to create the app on Reddit.
4. `npm run playtest` builds the game and installs it on a test subreddit. It builds again whenever you save a file.

To see the game without Reddit, run `npm run desktop`. It opens in a window, and only counts your own taps.

## Commands

| Command | Does |
|---------|------|
| `npm run desktop` | Opens the game in a window, the quickest way to work on it |
| `npm run playtest` | Runs it on Reddit and builds again after changes |
| `npm run build` | Builds `webroot/` and `dist/server/` for release |
| `npm test` | Checks types and runs the Kotlin and server tests |
| `npm run publish-app` | Tests, uploads and asks Reddit to review the app |

## What is where

| Path | What |
|------|------|
| `game/src/commonMain` | **The game.** `App.kt` draws it, `Ball.kt` is its physics, `TapCounter.kt` talks to the server |
| `game/src/wasmJsMain` | Its start on Reddit, and the page with the loading screen |
| `game/src/desktopMain` | Its start in a window |
| `src/server/routes.ts` | **The server**, in TypeScript: answers the game, saves with Redis, creates posts |
| `src/client/` | The splash page: what people see in the feed before they press Play |
| `devvit.json` | The app for Reddit: pages, permissions, menu items |

## How it fits together

**[Diagrams of how it all works](docs/HOW_IT_WORKS.md)**: what runs where, the start, a tap, and the build.

- The feed shows the **splash page**, a few KB. The game (about 11 MB before compression, most of it Compose's drawing
  library) loads only after Play.
- [devvit-kotlin-bridge](https://github.com/esgaltur/devvit-kotlin-bridge) connects Kotlin to Reddit. It is one npm package with
  the Kotlin library inside, so run `npm install` before Gradle. To update it, change its version in `package.json` and
  `gradle/libs.versions.toml`.
- Its `devvit-loader.js` shows the progress, loads files again that do not arrive, and works around things
  that stop Kotlin/Wasm inside Reddit's apps. Problems of players show up in `npx devvit logs <subreddit>`.
- The game calls the server with `DevvitApi`. Messages are `@Serializable` classes in Kotlin; `TapCounter.kt` and
  `routes.ts` have to agree on them.
- Toasts, forms, sharing, login, purchases and realtime messages are there for Kotlin too, through `DevvitClient` and
  `DevvitRealtime`.

Players need a browser with WebAssembly garbage collection: current Chrome, Edge and Firefox, or Safari 18.2 and newer.
The loader tells everyone else to update.

## Advice

- Never trust the game on the server: anybody can send any request. Check values, and take the post and the player
  from Devvit's `context`.
- Bundle taps, moves and scores instead of sending each one, as `TapCounter` does.
- If you store anything about players, read Reddit's rules on
  [user data](https://developers.reddit.com/docs/) first. The example stores none.

## License

[BSD 3-Clause](LICENSE)
