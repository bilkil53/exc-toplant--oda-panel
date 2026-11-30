// Panel düzen testi: farklı tablet boyutlarında taşma var mı? Taşma varsa çıkış kodu 1 (CI yayını durdurur).
// Kullanım: node tools/layout-check.mjs [cikti-klasoru]
import { createRequire } from 'module';
import { pathToFileURL } from 'url';
import path from 'path';
import fs from 'fs';
const require = createRequire(import.meta.url);
let pw; try { pw = require('playwright'); } catch { pw = require(path.join(process.env.PW_GLOBAL || '', 'playwright')); }
const out = process.argv[2] || 'layout-shots'; fs.mkdirSync(out, { recursive: true });
const page_url = pathToFileURL(path.resolve('app/src/main/assets/panel.html')).href;
const SIZES = [
  ['8in-16x10', 1280, 800], ['10in-T10s-16x10', 1920, 1200], ['11in-4x3', 2048, 1536],
  ['16x9', 1920, 1080], ['12in-3x2', 2160, 1440], ['genis-20x9', 2400, 1080],
];
const now = Date.now(), H = 36e5, LONG = 'Çok uzun bir toplantı konusu: yıllık bütçe planlaması, risk değerlendirmesi ve mevzuat uyum çalışmaları';
const many = Array.from({ length: 12 }, (_, i) => ({ s: now + (i - 3) * H / 2, e: now + (i - 2.5) * H / 2, t: i % 3 ? 'Toplantı ' + i : LONG, o: 'EB', p: i == 5, kind: 'accepted', k: ['HÇ','HG','AY','MK','SD','ZT','CÖ','BN','FK','OT','KY','DE'].slice(0, i + 1) }));
const K14 = ['Ali Veli Yılmaz','Ayşe Kara','Ayşe Yıldız','Mustafa Kemal Şahinoğlu','Selin Demir','Zeynep Tan','Can Özkan','Burak Nas','Fatma Kılıç','Osman Tunç','Kemal Yurt','Deniz Er','Gül Uz','Rıza Han'];
const D14 = K14.map((n, i) => i % 2 ? 'Bilgi Teknolojileri ve Altyapı Yönetimi' : 'Hasar');
const cur = { s: now - H, e: now + H, t: LONG, o: 'LO', on: 'Deneme Uzunisimli Kullanıcıoğlu', od: 'Bilgi Teknolojileri ve Altyapı Yönetimi', dk: D14, p: false, kind: 'invited', k: K14 };
// Sonraki toplantı: 14 davetli + uzun konu (katılımcı satırı taşmasın)
// Hangisi 'sonraki' olursa olsun yeni görünüm denensin: tüm toplantılara 14 davetli + departman
many.forEach((m, i) => Object.assign(m, { on: 'Örnek Düzenleyen', od: 'Bilgi Teknolojileri', dk: D14, kind: 'invited', k: K14, t: i % 2 ? LONG : m.t }));
const DATA = { room: 'Örnek Toplantı Odası (Çok Uzun Bir Oda Adı) ve Eğitim Alanı', sub: 'Örnek Şirket · 5. Kat', ok: false, status: 'Sunucuya ulaşılamıyor · son güncelleme 10:42', meetings: [cur, ...many] };

