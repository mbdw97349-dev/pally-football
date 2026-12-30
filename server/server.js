const http = require('http');
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 8080;

// Lightweight usage counter (in memory, resets when the server restarts).
// A player is identified by a persistent install/device id if the app sends one;
// otherwise by account name, or by a generated per-connection session id.
const seenPlayers = new Map(); // playerId -> firstSeen ms
const dailyPlayers = new Map(); // YYYY-MM-DD -> Set of playerId
let roomsCreated = 0;
function dayKey(ts) { return new Date(ts).toISOString().slice(0, 10); }
function trackPlayer(id) {
  if (!id) return;
  const now = Date.now();
  if (!seenPlayers.has(id)) seenPlayers.set(id, now);
  const k = dayKey(now);
  let set = dailyPlayers.get(k);
  if (!set) { set = new Set(); dailyPlayers.set(k, set); }
  set.add(id);
  if (dailyPlayers.size > 14) {
    for (const key of Array.from(dailyPlayers.keys())) if (key < dayKey(now - 13 * 86400000)) dailyPlayers.delete(key);
  }
}
function statsSnapshot() {
  const today = dailyPlayers.get(dayKey(Date.now()));
  return { totalPlayers: seenPlayers.size, playersToday: today ? today.size : 0, roomsCreated };
}

const server = http.createServer((req, res) => {
  const url = (req.url || '/').split('?')[0];
  if (url === '/stats') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8', 'Access-Control-Allow-Origin': '*' });
    res.end(JSON.stringify(statsSnapshot()));
    return;
  }
  if (url === '/leaderboard') {
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8', 'Access-Control-Allow-Origin': '*' });
    res.end(JSON.stringify({ list: leaderboardList() }));
    return;
  }
  res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end('Play Football 2026 online server is running\n');
});
const wss = new WebSocketServer({ server });

