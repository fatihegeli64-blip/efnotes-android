// README'deki her resmin düzeni. Ölçüler ekranın kendi pikselidir (tablet dik: 1200x1920, yan: 1920x1200).
module.exports = ({parca, tablet, kutu, sira, ok, ekran, masa, url, KOK}) => {
  const kitap = [0, 575, 1200, 890];   // dik ekranda açık defterin çevresi
  const defter = (ad, g, alt) => kutu(parca(ad, ...kitap, g), alt);
  const R = {};

  R.kapak = {css: `#k{padding:0}.h{position:relative;width:2400px;height:1180px;border-radius:44px;overflow:hidden;background:linear-gradient(100deg,rgba(255,252,246,.93) 0%,rgba(255,252,246,.66) 38%,rgba(255,252,246,.05) 70%),url('${masa('linen')}');background-size:cover}
.y{position:absolute;left:110px;top:270px;width:760px}.y img{width:210px;display:block}.y h1{font-size:150px;letter-spacing:-5px;color:#17181d;margin:26px 0 18px;font-weight:750}.y p{font-size:45px;line-height:1.42;color:#4b4f63}`,
    html: `<div class="h"><div class="y"><img src="${url(KOK + '/docs/resimler/logo.svg')}"><h1>Efnotes</h1><p>Kapağı açılan, sayfası kâğıt gibi kıvrılan bir defter. Android tabletin için.</p></div>
${tablet('yatay-linen', 1330, {yatay: 1, stil: 'position:absolute;left:900px;top:120px'})}${tablet('kutuphane', 400, {stil: 'position:absolute;left:1945px;top:470px'})}</div>`};

  R.kutuphane = {html: sira([kutu(parca('kutuphane', 0, 0, 1200, 1920, 640), 'Raf'), kutu(parca('kapagi-duzenle', 0, 0, 1200, 1920, 640), 'Kapağı düzenle'), kutu(parca('koyu-kutuphane', 0, 0, 1200, 1920, 640), 'Koyu görünüm')])};
  R.ajanda = {html: sira([defter('Ajanda-mart', 1000, 'Ay ve alışkanlık takibi'), defter('Ajanda-gun', 1000, 'Gün sayfaları')])};
  R.gunluk = {html: sira([defter('Günlük-gun', 1000, 'Günlük'), kutu(parca('Ajanda-icindekiler', 0, 0, 1200, 890, 1000), 'İçindekiler: ay, gün')])};
  R.sticker = {html: sira([kutu(parca('fotograftan-kement', 60, 60, 1080, 1800, 560), 'Fotoğrafı seç'), ok, kutu(parca('fotograftan-onizle', 60, 60, 1080, 1800, 560), 'Arka plan gitsin'), ok, kutu(parca('sticker-dondu', 602, 575, 590, 890, 616), 'Sayfaya yapıştır')], 22)};
  R.tabaka = {html: sira([kutu(parca('tabaka', 0, 0, 1200, 1920, 640), 'Sticker sayfası'), kutu(parca('sticker-Doğa', 0, 0, 1200, 1920, 640), 'Paketlerin')])};
  R.not = {html: sira([kutu(parca('not-menusu', 780, 0, 420, 700, 540), 'Yapışkan not'), defter('yaprak-son', 1213, 'Notlar sayfada')])};
  R.kalemler = {html: `<div style="display:flex;flex-direction:column;gap:30px;align-items:center">${parca('kalemler', 225, 8, 420, 114, 1240)}${parca('kalemler-yakin', 0, 0, 1200, 1300, 1240)}</div>`};
  R.sayfalar = {html: sira([kutu(parca('panel-Sayfalar', 0, 0, 1200, 1920, 640), 'Sayfalar'), kutu(parca('sayfa-menusu', 0, 0, 1200, 1920, 640), 'Sayfa menüsü'), kutu(parca('sayfa-ekle', 0, 0, 1200, 1920, 640), 'Sayfa ekle')])};
  R.masa = {html: `<div style="display:grid;grid-template-columns:repeat(3,640px);gap:30px">${[['linen', 'Keten'], ['oak', 'Meşe'], ['walnut', 'Ceviz'], ['felt', 'Keçe'], ['leather', 'Deri'], ['daylight', 'Gün ışığı']].map(([m, a]) => kutu(parca('yatay-' + m, 0, 0, 1920, 1200, 640, {sayfa: 1920}), a)).join('')}</div>`};
  R.pdf = {html: sira([['Ajanda-gun', 'Normal'], ['pdf-Sıcak', 'Sıcak'], ['pdf-Gece', 'Gece'], ['pdf-Loş', 'Loş']].map(([a, b]) => kutu(parca(a, 0, 590, 606, 860, 470), b)), 28)};
  R.koyu = {html: sira([defter('koyu-defter', 1000), defter('koyu-gece', 1000)])};
  return R;
};
