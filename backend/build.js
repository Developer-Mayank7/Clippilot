// node backend/build.js  ->  writes backend/worker.js (paste that single file into Cloudflare)
const fs = require('fs'), path = require('path');
const prompts = fs.readFileSync(path.join(__dirname, '..', 'prompts.js'), 'utf8');
const src = fs.readFileSync(path.join(__dirname, 'worker.src.js'), 'utf8');
const lines = src.split('\n'), end = lines.findIndex(l => l.startsWith('*/')) + 1;
const out = lines.slice(0, end).join('\n') + '\n\n/* ---- prompts.js (shared with the app) ---- */\n' + prompts + '\n/* ---- worker ---- */\n' + lines.slice(end).join('\n');
fs.writeFileSync(path.join(__dirname, 'worker.js'), out);
console.log('worker.js written,', out.length, 'bytes');
