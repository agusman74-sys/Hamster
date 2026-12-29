// Templat dan prompt. Struktur mengacu pada Permendikdasmen 1/2026 (tujuan, langkah,
// asesmen; memahami, mengaplikasi, merefleksi) dan 13/2025 (8 dimensi profil lulusan).
const MAPEL = ['Pendidikan Agama dan Budi Pekerti', 'Pendidikan Pancasila', 'Bahasa Indonesia', 'Matematika',
  'Ilmu Pengetahuan Alam', 'Ilmu Pengetahuan Sosial', 'Bahasa Inggris', 'PJOK', 'Informatika', 'Seni Budaya',
  'Prakarya', 'Koding dan Kecerdasan Artifisial', 'Bahasa Daerah / Muatan Lokal'];
const MODEL = ['Pembelajaran berbasis masalah (PBL)', 'Pembelajaran berbasis proyek (PjBL)', 'Inkuiri',
  'Discovery learning', 'Kooperatif', 'Pembelajaran langsung'];
const DIMENSI = ['Keimanan dan ketakwaan kepada Tuhan YME', 'Kewargaan', 'Penalaran kritis', 'Kreativitas',
  'Kolaborasi', 'Kemandirian', 'Kesehatan', 'Komunikasi'];
const JENIS = { modul: 'Modul Ajar', lkpd: 'LKPD', soal: 'Soal & Kisi-kisi', slide: 'Slide' };
const JUDUL = { modul: 'MODUL AJAR', lkpd: 'LEMBAR KERJA PESERTA DIDIK (LKPD)', soal: 'ASESMEN', slide: 'PRESENTASI' };

function daftarTujuan(d) {
  const t = (d.tujuan || '').split('\n').map(s => s.trim()).filter(Boolean);
  return t.length ? t : [`Murid mampu menjelaskan konsep ${d.topik}.`, `Murid mampu menerapkan ${d.topik} dalam kehidupan sehari-hari.`];
}
const nomor = a => a.map((x, i) => `${i + 1}. ${x}`).join('\n');
const urut = n => Array.from({ length: n }, (_, i) => i + 1);
// Bagi waktu satu pertemuan (1 JP SMP = 40 menit); sisa pembulatan masuk ke "mengaplikasi".
function bagiWaktu(jp) {
  const total = jp * 40;
  const [awal, paham, refleksi, tutup] = [.15, .3, .1, .1].map(p => Math.round(total * p / 5) * 5);
  return { total, awal, paham, aplikasi: total - awal - paham - refleksi - tutup, refleksi, tutup };
}

