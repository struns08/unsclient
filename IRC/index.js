'use strict';

const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const { createHash, timingSafeEqual } = require('node:crypto');
const { Client, GatewayIntentBits, WebhookClient } = require('discord.js');
const { WebSocket, WebSocketServer } = require('ws');

const PORT = Number(process.env.PORT || 3000);
const BOT_TOKEN = process.env.DISCORD_BOT_TOKEN || '';
const CHANNEL_ID = process.env.DISCORD_CHANNEL_ID || '';
const WEBHOOK_URL = process.env.DISCORD_WEBHOOK_URL || '';
const INVITES_FILE = path.join(__dirname, 'pairing-codes.json');
const CLIENTS_FILE = path.join(__dirname, 'authorized-clients.json');
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const NAME_PATTERN = /^[A-Za-z0-9_]{1,16}$/;
const INVITE_PATTERN = /^[A-Za-z0-9_-]{32}$/;
const sockets = new Map();

function requireSettings() {
    if (!Number.isInteger(PORT) || PORT < 1 || PORT > 65535) throw new Error('PORT must be a valid TCP port.');
    if (!/^[0-9]{17,20}$/.test(CHANNEL_ID)) throw new Error('DISCORD_CHANNEL_ID must be a Discord channel ID.');
    if (!BOT_TOKEN) throw new Error('DISCORD_BOT_TOKEN is required.');

    const webhook = new URL(WEBHOOK_URL);
    if (webhook.protocol !== 'https:' ||
        !['discord.com', 'discordapp.com'].includes(webhook.hostname.toLowerCase()) ||
        !/^\/api\/webhooks\/[0-9]+\/[^/]+$/.test(webhook.pathname)) {
        throw new Error('DISCORD_WEBHOOK_URL must be a Discord webhook URL.');
    }
}

function readArray(file, property) {
    try {
        const data = JSON.parse(fs.readFileSync(file, 'utf8'));
        if (!Array.isArray(data[property])) throw new Error(`Invalid ${property} store.`);
        return data[property];
    } catch (error) {
        if (error.code === 'ENOENT') return [];
        throw error;
    }
}

function writeArray(file, property, values) {
    const temporary = `${file}.tmp`;
    fs.writeFileSync(temporary, `${JSON.stringify({ [property]: values }, null, 2)}\n`, { mode: 0o600 });
    fs.renameSync(temporary, file);
}

function hashKey(value) {
    return createHash('sha256').update('uns-irc-v1:').update(value, 'utf8').digest('hex');
}

function equalHash(left, right) {
    if (typeof left !== 'string' || typeof right !== 'string' ||
        !/^[0-9a-f]{64}$/.test(left) || !/^[0-9a-f]{64}$/.test(right)) return false;
    return timingSafeEqual(Buffer.from(left, 'hex'), Buffer.from(right, 'hex'));
}

function isAuthorized(key, uuid) {
    return isAuthorizedHash(hashKey(key), uuid);
}

function isAuthorizedHash(keyHash, uuid) {
    return readArray(CLIENTS_FILE, 'clients').some(client =>
        client && client.uuid === uuid && equalHash(client.keyHash, keyHash));
}

function pairClient(inviteCode, uuid) {
    const inviteHash = hashKey(inviteCode);
    const clients = readArray(CLIENTS_FILE, 'clients');
    const invites = readArray(INVITES_FILE, 'inviteHashes');
    const previousOwner = clients.find(client => client && equalHash(client.keyHash, inviteHash));

    if (previousOwner) {
        if (previousOwner.uuid !== uuid) return false;
        if (invites.some(hash => equalHash(hash, inviteHash)))
            writeArray(INVITES_FILE, 'inviteHashes', invites.filter(hash => !equalHash(hash, inviteHash)));
        return true;
    }
    if (!invites.some(hash => equalHash(hash, inviteHash))) return false;

    const updatedClients=clients.filter(client => !client || client.uuid !== uuid);
    updatedClients.push({ uuid, keyHash: inviteHash });
    writeArray(CLIENTS_FILE, 'clients', updatedClients);
    writeArray(INVITES_FILE, 'inviteHashes', invites.filter(hash => !equalHash(hash, inviteHash)));
    return true;
}

requireSettings();

const discord = new Client({
    intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMessages, GatewayIntentBits.MessageContent]
});
const webhook = new WebhookClient({ url: WEBHOOK_URL });
const server = http.createServer((request, response) => {
    if (request.method === 'GET' && request.url === '/health') {
        const body = JSON.stringify({ ok: true, discordReady: discord.isReady() });
        response.writeHead(200, { 'content-type': 'application/json', 'content-length': Buffer.byteLength(body) });
        response.end(body);
        return;
    }
    response.writeHead(404);
    response.end();
});
const websocketServer = new WebSocketServer({ noServer: true, maxPayload: 8192 });

server.on('upgrade', (request, socket, head) => {
    let requestPath;
    try {
        requestPath = new URL(request.url, 'http://localhost').pathname;
    } catch {
        socket.destroy();
        return;
    }
    if (requestPath !== '/ws') {
        socket.destroy();
        return;
    }
    websocketServer.handleUpgrade(request, socket, head, client => websocketServer.emit('connection', client, request));
});

function sendJson(socket, payload) {
    if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(payload));
}

function reject(socket, message) {
    sendJson(socket, { type: 'error', message });
}