const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
const rooms = new Map();
const users = new Map();
const friends = new Map();
const messages = new Map();
const pendingInvites = new Map();
// In-game accounts: name -> { salt, hash }. Kept in memory, so they reset when the server restarts.
const accounts = new Map();
// Online points leaderboard: name -> { points, wins }
const points = new Map();
function ensurePoints(name) {
  if (!points.has(name)) points.set(name, { points: 0, wins: 0 });
  return points.get(name);
}
function leaderboardList() {
  return Array.from(points.entries())
    .filter(([name, v]) => v.points > 0 || v.wins > 0)
    .map(([name, v]) => ({ name, points: v.points, wins: v.wins }))
    .sort((a, b) => b.points - a.points || b.wins - a.wins || a.name.localeCompare(b.name))
    .slice(0, 100);
}
const LEAGUE_FILE = process.env.LEAGUE_FILE || path.join(__dirname, 'leagues.json');
let leagues = new Map(); // code -> league
try { if (fs.existsSync(LEAGUE_FILE)) { const arr = JSON.parse(fs.readFileSync(LEAGUE_FILE, 'utf8')); for (const l of arr) leagues.set(l.code, l); } } catch (e) {}
function saveLeagues() { try { fs.writeFileSync(LEAGUE_FILE, JSON.stringify(Array.from(leagues.values()))); } catch (e) {} }
function emptyRow() { return { played: 0, won: 0, drawn: 0, lost: 0, gf: 0, ga: 0, points: 0 }; }
function leagueRoundRobin(members) {
  const list = members.slice();
  const bye = list.length % 2 !== 0;
  if (bye) list.push('__BYE__');
  const n = list.length, rounds = [];
  for (let r = 0; r < n - 1; r++) {
    const pairs = [];
    for (let i = 0; i < n / 2; i++) {
      const a = list[i], b = list[n - 1 - i];
      if (a !== '__BYE__' && b !== '__BYE__') pairs.push({ home: a, away: b });
    }
    rounds.push(pairs);
    list.splice(1, 0, list.pop());
  }
  return rounds;
}
function rebuildLeagueFixtures(lg) {
  const old = new Map();
  for (const f of (lg.fixtures || [])) if (f.hs != null && f.as != null) old.set([f.home, f.away].sort().join('|') + ':' + f.round, f);
  const rounds = leagueRoundRobin(lg.members);
  const fx = [];
  const usedOld = new Set();
  rounds.forEach((pairs, ri) => {
    for (const p of pairs) {
      const f = { round: ri + 1, home: p.home, away: p.away, hs: null, as: null };
      for (const of of old.values()) {
        if (of.home === f.home && of.away === f.away && !usedOld.has(of)) { f.hs = of.hs; f.as = of.as; usedOld.add(of); }
      }
      fx.push(f);
    }
  });
  lg.fixtures = fx;
  lg.currentRound = 1;
  for (const f of fx) if (f.hs == null && f.round > 0) { lg.currentRound = Math.min(lg.currentRound || f.round, f.round); }
  computeLeagueTable(lg);
}
function computeLeagueTable(lg) {
  const table = {};
  for (const m of lg.members) table[m] = emptyRow();
  for (const f of (lg.fixtures || [])) {
    if (f.hs == null || f.as == null) continue;
    const h = table[f.home], a = table[f.away];
    if (!h || !a) continue;
    h.played++; a.played++; h.gf += f.hs; h.ga += f.as; a.gf += f.as; a.ga += f.hs;
    if (f.hs > f.as) { h.won++; h.points += 3; a.lost++; }
    else if (f.hs < f.as) { a.won++; a.points += 3; h.lost++; }
    else { h.drawn++; a.drawn++; h.points++; a.points++; }
  }
  lg.table = table;
}
function leagueState(lg) {
  return { type: 'league_state', code: lg.code, name: lg.name, members: lg.members, currentRound: lg.currentRound, fixtures: lg.fixtures, table: lg.table };
}
function broadcastLeague(lg) {
  const set = new Set(lg.members);
  for (const [nm, ws] of users.entries()) {
    if (set.has(nm) && ws && ws.readyState === 1) send(ws, leagueState(lg));
  }
}
function makeLeagueCode() {
  let c = '';
  for (let i = 0; i < 6; i++) c += CODE_CHARS[Math.floor(Math.random() * CODE_CHARS.length)];
  return leagues.has(c) ? makeLeagueCode() : c;
}
function recordLeagueResult(winner, loser, hostName, guestName, hs, gs) {
  for (const lg of leagues.values()) {
    if (!lg.members.includes(winner) || !lg.members.includes(loser)) continue;
    const pair = [winner, loser].sort().join('|');
    const candidates = (lg.fixtures || []).filter(f => f.hs == null && [f.home, f.away].sort().join('|') === pair);
    if (!candidates.length) continue;
    const f = candidates[0];
    let wScore = 1, lScore = 0;
    if (typeof hs === 'number' && typeof gs === 'number' && hostName && guestName) {
      if (hostName === f.home && guestName === f.away) { wScore = hs; lScore = gs; }
      else if (hostName === f.away && guestName === f.home) { wScore = gs; lScore = hs; }
    }
    if (winner === f.home) { f.hs = wScore; f.as = lScore; } else { f.hs = lScore; f.as = wScore; }
    computeLeagueTable(lg);
    const next = (lg.fixtures || []).find(x => x.hs == null);
    lg.currentRound = next ? next.round : 99;
    lg.updated = Date.now();
    saveLeagues();
    broadcastLeague(lg);
  }
}
let queue = [];

function makeCode() {
  let c = '';
  for (let i = 0; i < 6; i++) c += CODE_CHARS[Math.floor(Math.random() * CODE_CHARS.length)];
  return rooms.has(c) ? makeCode() : c;
}
function send(ws, obj) { if (ws && ws.readyState === 1) { try { ws.send(JSON.stringify(obj)); } catch (e) {} } }
function pairKey(a, b) { return [a, b].sort().join('|'); }
function lobbyMsg(room) {
  return { type: 'lobby', hostTeam: room.hostTeam, guestTeam: room.guestTeam, competition: room.competition, difficulty: room.difficulty, hostName: room.hostName, guestName: room.guestName, started: room.started };
}
function deliverInvites(ws, name) {
  if (!ws || !name) return;
  const list = pendingInvites.get(name);
  if (!list) return;
  pendingInvites.delete(name);
  const now = Date.now();
  for (const inv of list) {
    if (now - inv.ts > 120000) continue;
    send(ws, { type: 'invite', from: inv.from, to: name, code: inv.code });
  }
}
function createRoom(hostWs, hostName) {
  const code = makeCode();
  const room = { code, host: hostWs, guest: null, hostTeam: null, guestTeam: null, competition: '', difficulty: 'MEDIUM', hostName: hostName || '', guestName: '', started: false, lastState: null, updated: Date.now() };
  rooms.set(code, room);
  roomsCreated++;
  hostWs.roomCode = code; hostWs.role = 'host';
  send(hostWs, { type: 'room', code, role: 'host' });
  return room;
}
function joinRoom(ws, name, code) {
  const room = rooms.get(code);
  if (!room) { send(ws, { type: 'error', message: 'room_not_found' }); return; }
  if (room.guest && room.guest !== ws && room.guest.readyState === 1) { send(ws, { type: 'error', message: 'room_full' }); return; }
  room.guest = ws; room.guestName = name || ''; ws.roomCode = code; ws.role = 'guest';
  send(ws, { type: 'room', code, role: 'guest' });
  send(room.host, { type: 'guest_joined' });
  send(room.host, lobbyMsg(room));
  send(ws, lobbyMsg(room));
}

