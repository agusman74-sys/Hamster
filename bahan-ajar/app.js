const $ = s => document.querySelector(s);
const KUNCI = 'bahanAjar.v1';
const form = $('#form');

/* ---------- Markdown sederhana (seluruh teks di-escape lebih dulu) ---------- */
const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
const inline = s => esc(s).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>').replace(/(^|[^*])\*([^*\s][^*]*)\*/g, '$1<em>$2</em>');
function md(teks) {
  const baris = teks.replace(/\r/g, '').split('\n');
  const out = [];
  const sel = l => l.trim().replace(/^\||\|$/g, '').split('|').map(c => c.trim());
  const reDaftar = /^\s*([-*]|\d+[.)])\s+(.*)$/;
  for (let i = 0; i < baris.length; i++) {
    const l = baris[i];
    let m;
    if (!l.trim()) continue;
    if ((m = l.match(/^(#{1,4})\s+(.*)/))) out.push(`<h${m[1].length}>${inline(m[2])}</h${m[1].length}>`);
    else if (/^\s*(---|\*\*\*)\s*$/.test(l)) out.push('<hr>');
    else if (/^\s*\|/.test(l)) {
      const rows = [];
      for (; i < baris.length && /^\s*\|/.test(baris[i]); i++) rows.push(sel(baris[i]));
      i--;
      const adaKepala = rows[1] && rows[1].every(c => /^:?-+:?$/.test(c));
      const tr = (r, t) => `<tr>${r.map(c => `<${t}>${inline(c)}</${t}>`).join('')}</tr>`;
      out.push('<table>' + (adaKepala ? tr(rows[0], 'th') + rows.slice(2).map(r => tr(r, 'td')).join('') : rows.map(r => tr(r, 'td')).join('')) + '</table>');
    } else if ((m = l.match(reDaftar))) {
      const tag = /\d/.test(m[1]) ? 'ol' : 'ul';
      const awal = tag === 'ol' ? ` start="${parseInt(m[1], 10)}"` : '';
      const item = [];
      for (; i < baris.length && (m = baris[i].match(reDaftar)) && (/\d/.test(m[1]) ? 'ol' : 'ul') === tag; i++) item.push(`<li>${inline(m[2])}</li>`);
      i--;
      out.push(`<${tag}${awal}>${item.join('')}</${tag}>`);
    } else {
      const p = [l];
      while (i + 1 < baris.length && baris[i + 1].trim() && !/^(\s*\||#{1,4}\s)/.test(baris[i + 1]) && !reDaftar.test(baris[i + 1])) p.push(baris[++i]);
      out.push(`<p>${p.map(x => inline(x.trim())).join('<br>')}</p>`);
    }
  }
  return out.join('\n');
}

/* ---------- Data ---------- */
let jenis = 'modul';
let proyek = proyekBaru();

function proyekBaru() { return { id: Date.now().toString(36) + Math.random().toString(36).slice(2, 6), data: {}, isi: {}, diubah: 0 }; }
function muatSemua() {
  try { const a = JSON.parse(localStorage.getItem(KUNCI)); return Array.isArray(a) ? a : []; } catch { return []; }
}
function tulisSemua(a) {
  try { localStorage.setItem(KUNCI, JSON.stringify(a)); return true; }
  catch { pesan('Gagal menyimpan: penyimpanan penuh atau diblokir browser.'); return false; }
}
function simpan() {
  proyek.data = bacaForm();
  if (!proyek.data.topik) return;
  proyek.diubah = Date.now();
  tulisSemua([proyek, ...muatSemua().filter(p => p.id !== proyek.id)]);
}
function bacaForm() {
  const d = Object.fromEntries(new FormData(form));
  for (const k of ['pertemuan', 'jp', 'pg', 'esai', 'slide']) {
    const el = form.elements[k];
    const n = parseInt(el.value, 10);
    d[k] = Math.min(+el.max, Math.max(+el.min, Number.isNaN(n) ? +el.defaultValue : n));
  }
  d.topik = d.topik.trim();
  d.dimensi = new FormData(form).getAll('dimensi');
  return d;
}
function isiForm(d) {
  form.reset();
  for (const [k, v] of Object.entries(d)) {
    if (k !== 'dimensi' && form.elements[k]) form.elements[k].value = v;
  }
  for (const c of form.querySelectorAll('[name=dimensi]')) c.checked = (d.dimensi || []).includes(c.value);
}

/* ---------- Tampilan ---------- */
function kepala() {
  const d = bacaForm();
  const baris = [['Satuan pendidikan', d.sekolah], ['Penyusun', d.guru], ['Mata pelajaran', d.mapel],
    ['Kelas / Semester', `${d.kelas} (Fase D) / ${d.semester}`], ['Tahun ajaran', d.tahun], ['Topik', d.topik]];
  return `<h1>${JUDUL[jenis]}</h1><table>${baris.map(([k, v]) => `<tr><th style="width:30%">${k}</th><td>${esc(v || '-')}</td></tr>`).join('')}</table>`;
}
function isiTampil() {
  const isi = proyek.isi[jenis] || '';
  // Lembar untuk murid: potong mulai dari judul kisi-kisi atau kunci.
  return jenis === 'soal' && $('#tanpaKunci').checked ? isi.split(/^#{1,4}.*(?:kisi|kunci).*$/im)[0] : isi;
}
function render() {
  const ada = !!proyek.isi[jenis];
  $('#kertas').innerHTML = ada ? kepala() + md(isiTampil())
    : '<p class="kosong">Isi topik, lalu tekan <strong>Buat kerangka</strong>. Untuk isi yang lengkap, salin prompt ke asisten AI dan tempel hasilnya di sini.</p>';
  for (const b of $('#tab').children) b.setAttribute('aria-selected', b.dataset.jenis === jenis);
  $('#editor').value = proyek.isi[jenis] || '';
  $('#presentasi').hidden = jenis !== 'slide';
  $('#opsiKunci').hidden = jenis !== 'soal';
}
function pesan(t) {
  const el = $('#pesan');
  el.textContent = t;
  el.classList.add('tampil');
  clearTimeout(pesan.t);
  pesan.t = setTimeout(() => el.classList.remove('tampil'), 3000);
}
function topikAda() {
  if (bacaForm().topik) return true;
  pesan('Isi topik terlebih dahulu.');
  form.elements.topik.focus();
  return false;
}
function adaIsi() {
  if (proyek.isi[jenis]) return true;
  pesan('Belum ada isi pada tab ini.');
  return false;
}
function setIsi(teks) { proyek.isi[jenis] = teks; simpan(); render(); }

/* ---------- Aksi ---------- */
$('#kerangka').onclick = () => {
  if (!topikAda()) return;
  if (proyek.isi[jenis] && !confirm('Ganti isi tab ini dengan kerangka baru?')) return;
  setIsi(KERANGKA[jenis](bacaForm()));
};
$('#salinPrompt').onclick = async () => {
  if (!topikAda()) return;
  const d = bacaForm();
  const teks = buatPrompt(jenis, d, KERANGKA[jenis](d));
  try { await navigator.clipboard.writeText(teks); pesan('Prompt disalin. Tempel ke asisten AI.'); }
  catch { $('#teksPrompt').value = teks; $('#dlgPrompt').showModal(); $('#teksPrompt').select(); }
};
$('#tempel').onclick = () => {
  if (!topikAda()) return;
  $('#hasilAI').value = '';
  $('#dlgTempel').returnValue = '';
  $('#dlgTempel').showModal();
};
$('#dlgTempel').onclose = e => {
  const t = $('#hasilAI').value.trim().replace(/^```(?:markdown|md)?\s*\n/i, '').replace(/\n```$/, '');
  if (e.target.returnValue === 'pakai' && t) setIsi(t);
};
$('#edit').onclick = () => {
  const aktif = $('#editor').hidden;
  $('#editor').hidden = !aktif;
  $('#edit').setAttribute('aria-pressed', aktif);
  $('#edit').textContent = aktif ? 'Selesai edit' : 'Edit teks';
  if (aktif) $('#editor').focus();
};
$('#editor').oninput = e => { proyek.isi[jenis] = e.target.value; simpan(); $('#kertas').innerHTML = kepala() + md(isiTampil()); };
$('#tanpaKunci').onchange = render;
$('#cetak').onclick = () => { if (adaIsi()) { render(); window.print(); } };

function unduh(nama, isi, tipe) {
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([isi], { type: tipe }));
  a.download = nama;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}
$('#word').onclick = () => {
  if (!adaIsi()) return;
  render();
  const css = 'body{font-family:Calibri,sans-serif;font-size:11pt}table{border-collapse:collapse;width:100%}th,td{border:1px solid #555;padding:4px 6px;vertical-align:top;text-align:left}h1{font-size:14pt;text-align:center}h2{font-size:12pt}';
  const nama = `${jenis}-${bacaForm().topik}`.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/-+$/, '');
  unduh(nama + '.doc', `\ufeff<html xmlns:w="urn:schemas-microsoft-com:office:word"><head><meta charset="utf-8"><style>${css}</style></head><body>${$('#kertas').innerHTML}</body></html>`, 'application/msword');
};

/* ---------- Presentasi ---------- */
let slide = [], posisi = 0;
function tampilSlide(n) {
  posisi = Math.max(0, Math.min(slide.length - 1, n));
  $('#layar').innerHTML = md(slide[posisi]);
  $('#nomor').textContent = `${posisi + 1} / ${slide.length}`;
}
function tutupPresentasi() {
  $('#panggung').hidden = true;
  if (document.fullscreenElement) document.exitFullscreen();
}
$('#presentasi').onclick = () => {
  if (!adaIsi()) return;
  slide = proyek.isi.slide.split(/^(?=#{1,2}\s)/m).map(s => s.replace(/^---\s*$/gm, '').trim()).filter(Boolean);
  $('#panggung').hidden = false;
  $('#panggung').requestFullscreen?.().catch(() => {});
  document.activeElement.blur();
  tampilSlide(0);
};
$('#maju').onclick = () => tampilSlide(posisi + 1);
$('#mundur').onclick = () => tampilSlide(posisi - 1);
$('#tutupPresentasi').onclick = tutupPresentasi;
document.addEventListener('keydown', e => {
  if ($('#panggung').hidden) return;
  if (['ArrowRight', 'PageDown', ' '].includes(e.key)) { e.preventDefault(); tampilSlide(posisi + 1); }
  else if (['ArrowLeft', 'PageUp'].includes(e.key)) { e.preventDefault(); tampilSlide(posisi - 1); }
  else if (e.key === 'Escape') tutupPresentasi();
});
document.addEventListener('fullscreenchange', () => { if (!document.fullscreenElement) $('#panggung').hidden = true; });

/* ---------- Proyek tersimpan ---------- */
function buka(p) { proyek = p; isiForm(p.data); render(); }
function renderDaftar() {
  const ul = $('#daftar');
  ul.textContent = '';
  const semua = muatSemua();
  if (!semua.length) ul.innerHTML = '<li>Belum ada.</li>';
  for (const p of semua) {
    const li = document.createElement('li');
    const b = document.createElement('button');
    b.textContent = `${p.data.topik} · ${p.data.mapel} ${p.data.kelas}`;
    b.onclick = () => { buka(p); $('#dlgDaftar').close(); };
    const h = document.createElement('button');
    h.textContent = 'Hapus';
    h.onclick = () => {
      if (!confirm(`Hapus "${p.data.topik}"?`)) return;
      tulisSemua(muatSemua().filter(x => x.id !== p.id));
      if (proyek.id === p.id) buka(proyekBaru());
      renderDaftar();
    };
    li.append(b, h);
    ul.append(li);
  }
}
$('#bukaDaftar').onclick = () => { renderDaftar(); $('#dlgDaftar').showModal(); };
$('#baru').onclick = () => {
  // Identitas dipertahankan agar tidak perlu diketik ulang.
  const { sekolah, guru, tahun, mapel, kelas, semester } = bacaForm();
  buka({ ...proyekBaru(), data: { sekolah, guru, tahun, mapel, kelas, semester } });
  form.elements.topik.focus();
};
$('#cadangkan').onclick = () => unduh('cadangan-bahan-ajar.json', JSON.stringify(muatSemua(), null, 1), 'application/json');
$('#pulihkan').onchange = async e => {
  const file = e.target.files[0];
  e.target.value = '';
  if (!file) return;
  try {
    const masuk = JSON.parse(await file.text());
    const sah = p => p && typeof p.id === 'string' && typeof p.data?.topik === 'string' && p.isi && Object.values(p.isi).every(v => typeof v === 'string');
    if (!Array.isArray(masuk) || !masuk.every(sah)) throw new Error('format');
    const ids = new Set(masuk.map(p => p.id));
    if (tulisSemua([...masuk, ...muatSemua().filter(p => !ids.has(p.id))])) pesan(`${masuk.length} proyek dipulihkan.`);
    renderDaftar();
  } catch { pesan('Berkas cadangan tidak valid.'); }
};

/* ---------- Mulai ---------- */
const opsi = (sel, a) => a.forEach(x => sel.add(new Option(x)));
opsi(form.elements.mapel, MAPEL);
opsi(form.elements.model, MODEL);
for (const d of DIMENSI) {
  const l = document.createElement('label');
  const c = document.createElement('input');
  c.type = 'checkbox'; c.name = 'dimensi'; c.value = d;
  l.append(c, d);
  $('#dimensi').append(l);
}
for (const [k, v] of Object.entries(JENIS)) {
  const b = document.createElement('button');
  b.textContent = v; b.dataset.jenis = k; b.role = 'tab';
  b.onclick = () => { jenis = k; render(); };
  $('#tab').append(b);
}
form.onsubmit = e => e.preventDefault();
form.oninput = () => { simpan(); if (proyek.isi[jenis]) $('#kertas').innerHTML = kepala() + md(isiTampil()); };
const terakhir = muatSemua()[0];
if (terakhir) buka(terakhir); else render();
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js');