websocketServer.on('connection', socket => {
    const state = { authenticated: false, uuid: '', windowStart: Date.now(), sentInWindow: 0 };
    sockets.set(socket, state);
    const authTimer = setTimeout(() => {
        if (!state.authenticated && socket.readyState === WebSocket.OPEN) socket.close(4001, 'Authentication required');
    }, 10000);
    authTimer.unref();

    socket.on('message', (raw, isBinary) => {
        if (isBinary || raw.length > 8192) {
            socket.close(1003, 'Invalid message');
            return;
        }
        let payload;
        try {
            payload = JSON.parse(raw.toString('utf8'));
        } catch {
            reject(socket, 'Invalid JSON');
            return;
        }

        if (!state.authenticated) {
            try {
                if (payload.type === 'pair') {
                    if (typeof payload.inviteCode === 'string' && INVITE_PATTERN.test(payload.inviteCode) &&
                        typeof payload.uuid === 'string' && UUID_PATTERN.test(payload.uuid) &&
                        pairClient(payload.inviteCode, payload.uuid.toLowerCase())) {
                        state.authenticated = true;
                        state.uuid = payload.uuid.toLowerCase();
                        state.keyHash = hashKey(payload.inviteCode);
                        clearTimeout(authTimer);
                        sendJson(socket, { type: 'paired' });
                    } else sendJson(socket, { type: 'pair_failed' });
                    return;
                }
                if (payload.type === 'auth' && typeof payload.key === 'string' &&
                    typeof payload.uuid === 'string' && UUID_PATTERN.test(payload.uuid) &&
                    isAuthorized(payload.key, payload.uuid.toLowerCase())) {
                    state.authenticated = true;
                    state.uuid = payload.uuid.toLowerCase();
                    state.keyHash = hashKey(payload.key);
                    clearTimeout(authTimer);
                    sendJson(socket, { type: 'authenticated' });
                    return;
                }
            } catch (error) {
                console.error('Relay authorization store error:', error.name || 'unknown error');
                if (payload.type === 'pair') {
                    sendJson(socket, { type: 'pair_failed' });
                    return;
                }
            }
            socket.close(4003, 'Pairing or authentication failed');
            return;
        }

        if (payload.type === 'pong') return;
        if (payload.type !== 'send') {
            reject(socket, 'Unsupported message type');
            return;
        }
        let stillAuthorized;
        try {
            stillAuthorized = isAuthorizedHash(state.keyHash, state.uuid);
        } catch (error) {
            console.error('Relay client store error:', error.name || 'unknown error');
            socket.close(1011, 'Authorization unavailable');
            return;
        }
        if (!stillAuthorized) {
            socket.close(4003, 'Authorization revoked');
            return;
        }

        const now = Date.now();
        if (now - state.windowStart >= 10000) {
            state.windowStart = now;
            state.sentInWindow = 0;
        }
        if (++state.sentInWindow > 5) {
            reject(socket, 'Rate limit exceeded');
            return;
        }

        const username = payload.username;
        const uuid = payload.uuid;
        const content = typeof payload.content === 'string' ? payload.content.trim() : '';
        if (typeof username !== 'string' || !NAME_PATTERN.test(username) ||
            typeof uuid !== 'string' || uuid.toLowerCase() !== state.uuid ||
            !content || content.length > 2000) {
            reject(socket, 'Invalid message fields');
            return;
        }

        webhook.send({
            content,
            username,
            avatarURL: `https://mc-heads.net/avatar/${state.uuid}`,
            allowedMentions: { parse: [] }
        }).then(() => sendJson(socket, { type: 'sent' }))
            .catch(error => {
                console.error('Discord webhook send failed:', error.code || error.name || 'unknown error');
                reject(socket, 'Discord send failed');
            });
    });

    socket.on('close', () => sockets.delete(socket));
    socket.on('error', () => sockets.delete(socket));
});

function broadcast(payload) {
    const message = JSON.stringify(payload);
    for (const [socket, state] of sockets) {
        if (state.authenticated && socket.readyState === WebSocket.OPEN) socket.send(message);
    }
}

discord.on('messageCreate', message => {
    if (message.channelId !== CHANNEL_ID || message.author.bot || message.webhookId) return;
    const content = message.content.replace(/[\r\n]+/g, ' ').trim();
    if (!content) return;
    broadcast({ type: 'discord', username: message.author.username, content });
});

discord.once('ready', () => console.log('Discord bot connected.'));
discord.on('error', error => console.error('Discord client error:', error.code || error.name || 'unknown error'));

const heartbeat = setInterval(() => {
    for (const [socket, state] of sockets) {
        if (state.authenticated) sendJson(socket, { type: 'ping' });
    }
}, 25000);
heartbeat.unref();

server.listen(PORT, '0.0.0.0', () => console.log(`UNS Discord relay listening on port ${PORT}.`));
discord.login(BOT_TOKEN).catch(error => {
    console.error('Discord login failed:', error.code || error.name || 'unknown error');
    process.exitCode = 1;
    server.close();
});

function shutdown() {
    clearInterval(heartbeat);
    for (const socket of sockets.keys()) socket.close(1001, 'Relay shutting down');
    discord.destroy();
    webhook.destroy();
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(1), 10000).unref();
}

process.on('SIGINT', shutdown);
process.on('SIGTERM', shutdown);
