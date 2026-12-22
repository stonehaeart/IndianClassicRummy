# Indian Classic Rummy
Made by Kaladharan

Online, up to 4 players.

Classic 13-card Indian Rummy for Android. See who is online, send an invitation, and play with table chat.

- `server/`  Node.js game server (WebSocket). It deals, checks every move and keeps hands secret.
- `android/` Android app (Kotlin, Jetpack Compose, Material 3 Expressive).

## Playing with friends
1. Open the app, enter your name and the server address, tap **Go online**.
2. You see everyone who is online. Tap **Invite** next to a player.
3. They get a pop-up and can accept or decline. Invitations expire after 60 seconds.
4. Up to 4 players. The host (the person who invited first) picks the number of deals and starts the game.
5. Invitations arrive while the app is open and online. There are no push notifications.

## How it plays
- 2 decks plus 2 printed jokers, 13 cards each, one random wild joker per deal.
- Draw from the stock or the discard pile, then discard. Group your cards, select your finish card and Declare.
- A valid declaration needs at least two sequences, one of them pure (no joker). The rest can be sets or sequences.
- The other players then show their cards. Their points are the cards outside valid groups (max 80).
- Drop: 20 points before your first draw, 40 after. Wrong declaration: 80 points.
- The host picks the number of deals (1 to 10). Lowest total wins.
- Turn timer 40 s: if you are away the server plays a draw and discard for you, and drops you after 3 missed turns.

## Run the server
```
cd server
npm install
npm start
npm test
```

## Deploy the server (free, from your phone)
1. Push this repo to GitHub.
2. On render.com choose **New > Blueprint**, pick this repo. `render.yaml` sets everything up.
3. Copy the address Render gives you and change `https://` to `wss://`.
4. Paste it in the app under **Server address**.

Free hosting sleeps when idle, so the first connection can take about a minute.

## Build the app
GitHub Actions builds the APK (see `.github/workflows/build.yml`). Download it from the run's Artifacts.
