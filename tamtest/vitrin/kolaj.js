// README resimlerini ekran görüntülerinden kurar: node kolaj.js EKRANLAR ÇIKTI [ad...]
// Ekran görüntüleri tam-<ad>.jpg adıyla bir klasörde durur (hepsi uygulamanın kendi ekranı); burada yalnız kırpılır, çerçevelenir ve yan yana konur.
const {chromium} = require('playwright'), fs = require('fs'), path = require('path');
const [, , GIR, CIK, ...SEC] = process.argv, KOK = path.resolve(__dirname, '../..'), url = f => 'file://' + encodeURI(path.resolve(f));
const ekran = a => url(path.join(GIR, `tam-${a}.jpg`)), masa = a => url(`${KOK}/app/src/main/res/drawable-nodpi/desk_${a}.webp`);

/** [ad] ekranının (x, y, en, boy) parçası, [g] piksel genişlikte. sayfa: ekranın kendi genişliği. */
const parca = (ad, x, y, en, boy, g, k = {}) => `<div class="p ${k.sinif || ''}" style="width:${g}px;height:${g * boy / en}px;background-image:url('${ekran(ad)}');background-size:${(k.sayfa || 1200) * g / en}px auto;background-position:${-x * g / en}px ${-y * g / en}px;${k.stil || ''}"></div>`;
const tablet = (ad, g, k = {}) => { const yan = k.yatay, W = yan ? 1920 : 1200, H = yan ? 1200 : 1920; return `<div class="t" style="${k.stil || ''}">${parca(ad, 0, 0, W, H, g, {sayfa: W, stil: 'border-radius:14px;box-shadow:none'})}</div>`; };
const kutu = (ic, alt) => `<figure>${ic}${alt ? `<figcaption>${alt}</figcaption>` : ''}</figure>`;
const sira = (l, ara = 36) => `<div class="s" style="gap:${ara}px">${l.join('')}</div>`;
const ok = '<svg width="54" height="54" viewBox="0 0 24 24" fill="none" stroke="#8b8fa3" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 12h15M13 6l6 6-6 6"/></svg>';

const R = require('./kolaj-resimler.js')({parca, tablet, kutu, sira, ok, ekran, masa, url, KOK});
const CSS = `*{box-sizing:border-box;margin:0}body{background:transparent;font-family:Inter,sans-serif}
@font-face{font-family:Inter;src:url('${url(KOK + '/app/src/main/assets/fonts/inter/regular.ttf')}');font-weight:100 900}
#k{display:inline-block;padding:26px}.s{display:flex;align-items:center;justify-content:center}figure{display:flex;flex-direction:column;align-items:center;gap:16px}
figcaption{font-size:24px;font-weight:700;color:#6b7086}.p{border-radius:20px;background-repeat:no-repeat;box-shadow:0 0 0 1px rgba(30,32,50,.10),0 12px 28px rgba(30,32,50,.20)}
.t{display:inline-block;padding:15px;background:#17181d;border-radius:28px;box-shadow:0 0 0 1px #34363f,0 26px 60px rgba(30,25,15,.38),0 6px 14px rgba(30,25,15,.22)}`;

(async () => {
  const b = await chromium.launch(), p = await b.newPage({viewport: {width: 2600, height: 2400}});
  fs.mkdirSync(CIK, {recursive: true});
  for (const [ad, r] of Object.entries(R)) {
    if (SEC.length && !SEC.includes(ad)) continue;
    const eksik = [...r.html.matchAll(/file:\/\/([^'"]+)/g)].map(m => decodeURI(m[1])).filter(f => !fs.existsSync(f));
    if (eksik.length) { console.log('ATLANDI', ad, eksik.map(f => path.basename(f)).join(' ')); continue; }
    fs.writeFileSync(`${CIK}/_.html`, `<!doctype html><meta charset="utf-8"><style>${CSS}${r.css || ''}</style><div id="k">${r.html}</div>`);
    await p.goto(url(`${CIK}/_.html`)); await p.evaluate(() => document.fonts.ready); await p.waitForTimeout(150);
    await p.locator('#k').screenshot({path: `${CIK}/${ad}.png`, omitBackground: true}); console.log(ad);
  }
  fs.rmSync(`${CIK}/_.html`, {force: true}); await b.close();
})();