const b = await pw.chromium.launch();
let fails = 0;
for (const [name, w, h] of SIZES) {
  const p = await b.newPage({ viewport: { width: w, height: h } });
  const errs = []; p.on('pageerror', e => errs.push(e.message));
  await p.goto(page_url);
  await p.evaluate(d => { window.isIdle = () => false; window.setData(d); }, DATA);
  // Boş oda senaryosu da denenir (ilk sayfa)
  await p.evaluate(d => { window.setData({ ...d, meetings: d.meetings.slice(4) }); }, DATA);
  await p.evaluate(() => show(0)); await p.waitForTimeout(1600);
  await p.screenshot({ path: `${out}/${name}-bos-oda.png` });
  const freeBad = await p.evaluate(() => [...document.querySelectorAll('#p1 .card > *')].filter(e => { const c = e.parentElement.getBoundingClientRect(), q = e.getBoundingClientRect(); return q.bottom > c.bottom - 1; }).map(e => 'boş oda kartı taşıyor: ' + e.className));
  if (freeBad.length) { console.log(`HATA ${name} bos-oda ${freeBad.join(' | ')}`); fails++; } else console.log(`OK   ${name} bos-oda`);
  await p.evaluate(d => window.setData(d), DATA);
  for (const pg of [0, 1]) {
    await p.evaluate(x => show(x), pg); await p.waitForTimeout(1600);
    await p.screenshot({ path: `${out}/${name}-sayfa${pg + 1}.png` });
    const bad = await p.evaluate(pg => {
      const r = [], st = document.getElementById('stage').getBoundingClientRect();
      if (Math.abs(st.width - innerWidth) > 2 || Math.abs(st.height - innerHeight) > 2) r.push(`sahne ekranı doldurmuyor ${Math.round(st.width)}x${Math.round(st.height)}`);
      // Kartlar: parlama animasyonu (::after) kaydırma ölçüsünü şişirir; bu yüzden kartın içindeki öğelerin konumuna bakılır.
      document.querySelectorAll('#p1 .card').forEach(c => { if (pg != 0) return; const cr = c.getBoundingClientRect();
        [...c.children].forEach(e => { const q = e.getBoundingClientRect();
          if (q.height && (q.bottom > cr.bottom - 1 || q.right > cr.right + 1)) r.push(`kart dışına taşıyor: ${e.className}`); }); });
      const sel = (pg == 0 ? '#p1 .at' : '#p2 .list, #p2 .tl, #p2 .row .sj') + ', header .room, #demo';
      document.querySelectorAll('#p1 .at .nm').forEach(e => { if (pg == 0 && e.getBoundingClientRect().height < 24) r.push('katılımcı satırı ezilmiş'); });
      // Kural: düzenleyen + en az 2 davetli (toplam 3 kişi) her kartta görünmeli
      document.querySelectorAll('#p1 .at').forEach(at => { if (pg != 0) return;
        const shown = at.querySelectorAll('.nm:not(.more)').length, total = +at.dataset.n;
        if (shown < Math.min(2, total)) r.push(`yalnızca ${shown} davetli görünüyor (en az 2 olmalı)`); });
      // Katılımcı satırı: son öğe (+N) görünür alanda olmalı
      document.querySelectorAll('#p1 .at').forEach(a => { if (pg != 0) return; const ar = a.getBoundingClientRect(), last = a.lastElementChild;
        if (last) { const q = last.getBoundingClientRect(); if (q.bottom > ar.bottom + 1 || q.right > ar.right + 1) r.push('katılımcı satırı kesiliyor'); } });
      document.querySelectorAll(sel).forEach(e => {
        if (e.scrollHeight > e.clientHeight + 1 || e.scrollWidth > e.clientWidth + 1)
          if (getComputedStyle(e).textOverflow !== 'ellipsis' && !e.classList.contains('clip')) r.push(`taşma: ${e.className} ${e.scrollWidth}x${e.scrollHeight} > ${e.clientWidth}x${e.clientHeight}`);
      });
      const pgEl = document.getElementById(pg == 0 ? 'p1' : 'p2').getBoundingClientRect();
      document.querySelectorAll(pg == 0 ? '#p1 .card > *' : '#p2 .row, #p2 .tl, #p2 h2').forEach(e => {
        const q = e.getBoundingClientRect();
        if (q.height && (q.bottom > pgEl.bottom + 1 || q.right > pgEl.right + 1)) r.push(`sayfa dışına çıkıyor: ${e.className || e.tagName}`);
      });
      return r;
    }, pg);
    const all = [...bad, ...errs];
    console.log(`${all.length ? 'HATA' : 'OK  '} ${name} sayfa${pg + 1} ${all.join(' | ')}`);
    fails += all.length ? 1 : 0;
  }
  await p.close();
}
await b.close();
process.exit(fails ? 1 : 0);