function hashPassword(password, salt) {
  return crypto.pbkdf2Sync(password, salt, 10000, 32, 'sha256').toString('hex');
}
function cleanName(raw) {
  return String(raw == null ? '' : raw).trim().slice(0, 20);
}
function authenticate(ws, name) {
  ws.name = name;
  ws.authed = true;
  users.set(name, ws);
  trackPlayer('acct:' + name);
  deliverInvites(ws, name);
}
function registerAccount(ws, msg) {
  const name = cleanName(msg.name);
  const password = String(msg.password == null ? '' : msg.password);
  if (name.length < 2) { send(ws, { type: 'auth_error', reason: 'bad_name' }); return; }
  if (password.length < 4) { send(ws, { type: 'auth_error', reason: 'bad_password' }); return; }
  if (accounts.has(name)) { send(ws, { type: 'auth_error', reason: 'name_taken' }); return; }
  const salt = crypto.randomBytes(16).toString('hex');
  accounts.set(name, { salt, hash: hashPassword(password, salt) });
  ensurePoints(name);
  authenticate(ws, name);
  send(ws, { type: 'auth_ok', name, points: ensurePoints(name).points });
}
function loginAccount(ws, msg) {
  const name = cleanName(msg.name);
  const password = String(msg.password == null ? '' : msg.password);
  const acc = accounts.get(name);
  if (!acc) { send(ws, { type: 'auth_error', reason: 'no_account' }); return; }
  const h = Buffer.from(hashPassword(password, acc.salt), 'hex');
  const want = Buffer.from(acc.hash, 'hex');
  if (h.length !== want.length || !crypto.timingSafeEqual(h, want)) {
    send(ws, { type: 'auth_error', reason: 'wrong_password' });
    return;
  }
  authenticate(ws, name);
  ensurePoints(name);
  send(ws, { type: 'auth_ok', name, points: ensurePoints(name).points });
}
function logoutAccount(ws) {
  if (ws.name && users.get(ws.name) === ws) users.delete(ws.name);
  ws.name = '';
  ws.authed = false;
  send(ws, { type: 'logged_out' });
}