const KERANGKA = {
  modul(d) {
    const w = bagiWaktu(d.jp);
    const pertemuan = urut(d.pertemuan).map(p => `### Pertemuan ${p} (${d.jp} JP = ${w.total} menit)

| Tahap | Kegiatan guru dan murid | Waktu |
|---|---|---|
| Pendahuluan | Salam, presensi, apersepsi tentang ${d.topik}, menyampaikan tujuan dan manfaatnya | ${w.awal} menit |
| Memahami | Murid menggali konsep dari beberapa sumber; guru memantik dengan pertanyaan: … | ${w.paham} menit |
| Mengaplikasi | Kerja kelompok (${d.model}) pada masalah nyata: … | ${w.aplikasi} menit |
| Merefleksi | Murid menilai proses dan hasil belajarnya: … | ${w.refleksi} menit |
| Penutup | Simpulan, umpan balik, tindak lanjut | ${w.tutup} menit |`).join('\n\n');
    return `## A. Tujuan Pembelajaran
${nomor(daftarTujuan(d))}

## B. Dimensi Profil Lulusan
${d.dimensi.map(x => '- ' + x).join('\n') || '- …'}

## C. Kerangka Pembelajaran
- **Praktik pedagogis:** ${d.model}
- **Kemitraan pembelajaran:** …
- **Lingkungan pembelajaran:** aman, nyaman, dan inklusif; …
- **Pemanfaatan teknologi:** …
- **Prinsip:** berkesadaran, bermakna, menggembirakan
${d.murid ? '\n**Karakteristik murid:** ' + d.murid + '\n' : ''}
## D. Langkah Pembelajaran
${pertemuan}

## E. Asesmen
| Jenis | Teknik | Instrumen |
|---|---|---|
| Awal | Tanya jawab | Pertanyaan pemantik |
| Proses | Observasi diskusi | Lembar observasi |
| Akhir | Tes tulis / unjuk kerja | Soal dan rubrik |

## F. Diferensiasi
- **Perlu bimbingan:** …
- **Sudah mahir (pengayaan):** …

## G. Sumber Belajar
- Buku siswa ${d.mapel} kelas ${d.kelas}
- …`;
  },
  lkpd(d) {
    return `**Nama/Kelompok:** ……………………  **Tanggal:** ……………

## Tujuan
${nomor(daftarTujuan(d))}

## Petunjuk
1. Berdoa sebelum mengerjakan.
2. Baca setiap kegiatan dengan teliti.
3. Diskusikan bersama kelompok, lalu tuliskan jawabanmu.

## Kegiatan 1: Memahami
Cari informasi tentang **${d.topik}** dari buku atau sumber lain, lalu lengkapi tabel.

| No | Konsep penting | Penjelasan dengan bahasamu |
|---|---|---|
| 1 | | |
| 2 | | |
| 3 | | |

## Kegiatan 2: Mengaplikasi
**Situasi:** …

1. Apa masalah pada situasi tersebut?

   …………………………………………………………

2. Bagaimana ${d.topik} dapat dipakai untuk menyelesaikannya?

   …………………………………………………………

## Kegiatan 3: Merefleksi
1. Bagian mana yang sudah kamu pahami?
2. Bagian mana yang masih sulit?
3. Apa yang akan kamu lakukan selanjutnya?

## Rubrik Penilaian
| Aspek | Sangat baik (4) | Baik (3) | Cukup (2) | Perlu bimbingan (1) |
|---|---|---|---|---|
| Pemahaman konsep | Tepat dan lengkap | Tepat | Sebagian tepat | Belum tepat |
| Penerapan | Solusi logis dan beralasan | Solusi logis | Solusi kurang lengkap | Belum ada solusi |
| Kerja sama | Semua aktif | Sebagian besar aktif | Sebagian aktif | Belum bekerja sama |`;
  },
  soal(d) {
    const tp = daftarTujuan(d);
    // Komposisi level kognitif kira-kira 30% memahami, 50% mengaplikasi, 20% menalar.
    const level = (i, n) => (i < n * .3 ? 'L1 Memahami' : i < n * .8 ? 'L2 Mengaplikasi' : 'L3 Menalar');
    const total = d.pg + d.esai;
    const kisi = urut(total).map(i => `| ${i} | ${tp[(i - 1) % tp.length]} | … | ${level(i - 1, total)} | ${i <= d.pg ? 'PG' : 'Esai'} |`).join('\n');
    const pg = d.pg ? '## A. Pilihan Ganda\nPilih satu jawaban yang paling tepat.\n\n' +
      urut(d.pg).map(i => `**${i}.** …\n\nA. …\nB. …\nC. …\nD. …`).join('\n\n') : '';
    const esai = d.esai ? `## ${d.pg ? 'B' : 'A'}. Esai\n\n` +
      urut(d.esai).map(i => `**${d.pg + i}.** …`).join('\n\n') : '';
    return `**Nama:** ……………………  **Nomor:** ……  **Waktu:** …… menit

${pg}

${esai}

## Kisi-kisi
| No | Tujuan pembelajaran | Indikator soal | Level | Bentuk |
|---|---|---|---|---|
${kisi}

## Kunci Jawaban dan Pedoman Penskoran
| No | Kunci / jawaban yang diharapkan | Skor |
|---|---|---|
${urut(total).map(i => `| ${i} | … | ${i <= d.pg ? 1 : 5} |`).join('\n')}

**Nilai** = (skor diperoleh ÷ ${d.pg + d.esai * 5}) × 100`;
  },
  slide(d) {
    const isi = urut(d.slide - 4).map(i => `## Konsep ${i}\n- …\n- …\n- Contoh: …`);
    return [`## ${d.topik}\n${d.mapel} · Kelas ${d.kelas}`,
      `## Tujuan Belajar\n${nomor(daftarTujuan(d))}`, ...isi,
      '## Ayo Coba\n- Pertanyaan diskusi: …\n- Waktu: … menit',
      '## Refleksi\n- Hal baru yang saya pelajari: …\n- Yang masih ingin saya tanyakan: …'].join('\n\n');
  },
};

// Nama sekolah dan guru sengaja tidak disertakan dalam prompt.
function buatPrompt(jenis, d, isi) {
  const khusus = {
    modul: `Susun modul ajar lengkap untuk ${d.pertemuan} pertemuan, ${d.jp} JP per pertemuan (1 JP = 40 menit). Langkah harus konkret dan memuat pengalaman memahami, mengaplikasi, merefleksi. Sertakan rubrik asesmen.`,
    lkpd: 'Susun LKPD yang siap dikerjakan murid: ringkasan materi singkat, kegiatan bertahap, situasi kontekstual, ruang jawaban, refleksi, dan rubrik.',
    soal: `Susun ${d.pg} soal pilihan ganda (opsi A-D) dan ${d.esai} soal esai, komposisi sekitar 30% memahami, 50% mengaplikasi, 20% menalar. Letakkan kisi-kisi dan kunci jawaban di bagian paling akhir dengan judul "## Kisi-kisi" lalu "## Kunci Jawaban dan Pedoman Penskoran".`,
    slide: `Susun tepat ${d.slide} slide. Setiap slide diawali "## judul", berisi paling banyak 5 poin pendek.`,
  }[jenis];
  return `Anda adalah guru ${d.mapel} SMP berpengalaman. ${khusus}

Data:
- Kelas: ${d.kelas} (Fase D), semester ${d.semester}
- Topik: ${d.topik}
- Tujuan pembelajaran:
${nomor(daftarTujuan(d))}
- Model pembelajaran: ${d.model}
- Dimensi profil lulusan: ${d.dimensi.join(', ') || 'pilih yang relevan'}
- Karakteristik murid: ${d.murid || 'beragam'}

Aturan:
- Gunakan bahasa Indonesia baku yang sesuai usia murid SMP.
- Pastikan fakta akurat. Tandai dengan [PERIKSA] bila Anda tidak yakin, dan jangan mengarang sumber.
- Format Markdown (judul ##, daftar, tabel). Tulis rumus dengan karakter biasa, bukan LaTeX.
- Jawab hanya isi dokumen, tanpa kalimat pembuka. Jangan tulis bagian identitas.
- Isi semua titik-titik pada kerangka berikut:

${isi}`;
}
