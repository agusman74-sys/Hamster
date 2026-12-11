/* Hamster Solver core: deteksi grid dari screenshot + solver.
   Dipakai di browser (window.HS) dan Node (module.exports) untuk pengujian. */
(function (root) {
  'use strict';

  // Warna latar layar game (krem) dan warna dasar papan (putih krem)
  var BG = [[253, 236, 214], [254, 247, 238], [250, 230, 205]];

  function dist(a, b) {
    var d0 = a[0] - b[0], d1 = a[1] - b[1], d2 = a[2] - b[2];
    return Math.sqrt(d0 * d0 + d1 * d1 + d2 * d2);
  }

  // [start,end] run dari array boolean; gap <= mergeGap digabung
  function runs(active, mergeGap, minLen) {
    var out = [], s = -1, last = -1;
    for (var i = 0; i < active.length; i++) {
      if (active[i]) {
        if (s < 0) s = i;
        else if (i - last > mergeGap + 1) { out.push([s, last]); s = i; }
        last = i;
      }
    }
    if (s >= 0) out.push([s, last]);
    return out.filter(function (r) { return r[1] - r[0] + 1 >= (minLen || 1); });
  }

  function longest(rs) {
    var best = null;
    rs.forEach(function (r) { if (!best || r[1] - r[0] > best[1] - best[0]) best = r; });
    return best;
  }

  function median(a) {
    var s = a.slice().sort(function (x, y) { return x - y; });
    return s[s.length >> 1];
  }

  /* img = {data:Uint8ClampedArray RGBA, width, height}
     forceN = angka (ukuran grid) atau 0 untuk otomatis */
  function detectGrid(img, forceN) {
    var W = img.width, H = img.height, d = img.data;
    var mask = new Uint8Array(W * H);
    for (var i = 0, p = 0; i < W * H; i++, p += 4) {
      var px = [d[p], d[p + 1], d[p + 2]];
      var m = Math.min(dist(px, BG[0]), dist(px, BG[1]), dist(px, BG[2]));
      mask[i] = m > 45 ? 1 : 0;
    }
    var rowAct = new Array(H), y, x;
    for (y = 0; y < H; y++) {
      var c = 0, o = y * W;
      for (x = 0; x < W; x++) c += mask[o + x];
      rowAct[y] = c > 0.5 * W;
    }
    var merged = runs(rowAct, Math.max(6, Math.round(H * 0.02)), 20);
    var band = longest(merged);
    if (!band) return { error: 'Papan tidak ditemukan. Pastikan screenshot menampilkan seluruh papan.' };
    var y0 = band[0], y1 = band[1], bh = y1 - y0 + 1;

    var colAct = new Array(W);
    for (x = 0; x < W; x++) {
      var cc = 0;
      for (y = y0; y <= y1; y++) cc += mask[y * W + x];
      colAct[x] = cc > 0.5 * bh;
    }
    var mc = longest(runs(colAct, Math.max(6, Math.round(W * 0.02)), 20));
    if (!mc) return { error: 'Kolom papan tidak ditemukan.' };
    var x0 = mc[0], x1 = mc[1];

    // Pisahkan kotak lewat celah (celah = hampir tidak ada piksel kotak sepanjang papan)
    var rowGap = new Array(H), colGap = new Array(W);
    for (y = 0; y < H; y++) {
      var rc = 0, ro = y * W;
      for (x = x0; x <= x1; x++) rc += mask[ro + x];
      rowGap[y] = y >= y0 && y <= y1 && rc > 0.15 * (x1 - x0 + 1);
    }
    for (x = 0; x < W; x++) {
      var qc = 0;
      for (y = y0; y <= y1; y++) qc += mask[y * W + x];
      colGap[x] = x >= x0 && x <= x1 && qc > 0.15 * bh;
    }
    var rowRuns = runs(rowGap, 0, 8);
    var colRuns = runs(colGap, 0, 8);

    var N, xs, ys, auto = true;
    if (forceN) {
      N = forceN; auto = false;
      xs = []; ys = [];
      var pw = (x1 - x0 + 1) / N, ph = (y1 - y0 + 1) / N;
      for (var k = 0; k < N; k++) {
        xs.push([Math.round(x0 + k * pw), Math.round(x0 + (k + 1) * pw - 1)]);
        ys.push([Math.round(y0 + k * ph), Math.round(y0 + (k + 1) * ph - 1)]);
      }
    } else {
      if (colRuns.length !== rowRuns.length || colRuns.length < 4) {
        return { error: 'Ukuran grid tidak jelas (terdeteksi ' + colRuns.length + ' kolom, ' + rowRuns.length + ' baris). Coba pilih ukuran grid manual.', bbox: [x0, y0, x1, y1] };
      }
      N = colRuns.length; xs = colRuns; ys = rowRuns;
    }

    // Ambil warna tiap kotak dari 4 titik dekat sudut (hindari X/hamster di tengah)
    var colors = [];
    for (var r = 0; r < N; r++) {
      var row = [];
      for (var q = 0; q < N; q++) {
        var xa = xs[q][0], xb = xs[q][1], ya = ys[r][0], yb = ys[r][1];
        var w = xb - xa, h = yb - ya, pts = [];
        // Hamster hampir memenuhi kotak, jadi ambil sampel hanya dari pinggir atas/kiri/kanan
        [0.25, 0.4, 0.5, 0.6, 0.75].forEach(function (t) {
          pts.push([t, 0.08], [0.06, t], [0.94, t]);
        });
        var samples = pts.map(function (f) {
          var cx = Math.round(xa + f[0] * w), cy = Math.round(ya + f[1] * h);
          var pp = (cy * W + cx) * 4;
          return [d[pp], d[pp + 1], d[pp + 2]];
        });
        // modus: sampel dengan tetangga (jarak < 14) terbanyak
        var bestS = null, bestN = -1;
        samples.forEach(function (s1) {
          var nb = samples.filter(function (s2) { return dist(s1, s2) < 14; });
          if (nb.length > bestN) { bestN = nb.length; bestS = nb; }
        });
        var R = bestS.map(function (v) { return v[0]; }), G = bestS.map(function (v) { return v[1]; }), B = bestS.map(function (v) { return v[2]; });
        row.push([median(R), median(G), median(B)]);
      }
      colors.push(row);
    }
    return { N: N, auto: auto, colors: colors, xs: xs, ys: ys, bbox: [x0, y0, x1, y1] };
  }

  // Kelompokkan warna menjadi N wilayah: pengelompokan "leader" dengan pusat rata-rata,
  // cari ambang jarak yang menghasilkan tepat N kelompok.
  function leaderCluster(cells, t) {
    var cent = [], cnt = [], labels = [];
    cells.forEach(function (cell) {
      var best = -1, bd = 1e9;
      for (var k = 0; k < cent.length; k++) {
        var dd = dist(cell.c, cent[k]);
        if (dd < bd) { bd = dd; best = k; }
      }
      if (best >= 0 && bd <= t) {
        var n = cnt[best];
        for (var z = 0; z < 3; z++) cent[best][z] = (cent[best][z] * n + cell.c[z]) / (n + 1);
        cnt[best]++; labels.push(best);
      } else {
        cent.push(cell.c.slice()); cnt.push(1); labels.push(cent.length - 1);
      }
    });
    return { cent: cent, labels: labels };
  }

  function clusterRegions(colors, N) {
    var cells = [];
    colors.forEach(function (row, r) { row.forEach(function (c, q) { cells.push({ r: r, q: q, c: c }); }); });
    var valid = [];
    for (var t = 6; t <= 70; t += 1) {
      var res = leaderCluster(cells, t);
      if (res.cent.length === N) valid.push({ t: t, res: res });
      if (res.cent.length < N) break;
    }
    if (!valid.length) return null;
    var pick = valid[valid.length >> 1];
    // pass kedua: tetapkan ulang tiap sel ke pusat terdekat agar urutan sel tidak berpengaruh
    var cent = pick.res.cent;
    var grid = [];
    for (var r = 0; r < N; r++) grid.push([]);
    cells.forEach(function (cell) {
      var best = 0, bd = 1e9;
      cent.forEach(function (ct, k) { var dd = dist(cell.c, ct); if (dd < bd) { bd = dd; best = k; } });
      grid[cell.r][cell.q] = best;
    });
    return { grid: grid, palette: cent.map(function (c) { return c.map(Math.round); }), threshold: pick.t, range: [valid[0].t, valid[valid.length - 1].t] };
  }

  // Backtracking baris demi baris. Kembalikan hingga `limit` solusi (array kolom per baris).
  function solve(grid, N, limit) {
    limit = limit || 2;
    var sols = [], cols = new Array(N), usedC = new Array(N).fill(false), usedR = new Array(N).fill(false);
    (function go(r) {
      if (sols.length >= limit) return;
      if (r === N) { sols.push(cols.slice()); return; }
      for (var c = 0; c < N; c++) {
        if (usedC[c]) continue;
        var reg = grid[r][c];
        if (usedR[reg]) continue;
        if (r > 0 && Math.abs(c - cols[r - 1]) <= 1) continue;
        usedC[c] = usedR[reg] = true; cols[r] = c;
        go(r + 1);
        usedC[c] = usedR[reg] = false;
      }
    })(0);
    return sols;
  }

  function analyze(img, forceN) {
    var g = detectGrid(img, forceN);
    if (g.error) return g;
    var reg = clusterRegions(g.colors, g.N);
    if (!reg) return { error: 'Jumlah warna terdeteksi tidak sama dengan ' + g.N + '. Coba ukuran grid manual atau screenshot yang lebih jelas.', N: g.N, bbox: g.bbox };
    var sols = solve(reg.grid, g.N, 2);
    return { N: g.N, auto: g.auto, xs: g.xs, ys: g.ys, bbox: g.bbox, regions: reg.grid, palette: reg.palette, solutions: sols };
  }

  var API = { analyze: analyze, detectGrid: detectGrid, clusterRegions: clusterRegions, solve: solve };
  if (typeof module !== 'undefined' && module.exports) module.exports = API; else root.HS = API;
})(typeof window !== 'undefined' ? window : this);
