# How it works

Four pictures, from the whole to the details. They are [Mermaid](https://mermaid.js.org) text, which GitHub draws.

## 1. What runs where

The game runs on the player's device, inside the post. The server runs at Reddit. Purple is Kotlin, blue is TypeScript or
JavaScript, and everything named `devvit-*` comes from [devvit-kotlin-bridge](https://github.com/esgaltur/devvit-kotlin-bridge).

```mermaid
flowchart TB
    subgraph device["Player's device"]
        splash["Splash page"]
        loader["devvit-loader.js<br/>loading screen, reports"]
        game["Your game<br/>Kotlin/Wasm + Compose"]
        bridge["Bridge library<br/>Kotlin"]
        client["devvit-client.js<br/>Reddit's client library"]
        app["Reddit app or website"]
    end
    subgraph reddit["Reddit's servers"]
        server["Your server<br/>routes.ts"]
        redis[("Redis")]
        api["Reddit API"]
    end

    splash -- "Play" --> loader
    loader -- "starts" --> game
    game --> bridge
    bridge -- "toasts, sharing, login" --> client
    client --> app
    bridge -- "game requests" --> server
    loader -- "reports" --> server
    server -- "saves" --> redis
    server -- "creates posts" --> api

    classDef kotlin fill:#7f52ff,stroke:#4b2bb3,color:#ffffff
    classDef ts fill:#2f74c0,stroke:#1d4c80,color:#ffffff
    classDef other fill:#e8e8ee,stroke:#8a8a99,color:#1a1a1a
    class game,bridge kotlin
    class splash,loader,client,server ts
    class app,redis,api other
```

Reddit also calls your server itself: when a moderator picks the menu item, and when the app is installed.

## 2. From the feed to the first picture

The feed gets only the small splash page. The game is loaded after Play.

```mermaid
sequenceDiagram
    actor P as Player
    participant S as Splash page
    participant R as Reddit
    participant L as devvit-loader.js
    participant G as Your game
    participant V as Your server

    P->>S: taps Play
    S->>R: requestExpandedMode("game")
    R->>L: opens index.html in a large view
    L->>L: checks the browser, shows the progress bar
    L->>R: loads game.js and the .wasm files
    Note over L,R: A file that does not begin to arrive<br/>within 15 s is asked for again
    R-->>L: files
    L->>G: starts main()
    G-->>L: step("running"), step("drawing")
    G->>G: draws the first screen
    G-->>L: ready()
    L->>L: takes the loading screen away
    L->>V: POST /api/report (how the start went)
    G->>V: POST /api/taps
    V-->>G: taps of everyone so far
```

## 3. A tap, from the finger to Redis

The game shows a tap at once and sends the taps bundled, at most once a second.

```mermaid
sequenceDiagram
    actor P as Player
    participant A as App.kt
    participant T as TapCounter.kt
    participant D as DevvitApi
    participant V as routes.ts
    participant DB as Redis

    P->>A: taps the ball
    A->>T: tap()
    T-->>A: total + 1, shown at once
    Note over T,D: up to a second later
    T->>D: add-taps {count: 4}
    D->>V: POST /api/add-taps
    Note over D,V: Reddit adds which post and which player
    V->>V: is count a whole number from 1 to 50?
    alt valid
        V->>DB: incrBy taps:(post), 4
        DB-->>V: 105
        V-->>D: add-taps_response {total: 105}
        D-->>T: DevvitReply.Ok
    else not valid
        V-->>D: add-taps_error {code, retryable, error}
        D-->>T: DevvitReply.Error, with a text for the player
    end
    T-->>A: new total or the problem
```

Questions such as `taps` are sent up to three times when no answer comes. `add-taps` is sent once: if only the answer was
lost, sending it again would count the taps twice.

## 4. From source code to a post

```mermaid
flowchart LR
    subgraph source["Source"]
        kt["game/<br/>Kotlin"]
        splashsrc["src/client/<br/>splash page"]
        srv["src/server/<br/>TypeScript"]
        pkg["devvit-kotlin-bridge<br/>npm package"]
    end
    gradle["Gradle"]
    esbuild["esbuild"]
    webroot["webroot/<br/>what players load"]
    dist["dist/server/index.cjs"]
    upload["devvit upload<br/>or playtest"]
    post["Post on Reddit"]

    kt --> gradle
    pkg -- "Kotlin library" --> gradle
    pkg -- "page scripts, server routes" --> esbuild
    splashsrc --> esbuild
    srv --> esbuild
    gradle --> webroot
    esbuild --> webroot
    esbuild --> dist
    webroot --> upload
    dist --> upload
    upload --> post

    classDef kotlin fill:#7f52ff,stroke:#4b2bb3,color:#ffffff
    classDef ts fill:#2f74c0,stroke:#1d4c80,color:#ffffff
    classDef other fill:#e8e8ee,stroke:#8a8a99,color:#1a1a1a
    class kt,gradle kotlin
    class splashsrc,srv,esbuild ts
    class pkg,webroot,dist,upload,post other
```

`npm run build` does all of this up to `webroot/` and `dist/`. `npm run playtest` does it again after every change.
