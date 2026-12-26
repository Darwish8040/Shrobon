const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const root = 'G:/darwish.cc/Shrobon/app/src/main/res';
const here = __dirname;
const assets = path.join(here, 'assets');
const decode = value => value.replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/\\'/g, "'").replace(/\\"/g, '"').replace(/\\n/g, '\n');
const b64 = file => fs.readFileSync(path.join(assets, file)).toString('base64');
const sha = file => crypto.createHash('sha256').update(fs.readFileSync(path.join(assets, file))).digest('hex');

// Strings and vectors
let html = fs.readFileSync(path.join(here, 'index.src.html'), 'utf8');
const locales = {en:'values','en-GB':'values-en-rGB',bn:'values-bn',hi:'values-hi','zh-CN':'values-zh-rCN','zh-TW':'values-zh-rTW',it:'values-it',es:'values-es',ar:'values-ar',tr:'values-tr',af:'values-af',ja:'values-ja',ko:'values-ko',ru:'values-ru'};
const strings = {};
for (const [locale, folder] of Object.entries(locales)) {
 const xml = fs.readFileSync(path.join(root, folder, 'strings.xml'), 'utf8');
 strings[locale] = Object.fromEntries([...xml.matchAll(/<string\s+name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)].map(m => [m[1], decode(m[2])]));
}
const vectors = {};
for (const name of ['ic_ear_on', 'ic_ear_off', 'ic_theme_sun', 'ic_theme_moon']) {
 const xml = fs.readFileSync(path.join(root, 'drawable', name + '.xml'), 'utf8');
 const width = xml.match(/android:viewportWidth="([^"]+)"/)[1], height = xml.match(/android:viewportHeight="([^"]+)"/)[1];
 vectors[name] = `<svg viewBox="0 0 ${width} ${height}" xmlns="http://www.w3.org/2000/svg">` + [...xml.matchAll(/<path\s([\s\S]*?)\/>/g)].map(m => `<path fill="currentColor" fill-rule="${m[1].includes('evenOdd') ? 'evenodd' : 'nonzero'}" d="${m[1].match(/android:pathData="([^"]+)"/)[1]}"/>`).join('') + '</svg>';
}

// Media and fonts
const media = {
 __DAY_IMAGE__: 'bg_day.webp', __NIGHT_IMAGE__: 'bg_night.webp',
 __VIDEO_FWD__: 'sky_to_night.mp4', __VIDEO_REV__: 'sky_to_day.mp4',
 __NUNITO_LATIN__: 'nunito-latin.woff2', __NUNITO_LATIN_EXT__: 'nunito-latin-ext.woff2', __NUNITO_CYRILLIC__: 'nunito-cyrillic.woff2'
};
const manifest = [];
for (const [token, file] of Object.entries(media)) {
 if (!html.includes(token)) throw Error('Template token missing: ' + token);
 html = html.replace(token, b64(file));
 manifest.push({asset: file, bytes: fs.statSync(path.join(assets, file)).size, sha256: sha(file)});
}
html = html.replace('__FONT_LICENSE__', fs.readFileSync(path.join(assets, 'OFL-nunito.txt'), 'utf8').replace(/--/g, '- -'));
html = html.replace('__SOURCE_RESOURCES__', JSON.stringify(strings).replace(/</g, '\\u003c')).replace('__SOURCE_VECTORS__', JSON.stringify(vectors).replace(/</g, '\\u003c'));
if (/__(?:DAY_IMAGE|NIGHT_IMAGE|VIDEO_FWD|VIDEO_REV|NUNITO_[A-Z_]+|FONT_LICENSE|SOURCE_RESOURCES|SOURCE_VECTORS)__/.test(html)) throw Error('Unresolved asset');
fs.writeFileSync(path.join(here, 'index.html'), html);
fs.writeFileSync(path.join(here, 'asset-manifest.json'), JSON.stringify({entry: 'index.html', embedded: manifest}, null, 2) + '\n');
console.log(JSON.stringify({entry: 'index.html', locales: Object.keys(strings).length, embedded: manifest.length, bytes: Buffer.byteLength(html)}, null, 2));
