'use strict';
const http = require('http');
const { WebSocketServer } = require('ws');
const game = require('./game');

const PORT = process.env.PORT || 8080;

const server = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/plain' });
  res.end('Indian Rummy server is running\n');
});

const wss = new WebSocketServer({ server, maxPayload: 16 * 1024 });

wss.on('connection', (ws) => {
  ws.isAlive = true;
  ws.on('pong', () => { ws.isAlive = true; });
  const conn = {
    send: (obj) => { if (ws.readyState === 1) ws.send(JSON.stringify(obj)); },
    code: null,
    pid: null,
    count: 0,
  };
  ws.on('message', (data) => {
    if (++conn.count > 40) return; // simple flood guard (reset every second)
    try {
      game.handle(conn, JSON.parse(data.toString()));
    } catch (e) {
      conn.send({ t: 'error', msg: 'Bad message.' });
    }
  });
  ws.on('close', () => game.onClose(conn));
  ws.on('error', () => {});
  ws.conn = conn;
});

setInterval(() => {
  for (const ws of wss.clients) {
    ws.conn.count = 0;
    if (!ws.isAlive) { ws.terminate(); continue; }
    ws.isAlive = false;
    ws.ping();
  }
}, 25000);

setInterval(game.sweep, 60000);

server.listen(PORT, () => console.log(`Rummy server listening on ${PORT}`));