wss.on('connection', (ws) => {
  ws.isAlive = true;
  ws.name = '';
  ws.authed = false;
  ws.sessionId = 'sess:' + crypto.randomBytes(8).toString('hex');
  trackPlayer(ws.sessionId);
  ws.on('ping', () => { ws.isAlive = true; });
  ws.on('message', (data) => {
    let msg;
    try { msg = JSON.parse(data.toString()); } catch (e) { return; }
    if (!msg || typeof msg.type !== 'string') return;
    const devId = typeof msg.installId === 'string' ? msg.installId.trim().slice(0, 64)
      : (typeof msg.deviceId === 'string' ? msg.deviceId.trim().slice(0, 64) : '');
    if (devId) { ws.installId = devId; trackPlayer('dev:' + devId); }
    if (msg.type === 'register') { registerAccount(ws, msg); return; }
    if (msg.type === 'login') { loginAccount(ws, msg); return; }
    if (msg.type === 'logout') { logoutAccount(ws); return; }
    if (typeof msg.name === 'string' && msg.name.trim()) {
      const nm = msg.name.trim();
      if (!ws.authed) {
        ws.name = nm;
        users.set(nm, ws);
        trackPlayer('name:' + nm);
        deliverInvites(ws, nm);
      }
    }
    switch (msg.type) {
      case 'create': createRoom(ws, msg.name || ws.name); break;
      case 'join': joinRoom(ws, msg.name || ws.name, String(msg.code || '').toUpperCase().trim()); break;
      case 'quick': {
        if (ws.roomCode) break;
        const waiting = queue.find((q) => q !== ws && q.readyState === 1);
        queue = queue.filter((q) => q !== ws && q.readyState === 1);
        if (waiting) {
          const room = createRoom(waiting, waiting.name || 'host');
          room.guest = ws; room.guestName = ws.name || ''; ws.roomCode = room.code; ws.role = 'guest';
          send(ws, { type: 'room', code: room.code, role: 'guest' });
          send(waiting, lobbyMsg(room));
          send(ws, lobbyMsg(room));
        } else {
          queue.push(ws);
          send(ws, { type: 'queue' });
        }
        break;
      }
      case 'rejoin': {
        const code = String(msg.code || '').toUpperCase().trim();
        const room = rooms.get(code);
        if (!room) { send(ws, { type: 'error', message: 'room_not_found' }); return; }
        const role = msg.role === 'guest' ? 'guest' : 'host';
        if (role === 'host') room.host = ws; else room.guest = ws;
        ws.roomCode = code; ws.role = role;
        room.updated = Date.now();
        send(ws, { type: 'room', code, role, rejoined: true });
        send(ws, lobbyMsg(room));
        if (room.started && room.lastState) send(ws, room.lastState);
        break;
      }
      case 'pick': {
        const room = rooms.get(ws.roomCode); if (!room) return;
        if (ws.role === 'host') room.hostTeam = String(msg.team || ''); else room.guestTeam = String(msg.team || '');
        if (msg.competition) room.competition = String(msg.competition);
        if (msg.difficulty) room.difficulty = String(msg.difficulty);
        send(room.host, lobbyMsg(room)); send(room.guest, lobbyMsg(room));
        break;
      }
      case 'start': {
        const room = rooms.get(ws.roomCode); if (!room || ws.role !== 'host') return;
        if (!room.hostTeam || !room.guestTeam) { send(ws, { type: 'error', message: 'teams_missing' }); return; }
        room.started = true;
        const startMsg = { type: 'start', hostTeam: room.hostTeam, guestTeam: room.guestTeam, competition: room.competition, difficulty: room.difficulty, hostName: room.hostName, guestName: room.guestName };
        send(room.host, startMsg); send(room.guest, startMsg);
        break;
      }
      case 'state': {
        const room = rooms.get(ws.roomCode); if (!room || ws.role !== 'host') return;
        room.lastState = msg; room.updated = Date.now();
        send(room.guest, msg);
        break;
      }
      case 'action': {
        const room = rooms.get(ws.roomCode); if (!room) return;
        if (ws.role === 'guest') { room.updated = Date.now(); send(room.host, { type: 'action', action: String(msg.action || '') }); }
        break;
      }
      case 'leave': {
        const room = rooms.get(ws.roomCode); if (!room) return;
        const peer = room.host === ws ? room.guest : room.host;
        send(peer, { type: 'opponent_left' });
        rooms.delete(room.code);
        ws.roomCode = null;
        break;
      }
      case 'add_friend': {
        const me = String(msg.name || ws.name || '').trim();
        const fr = String(msg.friend || '').trim();
        if (!me || !fr || me === fr) { send(ws, { type: 'friends', list: friends.has(me) ? Array.from(friends.get(me)) : [] }); return; }
        if (!friends.has(me)) friends.set(me, new Set());
        if (!friends.has(fr)) friends.set(fr, new Set());
        friends.get(me).add(fr); friends.get(fr).add(me);
        send(ws, { type: 'friends', list: Array.from(friends.get(me)) });
        const fws = users.get(fr);
        if (fws && fws.readyState === 1) send(fws, { type: 'friends', list: Array.from(friends.get(fr)) });
        break;
      }
      case 'get_friends': {
        const me = String(msg.name || ws.name || '').trim();
        if (me) { if (!ws.authed) users.set(me, ws); deliverInvites(ws, me); }
        const list = friends.has(me) ? Array.from(friends.get(me)) : [];
        send(ws, { type: 'friends', list });
        break;
      }
      case 'chat': {
        const from = String(msg.from || ws.name || '').trim();
        const to = String(msg.to || '').trim();
        const kind = msg.kind === 'audio' ? 'audio' : 'text';
        const payload = String(msg.payload || '').slice(0, 400000);
        if (!from || !to || !payload) return;
        const k = pairKey(from, to);
        const list = messages.get(k) || [];
        list.push({ from, to, kind, payload, ts: Date.now() });
        if (list.length > 100) list.shift();
        messages.set(k, list);
        const tws = users.get(to);
        if (tws && tws.readyState === 1) send(tws, { type: 'chat_msg', from, to, kind, payload, ts: Date.now() });
        break;
      }
      case 'invite': {
        const from = String(msg.from || ws.name || '').trim();
        const toMsg = String(msg.to || '').trim();
        const code = String(msg.code || ws.roomCode || '').toUpperCase();
        if (!from || !toMsg || !code) return;
        const tws = users.get(toMsg);
        if (tws && tws.readyState === 1) {
          send(tws, { type: 'invite', from, to: toMsg, code });
          send(ws, { type: 'invite_sent', to: toMsg, online: true });
        } else {
          const list = pendingInvites.get(toMsg) || [];
          list.push({ from, code, ts: Date.now() });
          pendingInvites.set(toMsg, list.slice(-5));
          send(ws, { type: 'invite_sent', to: toMsg, online: false });
        }
        break;
      }
      case 'match_result': {
        const winner = String(msg.winner || '').trim().slice(0, 20);
        const loser = String(msg.loser || '').trim().slice(0, 20);
        if (!winner || winner === loser) break;
        const wp = ensurePoints(winner);
        wp.points += 3;
        wp.wins += 1;
        send(ws, { type: 'points_update', name: winner, points: wp.points, wins: wp.wins });
        recordLeagueResult(winner, loser, String(msg.hostName || '').trim(), String(msg.guestName || '').trim(),
          typeof msg.hs === 'number' ? msg.hs : null, typeof msg.gs === 'number' ? msg.gs : null);
        break;
      }
      case 'league_create': {
        const me = String(msg.name || ws.name || '').trim().slice(0, 20);
        if (!me) break;
        const code = makeLeagueCode();
        const lg = { code, name: String(msg.leagueName || 'دوري الأصدقاء').trim().slice(0, 30) || 'دوري الأصدقاء', members: [me], fixtures: [], table: {}, currentRound: 1, updated: Date.now() };
        leagues.set(code, lg);
        saveLeagues();
        send(ws, leagueState(lg));
        break;
      }
      case 'league_join': {
        const me = String(msg.name || ws.name || '').trim().slice(0, 20);
        const code = String(msg.code || '').toUpperCase().trim();
        const lg = leagues.get(code);
        if (!me || !lg) { send(ws, { type: 'league_error', message: 'league_not_found' }); break; }
        if (!lg.members.includes(me)) { lg.members.push(me); rebuildLeagueFixtures(lg); saveLeagues(); }
        send(ws, leagueState(lg));
        broadcastLeague(lg);
        break;
      }
      case 'league_list': {
        const me = String(msg.name || ws.name || '').trim();
        const list = Array.from(leagues.values()).filter(l => l.members.includes(me))
          .map(l => ({ code: l.code, name: l.name, members: l.members.length, currentRound: l.currentRound }));
        send(ws, { type: 'league_list', list });
        break;
      }
      case 'league_save': {
        const code = String(msg.code || '').toUpperCase().trim();
        const lg = leagues.get(code);
        if (!lg) { send(ws, { type: 'league_error', message: 'league_not_found' }); break; }
        lg.updated = Date.now();
        saveLeagues();
        send(ws, { type: 'league_saved', code });
        break;
      }
      case 'league_get': {
        const code = String(msg.code || '').toUpperCase().trim();
        const lg = leagues.get(code);
        if (!lg) { send(ws, { type: 'league_error', message: 'league_not_found' }); break; }
        send(ws, leagueState(lg));
        break;
      }
      case 'leaderboard': {
        send(ws, { type: 'leaderboard', list: leaderboardList() });
        break;
      }
      case 'invite_reply': {
        const from = String(msg.from || ws.name || '').trim();
        const toMsg = String(msg.to || '').trim();
        if (!from || !toMsg) return;
        const tws = users.get(toMsg);
        if (tws && tws.readyState === 1) send(tws, { type: 'invite_reply', from, to: toMsg, accept: !!msg.accept });
        break;
      }
    }
  });
  ws.on('close', () => {
    queue = queue.filter((q) => q !== ws);
    const room = rooms.get(ws.roomCode);
    if (room) {
      const peer = room.host === ws ? room.guest : room.host;
      if (room.host === ws) room.host = null; else if (room.guest === ws) room.guest = null;
      send(peer, { type: 'opponent_offline' });
      if (!room.host && !room.guest) rooms.delete(room.code);
    }
  });
});

setInterval(() => {
  const now = Date.now();
  for (const [code, room] of Array.from(rooms.entries())) {
    if (now - room.updated > 30 * 60 * 1000) rooms.delete(code);
  }
  for (const [name, list] of Array.from(pendingInvites.entries())) {
    const keep = list.filter((i) => now - i.ts <= 120000);
    if (keep.length) pendingInvites.set(name, keep); else pendingInvites.delete(name);
  }
  queue = queue.filter((q) => q.readyState === 1);
  wss.clients.forEach((ws) => {
    if (!ws.isAlive) return ws.terminate();
    ws.isAlive = false;
    try { ws.ping(); } catch (e) {}
  });
}, 30000);

server.listen(PORT, () => console.log('Play Football 2026 server listening on ' + PORT));
