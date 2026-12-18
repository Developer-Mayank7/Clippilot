// node build.mjs  ->  dist/  (minified, single JS file, cache-busting service worker). Needs: npm i esbuild
import fs from 'fs'; import crypto from 'crypto'; import { transformSync } from 'esbuild';
const order = ['logic.js', 'prompts.js', 'yt.js', 'analyst.js', 'app.js'];
const read = f => fs.readFileSync(f, 'utf8');
const js = transformSync(order.map(read).join('\n;\n'), { minify: true, target: 'es2019', legalComments: 'none' }).code;
const css = transformSync(read('style.css'), { loader: 'css', minify: true }).code;
const hash = crypto.createHash('sha256').update(js + css).digest('hex').slice(0, 10);
fs.rmSync('dist', { recursive: true, force: true }); fs.mkdirSync('dist');
fs.writeFileSync('dist/app.js', js); fs.writeFileSync('dist/style.css', css);
fs.writeFileSync('dist/index.html', read('index.html').replace(/(<script src="[^"]+"><\/script>\s*)+/, '<script src="app.js"></script>\n'));
fs.writeFileSync('dist/sw.js', read('sw.js').replace("'clippilot-dev'", "'clippilot-" + hash + "'"));
['manifest.webmanifest', 'icon-192.png', 'icon-512.png', 'icon-maskable-512.png'].forEach(f => fs.copyFileSync(f, 'dist/' + f));
const kb = f => (fs.statSync(f).size / 1024).toFixed(1) + ' KB';
console.log('dist built:', 'app.js', kb('dist/app.js'), '| style.css', kb('dist/style.css'), '| cache', hash);
