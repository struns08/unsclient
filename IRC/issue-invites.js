'use strict';

const fs = require('node:fs');
const path = require('node:path');
const { createHash, randomBytes } = require('node:crypto');

const count = Number(process.argv[2] || 1);
const outputFile = path.resolve(process.argv[3] || 'pairing-codes.json');

if (!Number.isInteger(count) || count < 1 || count > 100) {
    console.error('Usage: node issue-invites.js <count 1-100> [pairing-codes.json path]');
    process.exit(1);
}

let inviteHashes = [];
try {
    const data = JSON.parse(fs.readFileSync(outputFile, 'utf8'));
    if (!Array.isArray(data.inviteHashes)) throw new Error('Invalid invite store.');
    inviteHashes = data.inviteHashes;
} catch (error) {
    if (error.code !== 'ENOENT') throw error;
}

const codes = [];
for (let index = 0; index < count; index++) {
    const code = randomBytes(24).toString('base64url');
    codes.push(code);
    inviteHashes.push(createHash('sha256').update('uns-irc-v1:').update(code, 'utf8').digest('hex'));
}

fs.mkdirSync(path.dirname(outputFile), { recursive: true });
const temporaryFile = `${outputFile}.tmp`;
fs.writeFileSync(temporaryFile, `${JSON.stringify({ inviteHashes }, null, 2)}\n`, { mode: 0o600 });
fs.renameSync(temporaryFile, outputFile);
console.log(codes.join('\n'));
