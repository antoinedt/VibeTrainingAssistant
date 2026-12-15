/* Indoor bike game renderer v2. Pure canvas, 256x144, shared by the preview page and the Vibe app's WebView. */
(function (root) {
'use strict';
var W = 256, H = 144, G = 112, STRIP = 138;
var BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5];
function bay(x, y) { return (BAYER[(y & 3) * 4 + (x & 3)] + 0.5) / 16; }
function hsh(n) { var s = Math.sin(n * 12.9898 + 78.233) * 43758.5453; return s - Math.floor(s); }
function clamp(v, a, b) { return v < a ? a : v > b ? b : v; }
function sstep(t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); }
var HEXC = {};
function hx(s) {
  if (!s) return null;
  if (typeof s !== 'string') return s;
  var c = HEXC[s];
  if (!c) { var v = s.replace('#', ''); c = HEXC[s] = [parseInt(v.slice(0, 2), 16), parseInt(v.slice(2, 4), 16), parseInt(v.slice(4, 6), 16)]; }
  return c;
}
function css(c) { return 'rgb(' + c[0] + ',' + c[1] + ',' + c[2] + ')'; }
function cs(c) { return Array.isArray(c) ? css(c) : c; }
function mix(a, b, f) { return [Math.round(a[0] + (b[0] - a[0]) * f), Math.round(a[1] + (b[1] - a[1]) * f), Math.round(a[2] + (b[2] - a[2]) * f)]; }

/* ---------- pixel buffer for the background ---------- */
function Buf() { this.d = new Uint8ClampedArray(W * H * 4); }
Buf.prototype.px = function (x, y, c) {
  if (x < 0 || y < 0 || x >= W || y >= H || !c) return;
  var i = (y * W + x) * 4, d = this.d; d[i] = c[0]; d[i + 1] = c[1]; d[i + 2] = c[2]; d[i + 3] = 255;
};
Buf.prototype.get = function (x, y) { var i = (y * W + x) * 4, d = this.d; return [d[i], d[i + 1], d[i + 2]]; };
/* one-sided fade: dither in NES mode, colour blend otherwise */
Buf.prototype.fade = function (pick, x, y, c, a) {
  if (!c || a <= 0) return; if (a >= 1) return this.px(x, y, c);
  if (pick.mode === 'dither') { if (bay(x, y) < a) this.px(x, y, c); return; }
  this.px(x, y, pick.at(this.get(x, y), c, a, x, y));
};
Buf.prototype.v = function (x, y0, y1, c) { y0 = Math.max(0, Math.round(y0)); y1 = Math.min(H, Math.round(y1)); for (var y = y0; y < y1; y++) this.px(x, y, c); };

/* Column colour picker: between scene A and scene B by blend f.
   'dither' (NES): ordered dither, each pixel takes A or B.  'lerp': colours mix, 10 steps. */
function Picker(mode) { this.mode = mode; }
Picker.prototype.at = function (a, b, f, x, y) {
  if (!b || f <= 0) return a; if (!a || f >= 1) return b;
  if (this.mode === 'dither') return bay(x, y) < f ? b : a;
  var q = Math.round(f * 10) / 10;
  var k = a.join() + '|' + b.join() + '|' + q, m = Picker.cache[k];
  if (!m) m = Picker.cache[k] = mix(a, b, q);
  return m;
};
Picker.cache = {};

/* ---------- canvas painter for sprites ---------- */
function P(ctx) { this.c = ctx; }
P.prototype.r = function (x, y, w, h, col) { this.c.fillStyle = cs(col); this.c.fillRect(Math.round(x), Math.round(y), w, h); };
P.prototype.line = function (x0, y0, x1, y1, col, th) {
  x0 = Math.round(x0); y0 = Math.round(y0); x1 = Math.round(x1); y1 = Math.round(y1); th = th || 1;
  var dx = Math.abs(x1 - x0), sx = x0 < x1 ? 1 : -1, dy = -Math.abs(y1 - y0), sy = y0 < y1 ? 1 : -1, err = dx + dy, n = 0, o = Math.floor((th - 1) / 2);
  this.c.fillStyle = cs(col);
  while (n++ < 600) {
    this.c.fillRect(x0 - o, y0 - o, th, th);
    if (x0 === x1 && y0 === y1) break;
    var e2 = 2 * err; if (e2 >= dy) { err += dy; x0 += sx; } if (e2 <= dx) { err += dx; y0 += sy; }
  }
};
P.prototype.disc = function (cx, cy, r, col) {
  this.c.fillStyle = cs(col);
  for (var y = -r; y <= r; y++) { var w = Math.floor(Math.sqrt(r * r - y * y) + 0.35); this.c.fillRect(Math.round(cx - w), Math.round(cy + y), w * 2 + 1, 1); }
};
P.prototype.ell = function (cx, cy, rx, ry, col) {
  this.c.fillStyle = cs(col);
  for (var y = -ry; y <= ry; y++) { var w = Math.round(rx * Math.sqrt(Math.max(0, 1 - y * y / (ry * ry)))); this.c.fillRect(Math.round(cx - w), Math.round(cy + y), w * 2 + 1, 1); }
};
P.prototype.ring = function (cx, cy, r, col) {
  this.c.fillStyle = cs(col); var x = r, y = 0, e = 1 - r;
  while (x >= y) {
    var pts = [[x, y], [y, x], [-y, x], [-x, y], [-x, -y], [-y, -x], [y, -x], [x, -y]];
    for (var i = 0; i < 8; i++) this.c.fillRect(Math.round(cx + pts[i][0]), Math.round(cy + pts[i][1]), 1, 1);
    y++; if (e < 0) e += 2 * y + 1; else { x--; e += 2 * (y - x) + 1; }
  }
};
P.prototype.tri = function (cx, baseY, half, h, col) {
  this.c.fillStyle = cs(col);
  for (var i = 0; i < h; i++) { var w = Math.round(half * (i + 1) / h); this.c.fillRect(Math.round(cx - w), Math.round(baseY - h + i), w * 2 + 1, 1); }
};
P.prototype.text = function (s, x, y, col) {
  var F = FONT; this.c.fillStyle = cs(col);
  for (var i = 0; i < s.length; i++) {
    var g = F[s[i]]; if (!g) { x += 4; continue; }
    for (var gy = 0; gy < 5; gy++) for (var gx = 0; gx < 3; gx++) if (g[gy] & (4 >> gx)) this.c.fillRect(x + gx, y + gy, 1, 1);
    x += 4;
  }
};
var FONT = {
  A: [2, 5, 7, 5, 5], C: [7, 4, 4, 4, 7], D: [6, 5, 5, 5, 6], E: [7, 4, 6, 4, 7], F: [7, 4, 6, 4, 4], G: [7, 4, 5, 5, 7], H: [5, 5, 7, 5, 5],
  I: [7, 2, 2, 2, 7], K: [5, 5, 6, 5, 5], L: [4, 4, 4, 4, 7], N: [5, 7, 7, 7, 5], O: [7, 5, 5, 5, 7], P: [7, 5, 7, 4, 4], R: [6, 5, 6, 5, 5],
  S: [7, 4, 7, 1, 7], T: [7, 2, 2, 2, 2], U: [5, 5, 5, 5, 7], Y: [5, 5, 2, 2, 2], '!': [2, 2, 2, 0, 2], ' ': [0, 0, 0, 0, 0]
};

/* Sprites are drawn on a scratch canvas, outlined, then copied: that gives the 1 px
   dark outline the best-looking console games use for readable characters. */
var makeCanvas = function (w, h) { var c = document.createElement('canvas'); c.width = w; c.height = h; return c; };
function Sprite(w, h) { this.cv = makeCanvas(w, h); this.ctx = this.cv.getContext('2d'); this.p = new P(this.ctx); this.w = w; this.h = h; }
Sprite.prototype.clear = function () { this.ctx.clearRect(0, 0, this.w, this.h); };
Sprite.prototype.outline = function (col, glow) {
  var img = this.ctx.getImageData(0, 0, this.w, this.h), d = img.data, o = new Uint8ClampedArray(d), w = this.w, h = this.h, c = hx(col);
  for (var y = 0; y < h; y++) for (var x = 0; x < w; x++) {
    var i = (y * w + x) * 4; if (d[i + 3] > 0) continue;
    var n = (x > 0 && d[i - 1] > 0) || (x < w - 1 && d[i + 7] > 0) || (y > 0 && d[i - w * 4 + 3] > 0) || (y < h - 1 && d[i + w * 4 + 3] > 0);
    if (n) { o[i] = c[0]; o[i + 1] = c[1]; o[i + 2] = c[2]; o[i + 3] = glow ? 150 : 255; }
  }
  img.data.set(o); this.ctx.putImageData(img, 0, 0);
};
Sprite.prototype.blit = function (ctx, x, y) { ctx.drawImage(this.cv, Math.round(x), Math.round(y)); };
/* copy a bigger sprite into this one at a smaller size: each new pixel takes the colour
   that covers most of its patch, so the pixel art stays crisp instead of blurring */
Sprite.prototype.shrinkFrom = function (src) {
  var sd = src.ctx.getImageData(0, 0, src.w, src.h).data, img = this.ctx.createImageData(this.w, this.h), d = img.data;
  var sx = src.w / this.w, sy = src.h / this.h;
  for (var y = 0; y < this.h; y++) for (var x = 0; x < this.w; x++) {
    var x0 = Math.floor(x * sx), x1 = Math.max(x0 + 1, Math.floor((x + 1) * sx)), y0 = Math.floor(y * sy), y1 = Math.max(y0 + 1, Math.floor((y + 1) * sy));
    var best = -1, bn = 0, tot = 0, cnt = {};
    for (var yy = y0; yy < y1; yy++) for (var xx = x0; xx < x1; xx++) {
      var i = (yy * src.w + xx) * 4; tot++;
      if (sd[i + 3] < 128) continue;
      var k = (sd[i] << 16) | (sd[i + 1] << 8) | sd[i + 2], n = (cnt[k] || 0) + 1; cnt[k] = n;
      if (n > bn) { bn = n; best = k; }
    }
    var filled = 0; for (var kk in cnt) filled += cnt[kk];
    if (best < 0 || filled * 2 < tot) continue;
    var o = (y * this.w + x) * 4; d[o] = best >> 16; d[o + 1] = (best >> 8) & 255; d[o + 2] = best & 255; d[o + 3] = 255;
  }
  this.ctx.putImageData(img, 0, 0);
};

/* ---------- shapes: height above the ground line at a layer coordinate ---------- */
function tri(t) { t = ((t % 2) + 2) % 2; return 1 - Math.abs(t - 1); }
var SHAPES = {
  none: function () { return 0; },
  hills: function (L, x) { return L.base + L.amp * (0.55 + 0.3 * Math.sin(x * 0.019 + L.seed) + 0.15 * Math.sin(x * 0.057 + L.seed * 2)); },
  mountains: function (L, x) { return L.base + L.amp * (0.62 * tri(x / 64 + L.seed) + 0.38 * tri(x / 21 + L.seed * 0.7)); },
  treeline: function (L, x) {
    var cell = Math.floor(x / 7), c = cell * 7 + 3.5, r = 4 + hsh(cell + L.seed) * 3, d = (x - c) / r;
    var crown = Math.abs(d) < 1 ? Math.sqrt(1 - d * d) * r * 0.8 : 0;
    var c2 = (cell + 0.5) * 7 + 3.5, r2 = 3 + hsh(cell * 3 + L.seed) * 3, d2 = (x - c2) / r2;
    var crown2 = Math.abs(d2) < 1 ? Math.sqrt(1 - d2 * d2) * r2 * 0.8 - 1 : 0;
    return L.base + 2 * Math.sin(x * 0.03 + L.seed) + Math.max(crown, crown2);
  },
  pines: function (L, x) {
    var cell = Math.floor(x / 6), c = cell * 6 + 3, hh = L.amp * (0.6 + 0.4 * hsh(cell + L.seed));
    return L.base + Math.max(0, hh - Math.abs(x - c) * 2.6);
  },
  water: function (L) { return L.base; },
  cliffs: function (L, x) {
    var cell = Math.floor(x / 11), f = x / 11 - cell;
    return L.base + L.amp * (0.5 + 0.5 * hsh(cell + L.seed)) - (f > 0.82 ? 3 : 0);
  }
};
/* Skyline: buildings of varied width, with named landmarks at fixed spots. */
function skyCell(L, x) {
  // building index from a stable irregular grid
  var unit = 9, cell = Math.floor(x / unit), lx = x - cell * unit;
  var lm = L.landmarks ? L.landmarks[((cell % L.every) + L.every) % L.every] : null;
  return { cell: cell, lx: lx, unit: unit, lm: lm };
}
function skyHeight(L, x) {
  var s = skyCell(L, x), lx = s.lx;
  if (s.lm) return LANDMARKS[s.lm].h(lx);
  var h = L.base + Math.floor(hsh(s.cell + L.seed) * L.amp);
  if (lx >= s.unit - 1) h = Math.min(h, L.base * 0.6);
  if (hsh(s.cell * 7 + L.seed) > 0.8 && lx > 2 && lx < 6) h += 3;
  return h;
}
/* landmark profiles (lx 0..8 across a 9 px cell, may overhang neighbours via wide variants) */
var LANDMARKS = {
  willis: { h: function (lx) { return lx < 2 ? 46 : lx < 5 ? 62 : lx < 7 ? 54 : 40; }, ant: [2, 4], antH: 9, dark: true },
  hancock: { h: function (lx) { return 58 - Math.abs(lx - 4) * 1.5; }, ant: [3, 5], antH: 8, dark: true, xbrace: true },
  aon: { h: function (lx) { return lx > 0 && lx < 8 ? 56 : 30; }, light: true },
  trump: { h: function (lx) { return lx < 2 ? 40 : lx < 4 ? 48 : lx < 6 ? 58 : 50; }, ant: [5], antH: 10, light: true },
  marina: { h: function (lx) { return (lx >= 1 && lx <= 3) || (lx >= 5 && lx <= 7) ? 30 : 12; }, cob: true }
};
function skyColor(L, x, y, top, pal) {
  var s = skyCell(L, x), lx = s.lx, dy = y - top;
  var lm = s.lm ? LANDMARKS[s.lm] : null;
  if (lm && lm.ant && y < top) return null;
  var base = lm && lm.dark ? pal.dark : lm && lm.light ? pal.light : (hsh(s.cell * 5 + L.seed) > 0.5 ? pal.c : pal.c2 || pal.c);
  if (lm && lm.cob) { if (dy % 2 === 0) return pal.light; return (lx === 1 || lx === 5) ? pal.c : pal.light; }
  if (lm && lm.xbrace) { var row = (G - y) % 12, k = lx - 1; if (k >= 0 && k <= 6 && (Math.abs(row - k * 2 + 1) < 1 || Math.abs(row - (12 - k * 2) + 1) < 1)) return pal.hi; }
  if (dy === 0) return pal.hi;
  if (lx === 0) return pal.sh;
  if (lx % 2 === 1 && dy > 1 && (G - y) % 3 === 0 && y < G - 2) {
    if (hsh(s.cell * 13 + y * 3 + L.seed) < (pal.lit === undefined ? 0.55 : pal.lit)) return pal.win;
  }
  return base;
}
function antennaColor(L, x, y, top, pal) {
  var s = skyCell(L, x); if (!s.lm) return null;
  var lm = LANDMARKS[s.lm]; if (!lm.ant) return null;
  if (lm.ant.indexOf(s.lx) >= 0 && y >= top - lm.antH && y < top) return y === top - lm.antH ? pal.hi : pal.dark;
  return null;
}

/* ---------- one column of one layer, for one scene ---------- */
function layerTop(L, coord) {
  if (!L || L.shape === 'none') return G;
  if (L.shape === 'skyline') return G - skyHeight(L, coord);
  if (L.shape === 'chisky') return chiTop(L, coord);
  if (L.shape === 'megacity') return megaTop(L, coord);
  if (L.shape === 'signrow') return signTop(L, coord);
  if (L.shape === 'skyway') return G - L.base;
  if (L.shape === 'twoflats') return G - flatCol(L, coord).h;
  if (L.shape === 'rows') return rowTop(L, coord);
  if (L.shape === 'mural') return G - L.base;
  if (L.shape === 'ltrack' || L.shape === 'bridge' || L.shape === 'pier') return G - L.base;
  return G - SHAPES[L.shape](L, coord);
}
function layerColor(L, coord, y, top, t, x) {
  if (!L || L.shape === 'none') return null;
  var dy = y - top;
  switch (L.shape) {
    case 'skyline': if (y < top) return antennaColor(L, coord, y, top, L.pal); return skyColor(L, coord, y, top, L.pal);
    case 'chisky': return y < top ? null : chiColor(L, coord, y);
    case 'megacity': return y < top ? null : megaColor(L, coord, y, t);
    case 'signrow': return y < top ? null : signColor(L, coord, y, t);
    case 'skyway': return skywayColor(L, coord, y, top, t);
    case 'twoflats': return y < top ? null : flatColor(L, coord, y);
    case 'rows': return y < top ? null : rowColor(L, coord, y);
    case 'mural': return y < top ? null : muralColor(L, coord, y);
    case 'mountains': {
      if (y < top) return null;
      var slope = SHAPES.mountains(L, coord + 1) - SHAPES.mountains(L, coord);
      var hgt = G - top;
      if (L.snow && hgt > L.base + L.amp * 0.62 && dy < 3 + (hgt - L.base - L.amp * 0.62) * 0.6) return slope < 0 ? L.snowSh : L.snow;
      if (dy === 0) return L.hi;
      return slope < 0 ? L.sh : L.c;
    }
    case 'water': {
      if (y < top) return null;
      if (dy === 0) return L.hi;
      // calm water: long glints on every third row that drift, a darker lower half
      if (dy % 3 === 1) {
        var wv = coord + t * (6 + (dy % 6) * 2), cell = Math.floor(wv / 16), inC = wv - cell * 16, gl = hsh(cell * 31 + dy * 7);
        if (gl > 0.7 && inC < 4 + gl * 8) return gl > 0.85 ? L.hi : (L.refl || L.hi);
      }
      return dy > (G - top) / 2 ? L.sh : L.c;
    }
    case 'ltrack': {
      // elevated train structure: deck band with rivets, cross ties, and posts
      var u = Math.floor(coord) % 26;
      if (dy >= 0 && dy < 5) { if (dy === 0) return L.hi; if (dy === 4) return L.sh; return (Math.floor(coord) % 4 === 0) ? L.sh : L.c; }
      if (dy >= 5 && (u < 3)) return u === 0 ? L.hi : L.c;
      if (dy >= 5 && dy < 9 && u >= 3 && u < 7 && dy - 5 === u - 3) return L.c; // knee brace
      return null;
    }
    case 'bridge': {
      var u2 = Math.floor(coord) % 60;
      if (dy >= 0 && dy < 3) return dy === 0 ? L.hi : L.c;
      if (dy >= 3 && u2 < 4 && y < G - 6) return L.sh;
      if (y >= G - 6) return ((y % 3 === 1) && hsh(Math.floor((coord + t * 6) / 14) * 7 + y) > 0.8) ? L.hi : (L.water2 && y > G - 3 ? L.water2 : L.water);
      return null;
    }
    case 'pier': {
      var u3 = Math.floor(coord) % 14;
      if (dy >= 0 && dy < 2) return dy === 0 ? L.hi : L.c;
      if (dy >= 2 && u3 < 2) return L.sh;
      if (y >= G - 5) return ((y % 3 === 1) && hsh(Math.floor((coord + t * 6) / 14) * 7 + y) > 0.8) ? L.hi : L.water;
      return null;
    }
    default: {
      if (y < top) return null;
      if (dy === 0) return L.hi;
      if (L.sh && y > G - (L.shDepth || 4)) return L.sh;
      return L.c;
    }
  }
}
var SOLID = { hills: 1, mountains: 1, treeline: 1, pines: 1, cliffs: 1, water: 1, none: 1 };

/* ---------- the background, column by column ---------- */
function skyAt(S, x, y, mode) {
  var n = S.sky.length, hz = S.horizon || G;
  var u = clamp(y / hz, 0, 0.9999) * (n - 1), i = Math.floor(u), f = u - i;
  if (i >= n - 1) return S.sky[n - 1];
  if (S.bands) { var q = Math.floor(f * S.bands) / S.bands; return q === 0 ? S.sky[i] : skyMix(S, i, q); }
  if (mode === 'nes') return f < 0.5 ? S.sky[i] : S.sky[i + 1];
  if (mode === 'smooth') { var q = Math.round(f * 6) / 6; return bay(x, y) < (f * 6 - Math.floor(f * 6)) ? mix(S.sky[i], S.sky[i + 1], Math.min(1, q + 1 / 6)) : mix(S.sky[i], S.sky[i + 1], q); }
  // snes: flat band with a 4-row ordered-dither seam into the next band
  return f > 0.86 && bay(x, y) < (f - 0.86) / 0.14 ? S.sky[i + 1] : S.sky[i];
}
/* banded 16-bit gradients: a few flat steps between each key colour, no dither */
function skyMix(S, i, q) { var C = S._skyC || (S._skyC = {}), k = i * 100 + Math.round(q * 99); return C[k] || (C[k] = mix(S.sky[i], S.sky[i + 1], q)); }
function cloudAt(S, cx, y) {
  var C = S.clouds; if (!C) return null;
  var c0 = Math.floor(cx / C.gap);
  for (var k = -1; k <= 1; k++) { var r = cloudCell(C, c0 + k, cx, y); if (r) return r; }
  return null;
}
function cloudCell(C, cell, cx, y) {
  var seed = hsh(cell * 3.1 + C.seed);
  if (seed > C.density) return null;
  var ccx = cell * C.gap + C.gap * 0.5, cy = C.y + Math.floor(hsh(cell * 7.3) * C.spread), w = C.w * (0.6 + 0.6 * hsh(cell * 1.7));
  var dx = (cx - ccx) / w; if (Math.abs(dx) > 1) return null;
  // lumpy top, flat bottom
  var bump = 0.55 + 0.45 * Math.abs(Math.sin(dx * 5 + cell));
  var top = cy - C.h * Math.sqrt(1 - dx * dx) * bump, bot = cy + 2;
  if (y < top || y > bot) return null;
  if (y >= bot - 1) return C.sh;
  if (y - top < 1.5) return C.hi;
  return y > cy - 1 ? C.mid || C.sh : C.c;
}

function GroundSpec(S) { return S.ground; }
/* painted lines along the road, and decals (crossings, manholes, painted words) that move as one piece */
function roadMark(Gd, wx, y, x, ry) {
  var D = Gd.decal;
  if (D) {
    var sc = (wx - x) / rowSpeed(y), ax = sc * rowSpeed(G + 6) + x, cell = Math.floor(ax / D.every), cx = ax - cell * D.every, on = hsh(cell * 4.7 + 1.3) < (D.p || 0.6);
    if (on && D.kind === 'zebra') {
      var zx = D.every * 0.5, zw = D.w || 26;
      if (cx >= zx && cx < zx + zw && ry >= (D.from || 0) && ry < (D.rows || 14)) { if ((ry - (D.from || 0)) % 3 < 2) return D.c; if (D.c2) return D.c2; }
      if (D.word && ry >= D.wordRow && ry < D.wordRow + 5 && cx >= zx - 50 && cx < zx - 50 + D.word.length * 4) {
        var ci = Math.floor((cx - (zx - 50)) / 4), col = Math.floor(cx - (zx - 50)) - ci * 4, ch = FONT[D.word[ci]];
        if (ch && col < 3 && (ch[ry - D.wordRow] >> (2 - col)) & 1) return D.c;
      }
    }
    if (D.hole) { // manhole: a dark oval on two rows, rim highlight
      var hx0 = Math.floor(hsh(cell * 2.3) * (D.every - 40)) + 8, hr = D.hole;
      if (ry === hr && cx >= hx0 + 1 && cx < hx0 + 7) return cx < hx0 + 3 ? D.holeHi : D.holeC;
      if (ry === hr + 1 && cx >= hx0 && cx < hx0 + 8) return D.holeC;
    }
  }
  var M = Gd.marks;
  if (M) for (var m = 0; m < M.length; m++) { var mm = M[m]; if (ry >= mm.row && ry < mm.row + (mm.h || 1) && (!mm.dash || md(Math.floor(wx), mm.dash) < mm.on)) return mm.brick && md(Math.floor(wx) + (ry - mm.row) * 3, 6) === 0 ? mm.brick : mm.c; }
  return null;
}
function groundAt(Gd, wx, y, x, t) {
  var dy = y - G, u = Math.floor(wx);
  if (dy === 0) return Gd.edge;
  if (dy < Gd.band) {
    if (Gd.bandTex === 'grass') return (hsh(Math.floor(wx / 2) * 3 + dy) > 0.7) ? Gd.band2 : Gd.bandC;
    if (Gd.bandTex === 'curb') return dy === 1 ? Gd.band2 : Gd.bandC;
    if (Gd.bandTex === 'rail') return (u % 6 === 0 || dy === 1) ? Gd.band2 : null;
    return Gd.bandC;
  }
  var ry = dy - Gd.band;
  if (Gd.marks || Gd.decal) { var mk = roadMark(Gd, wx, y, x, ry); if (mk) return mk; }
  switch (Gd.tex) {
    case 'brick': {
      var row = Math.floor(ry / 4), off = row % 2 ? 4 : 0;
      if (ry % 4 === 3 || (u + off) % 8 === 0) return Gd.mortar;
      return ry % 4 === 0 ? Gd.hi : Gd.c;
    }
    case 'path': {
      if (ry === Gd.lineAt) return (Math.floor(wx / 6) % 2 === 0) ? Gd.line : Gd.c;
      if (ry === 0) return Gd.sh;
      var cell = Math.floor(wx / 23), pr = 3 + Math.floor(hsh(cell * 5.1) * 12), px0 = Math.floor(hsh(cell * 2.9) * 18);
      var lx = Math.floor(wx) - cell * 23;
      if (ry === pr && (lx === px0 || lx === px0 + 1)) return Gd.hi;
      if (ry === pr + 1 && (lx === px0 || lx === px0 + 1)) return Gd.sh;
      return ry > 15 ? Gd.sh : Gd.c;
    }
    case 'asphalt': {
      if (ry === Gd.lineAt || ry === Gd.lineAt + 1) return md(Math.floor(wx / 12), 2) === 0 ? Gd.line : Gd.c;
      if (ry < 2) return Gd.hi === Gd.c ? Gd.c : (ry === 0 ? Gd.sh : Gd.c);
      var seg = Math.floor(wx / 64), sx0 = wx - seg * 64, ph = hsh(seg * 3.7);
      if (ph > 0.55 && ry >= 4 + Math.floor(ph * 8) && ry <= 6 + Math.floor(ph * 8) && sx0 > 10 && sx0 < 10 + ph * 30) return Gd.hi;
      return Gd.c;
    }
    case 'grate': {
      if (ry === Gd.lineAt) return md(Math.floor(wx / 6), 2) === 0 ? Gd.line : Gd.c;
      if (md(u, 16) === 0 || ry === 5 || ry === 13) return Gd.sh;
      if (md(u, 16) === 1 || ry === 6 || ry === 14) return Gd.hi;
      return Gd.c;
    }
    case 'cobble': {
      // setts in offset rows, each with a light top edge
      var crow = Math.floor(ry / 3), cr = ry - crow * 3, cu = u + (crow % 2) * 3;
      if (cr === 2 || md(cu, 6) === 5) return Gd.sh;
      if (cr === 0 && md(cu, 6) < 3) return Gd.hi;
      return Gd.c;
    }
    case 'planks': {
      if (ry === 0) return Gd.sh;
      if (md(u, 10) === 0) return Gd.sh;
      if (md(u, 10) === 1) return Gd.hi;
      return Gd.c;
    }
    case 'wet': {
      if (ry === Gd.lineAt) return md(Math.floor(wx / 8), 2) === 0 ? Gd.line : Gd.c;
      // calm puddle glints: a few short horizontal streaks on alternate rows
      if (ry >= 2 && ry <= 8 && ry % 2 === 0) {
        var k = Math.floor(wx / 14), rh = hsh(k * 3.31 + ry * 7.7), sx0 = wx - k * 14;
        if (rh > 0.82 && sx0 >= 3 && sx0 < 3 + 3 + Math.floor(hsh(k * 1.3 + ry) * 6)) return [Gd.r1, Gd.r2, Gd.r3][Math.floor(hsh(k * 7.1 + ry) * 3)];
      }
      return ry > 11 ? Gd.sh : Gd.c;
    }
    case 'neon': {
      return ry < 2 ? Gd.sh : Gd.c;
    }
  }
  return Gd.c;
}

/* blocks: [{kind, start, end, scene}] in world px; maxTZ caps how long a transition lasts.
   When the theme has a link scene (blocks.link), each change goes area A -> link -> area B:
   A fades into the link over the first 30% of the zone, the link holds, then fades into B. */
function zoneAt(A, B, u, L, i) {
  if (!L) return { a: A, b: B, f: sstep(u), i: i };
  if (u < 0.3) return { a: A, b: L, f: sstep(u / 0.3), i: i };
  if (u > 0.7) return { a: L, b: B, f: sstep((u - 0.7) / 0.3), i: i };
  return { a: L, b: null, f: 0, i: i };
}
function zoneTZ(blocks, i, maxTZ) { return Math.min(maxTZ, 0.4 * Math.min(blocks[i].end - blocks[i].start, blocks[i + 1].end - blocks[i + 1].start)); }
function sceneAt(blocks, wx, maxTZ) {
  var n = blocks.length, i = 0, L = blocks.link;
  if (wx <= blocks[0].start) return { a: blocks[0].scene, b: null, f: 0, i: 0 };
  while (i < n - 1 && wx >= blocks[i].end) i++;
  var B = blocks[i];
  if (i < n - 1) {
    var tz = zoneTZ(blocks, i, maxTZ);
    if (wx > B.end - tz) return zoneAt(B.scene, blocks[i + 1].scene, (wx - (B.end - tz)) / (2 * tz), L, i);
  }
  if (i > 0) {
    var tz2 = zoneTZ(blocks, i - 1, maxTZ);
    if (wx < B.start + tz2) return zoneAt(blocks[i - 1].scene, B.scene, (wx - (B.start - tz2)) / (2 * tz2), L, i);
  }
  return { a: B.scene, b: null, f: 0, i: i };
}
/* how much of the link scene shows at a point, 0..1 */
function linkW(sc, L) { if (!L) return 0; return (sc.a === L ? 1 - sc.f : 0) + (sc.b === L ? sc.f : 0); }

/* a hazy far-off layer behind the 'far' one, made from the scene itself so every scene gets one */
function backSpec(S) {
  if (S._back !== undefined) return S._back;
  var F = S.far, sky = S.sky[S.sky.length - 1], b = null;
  if (F && F.shape !== 'none') {
    var isSky = F.shape === 'skyline' || F.shape === 'chisky' || F.shape === 'megacity', base = isSky ? F.pal.c : F.c;
    var col = mix(base, sky, 0.6), col2 = mix(base, sky, 0.45);
    if (isSky) b = { kind: 'blocks', top: ((F.base || 10) + (F.amp || 20)) * 1.1, seed: (F.seed || 1) + 5, c: col, hi: col2, win: F.pal.lit > 0.4 || S.stars ? mix(F.pal.win, col, 0.5) : null };
    else b = { kind: 'ridge', L: { base: (F.base || 10) + 14, amp: (F.amp || 20) * 0.8, seed: (F.seed || 1) + 2.3 }, c: col, hi: col2 };
  }
  S._back = b; return b;
}
function backTop(B, coord) {
  if (!B) return G;
  if (B.kind === 'blocks') { var cell = Math.floor(coord / 13); return G - Math.round(B.top * (0.4 + 0.6 * hsh(cell * 1.31 + B.seed))); }
  return G - SHAPES.mountains(B.L, coord);
}
function backColor(B, coord, y, top) {
  if (!B || y < top) return null;
  if (y === top) return B.hi;
  if (B.win && B.kind === 'blocks' && (y & 3) === 1 && (Math.floor(coord) % 3) === 1 && hsh(Math.floor(coord) * 7 + y * 3 + B.seed) > 0.72) return B.win;
  return B.c;
}
/* how fast each ground row slides: the far edge slower than the rider's line, the bottom edge faster */
function rowSpeed(y) { return 0.8 + (y - G) * 0.025; }
function drawBackground(buf, theme, blocks, riderWorld, riderX, t, maxTZ, scroll, kx) {
  kx = kx || 1;
  if (scroll === undefined) scroll = riderWorld;
  var mode = theme.mode, pick = theme.picker, here = sceneAt(blocks, riderWorld, maxTZ);
  var Sa = here.a, Sb = here.b, sf = here.f;
  // the sun follows the sky blend, so it rises or sets through a transition
  var sunA = Sa.sun, sunB = Sb ? Sb.sun : null, sun = null;
  if (sunA || sunB) {
    var a0 = sunA || { x: (sunB.x), y: G + 30, r: sunB.r, c: sunB.c, c2: sunB.c2, stripes: sunB.stripes };
    var b0 = sunB || { x: a0.x, y: G + 30, r: a0.r, c: a0.c, c2: a0.c2, stripes: a0.stripes };
    sun = { x: a0.x + (b0.x - a0.x) * sf, y: a0.y + (b0.y - a0.y) * sf, r: a0.r + (b0.r - a0.r) * sf, c: pick.at(a0.c, b0.c, sf, 0, 0), c2: pick.at(a0.c2 || a0.c, b0.c2 || b0.c, sf, 0, 0), stripes: a0.stripes || b0.stripes };
  }
  for (var sx = 0; sx < W; sx++) {
    var wx = riderWorld + (sx - riderX) * kx;
    var col = sceneAt(blocks, wx, maxTZ), A = col.a, B = col.b, f = col.f;
    var backX = scroll * 0.08 + sx, farX = scroll * 0.2 + sx, midX = scroll * 0.45 + sx, cloudX = scroll * 0.035 + sx + t * 3;
    // sky + clouds + sun
    for (var y = 0; y < G; y++) {
      var c = pick.at(skyAt(Sa, sx, y, mode), Sb ? skyAt(Sb, sx, y, mode) : null, sf, sx, y);
      if ((Sa.stars || (Sb && Sb.stars)) && y < 60) {
        var st = hsh(Math.floor(sx + scroll * 0.01) * 17 + y * 131);
        var on = (Sa.stars ? 1 - sf : 0) + (Sb && Sb.stars ? sf : 0);
        if (st > 1 - 0.012 * on) c = (st > 0.9995 && (Math.floor(t * 3 + sx) % 3 === 0)) ? hx('#9fdfff') : hx('#ffffff');
      }
      if (sun) {
        var ddx = sx - sun.x, ddy = y - sun.y, rr = ddx * ddx + ddy * ddy;
        if (rr <= sun.r * sun.r) {
          if (!(sun.stripes && ddy > 0 && (Math.floor(ddy) % 5) < Math.min(3, 1 + ddy / 6))) c = ddy < 0 ? sun.c : sun.c2;
        } else if (theme.sunGlow && rr <= (sun.r + 3) * (sun.r + 3) && bay(sx, y) < 0.35) c = sun.c2;
      }
      var ca = cloudAt(Sa, cloudX, y), cb = Sb ? cloudAt(Sb, cloudX, y) : null;
      buf.px(sx, y, c);
      if (ca && cb) buf.px(sx, y, pick.at(ca, cb, sf, sx, y)); else if (ca) buf.fade(pick, sx, y, ca, 1 - sf); else if (cb) buf.fade(pick, sx, y, cb, sf);
    }
    // back + far + mid layers
    var bA = backSpec(A), bB = B ? backSpec(B) : null;
    if (bA || bB) {
      var tA = backTop(bA, backX), tB = bB ? backTop(bB, backX) : tA, top = Math.round(B ? (bA ? tA + (tB - tA) * f : tB) : tA);
      for (var by = top; by < G; by++) {
        var ka = bA ? backColor(bA, backX, by, top) : null, kb = bB ? backColor(bB, backX, by, top) : null;
        if (ka && kb) buf.px(sx, by, pick.at(ka, kb, f, sx, by)); else if (ka) buf.fade(pick, sx, by, ka, B ? 1 - f : 1); else if (kb) buf.fade(pick, sx, by, kb, f);
      }
    }
    drawLayerCol(buf, pick, sx, farX, A.far, B ? B.far : null, f, t);
    drawLayerCol(buf, pick, sx, midX, A.mid, B ? B.mid : null, f, t);
    // ground
    for (var gy = G; gy < STRIP; gy++) {
      var gu = scroll * rowSpeed(gy) + sx;
      var ga = groundAt(A.ground, gu, gy, sx, t), gb = B ? groundAt(B.ground, gu, gy, sx, t) : null;
      var gc = (ga && gb) ? pick.at(ga, gb, f, sx, gy) : (ga || gb);
      if (gc) buf.px(sx, gy, gc);
    }
  }
}
function drawLayerCol(buf, pick, sx, coord, La, Lb, f, t) {
  if (!La && !Lb) return;
  var solidA = !La || SOLID[La.shape], solidB = !Lb || SOLID[Lb.shape];
  if (f > 0 && Lb && solidA && solidB && La && La.shape !== 'none' && Lb.shape !== 'none') {
    // morph the outline between the two shapes, and blend the colours
    var ta = layerTop(La, coord), tb = layerTop(Lb, coord), top = Math.round(ta + (tb - ta) * f);
    for (var y = top; y < G; y++) {
      var ca = layerColor(La, coord, y - (top - Math.round(ta)), Math.round(ta), t, sx) || layerColor(La, coord, G - 1, Math.round(ta), t, sx);
      var cb = layerColor(Lb, coord, y - (top - Math.round(tb)), Math.round(tb), t, sx) || layerColor(Lb, coord, G - 1, Math.round(tb), t, sx);
      buf.px(sx, y, pick.at(ca, cb, f, sx, y));
    }
    return;
  }
  // otherwise each scene keeps its own shape and they dissolve into each other
  var topA = La ? Math.round(layerTop(La, coord)) : G, topB = Lb ? Math.round(layerTop(Lb, coord)) : G;
  var y0 = Math.max(0, Math.min(topA, topB) - 12);
  for (var y2 = y0; y2 < G; y2++) {
    var a = (La && f < 1) ? layerColor(La, coord, y2, topA, t, sx) : null;
    var b = (Lb && f > 0) ? layerColor(Lb, coord, y2, topB, t, sx) : null;
    if (a && b) buf.px(sx, y2, pick.at(a, b, f, sx, y2));
    else if (a) buf.fade(pick, sx, y2, a, 1 - f);
    else if (b) buf.fade(pick, sx, y2, b, f);
  }
}
/* ---------- Chicago: a skyline of real landmarks that don't repeat often, and streets of two-flats ---------- */
var CHI_LOT = 22;
/* each landmark: width, body height per column, optional spire/antennas, and how it is coloured */
var CHI_LM = {
  willis: { w: 13, h: function (lx) { return lx < 3 ? 46 : lx < 6 ? 64 : lx < 9 ? 72 : lx < 11 ? 58 : 40; }, ant: { 6: 12, 8: 10 },
    col: function (lx, up, h, P) { if (up === h - 1) return P.c2; if (up === 20 || up === 44 || up === 63) return P.c2; if (lx === 3 || lx === 6 || lx === 9) return P.sh; return P.dark; } },
  hancock: { w: 11, h: function (lx) { var d = Math.abs(lx - 5); return d <= 3 ? 66 : d === 4 ? 46 : 22; }, ant: { 4: 14, 6: 14 },
    col: function (lx, up, h, P) { if (up === h - 1) return P.c2; var row = up % 18, k = lx - 1; if (h > 40 && k >= 0 && k <= 8 && (Math.abs(row - k * 2) < 1 || Math.abs(row - (16 - k * 2)) < 1)) return P.light; if (row === 0 && h > 40) return P.light; return P.dark; } },
  trump: { w: 10, h: function (lx) { return lx < 2 ? 36 : lx < 4 ? 50 : lx < 8 ? 62 : 52; }, ant: { 5: 16 },
    col: function (lx, up, h, P) { if (up === h - 1) return P.hi; return lx % 2 ? P.light : P.c; } },
  aon: { w: 9, h: function (lx) { return lx > 0 && lx < 8 ? 64 : 0; },
    col: function (lx, up, h, P) { if (up >= h - 2) return P.hi; return lx % 2 ? P.light : P.hi; } },
  marina: { w: 14, h: function (lx) { var a = lx >= 1 && lx <= 5, b = lx >= 8 && lx <= 12, e = lx === 1 || lx === 5 || lx === 8 || lx === 12; return a || b ? (e ? 33 : 34) : 9; },
    col: function (lx, up, h, P) { if (h < 12) return P.c; var e = lx === 1 || lx === 5 || lx === 8 || lx === 12; if (up % 3 === 0) return P.light; return e ? P.c : (up % 3 === 1 ? P.dark : P.c); } },
  tribune: { w: 9, h: function (lx) { if (lx < 1 || lx > 7) return 0; if (lx === 4) return 52; return lx % 2 ? 48 : 45; },
    col: function (lx, up, h, P) { if (up >= 42) return (lx + up) % 2 ? P.stone : P.stone2; return lx % 2 === 0 && up % 4 && up < 40 ? P.stone2 : P.stone; } },
  wrigley: { w: 11, h: function (lx) { return lx >= 4 && lx <= 6 ? 46 : 30; }, ant: { 5: 6 },
    col: function (lx, up, h, P) { if (lx === 5 && up === 39) return P.dark; if (up === h - 1) return P.light; return up % 3 === 1 && lx % 2 && up < 28 ? P.stone2 : P.white; } },
  carbide: { w: 7, h: function (lx) { return lx < 1 || lx > 5 ? 0 : lx === 3 ? 50 : (lx === 2 || lx === 4) ? 46 : 40; }, ant: { 3: 6 },
    col: function (lx, up, h, P) { if (up >= 40) return P.gold; return lx % 2 ? P.green : P.green2; }, antCol: 'gold' },
  crain: { w: 9, h: function (lx) { return [52, 55, 58, 61, 50, 61, 58, 55, 52][lx]; },
    col: function (lx, up, h, P) { if (up >= 50) return lx === 4 ? P.sh : P.light; return lx % 2 ? P.c : P.c2; } },
  stregis: { w: 12, h: function (lx) { return lx < 4 ? 58 : lx < 8 ? 68 : 62; },
    col: function (lx, up, h, P) { if (up === h - 1) return P.hi; if (up % 4 === 0) return P.light; var o = lx < 4 ? 0 : lx < 8 ? 1 : 2; return (lx + o) % 3 === 0 ? P.glass2 : P.glass; } },
  wacker: { w: 9, h: function (lx) { return lx < 1 || lx > 7 ? 0 : (lx >= 3 && lx <= 5) ? 64 : (lx === 2 || lx === 6) ? 60 : 54; },
    col: function (lx, up, h, P) { if (up >= 55 && up <= 57 && lx >= 2 && lx <= 6) return P.win; return lx % 2 ? P.stone : P.stone2; } },
  merch: { w: 20, h: function (lx) { return lx < 2 || lx > 17 ? 31 : 26; },
    col: function (lx, up, h, P) { if (up >= h - 1) return P.stone; if (up % 3 === 1 && lx % 2 === 1 && up < 24) return P.win; return P.brick; } }
};
function chiPal(L) {
  if (L._P) return L._P;
  var P = {}, k, src = L.pal; for (k in src) P[k] = src[k];
  var def = { stone: P.light, stone2: P.c, white: P.hi, gold: P.win, green: P.dark, green2: P.sh, glass: P.c2, glass2: P.c, brick: P.c2 };
  for (k in def) if (!P[k]) P[k] = def[k];
  // city street colours; a flat (hazy or dusk) palette keeps every building in its own few tones
  var def2 = P.flat ? { brick2: P.c, slate: P.sh, tank: P.sh, tank2: P.dark, panel1: P.c, panel2: P.c2, panel3: P.c, sign1: P.win, sign2: P.light, sign3: P.hi, copper: P.c2, copper2: P.c }
    : { brick2: P.brick, slate: P.sh, tank: P.brick, tank2: P.dark, panel1: P.c, panel2: P.c2, panel3: P.light, sign1: P.win, sign2: P.light, sign3: P.hi, copper: P.green, copper2: P.green2 };
  if (P.flat) { P.brick = P.c2; P.stone = P.c2; P.stone2 = P.c; }
  for (k in def2) if (P.flat || !P[k]) P[k] = def2[k];
  L._P = P; return P;
}
/* landmarks come one every few lots, and each one goes through the whole list before any comes back */
function chiPerm(n, c, seed) {
  var a = [], i; for (i = 0; i < n; i++) a.push(i);
  for (i = n - 1; i > 0; i--) { var j = Math.floor(hsh(c * 7.31 + i * 1.7 + seed) * (i + 1)), t = a[i]; a[i] = a[j]; a[j] = t; }
  return a;
}
function chiLmAt(L, lot) {
  if (!L.lms) return null;
  // landmarks take turns in a fixed order, spaced so the same one is never seen twice on one screen
  var n = L.lms.length, m = Math.max(3, Math.round(1 / ((L.lmRate || 0.34) * 0.8)));
  while (n * m - Math.floor(m / 3) < 13) m++;
  var j = Math.floor(lot / m), jit = Math.floor(hsh(j * 2.17 + L.seed) * Math.max(1, Math.floor(m / 3) + 1));
  if (lot !== j * m + jit) return null;
  return L.lms[md(j + Math.floor(L.seed * 7), n)];
}
/* what stands in one column of a Chicago skyline: body height, antenna, and the colour rule */
function chiCol(L, x) {
  var xi = Math.floor(x);
  if (!L._cc || L._ccn > 6000) { L._cc = {}; L._ccn = 0; }
  var hit = L._cc[xi]; if (hit) return hit;
  var lot = Math.floor(xi / CHI_LOT), lx = xi - lot * CHI_LOT, r = null, lmk = chiLmAt(L, lot);
  if (lmk) {
    var M = (L.city ? LM_SETS[L.city] : CHI_LM)[lmk], off = Math.floor((CHI_LOT - M.w) / 2), mx = lx - off;
    if (mx >= 0 && mx < M.w) { var hh = M.h(mx); if (hh > 0) r = { h: Math.round(hh * (L.lmScale || 1)), ant: M.ant && M.ant[mx] ? M.ant[mx] : 0, lm: M, mx: mx, scale: L.lmScale || 1 }; }
    if (!r) r = { h: Math.round(L.base * (0.45 + 0.4 * hsh(lot * 9.1 + lx))), plain: true, id: lot * 7 + (lx > 11 ? 1 : 0) };
  } else {
    r = fillCol(L, lot, lx);
  }
  L._cc[xi] = r; L._ccn++; return r;
}
/* ordinary buildings between landmarks; L.fill gives each city its own kind of street */
var FILL = {
  nyc: { amp: 1.1, segs: 3 }, paris: { amp: 0, segs: 2 }, london: { amp: 0.45, segs: 3 }, boston: { amp: 0.7, segs: 3 },
  berlin: { amp: 0.35, segs: 1 }, tokyo: { amp: 0.9, segs: 4 }, montreal: { amp: 0.8, segs: 3 }
};
function fillCol(L, lot, lx) {
  var F = L.fill ? FILL[L.fill] : null, amp = L.amp * (F ? F.amp : 1);
  // two to four buildings of different widths in this lot (one wide slab in Berlin)
  var a, b;
  if (F && F.segs === 1) { a = CHI_LOT; b = CHI_LOT; }
  else if (F && F.segs === 4) { a = 4 + Math.floor(hsh(lot * 2.13 + L.seed) * 3); b = a + 4 + Math.floor(hsh(lot * 3.31 + L.seed) * 4); }
  else { a = 5 + Math.floor(hsh(lot * 2.13 + L.seed) * 6); b = a + 4 + Math.floor(hsh(lot * 3.31 + L.seed) * 6); }
  var seg = lx < a ? 0 : lx < b ? 1 : 2, s0 = seg === 0 ? 0 : seg === 1 ? a : b, s1 = seg === 0 ? a : seg === 1 ? b : CHI_LOT;
  var id = lot * 3 + seg, bh = L.base + Math.floor(Math.pow(hsh(id * 1.11 + L.seed), 1.6) * amp), roof = Math.floor(hsh(id * 1.93 + L.seed) * 6), sty = Math.floor(hsh(id * 2.71 + L.seed) * 4);
  if (L.fill === 'paris') bh = Math.round(L.base * 0.55) + 4 + Math.floor(hsh(id * 1.11 + L.seed) * 3);
  var bx = lx - s0, bw = s1 - s0;
  if (bx === bw - 1 && !(F && F.segs === 1)) bh = Math.min(bh, Math.round(L.base * 0.5)); // a sliver of street between
  if (F && F.segs === 1 && (bx < 2 || bx > CHI_LOT - 3)) bh = Math.min(bh, Math.round(L.base * 0.4));
  var h2 = bh, ant = 0, extra = null;
  if (!L.fill) {
    if (roof === 1 && bw > 4 && (bx === 0 || bx === bw - 2)) h2 = bh - 3;               // setback
    if (roof === 2 && bx === Math.floor((bw - 1) / 2)) ant = 4 + Math.floor(hsh(id) * 6); // mast
    if (roof === 3 && (bx === 0 || bx === bw - 2)) h2 = bh - 2;                           // mansard steps
    if (roof === 3 && (bx === 1 || bx === bw - 3)) h2 = bh - 1;
    if (roof === 4 && bw > 5 && bx >= 1 && bx <= 2 && bh < L.base + amp * 0.5) h2 = bh + 3; // rooftop box
  } else {
    var inner = bx < bw - 1;
    switch (L.fill) {
      case 'nyc': // wedding-cake setbacks and wooden water tanks on the roofs
        if (bh > L.base + amp * 0.45 && bw > 5) { if (bx === 0 || bx === bw - 2) h2 = bh - 6; else if (bx === 1 || bx === bw - 3) h2 = bh - 3; }
        if (roof >= 3 && bw > 5 && bx >= 2 && bx <= 4 && bh < L.base + amp * 0.6) { h2 = bh + 6; extra = 'tank'; }
        break;
      case 'paris': // slate mansards with chimney stacks
        extra = 'mansard'; if (inner && (bx === 0 || bx === bw - 2)) h2 = bh - 2;
        if (roof < 3 && bx === 2 && bw > 4) { h2 = bh + 2; extra = 'chimney'; }
        break;
      case 'london': case 'boston': // brick with chimney stacks, a few stone ones
        extra = sty < 3 ? 'brick' : null;
        if (roof < 3 && (bx === 1 || bx === bw - 3) && bw > 4) { h2 = bh + 2; extra = 'chimney'; }
        if (L.fill === 'boston' && roof === 5 && bx === Math.floor((bw - 1) / 2)) ant = 3;
        break;
      case 'berlin': // long panel slabs
        extra = 'panel'; break;
      case 'tokyo': // tight towers with signs down the front and tanks on top
        extra = (bx === 1 && bw > 3 && roof !== 0) ? 'sign' : null;
        if (roof === 2 && bx === bw - 3) ant = 3 + Math.floor(hsh(id) * 4);
        if (roof === 4 && bw > 4 && bx >= 1 && bx <= 3) { h2 = bh + 3; extra = 'box'; }
        break;
      case 'montreal': // copper roofs on some, stone and brick
        if (roof === 5 && bw > 4) { var mid = (bw - 2) / 2, d = Math.abs(bx - mid); h2 = bh + Math.max(0, Math.round(5 - d * 1.6)); extra = 'copper'; }
        else extra = sty < 2 ? 'brick' : null;
        break;
    }
  }
  return { h: Math.max(4, h2), ant: ant, sty: sty, bx: bx, bw: bw, id: id, top: bh, extra: extra };
}
function chiTop(L, x) { var c = chiCol(L, x); return G - c.h - c.ant; }
function chiColor(L, x, y) {
  var P = chiPal(L);
  var c = chiCol(L, x), up = G - 1 - y, bodyTop = G - c.h;
  if (y < bodyTop) { if (c.ant && y >= bodyTop - c.ant) return y === bodyTop - c.ant ? P.hi : (c.lm && c.lm.antCol ? P[c.lm.antCol] : P.dark); return null; }
  if (c.lm) { var lv = c.lm.col(c.mx, Math.floor(up / c.scale), Math.floor(c.h / c.scale), P); return lv === false ? null : (lv || P.c); }
  if (c.plain) return up === c.h - 1 ? P.hi : P.c2;
  if (c.bx === c.bw - 1) return P.sh;
  if (L.fill) return fillColor(L, P, c, up);
  if (up === c.h - 1) return P.hi;
  if (c.bx === 0) return P.sh;
  // tidy 2x2 windows in a regular grid, one colour per building, so the walls read clean
  var base = hsh(c.id * 5.3 + L.seed) > 0.5 ? P.c : P.c2, wc = hsh(c.id * 13.7 + L.seed) < (P.lit === undefined ? 0.5 : P.lit) ? P.win : P.sh;
  if (up >= c.h - 2) return base;
  // a light edge on the sunny side and a shaded side wall, for a rounder 16-bit read
  if (c.bx === 1 && c.bw > 4) return P.light;
  if (c.bx === c.bw - 2 && c.bw > 4) return P.sh;
  switch (c.sty) {
    case 0: // punched windows
      return (c.bx % 3 !== 0 && c.bx < c.bw - 1 && (up % 4 === 1 || up % 4 === 2)) ? wc : base;
    case 1: // ribbon windows
      return (up % 5 === 2 || up % 5 === 3) && c.bx < c.bw - 1 ? wc : base;
    case 2: // glass curtain with mullions
      if (c.bx % 4 === 0) return P.c2;
      return (up % 8 === 0) ? P.light : (P.glass || base);
    default: // stone with pilasters
      if (c.bx % 4 === 0) return P.light;
      return (up % 6 === 2 || up % 6 === 3) && c.bx < c.bw - 1 ? wc : base;
  }
}
function fillColor(L, P, c, up) {
  var bx = c.bx, bw = c.bw, top = c.top, lit = hsh(c.id * 13.7 + L.seed) < (P.lit === undefined ? 0.5 : P.lit), wc = lit ? P.win : P.sh, e = c.extra;
  var shade = bx === bw - 2 && bw > 4, edge = bx === 0;
  switch (L.fill) {
    case 'nyc': {
      if (e === 'tank' && up >= top) { var tu = up - top; if (tu < 2) return (bx === 2 || bx === 4) ? P.dark : null; return tu === 5 ? P.dark : (bx === 2 ? P.tank2 : P.tank); }
      var wall = hsh(c.id * 5.3 + L.seed) > 0.5 ? P.brick : P.stone, wall2 = hsh(c.id * 5.3 + L.seed) > 0.5 ? P.brick2 : P.stone2;
      if (up >= c.h - 1) return P.hi;
      if (edge) return P.light; if (shade) return wall2;
      if (c.sty === 2 && c.top > L.base + 10) return bx % 3 === 0 ? P.c2 : (up % 6 === 0 ? P.light : P.glass);
      return (bx % 2 === 1 && up % 4 >= 1 && up % 4 <= 2) ? wc : wall;
    }
    case 'paris': {
      if (e === 'chimney' && up >= top) return up === c.h - 1 ? P.brick2 : P.brick;
      if (up >= top - 3) { if (up === top - 3) return P.stone2; return (bx % 3 === 1 && up === top - 1) ? P.win : P.slate; }
      if (up === top - 4) return P.light;
      if (edge) return P.stone2; if (shade) return P.stone2;
      if (up % 5 === 0 && up > 0) return P.stone2;
      return (bx % 3 !== 0 && up % 5 >= 2 && up % 5 <= 3) ? wc : P.stone;
    }
    case 'london': case 'boston': {
      if (e === 'chimney' && up >= top) return up === c.h - 1 ? P.dark : P.brick2;
      var br = e === 'brick' || e === 'chimney', w1 = br ? P.brick : P.stone, w2 = br ? P.brick2 : P.stone2;
      if (up >= c.h - 1) return br ? P.stone : P.hi;
      if (edge) return br ? P.brick2 : P.light; if (shade) return w2;
      if (bx % 3 !== 0 && up % 5 >= 1 && up % 5 <= 3) return up % 5 === 1 ? P.white : wc;
      return w1;
    }
    case 'berlin': {
      var cols = [P.panel1, P.panel2, P.panel3], pw = cols[Math.floor(hsh(c.id * 3.3 + L.seed) * 3)];
      if (up >= c.h - 1) return P.light;
      if (bx < 2 || bx > CHI_LOT - 3) return bx === 0 ? P.sh : P.c2;
      if (up % 4 === 0) return P.c2; // panel joints between floors
      return (bx % 3 !== 0 && up % 4 >= 2) ? wc : pw;
    }
    case 'tokyo': {
      if (e === 'box' && up >= top) return up === c.h - 1 ? P.light : P.c2;
      if (up >= c.h - 1) return P.hi;
      if (e === 'sign' && up >= 3 && up < top - 3) { var sg = Math.floor(up / 7); return [P.sign1, P.sign2, P.sign3][(sg + c.id) % 3]; }
      if (edge) return P.light; if (shade) return P.sh;
      var tw = hsh(c.id * 5.3 + L.seed) > 0.5 ? P.c : P.c2;
      if (c.sty === 1) return up % 3 === 1 ? wc : tw;
      return (bx % 2 === 0 && up % 3 === 1) ? wc : tw;
    }
    case 'montreal': {
      if (e === 'copper' && up >= top) return up === c.h - 1 ? P.light : (bx % 2 ? P.copper : P.copper2);
      var br2 = e === 'brick', m1 = br2 ? P.brick : (c.sty === 2 ? P.glass : P.stone), m2 = br2 ? P.brick2 : (c.sty === 2 ? P.glass2 : P.stone2);
      if (up >= c.h - 1) return P.hi;
      if (edge) return P.light; if (shade) return m2;
      if (c.sty === 2) return (bx % 3 === 0 || up % 6 === 0) ? m2 : m1;
      return (bx % 3 !== 0 && up % 4 >= 1 && up % 4 <= 2) ? wc : m1;
    }
  }
  return P.c;
}
/* two-flats and greystones along a neighbourhood street */
function flatCol(L, x) {
  var xi = Math.floor(x), lot = Math.floor(xi / 19), bx = xi - lot * 19, kind = Math.floor(hsh(lot * 3.7 + L.seed) * 3), h = 23 + Math.floor(hsh(lot * 1.9 + L.seed) * 3) * 4;
  return { lot: lot, bx: bx, kind: kind, h: bx >= 17 ? 0 : h };
}
function flatColor(L, x, y) {
  var f = flatCol(L, x); if (!f.h) return null;
  var up = G - 1 - y, P = L, wall = f.kind === 0 ? P.grey : f.kind === 1 ? P.brick : P.yellow, wall2 = f.kind === 0 ? P.grey2 : f.kind === 1 ? P.brick2 : P.yellow2;
  if (up >= f.h) return null;
  if (up >= f.h - 2) return P.cornice;
  if (up === f.h - 3) return f.bx % 2 ? P.cornice : wall2;
  // two floors of windows over a raised basement; a bay on the left on greystones
  var floorUp = up - 4, fl = Math.floor(floorUp / 9), fr = floorUp - fl * 9;
  var inWin = floorUp >= 0 && fr >= 2 && fr <= 6 && ((f.bx >= 2 && f.bx <= 3) || (f.bx >= 5 && f.bx <= 6) || (f.bx >= 10 && f.bx <= 11) || (f.bx >= 13 && f.bx <= 14));
  if (inWin && up < f.h - 4) return fr === 6 ? P.cornice : (hsh(f.lot * 31 + fl * 7 + (f.bx > 8 ? 1 : 0)) < 0.4 ? P.lit : P.win);
  if (f.kind === 0 && f.bx >= 1 && f.bx <= 7 && floorUp >= 0 && up < f.h - 4 && (f.bx === 1 || f.bx === 7)) return wall2;
  // stoop and door
  if (up < 4 && f.bx >= 9 && f.bx <= 15 && up <= 15 - f.bx) return P.step;
  if (up >= 4 && up < 12 && f.bx >= 13 && f.bx <= 15 && floorUp < 9) return up === 11 ? P.cornice : P.door;
  if (up < 4 && f.bx < 8 && f.bx % 3 === 1 && up === 2) return P.win;
  if (f.bx === 0 || f.bx === 16) return wall2;
  return (f.kind === 1 && up % 2 === 0 && (f.bx + (up >> 1)) % 3 === 0) ? wall2 : wall;
}
/* ---------- world cities: skylines of landmarks in the Chicago style (original pixel silhouettes) ---------- */
/* a landmark's col() may return false for open sky inside its outline (arches, cables, gaps) */
function dd(lx, c) { return Math.abs(lx - c); }
function dome(lx, c, r, h) { var d = dd(lx, c); return d > r ? 0 : Math.round(Math.sqrt(1 - Math.pow(d / (r + 0.5), 2)) * h); }
var LM_SETS = {
  nyc: {
    empire: { w: 11, h: function (lx) { var d = dd(lx, 5); return d <= 1 ? 72 : d <= 2 ? 64 : d <= 3 ? 54 : d <= 4 ? 42 : 30; }, ant: { 5: 16 },
      col: function (lx, up, h, P) { if (up >= h - 1) return P.hi; if (up === 29 || up === 41 || up === 53 || up === 63) return P.light; return lx % 2 ? P.stone : P.stone2; } },
    chrysler: { w: 9, h: function (lx) { var d = dd(lx, 4); return d === 0 ? 70 : d === 1 ? 66 : d === 2 ? 61 : d === 3 ? 50 : 40; }, ant: { 4: 12 },
      col: function (lx, up, h, P) { if (up >= 54) { var d = dd(lx, 4); return (up - d * 3) % 4 === 0 ? P.dark : P.hi; } return lx % 2 ? P.c2 : P.light; }, antCol: 'hi' },
    onewtc: { w: 11, h: function (lx) { var d = dd(lx, 5); return d > 4 ? 26 : 78 - d * 3; }, ant: { 5: 18 },
      col: function (lx, up, h, P) { if (h < 30) return up % 4 === 1 ? P.glass2 : P.c2; return (lx + Math.floor(up / 7)) % 2 ? P.glass : P.glass2; } },
    park432: { w: 7, h: function (lx) { return lx >= 2 && lx <= 4 ? 76 : 0; },
      col: function (lx, up, h, P) { return up % 5 === 0 || lx === 3 ? P.light : P.dark; } },
    flatiron: { w: 11, h: function (lx) { return lx < 2 ? 0 : lx < 4 ? 26 : 32; },
      col: function (lx, up, h, P) { if (up >= h - 2) return P.stone2; return up % 3 === 1 && lx % 2 ? P.win : P.stone; } },
    liberty: { w: 9, h: function (lx) { return lx === 5 ? 44 : lx === 3 || lx === 4 ? 30 : lx >= 2 && lx <= 6 ? 16 : lx >= 1 && lx <= 7 ? 10 : 0; },
      col: function (lx, up, h, P) { if (up < 10) return P.stone2; if (lx === 5 && up >= 41) return P.gold; if (up >= 27 && lx <= 4 && up <= 29) return P.green; return lx === 5 && up > 30 && up < 41 ? P.green2 : P.green; } }
  },
  montreal: {
    pvm: { w: 15, h: function (lx) { var d = dd(lx, 7); return d <= 1 ? 58 : d <= 6 ? 54 : 0; },
      col: function (lx, up, h, P) { if (up >= h - 1) return P.hi; if (dd(lx, 7) === 2) return P.sh; return lx % 2 ? P.light : P.c2; } },
    gauche: { w: 11, h: function (lx) { var d = dd(lx, 5); return d > 4 ? 0 : 58 + (4 - d) * 2; },
      col: function (lx, up, h, P) { if (up >= 57) return up % 2 ? P.green : P.green2; return up % 4 === 0 ? P.light : (lx % 2 ? P.glass : P.glass2); } },
    stadium: { w: 20, h: function (lx) { return lx < 1 ? 0 : lx < 7 ? 12 + (lx % 2) : lx <= 15 ? 13 + (lx - 6) * 4 : lx <= 17 ? 50 - (lx - 16) * 3 : 0; },
      col: function (lx, up, h, P) { if (lx < 7) return up === h - 1 ? P.hi : (lx % 2 ? P.light : P.c2); if (lx > 15) return up > h - 3 ? P.c2 : (up > 40 ? P.light : false); if (up >= h - 2) return P.hi; return up > 30 && (lx + up) % 5 === 0 ? P.sh : P.light; } },
    mountroyal: { w: 22, h: function (lx) { var b = dome(lx, 11, 11, 20); return lx === 11 ? 34 : (lx === 9 || lx === 10 || lx === 12 || lx === 13) ? Math.max(b, 30) : b; },
      col: function (lx, up, h, P) { var b = dome(lx, 11, 11, 20); if (up < b) return up >= b - 1 ? P.green2 : P.green; if (lx === 11) return P.white; return (up === 28 || up === 29) ? P.white : false; } },
    habitat: { w: 18, h: function (lx) { return [0, 10, 16, 16, 22, 22, 28, 28, 22, 22, 28, 28, 34, 34, 22, 22, 12, 0][lx]; },
      col: function (lx, up, h, P) { if (up % 6 === 5) return P.sh; if (up % 6 >= 2 && up % 6 <= 3 && lx % 2) return P.win; return P.stone; } },
    biosphere: { w: 15, h: function (lx) { return dome(lx, 7, 7, 24); },
      col: function (lx, up, h, P) { return (lx + up) % 3 === 0 || (lx - up + 30) % 3 === 0 ? P.light : P.sh; } },
    oratory: { w: 13, h: function (lx) { var d = dd(lx, 6); return d <= 3 ? 24 + dome(lx, 6, 3, 12) : d <= 6 ? 24 : 0; }, ant: { 6: 5 },
      col: function (lx, up, h, P) { if (up >= 24) return up >= h - 1 ? P.hi : P.green; return up % 5 === 2 && lx % 2 ? P.sh : P.stone; } }
  },
  london: {
    bigben: { w: 7, h: function (lx) { var d = dd(lx, 3); return d <= 2 ? 56 + (2 - d) * 4 : 0; }, ant: { 3: 6 },
      col: function (lx, up, h, P) { if (up >= 54) return P.sh; if (up >= 42 && up <= 47 && dd(lx, 3) <= 1) return up === 44 && lx === 3 ? P.dark : P.hi; if (up === 41 || up === 48) return P.gold; return lx % 2 ? P.stone : P.stone2; }, antCol: 'gold' },
    shard: { w: 15, h: function (lx) { var d = dd(lx, 7); return Math.max(0, 84 - d * 11); }, ant: { 7: 4 },
      col: function (lx, up, h, P) { if (up >= h - 2) return P.hi; return lx < 7 ? (up % 6 === 0 ? P.light : P.glass) : (up % 6 === 0 ? P.light : P.glass2); } },
    gherkin: { w: 11, h: function (lx) { return dome(lx, 5, 5, 18) + (dd(lx, 5) <= 5 ? 36 : 0); },
      col: function (lx, up, h, P) { if (up >= h - 1) return P.dark; return (lx + Math.floor(up / 2)) % 4 < 2 ? P.glass2 : P.glass; } },
    stpauls: { w: 17, h: function (lx) { var d = dd(lx, 8); return d <= 4 ? 24 + dome(lx, 8, 4, 14) : d <= 8 ? (d === 7 ? 28 : 22) : 0; }, ant: { 8: 8 },
      col: function (lx, up, h, P) { if (up >= 24 && dd(lx, 8) <= 4) return up >= h - 1 ? P.hi : P.c2; if (up >= 18 && up <= 23 && lx % 2) return P.sh; return P.stone; }, antCol: 'gold' },
    towerbridge: { w: 22, h: function (lx) { return (lx >= 2 && lx <= 5) || (lx >= 16 && lx <= 19) ? (lx === 2 || lx === 5 || lx === 16 || lx === 19 ? 48 : 44) : lx >= 6 && lx <= 15 ? 40 : 0; },
      col: function (lx, up, h, P) {
        var tower = (lx >= 2 && lx <= 5) || (lx >= 16 && lx <= 19);
        if (tower) { if (up >= 40) return (lx === 2 || lx === 5 || lx === 16 || lx === 19) ? P.dark : P.c2; return up % 6 === 3 && (lx === 3 || lx === 18) ? P.dark : P.stone; }
        if (up >= 36) return up === 36 || up === 39 ? P.dark : P.blue || P.glass;
        if (up >= 4 && up <= 6) return P.blue || P.glass;
        return false;
      } }
  },
  paris: {
    eiffel: { w: 25, h: function (lx) { var d = dd(lx, 12); return d <= 1 ? 88 : Math.max(0, Math.round(80 * Math.pow(1 - d / 12.5, 2.2))); }, ant: { 12: 6 },
      col: function (lx, up, h, P) {
        var d = dd(lx, 12);
        if (up === 20 || up === 21 || up === 46 || up === 72) return P.light;
        if (up < 19 && d <= Math.round(8 - up * 0.35) && d >= 0 && up < 16 - Math.round(d * d * 0.15)) return false;
        if (up > 22 && up < 46 && d >= 1 && d <= Math.round(4 - (up - 22) * 0.1) && (lx + up) % 2) return false;
        return (lx + up) % 3 === 0 ? P.dark : P.c;
      } },
    montparnasse: { w: 9, h: function (lx) { return lx >= 1 && lx <= 7 ? 62 : 0; },
      col: function (lx, up, h, P) { if (up >= h - 2) return P.light; return lx % 2 ? P.dark : P.sh; } },
    sacrecoeur: { w: 19, h: function (lx) { var m = 24 + dome(lx, 9, 3, 12), s1 = 20 + dome(lx, 4, 2, 6), s2 = 20 + dome(lx, 14, 2, 6); if (lx === 17) return 40; if (lx === 16 || lx === 18) return 34; if (dd(lx, 9) <= 3) return m; if (dd(lx, 4) <= 2) return s1; if (dd(lx, 14) <= 2) return s2; return lx >= 1 ? 16 : 0; }, ant: { 9: 5, 17: 3 },
      col: function (lx, up, h, P) { if (up >= h - 1) return P.light; if (up > 16 && up % 4 === 1 && lx % 2) return P.stone2; return P.white; } },
    notredame: { w: 15, h: function (lx) { return (lx >= 1 && lx <= 4) || (lx >= 10 && lx <= 13) ? 40 : lx >= 5 && lx <= 9 ? 30 : 0; }, ant: { 7: 14 },
      col: function (lx, up, h, P) { var dx = lx - 7, dy = up - 22; if (dx * dx + dy * dy <= 5) return dx * dx + dy * dy <= 1 ? P.gold : P.win; if (up >= h - 2) return P.stone2; if ((lx === 2 || lx === 3 || lx === 11 || lx === 12) && up >= 28 && up <= 36) return P.sh; if (up < 10 && (lx === 2 || lx === 7 || lx === 12)) return P.sh; return P.stone; } },
    arc: { w: 13, h: function (lx) { return lx >= 1 && lx <= 11 ? 28 : 0; },
      col: function (lx, up, h, P) { var d = dd(lx, 6); if (up < 15 && d <= 2 && up < 13 + (d < 2 ? 2 : 0)) return false; if (up >= 24) return up === 24 ? P.stone2 : P.stone; if (up === 18 || up === 19) return P.stone2; return P.stone; } }
  },
  berlin: {
    tvtower: { w: 13, h: function (lx) { var d = dd(lx, 6); return d === 0 ? 74 : d <= 4 ? 52 + dome(lx, 6, 4, 6) : 0; }, ant: { 6: 16 },
      col: function (lx, up, h, P) {
        var d = dd(lx, 6), dy = up - 52, r2 = d * d + dy * dy;
        if (r2 <= 22) return dy === 0 && d <= 4 ? P.dark : (d <= 1 && dy > 0 ? P.hi : P.light);
        if (d === 0) return up >= 60 && up <= 62 ? P.dark : P.white;
        if (d === 1 && up < 12) return P.white;
        return false;
      }, antCol: 'red' },
    brandenburg: { w: 21, h: function (lx) { return lx === 10 ? 34 : (lx >= 8 && lx <= 12) ? 30 : lx >= 1 && lx <= 19 ? 24 : 0; },
      col: function (lx, up, h, P) { if (up >= 25) return P.green; if (up >= 16) return up === 16 || up === 20 ? P.stone2 : P.stone; if (lx % 3 === 1) return lx % 6 === 1 ? P.stone2 : P.stone; return false; } },
    reichstag: { w: 21, h: function (lx) { var d = dd(lx, 10); return d <= 4 ? 22 + dome(lx, 10, 4, 10) : (lx === 1 || lx === 19 || lx === 2 || lx === 18) ? 26 : lx >= 1 && lx <= 19 ? 20 : 0; },
      col: function (lx, up, h, P) { if (up >= 22 && dd(lx, 10) <= 4) return (lx + up) % 3 === 0 ? P.light : P.glass; if (up % 4 === 2 && lx % 2) return P.sh; return P.stone; } },
    kollhoff: { w: 9, h: function (lx) { return lx >= 1 && lx <= 7 ? (lx === 7 ? 46 : 54) : 0; },
      col: function (lx, up, h, P) { if (up >= h - 1) return P.light; return up % 3 === 1 && lx % 2 ? P.win : P.brick; } },
    oberbaum: { w: 24, h: function (lx) { return (lx >= 3 && lx <= 5) || (lx >= 18 && lx <= 20) ? (lx === 4 || lx === 19 ? 40 : 34) : lx >= 1 && lx <= 22 ? 16 : 0; },
      col: function (lx, up, h, P) {
        var tower = (lx >= 3 && lx <= 5) || (lx >= 18 && lx <= 20);
        if (tower) { if (up >= 30) return lx === 4 || lx === 19 ? P.green2 : P.green; return up % 6 === 2 && (lx === 4 || lx === 19) ? P.win : P.brick; }
        if (up >= 12 && up <= 14) return P.yellow || P.gold;
        if (up >= 10) return P.brick;
        var u = md(lx, 4); if (up < 8 && u >= 1 && u <= 2 && up < 6 + (u === 1 ? 1 : 1)) return false;
        return P.brick;
      } }
  },
  tokyo: {
    tokyotower: { w: 17, h: function (lx) { var d = dd(lx, 8); return Math.max(0, Math.round(80 * Math.pow(1 - d / 8.5, 1.7))); }, ant: { 8: 10 },
      col: function (lx, up, h, P) { var d = dd(lx, 8); if (up >= 30 && up <= 33) return P.white; if (up >= 54 && up <= 56) return P.white; if (up < 12 && d <= 3 && up < 10 - d) return false; if ((lx + up) % 4 === 0) return P.dark; return Math.floor(up / 7) % 2 ? P.white : P.red; }, antCol: 'red' },
    skytree: { w: 11, h: function (lx) { var d = dd(lx, 5); return d === 0 ? 92 : d === 1 ? 84 : d === 2 ? (lx < 5 ? 66 : 66) : d === 3 ? 30 : d === 4 ? 14 : 0; }, ant: { 5: 8 },
      col: function (lx, up, h, P) { var d = dd(lx, 5); if ((up >= 60 && up <= 66 && d <= 2) || (up >= 82 && up <= 84 && d <= 1)) return up % 2 ? P.light : P.glass2; return (lx + up) % 3 === 0 ? P.light : P.white; } },
    cocoon: { w: 11, h: function (lx) { return dd(lx, 5) <= 4 ? 38 + dome(lx, 5, 4, 20) : 0; },
      col: function (lx, up, h, P) { if ((lx * 3 + up) % 9 === 0 || (up - lx * 2 + 40) % 11 === 0) return P.white; return lx < 5 ? P.glass : P.glass2; } },
    tocho: { w: 17, h: function (lx) { return (lx >= 1 && lx <= 6) || (lx >= 10 && lx <= 15) ? (lx === 3 || lx === 4 || lx === 12 || lx === 13 ? 66 : 62) : lx >= 7 && lx <= 9 ? 42 : 0; },
      col: function (lx, up, h, P) { if (up >= h - 1) return P.hi; if (up % 4 === 0) return P.c2; return lx % 2 ? P.stone : P.stone2; } },
    pagoda: { w: 13, h: function (lx) { var d = dd(lx, 6), best = 0; for (var i = 0; i < 5; i++) { var w = 6 - i * 0.9; if (d <= w) best = 8 + i * 7; } return best; }, ant: { 6: 9 },
      col: function (lx, up, h, P) { var tier = Math.floor((up - 1) / 7), r = (up - 1) - tier * 7; if (up < 1) return P.dark; if (r >= 5) return P.dark; if (r === 4) return P.c2; return dd(lx, 6) <= 4 - tier * 0.8 ? P.red : P.dark; }, antCol: 'gold' }
  },
  boston: {
    pru: { w: 11, h: function (lx) { return lx >= 1 && lx <= 9 ? 62 : 0; }, ant: { 5: 18, 3: 6 },
      col: function (lx, up, h, P) { if (up >= h - 3) return P.light; return up % 3 === 0 || lx % 2 === 0 ? P.c2 : P.light; } },
    clarendon: { w: 9, h: function (lx) { return lx >= 1 && lx <= 7 ? 70 : 0; },
      col: function (lx, up, h, P) { if (lx === 4) return P.glass2; if (up % 9 === 0) return P.light; return lx < 4 ? P.glass : P.light; } },
    statehouse: { w: 17, h: function (lx) { var d = dd(lx, 8); return d <= 3 ? 18 + dome(lx, 8, 3, 9) : lx >= 1 && lx <= 15 ? 16 : 0; }, ant: { 8: 5 },
      col: function (lx, up, h, P) { if (up >= 18 && dd(lx, 8) <= 3) return up >= h - 1 ? P.hi : P.gold; if (up < 12 && up > 2 && lx % 2 && dd(lx, 8) <= 4) return P.white; return up % 3 === 1 && lx % 3 === 0 ? P.white : P.brick; }, antCol: 'gold' },
    oldnorth: { w: 7, h: function (lx) { var d = dd(lx, 3); return d === 0 ? 50 : d === 1 ? 38 : d === 2 ? 30 : 0; },
      col: function (lx, up, h, P) { if (up >= 30) return up % 4 === 0 ? P.c2 : P.white; return up % 5 === 2 && lx === 3 ? P.sh : P.brick; } },
    customhouse: { w: 9, h: function (lx) { var d = dd(lx, 4); return d <= 2 ? 50 + (2 - d) * 3 : d === 3 ? 20 : 0; }, ant: { 4: 3 },
      col: function (lx, up, h, P) { if (up >= 49) return P.green; if (up >= 42 && up <= 46 && dd(lx, 4) <= 1) return up === 44 && lx === 4 ? P.dark : P.hi; return up % 4 === 1 && lx % 2 ? P.sh : P.stone; } },
    zakim: { w: 24, h: function (lx) { var d = Math.min(dd(lx, 6), dd(lx, 17)); return d === 0 ? 46 : 40 - d * 4 > 8 ? 46 - d * 4 : 8; },
      col: function (lx, up, h, P) {
        var d = Math.min(dd(lx, 6), dd(lx, 17));
        if (d === 0) return up >= 42 ? P.hi : P.white;
        if (up >= 6 && up <= 8) return up === 8 ? P.light : P.sh;
        if (up > 8 && up >= h - 1) return P.light;
        return false;
      } }
  }
};

/* ---------- rows of houses for each city's neighbourhood streets ---------- */
/* L.style: plex (Montréal, outdoor stairs), haussmann (Paris), terrace (London), brownstone (New York, Boston), altbau (Berlin), machiya (Tokyo) */
var ROW_W = { plex: 18, haussmann: 24, terrace: 16, brownstone: 17, altbau: 22, machiya: 15 };
function rowCol(L, x) {
  var xi = Math.floor(x), lw = ROW_W[L.style] || 18, lot = Math.floor(xi / lw), bx = xi - lot * lw, v = hsh(lot * 3.7 + L.seed);
  var base = L.style === 'haussmann' ? 40 : L.style === 'altbau' ? 34 : L.style === 'plex' ? 26 : L.style === 'machiya' ? 18 : 28;
  var h = base + Math.floor(hsh(lot * 1.9 + L.seed) * 2) * (L.style === 'haussmann' ? 0 : 4);
  if (bx >= lw - 1 && L.style !== 'terrace' && L.style !== 'haussmann' && L.style !== 'brownstone') h = 0;
  return { lot: lot, bx: bx, lw: lw, v: v, h: h, k: Math.floor(v * (L.walls ? L.walls.length : 1)) };
}
function rowTop(L, x) {
  var r = rowCol(L, x);
  if (L.style === 'haussmann') { var m = r.bx; return G - r.h - (m >= 3 && m <= r.lw - 4 ? 6 : (m >= 1 && m <= r.lw - 2 ? 3 : 0)) - ((m === 6 || m === r.lw - 7) ? 4 : 0); }
  if (L.style === 'terrace' && (r.bx === 2 || r.bx === 3)) return G - r.h - 5;
  if (L.style === 'machiya') return G - r.h - Math.max(0, 5 - Math.abs(r.bx - 7));
  return G - r.h;
}
function rowColor(L, x, y) {
  var r = rowCol(L, x), up = G - 1 - y, bx = r.bx, lw = r.lw, wall = L.walls[r.k], wall2 = L.walls2[r.k];
  if (r.h === 0 && up >= 0 && L.style !== 'haussmann') return null;
  switch (L.style) {
    case 'plex': {
      if (up >= r.h) return null;
      if (up >= r.h - 2) return L.cornice;
      // three floors; the top two reached by an outdoor staircase on the right
      var fl = Math.floor(up / 8), fr = up - fl * 8;
      var stairX = lw - 6, sx = bx - stairX;
      if (sx >= 0 && sx < 5 && up < 16 && up >= 0) { var line = 15 - sx * 3; if (Math.abs(up - line) <= 0 || Math.abs(up - (line - 1)) <= 0 || (up === 8 && sx <= 1) || (sx === 4 && up < 3)) return L.iron; }
      if (fr === 7) return L.iron;
      var inW = fr >= 2 && fr <= 5 && ((bx >= 2 && bx <= 4) || (bx >= 7 && bx <= 9));
      if (inW) return fr === 2 ? L.sill : (hsh(r.lot * 13 + fl * 7 + (bx > 5 ? 1 : 0)) < 0.35 ? L.lit : L.win);
      if (fr >= 1 && fr <= 6 && bx >= 11 && bx <= 12 && fl < 3) return L.door;
      return bx === 0 ? wall2 : wall;
    }
    case 'haussmann': {
      var top = r.h;
      if (up >= top) {
        // slate mansard with dormers and chimneys
        var m = bx; if (up > top + 9) return null;
        if ((m === 6 || m === lw - 7) && up < top + 10) return L.chimney;
        if (m >= 3 && m <= lw - 4 && up < top + 6) { if ((m - 3) % 5 === 1 && up >= top + 1 && up <= top + 3) return up === top + 3 ? L.cornice : L.win; return up === top + 5 ? L.cornice : L.slate; }
        if (m >= 1 && m <= lw - 2 && up < top + 3) return L.slate;
        return null;
      }
      if (bx === 0) return wall2;
      var fl2 = Math.floor(up / 7), fr2 = up - fl2 * 7;
      if (fl2 === 0) return (bx >= 9 && bx <= 13 && up < 6) ? L.door : (up === 6 ? wall2 : (bx % 6 === 3 && up >= 1 && up <= 4 ? L.win : wall));
      if (fr2 === 0 && (fl2 === 2 || fl2 === 5)) return L.iron; // balconies
      if (fr2 >= 2 && fr2 <= 5 && bx % 4 >= 1 && bx % 4 <= 2) return fr2 === 2 && (fl2 === 2 || fl2 === 5) ? L.iron : (hsh(r.lot * 11 + fl2 * 5 + Math.floor(bx / 4)) < 0.3 ? L.lit : L.win);
      if (up === top - 1) return L.cornice;
      return wall;
    }
    case 'terrace': {
      if (bx === 2 || bx === 3) { if (up >= r.h) return up >= r.h + 4 ? L.cornice : L.brick2; }
      if (up >= r.h) return null;
      if (up >= r.h - 1) return L.cornice;
      if (up < 11) { // white stucco ground floor with a black door and railings
        if (bx >= 10 && bx <= 12 && up >= 1 && up < 8) return up === 7 ? L.cornice : L.door;
        if (bx >= 3 && bx <= 6 && up >= 3 && up <= 8) return hsh(r.lot * 7) < 0.3 ? L.lit : L.win;
        if (up === 0 || (up < 3 && bx % 2 === 0)) return L.iron;
        return L.stucco;
      }
      var fr3 = (up - 11) % 9;
      if (fr3 >= 2 && fr3 <= 6 && ((bx >= 3 && bx <= 5) || (bx >= 9 && bx <= 11))) return fr3 === 2 ? L.stucco : L.win;
      if (bx === lw - 1) return wall2;
      return (up % 3 === 0 && (bx + up) % 4 === 0) ? wall2 : wall;
    }
    case 'brownstone': {
      if (up >= r.h) return null;
      if (up >= r.h - 2) return L.cornice;
      if (bx === lw - 1) return wall2;
      // stoop up to a raised parlour floor
      if (up < 7 && bx >= 10 && bx <= 15 && up <= 16 - bx) return L.step;
      if (up < 7 && bx >= 10 && bx <= 15) return bx === 15 ? L.iron : wall2;
      if (up >= 7 && up < 15 && bx >= 12 && bx <= 14) return up === 14 ? L.cornice : L.door;
      // a rounded bay on the left on half the houses
      var bay = r.v > 0.5 && bx >= 1 && bx <= 7;
      var fr4 = (up - 7) % 9;
      if (up >= 7 && fr4 >= 2 && fr4 <= 6 && ((bx >= 2 && bx <= 3) || (bx >= 5 && bx <= 6) || (!bay && bx >= 9 && bx <= 10))) return fr4 === 6 ? L.cornice : (hsh(r.lot * 31 + up) < 0.25 ? L.lit : L.win);
      if (bay && (bx === 1 || bx === 7)) return wall2;
      return wall;
    }
    case 'altbau': {
      if (up >= r.h) return null;
      if (up >= r.h - 2) return L.cornice;
      if (bx === 0) return wall2;
      var fl5 = Math.floor(up / 8), fr5 = up - fl5 * 8;
      if (fl5 === 0) return (bx >= 8 && bx <= 11 && up < 7) ? (up === 6 ? L.cornice : L.door) : (up === 7 ? wall2 : wall);
      if (fr5 >= 2 && fr5 <= 6 && bx % 5 >= 2 && bx % 5 <= 3) return fr5 === 6 ? L.cornice : (hsh(r.lot * 17 + fl5 * 3 + Math.floor(bx / 5)) < 0.25 ? L.lit : L.win);
      if (fr5 === 0) return wall2;
      return wall;
    }
    case 'machiya': {
      var rf = G - rowTop(L, x) - 1;
      if (up > rf) return null;
      if (up >= r.h) return up >= rf - 0 ? L.cornice : L.slate;
      if (up === r.h - 1) return L.slate;
      if (up >= 8 && up <= 10) return L.slate;
      if (up < 8) { if (bx >= 2 && bx <= 12) return bx % 2 ? L.door : (r.v < 0.4 ? L.lit : L.win); return wall; }
      return bx % 2 ? wall2 : wall;
    }
  }
  return wall;
}

/* ---------- a long painted wall: Berlin's riverside murals ---------- */
var MURAL_COLS = ['#e03a3a', '#f8c838', '#3a8ae8', '#58c858', '#e868c8', '#ffffff', '#f08a30', '#20b0b0'].map(hx);
function muralColor(L, x, y) {
  var up = G - 1 - y, xi = Math.floor(x); if (up >= L.base) return null;
  if (up === L.base - 1) return L.cap;
  var cell = Math.floor(xi / 30), cx = xi - cell * 30, seed = hsh(cell * 5.1 + L.seed);
  var bg = MURAL_COLS[Math.floor(seed * MURAL_COLS.length)], fg = MURAL_COLS[Math.floor(hsh(cell * 2.3) * MURAL_COLS.length)];
  var shape = Math.floor(hsh(cell * 9.7) * 3), d;
  if (shape === 0) { d = (cx - 15) * (cx - 15) / 64 + (up - 6) * (up - 6) / 16; if (d < 1) return d < 0.4 ? L.ink : fg; }
  else if (shape === 1) { if (Math.abs((cx + up * 2) % 12 - 6) < 2) return fg; }
  else { if (cx > 6 && cx < 24 && up > 2 && up < 10 && (cx - up) % 6 < 3) return fg; if (cx === 6 || cx === 24) return L.ink; }
  if (cx === 0) return L.cap;
  return bg;
}
/* ---------- Neon: a rain-soaked megacity ---------- */
/* made-up 3x5 glyphs for the signs: a pattern of strokes from a hash, never real writing */
function glyphOn(seed, gx, gy) {
  var g = Math.floor(hsh(seed * 3.17) * 4096);
  if (gy === 0 || gy === 4) return ((g >> gx) & 1) || gx === 1;
  if (gy === 2) return ((g >> (3 + gx)) & 1) || gx === 1;
  return gx === 1 ? ((g >> (6 + gy)) & 1) : ((g >> (9 + gx + gy)) & 1);
}
function megaCol(L, x) {
  var xi = Math.floor(x);
  if (!L._mc || L._mcn > 6000) { L._mc = {}; L._mcn = 0; }
  var hit = L._mc[xi]; if (hit) return hit;
  var lot = Math.floor(xi / 16), lx = xi - lot * 16;
  var isPag = function (q) { return hsh(q * 5.17 + L.seed * 0.31) < L.pagoda; }, pagOk = L.pagoda && isPag(lot);
  // pagodas stand well apart, never two side by side
  if (pagOk) for (var q = lot - 1; q >= lot - 5; q--) if (isPag(q)) { pagOk = false; break; }
  if (pagOk) {
    // a five-storey pagoda: each tier a little narrower, flared eaves, a spire on top
    var d = Math.abs(lx - 7.5), tiers = 0, pb = Math.round(L.base * 0.3);
    for (var k = 0; k < 5; k++) if (d <= 7.5 - k * 1.1) tiers = k + 1;
    var ph = tiers ? pb + tiers * 7 : 0, pr = { id: lot * 2, pagoda: true, lx: lx, d: d, tiers: tiers, base: pb, h: ph, top: ph, ant: d < 1 ? 9 : 0 };
    L._mc[xi] = pr; L._mcn++; return pr;
  }
  var a = 4 + Math.floor(hsh(lot * 2.3 + L.seed) * 6), seg = lx < a ? 0 : 1, s0 = seg ? a : 0, s1 = seg ? 16 : a;
  var id = lot * 2 + seg, bx = lx - s0, bw = s1 - s0, h = L.base + Math.floor(Math.pow(hsh(id * 1.7 + L.seed), 0.7) * L.amp);
  var r = { id: id, bx: bx, bw: bw, h: bx === bw - 1 ? Math.round(h * 0.55) : h, top: h, ant: 0 };
  if (hsh(id * 4.1) > 0.55 && bx === Math.floor(bw / 2)) r.ant = 3 + Math.floor(hsh(id) * 7);
  r.sign = bw >= 5 && hsh(id * 6.7 + L.seed) > 0.8; r.board = bw >= 6 && hsh(id * 8.3 + L.seed) > 0.9;
  r.neon = Math.floor(hsh(id * 9.9) * 3);
  L._mc[xi] = r; L._mcn++; return r;
}
function megaTop(L, x) { var c = megaCol(L, x); return G - c.h - c.ant; }
function megaColor(L, x, y, t) {
  var c = megaCol(L, x), P = L.pal, up = G - 1 - y, bodyTop = G - c.h, N = [P.n1, P.n2, P.n3][c.neon];
  if (c.pagoda) {
    if (y < bodyTop) { if (!c.ant || y < bodyTop - c.ant) return null; return y === bodyTop - c.ant ? P.blink : (md(y, 3) ? P.dark : P.sh); }
    if (up < c.base) return P.dark;
    var tu = (up - c.base) % 7, tk = Math.floor((up - c.base) / 7), wall = 7.5 - tk * 1.1 - 1.2;
    if (tu >= 5) return tu === 5 ? P.blink : P.dark; // eave and its neon trim
    if (c.d > wall) return null;
    if (tu === 2 && md(Math.floor(c.lx), 2) === 0 && c.d < wall - 1) return hsh(c.id + tk * 3 + c.lx) < 0.6 ? P.win2 : P.sh;
    return c.d > wall - 1 ? P.sh : P.c2;
  }
  if (y < bodyTop) { if (!c.ant || y < bodyTop - c.ant) return null; return y === bodyTop - c.ant ? (md(Math.floor(t * 2 + c.id), 2) ? P.blink : P.dark) : P.dark; }
  if (c.bx === c.bw - 1) return P.dark;
  if (up === c.h - 1) return P.hi;
  if (c.bx === 0) return P.sh;
  // a giant animated billboard near the top
  if (c.board && up < c.h - 4 && up >= c.h - 18 && c.bx >= 1 && c.bx <= c.bw - 2) {
    if (up === c.h - 5 || up === c.h - 18 || c.bx === 1 || c.bx === c.bw - 2) return P.n2;
    var ph = md(Math.floor(t * 0.5 + c.id), 3), band = md(Math.floor((up + t * 10) / 3), 3);
    if (ph === 0) return band === 0 ? P.n1 : band === 1 ? P.n3 : P.board;
    if (ph === 1) return glyphOn(c.id * 7 + Math.floor((c.bx - 2) / 4) + Math.floor((up - c.h + 17) / 6) * 5, (c.bx - 2) % 4, (up - c.h + 17) % 6) && (c.bx - 2) % 4 < 3 && (up - c.h + 17) % 6 < 5 ? P.n1 : P.board;
    return md(c.bx + up + Math.floor(t * 6), 5) === 0 ? P.n3 : P.board;
  }
  // a vertical sign of glyphs down one side
  if (c.sign && c.bx >= 1 && c.bx <= 5 && up < c.h * 0.75 && up > c.h * 0.25) {
    var on = md(Math.floor(t * 3 + c.id * 1.3), 9) !== 0;
    if (c.bx === 1 || c.bx === 5) return on ? N : P.sh;
    var gy = Math.floor(up - c.h * 0.25), cell = Math.floor(gy / 6), row = gy % 6;
    if (row === 5) return P.board;
    return on && glyphOn(c.id * 13 + cell, c.bx - 2, row) ? P.hi : P.board;
  }
  // windows
  if (c.bx % 2 === 1 && up % 3 === 1 && up < c.h - 2) { var w = hsh(c.id * 11 + up * 3 + c.bx); return w < (P.lit || 0.35) ? (w < P.lit * 0.2 ? P.win2 : P.win) : P.sh; }
  return hsh(c.id * 5.3) > 0.5 ? P.c : P.c2;
}
/* poles and hanging signs right along the street */
function signCol(L, x) {
  var xi = Math.floor(x), lot = Math.floor(xi / 21), bx = xi - lot * 21, s = hsh(lot * 3.3 + L.seed);
  var hs = 6 + Math.floor(hsh(lot * 1.9) * 10), hh = 14 + Math.floor(hsh(lot * 2.9) * 10);
  return { lot: lot, bx: bx, kind: s < 0.22 ? 'tall' : s < 0.36 ? 'wide' : 'none', hs: hs, hh: hh, col: Math.floor(hsh(lot * 7.7) * 3) };
}
function signTop(L, x) {
  var s = signCol(L, x);
  if (s.kind === 'tall') return s.bx === 2 || (s.bx >= 3 && s.bx <= 8) ? G - (s.hs + s.hh + 1) : G;
  if (s.kind === 'wide') return s.bx === 2 || s.bx === 15 ? G - 30 : (s.bx >= 1 && s.bx <= 16 ? G - 30 : G);
  return G;
}
function signColor(L, x, y, t) {
  var s = signCol(L, x), up = G - 1 - y, P = L, N = [P.n1, P.n2, P.n3][s.col], on = md(Math.floor(t * 4 + s.lot * 2.1), 11) !== 0;
  if (s.kind === 'tall') {
    if (s.bx === 2 && up < s.hs + s.hh) return P.pole;
    if (s.bx >= 3 && s.bx <= 8 && up >= s.hs && up <= s.hs + s.hh) {
      if (s.bx === 3 || s.bx === 8 || up === s.hs || up === s.hs + s.hh) return on ? N : P.frame;
      var gy = up - s.hs - 1, cell = Math.floor(gy / 6), row = gy % 6;
      if (row === 5 || s.bx === 7) return P.frame;
      return on && glyphOn(s.lot * 17 + cell, s.bx - 4, 4 - row) ? P.hi : P.frame;
    }
    return null;
  }
  if (s.kind === 'wide') {
    if ((s.bx === 2 || s.bx === 15) && up < 24) return P.pole;
    if (s.bx >= 1 && s.bx <= 16 && up >= 23 && up <= 29) {
      if (s.bx === 1 || s.bx === 16 || up === 23 || up === 29) return on ? N : P.frame;
      var gx = s.bx - 2, c4 = Math.floor(gx / 4);
      return on && gx % 4 < 3 && glyphOn(s.lot * 5 + c4, gx % 4, 28 - up) ? P.hi : P.frame;
    }
    return null;
  }
  return null;
}
/* an elevated skyway with streams of head and tail lights */
function md(v, n) { return ((v % n) + n) % n; }
function skywayColor(L, coord, y, top, t) {
  var dy = y - top, u = Math.floor(coord), m = md(u, 48);
  if (dy < 0) return null;
  if (dy === 0) return L.hi;
  if (dy === 1) return (md(u + Math.floor(t * 50), 11) < 2) ? L.tail : L.c;
  if (dy === 2) return (md(u - Math.floor(t * 70), 13) < 2) ? L.head : L.c;
  if (dy === 3) return L.c;
  if (dy === 4) return L.glow;
  if (m < 3 && y < G) return m === 0 ? L.hi : L.sh;
  return null;
}

/* ---------- themes ---------- */
var CHI_DAY = { c: '#7c7c7c', c2: '#bcbcbc', dark: '#000000', light: '#bcbcbc', hi: '#fcfcfc', sh: '#545454', win: '#a4e4fc', lit: 0.5, glass: '#3cbcfc', glass2: '#0078f8', stone: '#fce0a8', stone2: '#e4c890', white: '#fcfcfc', gold: '#f8b800', green: '#005800', green2: '#004058', brick: '#881400' };
var T_CHICAGO = {
  key: 'chicago', name: 'Chicago coach chase', mode: 'nes', pickMode: 'dither', chaser: 'coach', dest: 'finish', outline: '#000000',
  rider: { jersey: '#3cbcfc', jersey2: '#fcfcfc', accent: '#f83800', shorts: '#000000', skin: '#fca044', skin2: '#e45c10', helmet: '#f83800', helmet2: '#a81000', frame: '#f8b800', frame2: '#ac7c00', tire: '#000000', rim: '#bcbcbc', shoe: '#fcfcfc' },
  grid: null,
  link: {
    name: 'Chicago River bridge', sky: ['#0078f8', '#3cbcfc', '#a4e4fc'], horizon: 78,
    clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', y: 24, h: 6, w: 22, gap: 88, density: 0.5, spread: 14, seed: 12 },
    far: { shape: 'chisky', base: 30, amp: 34, seed: 29, lmRate: 0.36, lms: ['marina', 'trump', 'wrigley', 'tribune', 'willis', 'wacker'], pal: CHI_DAY },
    mid: { shape: 'water', base: 26, c: '#008888', sh: '#004058', hi: '#00e8d8', refl: '#58f898' },
    ground: { edge: '#000000', band: 1, tex: 'grate', c: '#7c7c7c', hi: '#bcbcbc', sh: '#545454', line: '#f8b800', lineAt: 10 },
    boats: true,
    rail: { c: '#881400', hi: '#e45c10', sh: '#503000' },
    decor: [], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
  },
  scenes: {
    warm: [{
      name: 'Lakefront trail', sky: ['#0078f8', '#3cbcfc', '#a4e4fc', '#a4e4fc'], horizon: 86,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', mid: '#fcfcfc', y: 26, h: 7, w: 22, gap: 76, density: 0.6, spread: 18, seed: 2 },
      far: { shape: 'chisky', base: 12, amp: 26, seed: 1, lms: ['willis', 'hancock', 'aon', 'trump', 'stregis', 'crain', 'wacker', 'carbide'], pal: CHI_DAY },
      mid: { shape: 'water', base: 9, c: '#0078f8', sh: '#0058f8', hi: '#a4e4fc', refl: '#3cbcfc' },
      ground: { edge: '#007800', band: 3, bandTex: 'grass', bandC: '#00a800', band2: '#58d854', tex: 'path', c: '#bcbcbc', hi: '#fcfcfc', sh: '#7c7c7c', line: '#f8b800', lineAt: 9 },
      decor: ['tree', 'lamp', 'bench', 'tree', 'jogger', 'bikedock', 'chiflag'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }],
    hard: [{
      name: 'Under the L', sky: ['#0058f8', '#3cbcfc', '#a4e4fc'], horizon: 70, train: true,
      far: { shape: 'chisky', base: 26, amp: 30, seed: 4, lms: ['willis', 'wacker', 'carbide', 'merch', 'crain', 'tribune'], pal: { c: '#a81000', c2: '#7c7c7c', dark: '#000000', light: '#bcbcbc', hi: '#fcfcfc', sh: '#000000', win: '#f8d878', lit: 0.45, glass: '#0078f8', glass2: '#0058f8', stone: '#fce0a8', stone2: '#e4c890', white: '#fcfcfc', gold: '#f8b800', green: '#005800', green2: '#004058', brick: '#881400' } },
      mid: { shape: 'ltrack', base: 34, c: '#545454', hi: '#7c7c7c', sh: '#000000' },
      ground: { edge: '#000000', band: 3, bandTex: 'curb', bandC: '#bcbcbc', band2: '#fcfcfc', tex: 'asphalt', c: '#545454', hi: '#7c7c7c', sh: '#000000', line: '#f8b800', lineAt: 11 },
      decor: ['hydrant', 'lamp', 'newsbox', 'lstop', 'lamp', 'hotdog'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }, {
      name: 'Riverwalk', sky: ['#0078f8', '#3cbcfc', '#a4e4fc'], horizon: 74,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', y: 22, h: 6, w: 20, gap: 90, density: 0.5, spread: 12, seed: 5 },
      far: { shape: 'chisky', base: 18, amp: 28, seed: 7, lmRate: 0.42, lms: ['marina', 'trump', 'wrigley', 'tribune', 'carbide', 'stregis', 'willis'], pal: CHI_DAY },
      mid: { shape: 'bridge', base: 16, c: '#a81000', hi: '#f87858', sh: '#881400', water: '#007800', water2: '#00a800' },
      ground: { edge: '#881400', band: 2, bandTex: 'rail', band2: '#000000', tex: 'brick', c: '#e45c10', hi: '#fca044', mortar: '#881400' },
      decor: ['lamp', 'planter', 'bench', 'lamp', 'chiflag'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#ac7c00' }
    }, {
      name: 'Wicker Park two-flats', sky: ['#0078f8', '#3cbcfc', '#a4e4fc'], horizon: 80,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', y: 20, h: 6, w: 24, gap: 84, density: 0.55, spread: 14, seed: 8 },
      far: { shape: 'chisky', base: 8, amp: 18, seed: 13, lmRate: 0.3, lmScale: 0.75, lms: ['willis', 'hancock', 'trump', 'stregis'], pal: { c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc' } },
      mid: { shape: 'twoflats', seed: 3, grey: '#bcbcbc', grey2: '#7c7c7c', brick: '#a81000', brick2: '#881400', yellow: '#f8d878', yellow2: '#ac7c00', cornice: '#545454', win: '#0058f8', lit: '#a4e4fc', step: '#bcbcbc', door: '#503000' },
      ground: { edge: '#000000', band: 3, bandTex: 'curb', bandC: '#bcbcbc', band2: '#fcfcfc', tex: 'asphalt', c: '#545454', hi: '#7c7c7c', sh: '#000000', line: '#fcfcfc', lineAt: 12 },
      decor: ['tree', 'hydrant', 'lstop', 'tree', 'newsbox', 'hotdog'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }, {
      name: 'Magnificent Mile', sky: ['#0058f8', '#0078f8', '#3cbcfc', '#a4e4fc'], horizon: 76,
      far: { shape: 'chisky', base: 22, amp: 30, seed: 19, lmRate: 0.45, lms: ['hancock', 'tribune', 'wrigley', 'trump', 'carbide'], pal: CHI_DAY },
      mid: { shape: 'none' },
      ground: { edge: '#000000', band: 3, bandTex: 'curb', bandC: '#bcbcbc', band2: '#fcfcfc', tex: 'asphalt', c: '#7c7c7c', hi: '#bcbcbc', sh: '#545454', line: '#f8b800', lineAt: 10 },
      decor: ['planter', 'lamp', 'watertower', 'flowerbed', 'chiflag', 'lamp'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }],
    easy: [{
      name: 'Navy Pier', sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#bcbcbc', y: 34, h: 8, w: 26, gap: 70, density: 0.65, spread: 16, seed: 3 },
      far: { shape: 'chisky', base: 6, amp: 12, seed: 9, lmRate: 0.3, lmScale: 0.6, lms: ['hancock', 'aon', 'stregis', 'trump', 'willis'], pal: { c: '#a4e4fc', c2: '#a4e4fc', dark: '#3cbcfc', light: '#fcfcfc', hi: '#fcfcfc', sh: '#3cbcfc', win: '#fcfcfc', lit: 0.3, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#fcfcfc', stone2: '#a4e4fc', white: '#fcfcfc', gold: '#fcfcfc', green: '#3cbcfc', green2: '#3cbcfc', brick: '#3cbcfc' } },
      mid: { shape: 'water', base: 16, c: '#0078f8', sh: '#0058f8', hi: '#fcfcfc', refl: '#3cbcfc' },
      ground: { edge: '#503000', band: 3, bandTex: 'rail', band2: '#fcfcfc', tex: 'planks', c: '#ac7c00', hi: '#f8b800', sh: '#503000' },
      decor: ['flags', 'lamp', 'wheel', 'bench', 'flags', 'hotdog'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }, {
      name: 'Millennium Park', sky: ['#0078f8', '#3cbcfc', '#a4e4fc'], horizon: 88,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', y: 22, h: 7, w: 24, gap: 80, density: 0.6, spread: 16, seed: 11 },
      far: { shape: 'chisky', base: 16, amp: 28, seed: 23, lmRate: 0.4, lms: ['aon', 'carbide', 'crain', 'stregis', 'wacker', 'willis'], pal: CHI_DAY },
      mid: { shape: 'treeline', base: 8, c: '#007800', hi: '#00a800', sh: '#005800' },
      ground: { edge: '#005800', band: 3, bandTex: 'grass', bandC: '#007800', band2: '#58d854', tex: 'path', c: '#fce0a8', hi: '#fcfcfc', sh: '#ac7c00', line: '#fce0a8', lineAt: -1 },
      decor: ['bean', 'tree', 'lamp', 'flowerbed', 'bikedock', 'tree'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }],
    cool: [{
      name: 'Grant Park dusk', sky: ['#881400', '#e45c10', '#fca044', '#f8d878'], horizon: 96,
      sun: { x: 196, y: 80, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: { shape: 'chisky', base: 16, amp: 28, seed: 11, lmRate: 0.4, lms: ['willis', 'aon', 'crain', 'wacker', 'carbide', 'trump'], pal: { c: '#6844fc', c2: '#4428bc', dark: '#000000', light: '#9878f8', hi: '#d8b8f8', sh: '#000000', win: '#f8d878', lit: 0.6, glass: '#6844fc', glass2: '#4428bc', stone: '#9878f8', stone2: '#6844fc', white: '#d8b8f8', gold: '#f8b800', green: '#000000', green2: '#4428bc', brick: '#4428bc' } },
      mid: { shape: 'treeline', base: 8, c: '#007800', hi: '#00a800', sh: '#005800' },
      ground: { edge: '#005800', band: 3, bandTex: 'grass', bandC: '#007800', band2: '#00a800', tex: 'path', c: '#fce0a8', hi: '#fcfcfc', sh: '#e45c10', line: '#fce0a8', lineAt: -1 },
      decor: ['tree', 'lamp', 'flowerbed', 'tree', 'chiflag'], dp: { leaf: '#007800', leafHi: '#00a800', leafSh: '#005800', trunk: '#503000', metal: '#000000', wood: '#881400' }
    }]
  }
};

var T_STORM = {
  key: 'storm', name: 'Storm Valley', mode: 'snes', pickMode: 'lerp', chaser: 'storm', dest: 'hut', outline: '#1a1020',
  rider: { jersey: '#e8384a', jersey2: '#ffffff', accent: '#ffd23f', shorts: '#26263a', skin: '#f4c08a', skin2: '#c88a5a', helmet: '#ffffff', helmet2: '#a8b0c8', frame: '#2a6fdb', frame2: '#1a3f8a', tire: '#1a1a22', rim: '#c8ccd8', shoe: '#ffffff' },
  scenes: {
    warm: [{
      name: 'Farm road at dawn', sky: ['#4a5bb5', '#7a6cc0', '#d0909e', '#f4b894', '#fbe0b0'], horizon: 88,
      sun: { x: 54, y: 80, r: 9, c: '#fff6d0', c2: '#ffdc8a' },
      clouds: { c: '#f8c8b4', hi: '#fff0e4', sh: '#b98aa8', mid: '#e4aab0', y: 32, h: 7, w: 28, gap: 72, density: 0.55, spread: 18, seed: 1 },
      far: { shape: 'mountains', base: 14, amp: 28, seed: 0.3, c: '#7d86c4', hi: '#b4b8e8', sh: '#5e64a6', snow: '#f4f0ff', snowSh: '#c8c4f0' },
      mid: { shape: 'hills', base: 6, amp: 12, seed: 1.2, c: '#6aa84f', hi: '#a4d470', sh: '#4f8a3a', shDepth: 3 },
      ground: { edge: '#3f7a33', band: 4, bandTex: 'grass', bandC: '#5ea84a', band2: '#8cc85a', tex: 'path', c: '#c8a070', hi: '#ecd0a0', sh: '#a07c54', lineAt: -1 },
      decor: ['farmhouse', 'fence', 'tree', 'wheat', 'tree', 'fence'], dp: { leaf: '#3f8a3a', leafHi: '#78c050', leafSh: '#2a5a2a', trunk: '#7a4a28', metal: '#4a4a5a', wood: '#a0683a' }
    }],
    hard: [{
      name: 'Storm front', sky: ['#1c2030', '#2a3044', '#3c455e', '#56607a'], horizon: 92, rain: true,
      clouds: { c: '#3a4256', hi: '#5c6682', sh: '#20263a', mid: '#2c3448', y: 28, h: 13, w: 44, gap: 46, density: 0.95, spread: 14, seed: 4 },
      far: { shape: 'mountains', base: 22, amp: 32, seed: 1.7, c: '#2f3848', hi: '#4c5872', sh: '#222a38', snow: '#8a94aa', snowSh: '#6a7488' },
      mid: { shape: 'pines', base: 5, amp: 20, seed: 2, c: '#1f3a2c', hi: '#2f5a40', sh: '#142a1e', shDepth: 6 },
      ground: { edge: '#1c3622', band: 4, bandTex: 'grass', bandC: '#2c5434', band2: '#3c6a44', tex: 'path', c: '#6a5a48', hi: '#8a7a64', sh: '#483c30', lineAt: -1 },
      decor: ['pine', 'rock', 'deadtree', 'pine', 'puddle'], dp: { leaf: '#1f4a30', leafHi: '#2f6a40', leafSh: '#122a1c', trunk: '#3a2a1e', metal: '#3a3a44', wood: '#4a3a2a' }
    }, {
      name: 'The gorge', sky: ['#221c38', '#3e3054', '#6a4c62', '#94706c'], horizon: 90, rain: true,
      clouds: { c: '#4a3c5c', hi: '#6c5a7c', sh: '#2a2238', mid: '#3a304c', y: 26, h: 11, w: 40, gap: 50, density: 0.9, spread: 12, seed: 6 },
      far: { shape: 'cliffs', base: 30, amp: 34, seed: 3, c: '#8a5040', hi: '#c07858', sh: '#5a3028', shDepth: 10 },
      mid: { shape: 'pines', base: 4, amp: 16, seed: 5, c: '#2a3a2c', hi: '#3c5440', sh: '#1a2a1e', shDepth: 5 },
      ground: { edge: '#3a2a22', band: 3, bandTex: 'curb', bandC: '#6a5a50', band2: '#8a7a6a', tex: 'path', c: '#7a6050', hi: '#9a8068', sh: '#54403a', lineAt: -1 },
      decor: ['boulder', 'deadtree', 'rock', 'pine'], dp: { leaf: '#2a4a34', leafHi: '#3c6a46', leafSh: '#1a2e22', trunk: '#3a2a1e', metal: '#3a3a44', wood: '#4a3a2a' }
    }],
    easy: [{
      name: 'Meadow after the rain', sky: ['#3a84dc', '#58a4ee', '#86c4f6', '#c0e2fb'], horizon: 90, rainbow: true,
      clouds: { c: '#ffffff', hi: '#ffffff', sh: '#bccce8', mid: '#e4eefc', y: 36, h: 9, w: 30, gap: 84, density: 0.6, spread: 14, seed: 7 },
      far: { shape: 'hills', base: 12, amp: 16, seed: 0.5, c: '#8cc07a', hi: '#bce4a4', sh: '#6aa060', shDepth: 4 },
      mid: { shape: 'treeline', base: 5, seed: 3, c: '#3f8a3a', hi: '#66b44c', sh: '#2c6a2c', shDepth: 3 },
      ground: { edge: '#3f8a33', band: 4, bandTex: 'grass', bandC: '#6cbc4e', band2: '#9ad864', tex: 'path', c: '#d8b480', hi: '#f4dcac', sh: '#b8946a', lineAt: -1 },
      decor: ['flowers', 'tree', 'flowers', 'bush', 'windmill', 'flowers'], dp: { leaf: '#3f9a3a', leafHi: '#80cc58', leafSh: '#2a6a2a', trunk: '#7a4a28', metal: '#4a4a5a', wood: '#a0683a' }
    }],
    cool: [{
      name: 'Golden pass', sky: ['#3a2a5c', '#7c4478', '#d27060', '#f4b060', '#fcdc9c'], horizon: 94,
      sun: { x: 186, y: 86, r: 14, c: '#fff2b8', c2: '#ffc860' },
      clouds: { c: '#e08a78', hi: '#ffd0a0', sh: '#8a4a6a', mid: '#c0707a', y: 30, h: 5, w: 34, gap: 80, density: 0.5, spread: 20, seed: 9 },
      far: { shape: 'mountains', base: 22, amp: 32, seed: 2.6, c: '#5a3a6c', hi: '#9a6a92', sh: '#40285a', snow: '#f8c8a8', snowSh: '#d0948e' },
      mid: { shape: 'pines', base: 5, amp: 16, seed: 4, c: '#2a2244', hi: '#4a3a5c', sh: '#1c1830', shDepth: 5 },
      ground: { edge: '#4a3a2a', band: 4, bandTex: 'grass', bandC: '#6a7a3a', band2: '#8a9a4a', tex: 'path', c: '#c89a68', hi: '#e8c08a', sh: '#9a7050', lineAt: -1 },
      decor: ['pine', 'tree', 'rock', 'pine'], dp: { leaf: '#2c4a3a', leafHi: '#4a6a44', leafSh: '#1c2e28', trunk: '#4a2a1e', metal: '#3a3a44', wood: '#6a4a2a' }
    }]
  }
};

var NEON_PAL = function (c, c2, hi, win, n1, n2, n3, lit) { return { c: c, c2: c2, dark: '#05020a', hi: hi, sh: '#0a0514', win: win, win2: '#ffe600', lit: (lit || 0.3) * 0.4, n1: n1, n2: n2, n3: n3, board: '#0a0418', blink: '#ff2b4a' }; };
var NEON_SIGNS = function (n1, n2, n3) { return { shape: 'signrow', seed: 1, pole: '#1a0a2a', frame: '#0a0418', hi: '#fff4ff', n1: n1, n2: n2, n3: n3 }; };
var T_NEON = {
  key: 'neon', name: 'Neon city', mode: 'smooth', pickMode: 'lerp', chaser: 'hovercar', dest: 'arcade', outline: '#22e6ff', glow: true, sunGlow: true,
  rider: { jersey: '#ff2bd6', jersey2: '#22e6ff', accent: '#ffe600', shorts: '#140028', skin: '#e8a888', skin2: '#a86a6a', helmet: '#22e6ff', helmet2: '#0a7a9a', frame: '#ff7a1a', frame2: '#a84a00', tire: '#0a0014', rim: '#ffffff', shoe: '#ffffff' },
  link: {
    name: 'Torii passage', sky: ['#05010a', '#12041e', '#2a0a2e', '#4a1030'], horizon: 98, lanterns: true,
    far: { shape: 'megacity', base: 22, amp: 40, seed: 21, pagoda: 0.22, pal: NEON_PAL('#140a1e', '#100818', '#2e1a3a', '#ffd27a', '#ff2b4a', '#ff8a3c', '#ffffff', 0.18) },
    mid: { shape: 'none' },
    ground: { edge: '#ff2b4a', band: 1, tex: 'wet', c: '#0c0408', sh: '#050204', hi: '#2a1018', r1: '#ff2b4a', r2: '#ff8a3c', r3: '#fff3c0', line: '#ff2b4a', lineAt: 10 },
    decor: ['torii'], sparse: 0.75, dp: { leaf: '#0d0220', leafHi: '#ff2b4a', trunk: '#0d0220', metal: '#2a1050' }
  },
  scenes: {
    warm: [{
      name: 'Yokocho lanes', sky: ['#07020f', '#160830', '#2e0c48', '#561654', '#8a2266'], horizon: 98, lanterns: true,
      far: { shape: 'megacity', base: 28, amp: 52, seed: 2, pagoda: 0.1, pal: NEON_PAL('#1a0f33', '#140a28', '#3a2a6a', '#22e6ff', '#ff2b4a', '#22e6ff', '#ffe600') },
      mid: NEON_SIGNS('#ff2b4a', '#22e6ff', '#ffe600'),
      ground: { edge: '#ff3fd2', band: 1, tex: 'wet', c: '#0c0616', sh: '#05020a', hi: '#3a2a5a', r1: '#ff2b4a', r2: '#22e6ff', r3: '#ffe600', line: '#22e6ff', lineAt: 10 },
      decor: ['yatai', 'vent', 'vending', 'yatai', 'vsign', 'stall'], sparse: 0.6, dp: { leaf: '#0d0220', leafHi: '#ff3fd2', trunk: '#0d0220', metal: '#2a1050' }
    }],
    hard: [{
      name: 'Rain alley', sky: ['#020208', '#080a1c', '#101a32', '#18283e'], horizon: 96, rain: true, rainN: 32, speed: true,
      far: { shape: 'megacity', base: 40, amp: 56, seed: 5, pal: NEON_PAL('#0e1426', '#0a0e1c', '#24345a', '#22e6ff', '#22e6ff', '#ff3fd2', '#7cff4a', 0.18) },
      mid: NEON_SIGNS('#22e6ff', '#ff3fd2', '#ff2b4a'),
      ground: { edge: '#22e6ff', band: 1, tex: 'wet', c: '#060a14', sh: '#02040a', hi: '#2a3a5a', r1: '#22e6ff', r2: '#ff3fd2', r3: '#ff2b4a', line: '#ff3fd2', lineAt: 10 },
      decor: ['vent', 'vsign', 'vending', 'yatai', 'vsign'], sparse: 0.6, dp: { leaf: '#05010f', leafHi: '#22e6ff', trunk: '#05010f', metal: '#1a2040' }
    }, {
      name: 'Maglev skyway', sky: ['#0c0006', '#260010', '#4e0a20', '#7a1a2a'], horizon: 96, traffic: true, speed: true, maglev: true,
      far: { shape: 'megacity', base: 34, amp: 48, seed: 8, pagoda: 0.08, pal: NEON_PAL('#2a0a18', '#1e0612', '#5a1a30', '#ff8a3c', '#ff2b4a', '#ff8a3c', '#ffe600', 0.35) },
      mid: { shape: 'skyway', base: 42, c: '#1a0a14', hi: '#ff2b4a', sh: '#0a0408', tail: '#ff2b4a', head: '#fff3c0', glow: '#ff8a3c' },
      ground: { edge: '#ff2b4a', band: 1, tex: 'wet', c: '#12060a', sh: '#060204', hi: '#3a1a24', r1: '#ff2b4a', r2: '#ff8a3c', r3: '#fff3c0', line: '#ffe600', lineAt: 10 },
      decor: ['lightpole', 'barrier', 'vsign', 'drone'], sparse: 0.6, dp: { leaf: '#14000c', leafHi: '#ff2b4a', trunk: '#14000c', metal: '#3a0020' }
    }, {
      name: 'Data highway', sky: ['#05010f', '#120530', '#2a0a50', '#5a1070'], horizon: 98, grid: '#b14cff', holo: true, speed: true,
      far: { shape: 'megacity', base: 22, amp: 46, seed: 14, pal: NEON_PAL('#140a30', '#0e0624', '#3a1a6a', '#b14cff', '#b14cff', '#22e6ff', '#ff3fd2') },
      mid: { shape: 'none' },
      ground: { edge: '#b14cff', band: 1, tex: 'neon', c: '#0a0418', sh: '#24084a' },
      decor: ['lightpole', 'drone', 'barrier', 'torii'], sparse: 0.6, dp: { leaf: '#05010f', leafHi: '#b14cff', trunk: '#05010f', metal: '#1a0a40' }
    }],
    easy: [{
      name: 'Harbor holograms', sky: ['#020818', '#06203a', '#0c3e66', '#167a96'], horizon: 100, holo: true,
      far: { shape: 'megacity', base: 18, amp: 36, seed: 12, pagoda: 0.08, pal: NEON_PAL('#06203a', '#041a30', '#0c3e66', '#9ff8ff', '#22e6ff', '#ff3fd2', '#9ff8ff', 0.25) },
      mid: { shape: 'bridge', base: 26, c: '#0a3a5a', hi: '#22e6ff', sh: '#062a40', water: '#04182e', water2: '#06243f' },
      ground: { edge: '#22e6ff', band: 1, tex: 'wet', c: '#030c18', sh: '#01060c', hi: '#0c3e66', r1: '#22e6ff', r2: '#ff3fd2', r3: '#9ff8ff', line: '#9ff8ff', lineAt: 11 },
      decor: ['vsign', 'vending', 'drone', 'yatai'], sparse: 0.6, dp: { leaf: '#020818', leafHi: '#22e6ff', trunk: '#020818', metal: '#0a3a5a' }
    }, {
      name: 'Shrine rooftop', sky: ['#0a0418', '#1e0a3a', '#3e1258', '#6e1e6a'], horizon: 98, sakura: true, lanterns: true,
      far: { shape: 'megacity', base: 14, amp: 30, seed: 17, pagoda: 0.3, pal: NEON_PAL('#1e0f3a', '#160a2c', '#4a2a7a', '#ffe600', '#ff2b4a', '#ff3fd2', '#22e6ff', 0.4) },
      mid: NEON_SIGNS('#ff2b4a', '#ff3fd2', '#ffe600'),
      ground: { edge: '#ff2b4a', band: 1, tex: 'wet', c: '#100a1c', sh: '#06040c', hi: '#3a2a4a', r1: '#ff2b4a', r2: '#ff3fd2', r3: '#ffb0d8', line: '#ff3fd2', lineAt: 10 },
      decor: ['torii', 'vending', 'yatai', 'torii', 'vent'], sparse: 0.6, dp: { leaf: '#0d0220', leafHi: '#ffe600', trunk: '#0d0220', metal: '#2a1050' }
    }],
    cool: [{
      name: 'Sakura dawn', sky: ['#1a0f2e', '#3e1a44', '#86364a', '#d8683c', '#ffb86a'], horizon: 100, sakura: true,
      sun: { x: 176, y: 90, r: 18, c: '#ffe0a0', c2: '#ff8a3c' },
      far: { shape: 'megacity', base: 24, amp: 44, seed: 15, pagoda: 0.22, pal: NEON_PAL('#3a1630', '#2c1026', '#6a2a44', '#ffd27a', '#ff9a3c', '#ff3fd2', '#22e6ff', 0.2) },
      mid: { shape: 'none' },
      ground: { edge: '#ff9a3c', band: 1, tex: 'wet', c: '#1a0a12', sh: '#0a0408', hi: '#4a2030', r1: '#ff9a3c', r2: '#ff3fd2', r3: '#ffb0d8', line: '#ffd27a', lineAt: 10 },
      decor: ['torii', 'vending', 'vent', 'yatai'], sparse: 0.6, dp: { leaf: '#2a0a1c', leafHi: '#ff9a3c', trunk: '#2a0a1c', metal: '#4a1430' }
    }]
  }
};

/* turn every '#rrggbb' in a theme into [r,g,b] once */
function prep(o, path) {
  if (typeof o === 'string') return o[0] === '#' && path !== 'outline' && path !== 'rider' ? hx(o) : o;
  if (Array.isArray(o)) return o.map(function (v) { return prep(v, path); });
  if (o && typeof o === 'object') { var r = {}; for (var k in o) r[k] = (k === 'rider' || k === 'outline' || k === 'coachOutfit') ? o[k] : prep(o[k], k); return r; }
  return o;
}
var THEMES = [T_CHICAGO, T_STORM, T_NEON].map(function (t) { var p = prep(t, ''); p.picker = new Picker(p.pickMode); return p; });
/* ---------- world cities, built like Chicago: same coach, dressed for each city ---------- */
function cpal(o) { var r = {}, k; for (k in CHI_DAY) r[k] = CHI_DAY[k]; r.red = '#d82800'; r.blue = '#0058f8'; r.yellow = '#f8d878';
  var city = { brick: '#a84420', brick2: '#6a2810', stone: '#e4c890', stone2: '#c8a870', slate: '#4a5a7a', tank: '#8a5a30', tank2: '#503018', panel1: '#e8d8a8', panel2: '#c8d8e0', panel3: '#e8b8a0', sign1: '#f83800', sign2: '#f8d878', sign3: '#fcfcfc', copper: '#58b898', copper2: '#3a8a6a' };
  for (k in city) r[k] = city[k]; for (k in (o || {})) r[k] = o[k]; return r; }
var W_DUSK = cpal({ flat: true, c: '#6844fc', c2: '#4428bc', dark: '#000000', light: '#9878f8', hi: '#d8b8f8', sh: '#000000', win: '#f8d878', lit: 0.6, glass: '#6844fc', glass2: '#4428bc', stone: '#9878f8', stone2: '#6844fc', white: '#d8b8f8', gold: '#f8b800', green: '#000000', green2: '#4428bc', brick: '#4428bc', red: '#f83800', blue: '#4428bc', yellow: '#f8d878' });
var W_HAZE = cpal({ flat: true, c: '#a4e4fc', c2: '#a4e4fc', dark: '#3cbcfc', light: '#fcfcfc', hi: '#fcfcfc', sh: '#3cbcfc', win: '#fcfcfc', lit: 0.3, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#fcfcfc', stone2: '#a4e4fc', white: '#fcfcfc', gold: '#fcfcfc', green: '#3cbcfc', green2: '#3cbcfc', brick: '#3cbcfc', red: '#3cbcfc', blue: '#3cbcfc', yellow: '#fcfcfc' });
var W_SKY = ['#0078f8', '#3cbcfc', '#a4e4fc'], W_SKY4 = ['#0058f8', '#0078f8', '#3cbcfc', '#a4e4fc'], W_DUSKSKY = ['#881400', '#e45c10', '#fca044', '#f8d878'];
var W_DP = { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' };
var W_DPDUSK = { leaf: '#007800', leafHi: '#00a800', leafSh: '#005800', trunk: '#503000', metal: '#000000', wood: '#881400' };
function wcl(seed, y, dens, grey) { return { c: '#fcfcfc', hi: '#fcfcfc', sh: grey ? '#bcbcbc' : '#a4e4fc', y: y || 24, h: 6, w: 22, gap: 84, density: dens || 0.55, spread: 14, seed: seed }; }
function wsky(city, base, amp, seed, lms, pal, rate, scale) { var o = { shape: 'chisky', city: city, fill: city, base: base, amp: amp, seed: seed, lmRate: rate || 0.4, lms: lms, pal: pal || cpal() }; if (scale) o.lmScale = scale; return o; }
var WG = {
  asph: function (line, at) { return { edge: '#000000', band: 3, bandTex: 'curb', bandC: '#bcbcbc', band2: '#fcfcfc', tex: 'asphalt', c: '#545454', hi: '#7c7c7c', sh: '#000000', line: line || '#f8b800', lineAt: at || 11 }; },
  path: function () { return { edge: '#007800', band: 3, bandTex: 'grass', bandC: '#00a800', band2: '#58d854', tex: 'path', c: '#bcbcbc', hi: '#fcfcfc', sh: '#7c7c7c', line: '#f8b800', lineAt: 9 }; },
  park: function (sh) { return { edge: '#005800', band: 3, bandTex: 'grass', bandC: '#007800', band2: '#58d854', tex: 'path', c: '#fce0a8', hi: '#fcfcfc', sh: sh || '#ac7c00', line: '#fce0a8', lineAt: -1 }; },
  cobble: function (c, hi, sh) { return { edge: '#000000', band: 2, bandTex: 'curb', bandC: '#bcbcbc', band2: '#fcfcfc', tex: 'cobble', c: c || '#7c7c7c', hi: hi || '#bcbcbc', sh: sh || '#545454' }; },
  brick: function () { return { edge: '#881400', band: 2, bandTex: 'rail', band2: '#000000', tex: 'brick', c: '#e45c10', hi: '#fca044', mortar: '#881400' }; },
  planks: function () { return { edge: '#503000', band: 3, bandTex: 'rail', band2: '#fcfcfc', tex: 'planks', c: '#ac7c00', hi: '#f8b800', sh: '#503000' }; },
  grate: function (line) { return { edge: '#000000', band: 1, tex: 'grate', c: '#7c7c7c', hi: '#bcbcbc', sh: '#545454', line: line || '#f8b800', lineAt: 10 }; }
};
var WM = {
  water: function (base, c, sh, hi, refl) { return { shape: 'water', base: base, c: c || '#0078f8', sh: sh || '#0058f8', hi: hi || '#a4e4fc', refl: refl || '#3cbcfc' }; },
  trees: function (base) { return { shape: 'treeline', base: base || 8, c: '#007800', hi: '#00a800', sh: '#005800' }; },
  rows: function (style, seed, o) { var r = { shape: 'rows', style: style, seed: seed, cornice: '#545454', iron: '#000000', sill: '#bcbcbc', win: '#0058f8', lit: '#f8d878', door: '#503000', slate: '#3a4a6a', chimney: '#881400', stucco: '#fcfcfc', brick2: '#881400', step: '#bcbcbc' }; for (var k in o) r[k] = o[k]; return r; }
};
function wtheme(key, name, link, scenes, outfit, rider) {
  return { key: key, name: name, mode: 'nes', pickMode: 'dither', chaser: 'coach', dest: 'finish', outline: '#000000', rider: rider || T_CHICAGO.rider, grid: null, link: link, scenes: scenes, coachOutfit: outfit };
}
function wsc(name, o) { o.name = name; if (!o.sky) o.sky = W_SKY; if (!o.dp) o.dp = W_DP; return o; }

/* ---------- New York ---------- */
var T_NYC = wtheme('nyc', 'New York', wsc('Brooklyn Bridge', {
    horizon: 78, clouds: wcl(31, 24, 0.5),
    far: wsky('nyc', 30, 34, 41, ['empire', 'chrysler', 'onewtc', 'park432', 'flatiron'], null, 0.4),
    mid: WM.water(26, '#005888', '#003858', '#a4e4fc', '#3cbcfc'), ground: WG.planks(), boats: true,
    rail: { c: '#7c6c54', hi: '#a89878', sh: '#503000' }, decor: []
  }), {
    warm: [wsc('Hudson River Greenway', { horizon: 86, clouds: wcl(32, 26, 0.6),
      far: wsky('nyc', 14, 28, 42, ['onewtc', 'park432', 'empire', 'chrysler'], null, 0.42), mid: WM.water(10), ground: WG.path(),
      decor: ['tree', 'lamp', 'bench', 'tree', 'jogger', 'nycart'] })],
    hard: [wsc('Midtown avenues', { sky: W_SKY4, horizon: 72,
        far: wsky('nyc', 28, 34, 43, ['empire', 'chrysler', 'park432', 'onewtc'], null, 0.48), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['taxi', 'hydrant', 'subway', 'newsbox', 'lamp', 'nycart'] }),
      wsc('Brooklyn brownstones', { horizon: 80, clouds: wcl(33, 20, 0.5),
        far: wsky('nyc', 8, 18, 44, ['empire', 'onewtc', 'chrysler'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#a4e4fc', stone2: '#3cbcfc' }), 0.3, 0.75),
        mid: WM.rows('brownstone', 5, { walls: ['#a84420', '#7c4020', '#a85a30'], walls2: ['#6a2810', '#503010', '#6a3818'], cornice: '#3a2010', step: '#a85a30', iron: '#000000' }),
        ground: WG.asph('#fcfcfc', 12), decor: ['tree', 'hydrant', 'taxi', 'tree', 'subway'] }),
      wsc('Flatiron & Broadway', { horizon: 76, clouds: wcl(34, 22, 0.45),
        far: wsky('nyc', 22, 30, 45, ['flatiron', 'empire', 'chrysler', 'park432'], null, 0.5), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['taxi', 'planter', 'lamp', 'nycart', 'hydrant'] })],
    easy: [wsc('Central Park loop', { horizon: 88, clouds: wcl(35, 22, 0.6),
        far: wsky('nyc', 18, 30, 46, ['park432', 'empire', 'chrysler', 'onewtc'], null, 0.4), mid: WM.trees(), ground: WG.park(),
        decor: ['tree', 'bench', 'lamp', 'flowerbed', 'tree', 'nycart'] }),
      wsc('Battery Park harbor', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92, clouds: wcl(36, 34, 0.65, true),
        far: wsky('nyc', 6, 14, 47, ['liberty', 'onewtc', 'empire'], W_HAZE, 0.34, 0.7), mid: WM.water(16, '#0078f8', '#0058f8', '#fcfcfc', '#3cbcfc'), ground: WG.planks(),
        decor: ['flags', 'lamp', 'bench', 'nycart'] })],
    cool: [wsc('Manhattan dusk', { sky: W_DUSKSKY, horizon: 96, sun: { x: 190, y: 82, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('nyc', 18, 30, 48, ['empire', 'chrysler', 'onewtc', 'park432'], W_DUSK, 0.45), mid: WM.trees(), ground: WG.park('#e45c10'),
      decor: ['tree', 'lamp', 'bench', 'tree'], dp: W_DPDUSK })]
  },
  { top: '#fcfcfc', top2: '#bcbcc8', pants: '#1a2a5a', pants2: '#0a1438', pin: '#1a2a5a', trackStripe: '#fcfcfc', zip: null, tags: false,
    look: 'ballcap', cap: '#1a2a5a', cap2: '#0a1438', capMark: '#fcfcfc', prop: 'megaphone', shoe: '#fcfcfc' });

/* ---------- Montréal ---------- */
var MTL_LEAF = { leaf: '#d82800', leafHi: '#f87858', leafSh: '#881400', trunk: '#503000', metal: '#000000', wood: '#881400' };
var T_MTL = wtheme('montreal', 'Montréal', wsc('Jacques-Cartier Bridge', {
    horizon: 78, clouds: wcl(51, 24, 0.5),
    far: wsky('montreal', 26, 30, 61, ['pvm', 'gauche', 'mountroyal', 'stadium'], null, 0.38),
    mid: WM.water(26, '#006888', '#004058', '#a4e4fc', '#3cbcfc'), ground: WG.grate(), boats: true,
    rail: { c: '#1a6a3a', hi: '#58a878', sh: '#0a3a1a' }, decor: []
  }), {
    warm: [wsc('Lachine Canal', { horizon: 86, clouds: wcl(52, 26, 0.6),
      far: wsky('montreal', 12, 26, 62, ['pvm', 'gauche', 'mountroyal', 'habitat'], null, 0.42), mid: WM.water(9, '#0078f8', '#0058f8', '#a4e4fc', '#3cbcfc'), ground: WG.path(),
      decor: ['tree', 'bench', 'bikedock', 'lamp', 'jogger', 'cone'] })],
    hard: [wsc('Plateau plexes', { horizon: 82, clouds: wcl(53, 20, 0.5),
        far: wsky('montreal', 8, 20, 63, ['mountroyal', 'pvm', 'oratory'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', green: '#3cbcfc', green2: '#0078f8', white: '#fcfcfc' }), 0.34, 0.8),
        mid: WM.rows('plex', 7, { walls: ['#a84420', '#c86838', '#7c5038', '#a8a898'], walls2: ['#6a2810', '#883818', '#503020', '#6a6a60'], cornice: '#3a3a3a', iron: '#000000', door: '#1a6a3a' }),
        ground: WG.asph('#fcfcfc', 12), decor: ['tree', 'cone', 'arret', 'tree', 'metromtl', 'hydrant'] }),
      wsc('Downtown, rue Sainte-Catherine', { sky: W_SKY4, horizon: 74,
        far: wsky('montreal', 24, 32, 64, ['pvm', 'gauche', 'oratory', 'mountroyal'], null, 0.46), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['metromtl', 'cone', 'lamp', 'newsbox', 'bikedock', 'arret'] }),
      wsc('Old Port', { horizon: 84, clouds: wcl(54, 22, 0.55),
        far: wsky('montreal', 10, 22, 65, ['habitat', 'biosphere', 'stadium'], null, 0.42), mid: WM.water(12), ground: WG.cobble('#a89878', '#d8c8a0', '#7c6c54'),
        decor: ['lamp', 'bench', 'flags', 'lamp', 'cone'] })],
    easy: [wsc('Mount Royal park', { horizon: 88, clouds: wcl(55, 22, 0.6),
        far: wsky('montreal', 16, 26, 66, ['mountroyal', 'oratory', 'pvm'], null, 0.42), mid: WM.trees(), ground: WG.park(),
        decor: ['tree', 'bench', 'flowerbed', 'tree', 'lamp'] }),
      wsc('Parc Jean-Drapeau', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92, clouds: wcl(56, 34, 0.65, true),
        far: wsky('montreal', 6, 14, 67, ['biosphere', 'stadium', 'habitat'], W_HAZE, 0.36, 0.7), mid: WM.water(16, '#0078f8', '#0058f8', '#fcfcfc', '#3cbcfc'), ground: WG.path(),
        decor: ['tree', 'flags', 'bench', 'tree'] })],
    cool: [wsc('Autumn dusk on the mountain', { sky: W_DUSKSKY, horizon: 96, sun: { x: 192, y: 80, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('montreal', 16, 28, 68, ['stadium', 'pvm', 'mountroyal', 'gauche'], W_DUSK, 0.45), mid: { shape: 'treeline', base: 8, c: '#a81000', hi: '#d82800', sh: '#881400' }, ground: WG.park('#e45c10'),
      decor: ['tree', 'lamp', 'tree', 'bench'], dp: MTL_LEAF })]
  },
  { top: '#c01020', top2: '#800810', pants: '#1a2a5a', pants2: '#0a1438', hockey: '#1a3a8a', hockey2: '#fcfcfc', trackStripe: '#fcfcfc', zip: null, tags: false,
    look: 'toque', cap: '#c01020', cap2: '#fcfcfc', pom: '#1a3a8a', prop: 'stopwatch', shoe: '#101010' });

/* ---------- London ---------- */
var LDN_SKY = ['#0078f8', '#3cbcfc', '#bcbcbc'];
var T_LDN = wtheme('london', 'London', wsc('Tower Bridge', {
    sky: LDN_SKY, horizon: 78, clouds: wcl(71, 24, 0.7, true),
    far: wsky('london', 26, 30, 81, ['towerbridge', 'shard', 'gherkin', 'stpauls'], null, 0.4),
    mid: WM.water(26, '#386858', '#204038', '#a4e4fc', '#58a898'), ground: WG.grate('#fcfcfc'), boats: true,
    rail: { c: '#3cbcfc', hi: '#a4e4fc', sh: '#0058f8' }, decor: []
  }), {
    warm: [wsc('Thames path', { sky: LDN_SKY, horizon: 86, clouds: wcl(72, 26, 0.7, true),
      far: wsky('london', 14, 28, 82, ['bigben', 'stpauls', 'shard', 'gherkin'], null, 0.42), mid: WM.water(9, '#386858', '#204038', '#a4e4fc', '#58a898'), ground: WG.path(),
      decor: ['lamp', 'bench', 'tree', 'eye', 'jogger', 'postbox'] })],
    hard: [wsc('Kensington terraces', { sky: LDN_SKY, horizon: 80, clouds: wcl(73, 20, 0.65, true),
        far: wsky('london', 8, 18, 83, ['shard', 'bigben', 'gherkin'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#a4e4fc', stone2: '#3cbcfc', gold: '#fcfcfc', brick: '#3cbcfc' }), 0.3, 0.75),
        mid: WM.rows('terrace', 9, { walls: ['#c8a070', '#a87850', '#e4c890'], walls2: ['#a87850', '#7c5030', '#c8a070'], cornice: '#fcfcfc', stucco: '#fcfcfc', door: '#101010', brick2: '#a85a30', iron: '#000000' }),
        ground: WG.asph('#fcfcfc', 12), decor: ['postbox', 'tree', 'phonebox', 'lamp', 'blackcab', 'tree'] }),
      wsc('The City', { sky: W_SKY4, horizon: 72,
        far: wsky('london', 28, 34, 84, ['gherkin', 'shard', 'stpauls'], null, 0.5), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['redbus', 'blackcab', 'lamp', 'phonebox', 'newsbox', 'postbox'] }),
      wsc('Westminster', { sky: LDN_SKY, horizon: 76, clouds: wcl(74, 22, 0.6, true),
        far: wsky('london', 22, 30, 85, ['bigben', 'stpauls', 'shard'], null, 0.48), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['redbus', 'phonebox', 'lamp', 'planter', 'blackcab'] })],
    easy: [wsc('Hyde Park', { sky: LDN_SKY, horizon: 88, clouds: wcl(75, 22, 0.7, true),
        far: wsky('london', 14, 24, 86, ['shard', 'bigben', 'gherkin'], null, 0.38), mid: WM.trees(), ground: WG.park(),
        decor: ['tree', 'bench', 'flowerbed', 'lamp', 'tree'] }),
      wsc('South Bank', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92, clouds: wcl(76, 34, 0.7, true),
        far: wsky('london', 6, 14, 87, ['bigben', 'stpauls', 'shard'], W_HAZE, 0.34, 0.7), mid: WM.water(16, '#386858', '#204038', '#fcfcfc', '#58a898'), ground: WG.planks(),
        decor: ['eye', 'bench', 'lamp', 'flags'] })],
    cool: [wsc('London dusk', { sky: W_DUSKSKY, horizon: 96, sun: { x: 188, y: 82, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('london', 18, 30, 88, ['bigben', 'shard', 'gherkin', 'stpauls'], W_DUSK, 0.45), mid: WM.trees(), ground: WG.park('#e45c10'),
      decor: ['tree', 'lamp', 'bench', 'tree'], dp: W_DPDUSK })]
  },
  { top: '#7c6044', top2: '#503820', pants: '#3a3a44', pants2: '#202028', tweed: '#a88a60', lapel: '#503820', scarf: '#c01020', scarf2: '#800810', trackStripe: null, zip: null, tags: false,
    look: 'flatcap', cap: '#6a5a44', cap2: '#4a3a24', prop: 'stopwatch', shoe: '#3a2010' });

/* ---------- Paris ---------- */
var T_PAR = wtheme('paris', 'Paris', wsc('Seine bridge', {
    horizon: 78, clouds: wcl(91, 24, 0.5),
    far: wsky('paris', 24, 30, 101, ['eiffel', 'notredame', 'montparnasse'], null, 0.4),
    mid: WM.water(26, '#386888', '#204058', '#a4e4fc', '#58a8c8'), ground: WG.cobble('#a89878', '#d8c8a0', '#7c6c54'), boats: true,
    rail: { c: '#d8c8a0', hi: '#fcfcfc', sh: '#a89878' }, decor: []
  }), {
    warm: [wsc('Banks of the Seine', { horizon: 86, clouds: wcl(92, 26, 0.6),
      far: wsky('paris', 14, 28, 102, ['eiffel', 'notredame', 'sacrecoeur'], null, 0.42), mid: WM.water(9, '#386888', '#204058', '#a4e4fc', '#58a8c8'), ground: WG.cobble('#a89878', '#d8c8a0', '#7c6c54'),
      decor: ['bouquiniste', 'lamp', 'tree', 'bench', 'bouquiniste'] })],
    hard: [wsc('Haussmann boulevards', { horizon: 78, clouds: wcl(93, 20, 0.5),
        far: wsky('paris', 8, 20, 103, ['eiffel', 'sacrecoeur'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#a4e4fc', stone2: '#3cbcfc', white: '#fcfcfc', gold: '#fcfcfc' }), 0.3, 0.8),
        mid: WM.rows('haussmann', 11, { walls: ['#e4d0a8', '#d8c090', '#f0dcb4'], walls2: ['#c8b080', '#b8a070', '#d8c090'], cornice: '#a89878', slate: '#4a5a7a', chimney: '#a85a30', iron: '#101010', door: '#1a3a2a', win: '#3a5a8a', lit: '#f8d878' }),
        ground: WG.asph('#fcfcfc', 12), decor: ['morris', 'tree', 'lamp', 'metroparis', 'cafe', 'tree'] }),
      wsc('Champs-Élysées', { sky: W_SKY4, horizon: 76,
        far: wsky('paris', 18, 30, 104, ['arc', 'eiffel'], null, 0.5), mid: WM.trees(10), ground: WG.cobble(),
        decor: ['tree', 'lamp', 'morris', 'cafe', 'flags'] }),
      wsc('Montmartre lanes', { horizon: 80, clouds: wcl(94, 22, 0.55),
        far: wsky('paris', 16, 30, 105, ['sacrecoeur', 'eiffel'], null, 0.5), mid: WM.rows('haussmann', 13, { walls: ['#f0dcb4', '#e4c890', '#fcfcfc'], walls2: ['#d8c090', '#c8a070', '#d8d8d8'], cornice: '#a89878', slate: '#4a5a7a', chimney: '#a85a30', iron: '#101010', door: '#7c1010', win: '#3a5a8a', lit: '#f8d878' }),
        ground: WG.cobble('#a89878', '#d8c8a0', '#7c6c54'), decor: ['cafe', 'lamp', 'wallace', 'tree', 'cafe'] })],
    easy: [wsc('Jardin du Luxembourg', { horizon: 88, clouds: wcl(95, 22, 0.6),
        far: wsky('paris', 14, 24, 106, ['eiffel', 'notredame', 'sacrecoeur'], null, 0.4), mid: WM.trees(), ground: WG.park(),
        decor: ['tree', 'bench', 'flowerbed', 'wallace', 'tree', 'lamp'] }),
      wsc('Champ de Mars', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92, clouds: wcl(96, 34, 0.6, true),
        far: wsky('paris', 10, 18, 107, ['eiffel', 'notredame'], null, 0.6), mid: WM.trees(6), ground: WG.park(),
        decor: ['tree', 'bench', 'lamp', 'flowerbed'] })],
    cool: [wsc('Paris dusk', { sky: W_DUSKSKY, horizon: 96, sun: { x: 196, y: 80, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('paris', 18, 30, 108, ['eiffel', 'sacrecoeur', 'notredame'], W_DUSK, 0.45), mid: WM.trees(), ground: WG.park('#e45c10'),
      decor: ['tree', 'lamp', 'bench', 'tree'], dp: W_DPDUSK })]
  },
  { top: '#fcfcfc', top2: '#bcbcc8', stripes: '#1a2a6a', pants: '#2a2a3a', pants2: '#141420', trackStripe: null, zip: null, tags: false,
    look: 'beret', cap: '#c01020', prop: 'clipboard', shoe: '#3a2010' });

/* ---------- Berlin ---------- */
var T_BER = wtheme('berlin', 'Berlin', wsc('Oberbaum Bridge', {
    horizon: 78, clouds: wcl(111, 24, 0.55, true),
    far: wsky('berlin', 26, 30, 121, ['oberbaum', 'tvtower', 'kollhoff'], cpal({ red: '#d82800' }), 0.42),
    mid: WM.water(26, '#386878', '#204048', '#a4e4fc', '#58a8b8'), ground: WG.brick(), boats: true,
    rail: { c: '#a83820', hi: '#d86848', sh: '#782010' }, decor: []
  }), {
    warm: [wsc('Spree riverbank', { horizon: 86, clouds: wcl(112, 26, 0.6),
      far: wsky('berlin', 14, 28, 122, ['tvtower', 'reichstag', 'kollhoff'], null, 0.42), mid: WM.water(9, '#386878', '#204048', '#a4e4fc', '#58a8b8'), ground: WG.path(),
      decor: ['tree', 'bench', 'lamp', 'jogger', 'bikedock', 'imbiss'] })],
    hard: [wsc('Gallery wall', { horizon: 80, clouds: wcl(113, 22, 0.5),
        far: wsky('berlin', 10, 24, 123, ['tvtower', 'oberbaum', 'kollhoff'], null, 0.42), mid: { shape: 'mural', base: 14, seed: 3, cap: '#d8d8d8', ink: '#101010' },
        ground: WG.asph('#fcfcfc', 12), decor: ['ampel', 'litfass', 'trabi', 'lamp', 'bikedock'] }),
      wsc('Kreuzberg Altbau', { horizon: 80, clouds: wcl(114, 20, 0.5),
        far: wsky('berlin', 8, 20, 124, ['tvtower', 'kollhoff'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#a4e4fc', stone2: '#3cbcfc', red: '#a4e4fc' }), 0.3, 0.8),
        mid: WM.rows('altbau', 15, { walls: ['#e4c890', '#c8d0d8', '#e8b898', '#d8d8b0'], walls2: ['#c8a870', '#a8b0b8', '#c89878', '#b8b890'], cornice: '#7c7c7c', door: '#503000', win: '#2a3a5a', lit: '#f8d878' }),
        ground: WG.asph('#fcfcfc', 12), decor: ['tree', 'ampel', 'imbiss', 'tree', 'litfass', 'bear'] }),
      wsc('Unter den Linden', { sky: W_SKY4, horizon: 76,
        far: wsky('berlin', 20, 30, 125, ['brandenburg', 'tvtower', 'reichstag'], null, 0.5), mid: WM.trees(10), ground: WG.cobble(),
        decor: ['tree', 'lamp', 'bear', 'litfass', 'ampel'] })],
    easy: [wsc('Tiergarten', { horizon: 88, clouds: wcl(115, 22, 0.6),
        far: wsky('berlin', 14, 24, 126, ['tvtower', 'reichstag', 'brandenburg'], null, 0.38), mid: WM.trees(), ground: WG.park(),
        decor: ['tree', 'bench', 'flowerbed', 'tree', 'lamp'] }),
      wsc('Tempelhof field', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 98, clouds: wcl(116, 34, 0.65, true),
        far: wsky('berlin', 4, 12, 127, ['tvtower', 'kollhoff'], W_HAZE, 0.3, 0.6), mid: { shape: 'none' },
        ground: { edge: '#005800', band: 3, bandTex: 'grass', bandC: '#007800', band2: '#58d854', tex: 'asphalt', c: '#7c7c7c', hi: '#bcbcbc', sh: '#545454', line: '#fcfcfc', lineAt: 10 },
        decor: ['flags', 'bench', 'jogger'] })],
    cool: [wsc('Berlin dusk', { sky: W_DUSKSKY, horizon: 96, sun: { x: 192, y: 80, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('berlin', 18, 30, 128, ['tvtower', 'brandenburg', 'reichstag', 'kollhoff'], W_DUSK, 0.45), mid: WM.trees(), ground: WG.park('#e45c10'),
      decor: ['tree', 'lamp', 'bench', 'tree'], dp: W_DPDUSK })]
  },
  { top: '#202024', top2: '#0a0a0e', pants: '#2a3a5a', pants2: '#1a2440', trackStripe: null, zip: null, tags: false,
    look: 'short', hair: '#3a2a1a', shades: true, prop: 'megaphone', shoe: '#fcfcfc' });

/* ---------- Tokyo ---------- */
var TKY_DP = { leaf: '#f8a8c8', leafHi: '#fce0ec', leafSh: '#d86890', trunk: '#503000', metal: '#000000', wood: '#d82818' };
var T_TKY = wtheme('tokyo', 'Tokyo', wsc('Rainbow Bridge', {
    horizon: 78, clouds: wcl(131, 24, 0.5),
    far: wsky('tokyo', 28, 32, 141, ['tokyotower', 'skytree', 'cocoon', 'tocho'], cpal({ red: '#f83800' }), 0.42),
    mid: WM.water(26, '#006888', '#004058', '#a4e4fc', '#3cbcfc'), ground: WG.grate(), boats: true,
    rail: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#bcbcbc' }, decor: []
  }), {
    warm: [wsc('Sumida riverside', { horizon: 86, clouds: wcl(132, 26, 0.6),
      far: wsky('tokyo', 14, 28, 142, ['skytree', 'tokyotower', 'pagoda'], cpal({ red: '#f83800' }), 0.42), mid: WM.water(9), ground: WG.path(),
      decor: ['sakura', 'lamp', 'bench', 'sakura', 'jogger', 'jihanki'], dp: TKY_DP })],
    hard: [wsc('Shinjuku streets', { sky: W_SKY4, horizon: 72,
        far: wsky('tokyo', 28, 34, 143, ['cocoon', 'tocho', 'skytree'], cpal({ red: '#f83800' }), 0.48), mid: { shape: 'none' }, ground: WG.asph('#fcfcfc'),
        decor: ['jihanki', 'lanternjp', 'postjp', 'lamp', 'jihanki', 'newsbox'] }),
      wsc('Old town lanes', { horizon: 82, clouds: wcl(133, 20, 0.5),
        far: wsky('tokyo', 10, 22, 144, ['skytree', 'pagoda', 'tokyotower'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', red: '#a4e4fc', white: '#fcfcfc' }), 0.36, 0.8),
        mid: WM.rows('machiya', 17, { walls: ['#7c5030', '#5a3a20', '#a87850'], walls2: ['#5a3a20', '#3a2010', '#7c5030'], slate: '#3a3a4a', cornice: '#202028', door: '#3a2010', win: '#fce0a8', lit: '#f8d878' }),
        ground: WG.asph('#fcfcfc', 12), decor: ['lanternjp', 'jihanki', 'postjp', 'sakura', 'dtorii'], dp: TKY_DP }),
      wsc('Tokyo Tower avenue', { horizon: 76, clouds: wcl(134, 22, 0.45),
        far: wsky('tokyo', 22, 30, 145, ['tokyotower', 'tocho', 'cocoon'], cpal({ red: '#f83800' }), 0.5), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['jihanki', 'lamp', 'planter', 'postjp', 'lanternjp'] })],
    easy: [wsc('Ueno Park', { horizon: 88, clouds: wcl(135, 22, 0.6),
        far: wsky('tokyo', 14, 24, 146, ['skytree', 'pagoda', 'tokyotower'], cpal({ red: '#f83800' }), 0.4), mid: { shape: 'treeline', base: 8, c: '#d86890', hi: '#f8a8c8', sh: '#a84870' }, ground: WG.park(),
        decor: ['sakura', 'bench', 'lanternjp', 'sakura', 'dtorii'], dp: TKY_DP }),
      wsc('Odaiba seaside', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92, clouds: wcl(136, 34, 0.65, true),
        far: wsky('tokyo', 6, 14, 147, ['tokyotower', 'skytree'], W_HAZE, 0.36, 0.7), mid: WM.water(16, '#0078f8', '#0058f8', '#fcfcfc', '#3cbcfc'), ground: WG.planks(),
        decor: ['flags', 'lamp', 'bench', 'jihanki'] })],
    cool: [wsc('Tokyo dusk', { sky: W_DUSKSKY, horizon: 96, sun: { x: 190, y: 82, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('tokyo', 18, 30, 148, ['skytree', 'tokyotower', 'cocoon', 'tocho'], W_DUSK, 0.45), mid: WM.trees(), ground: WG.park('#e45c10'),
      decor: ['sakura', 'lanternjp', 'bench', 'sakura'], dp: { leaf: '#d86890', leafHi: '#f8a8c8', leafSh: '#a84870', trunk: '#3a2010', metal: '#000000', wood: '#881400' } })]
  },
  { top: '#1a2a6a', top2: '#0a1440', trim: '#fcfcfc', pants: '#1a2a6a', pants2: '#0a1440', trackStripe: null, zip: null, tags: false,
    look: 'hachimaki', prop: 'megaphone', shoe: '#fcfcfc' });

/* ---------- Boston ---------- */
var T_BOS = wtheme('boston', 'Boston', wsc('Zakim Bridge', {
    horizon: 78, clouds: wcl(151, 24, 0.5),
    far: wsky('boston', 26, 30, 161, ['zakim', 'pru', 'clarendon', 'customhouse'], null, 0.4),
    mid: WM.water(26, '#005888', '#003858', '#a4e4fc', '#3cbcfc'), ground: WG.grate(), boats: true,
    rail: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#bcbcbc' }, decor: []
  }), {
    warm: [wsc('Charles River Esplanade', { horizon: 86, clouds: wcl(152, 26, 0.6),
      far: wsky('boston', 14, 26, 162, ['pru', 'clarendon', 'statehouse', 'customhouse'], null, 0.42), mid: WM.water(9), ground: WG.path(),
      decor: ['tree', 'bench', 'lamp', 'jogger', 'bikedock', 'tree'] })],
    hard: [wsc('Back Bay brownstones', { horizon: 80, clouds: wcl(153, 20, 0.5),
        far: wsky('boston', 8, 20, 163, ['pru', 'clarendon'], cpal({ flat: true, c: '#3cbcfc', c2: '#a4e4fc', dark: '#0058f8', light: '#a4e4fc', hi: '#fcfcfc', sh: '#0078f8', win: '#fcfcfc', lit: 0.2, glass: '#a4e4fc', glass2: '#3cbcfc', stone: '#a4e4fc', stone2: '#3cbcfc' }), 0.3, 0.8),
        mid: WM.rows('brownstone', 19, { walls: ['#a85a30', '#881400', '#a84420'], walls2: ['#6a3818', '#600800', '#6a2810'], cornice: '#3a2010', step: '#bcbcbc', iron: '#000000', door: '#101010' }),
        ground: WG.brick(), decor: ['gaslamp', 'tree', 'hydrant', 'gaslamp', 'tsign'] }),
      wsc('Boylston Street', { sky: W_SKY4, horizon: 74,
        far: wsky('boston', 24, 32, 164, ['pru', 'clarendon', 'customhouse'], null, 0.5), mid: { shape: 'none' }, ground: WG.asph(),
        decor: ['tsign', 'lamp', 'newsbox', 'hydrant', 'planter'] }),
      wsc('North End & Freedom Trail', { horizon: 80, clouds: wcl(154, 22, 0.55),
        far: wsky('boston', 14, 26, 165, ['oldnorth', 'customhouse', 'statehouse'], null, 0.5), mid: { shape: 'twoflats', seed: 9, grey: '#bcbcbc', grey2: '#7c7c7c', brick: '#a81000', brick2: '#881400', yellow: '#f8d878', yellow2: '#ac7c00', cornice: '#545454', win: '#0058f8', lit: '#a4e4fc', step: '#bcbcbc', door: '#503000' },
        ground: WG.brick(), decor: ['gaslamp', 'hydrant', 'tree', 'gaslamp', 'planter'] })],
    easy: [wsc('Public Garden', { horizon: 88, clouds: wcl(155, 22, 0.6),
        far: wsky('boston', 14, 24, 166, ['statehouse', 'pru', 'clarendon'], null, 0.42), mid: WM.water(8, '#007888', '#005858', '#a4e4fc', '#58d8c8'), ground: WG.park(),
        decor: ['swanboat', 'tree', 'ducks', 'bench', 'gaslamp', 'tree'] }),
      wsc('Harborwalk', { sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92, clouds: wcl(156, 34, 0.65, true),
        far: wsky('boston', 6, 14, 167, ['customhouse', 'zakim', 'pru'], W_HAZE, 0.36, 0.7), mid: WM.water(16, '#0078f8', '#0058f8', '#fcfcfc', '#3cbcfc'), ground: WG.planks(),
        decor: ['flags', 'lamp', 'bench'] })],
    cool: [wsc('Boston dusk', { sky: W_DUSKSKY, horizon: 96, sun: { x: 192, y: 80, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: wsky('boston', 18, 30, 168, ['pru', 'clarendon', 'statehouse', 'zakim'], W_DUSK, 0.45), mid: WM.trees(), ground: WG.park('#e45c10'),
      decor: ['tree', 'gaslamp', 'bench', 'tree'], dp: W_DPDUSK })]
  },
  { top: '#1a3a8a', top2: '#0a2058', pants: '#1a3a8a', pants2: '#0a2058', trackStripe: '#f8d020', zip: '#f8d020', tags: false,
    look: 'ballcap', cap: '#f8d020', cap2: '#1a3a8a', capMark: '#1a3a8a', hair: '#3a2a1a', prop: 'clipboard', shoe: '#fcfcfc' });


/* ---------- roads that look like each city: paint, crossings, manholes ---------- */
function zebra(o) { var z = { kind: 'zebra', c: '#fcfcfc', from: 2, rows: 22, w: 28, every: 300, p: 0.5 }; for (var k in o) z[k] = o[k]; return z; }
var ROADS = {
  chicago: { marks: [{ row: 10, c: '#f8b800' }, { row: 12, c: '#f8b800' }], decal: zebra({ every: 330, p: 0.45, w: 26, hole: 17, holeC: '#000000', holeHi: '#7c7c7c' }) },
  nyc: { marks: [{ row: 10, c: '#f8b800' }, { row: 12, c: '#f8b800' }], decal: zebra({ every: 260, p: 0.6, w: 30, hole: 16, holeC: '#000000', holeHi: '#bcbcbc', steam: true }) },
  montreal: { marks: [{ row: 8, c: '#f8b800', dash: 14, on: 7 }, { row: 15, c: '#fcfcfc', dash: 8, on: 4 }, { row: 16, h: 4, c: '#00a800' }, { row: 20, c: '#fcfcfc' }], decal: zebra({ every: 340, p: 0.35, w: 24, rows: 15 }) },
  london: { marks: [{ row: 9, c: '#fcfcfc', dash: 16, on: 8 }, { row: 19, c: '#f8d878' }, { row: 21, c: '#f8d878' }], decal: zebra({ every: 300, p: 0.55, w: 28, rows: 18, word: 'LOOK RIGHT', wordRow: 12, beacon: true }) },
  paris: { marks: [{ row: 9, c: '#fcfcfc', dash: 10, on: 3 }, { row: 16, c: '#fcfcfc', dash: 6, on: 3 }], decal: zebra({ every: 280, p: 0.5, w: 22, rows: 21 }) },
  berlin: { marks: [{ row: 9, c: '#fcfcfc', dash: 18, on: 9 }, { row: 15, c: '#fcfcfc' }, { row: 16, h: 4, c: '#a81000', brick: '#881400' }], decal: zebra({ every: 420, p: 0.25, w: 24, rows: 15 }) },
  tokyo: { marks: [{ row: 2, c: '#fcfcfc' }, { row: 11, c: '#f8b800' }, { row: 21, c: '#fcfcfc' }], decal: zebra({ every: 220, p: 0.75, w: 34, from: 3, rows: 21 }) },
  boston: { marks: [{ row: 10, c: '#f8b800' }, { row: 12, c: '#f8b800' }], decal: zebra({ every: 300, p: 0.45, w: 26, hole: 17, holeC: '#000000', holeHi: '#7c7c7c' }) }
};
var PATHS = {
  nyc: { c: '#7c7c7c', hi: '#bcbcbc', sh: '#545454', marks: [{ row: 2, h: 2, c: '#00a800' }] },
  montreal: { c: '#545454', hi: '#7c7c7c', sh: '#383838' },
  london: { c: '#e4c890', hi: '#fce0a8', sh: '#c8a870', lineAt: -1, marks: [{ row: 6, c: '#c8a870' }, { row: 12, c: '#c8a870' }, { row: 18, c: '#c8a870' }] },
  berlin: { c: '#bcbcbc', hi: '#fcfcfc', sh: '#7c7c7c', lineAt: -1, marks: [{ row: 5, c: '#7c7c7c' }, { row: 10, c: '#7c7c7c' }, { row: 15, c: '#7c7c7c' }] },
  tokyo: { c: '#fca044', hi: '#fce0a8', sh: '#e45c10', lineAt: -1, marks: [{ row: 6, c: '#e45c10' }, { row: 12, c: '#e45c10' }, { row: 18, c: '#e45c10' }] },
  boston: { c: '#7c7c7c', hi: '#bcbcbc', sh: '#545454', lineAt: -1 }
};
var CURB_GUTTER = [{ row: 0, h: 2, c: '#bcbcbc' }, { row: 2, c: '#545454' }];
function dressRoads(T) {
  var R = ROADS[T.key]; if (!R) return;
  var all = [T.link].concat(T.scenes.warm || [], T.scenes.hard || [], T.scenes.easy || [], T.scenes.cool || []);
  for (var i = 0; i < all.length; i++) {
    var S = all[i]; if (!S || !S.ground) continue;
    var Gd = S.ground;
    if (!S.bands) S.bands = 4;
    if (Gd.tex === 'asphalt') { Gd.marks = R.marks; Gd.decal = R.decal; Gd.lineAt = -1; }
    else if (Gd.tex === 'cobble' && (T.key === 'paris' || T.key === 'berlin' || T.key === 'boston' || T.key === 'montreal')) Gd.marks = CURB_GUTTER;
    else if (Gd.tex === 'brick' && T.key === 'boston') Gd.marks = [{ row: 8, h: 3, c: '#a81000', brick: '#881400' }];
    else if (Gd.tex === 'path' && Gd.lineAt >= 0 && PATHS[T.key]) { var PA = PATHS[T.key]; for (var pk in PA) Gd[pk] = PA[pk]; }
    if (Gd.bandTex === 'grass') S.fg = ['tuft', 'flowers', 'tuft', 'stone'];
  }
}

[T_NYC, T_MTL, T_LDN, T_PAR, T_BER, T_TKY, T_BOS].forEach(function (t) { dressRoads(t); var p = prep(t, ''); p.picker = new Picker(p.pickMode); THEMES.push(p); });
// Chicago was prepared in part3: dress it with prepared paint
(function () { var raw = ROADS.chicago; ROADS.chicago = prep(raw, ''); CURB_GUTTER = prep(CURB_GUTTER, ''); dressRoads(THEMES[0]); ROADS.chicago = raw; })();

/* ---------- characters ---------- */
function ik(hx0, hy0, px, py, l1, l2) {
  var dx = px - hx0, dy = py - hy0, d = Math.sqrt(dx * dx + dy * dy); d = Math.min(d, l1 + l2 - 0.01);
  var a = (l1 * l1 - l2 * l2 + d * d) / (2 * d), h = Math.sqrt(Math.max(0, l1 * l1 - a * a));
  var mx = hx0 + a * dx / d, my = hy0 + a * dy / d;
  var k1 = [mx + h * (-dy) / d, my + h * dx / d], k2 = [mx - h * (-dy) / d, my - h * dx / d];
  return k1[0] > k2[0] ? k1 : k2; // knee forward
}
function wheel(p, cx, cy, r, ang, C) {
  p.ring(cx, cy, r, C.tire); p.ring(cx, cy, r - 1, C.tire); p.ring(cx, cy, r - 2, C.rim);
  for (var s = 0; s < 3; s++) { var a = ang + s * Math.PI / 3 * 2; p.line(cx, cy, cx + Math.cos(a) * (r - 2), cy + Math.sin(a) * (r - 2), C.spoke || C.rim); }
  p.r(cx - 1, cy - 1, 2, 2, C.frame2);
}
/* Chicago's chaser: an original stocky coach in a red tracksuit and cap, on a heavy cruiser with a basket */
function drawCoach(p, phase, yell, t) {
  var C = { tire: '#000000', rim: '#7c7c7c', frame: '#7c7c7c', frame2: '#545454', spoke: '#bcbcbc' };
  var ay = 41, rx = 12, fx = 40, bbx = 25, bby = 42, cr = 4;
  var hipX = 22, hipY = 24, shX = 27, shY = 11, hdX = 30, hdY = 4;
  var pNear = [bbx + Math.cos(phase) * cr, bby + Math.sin(phase) * cr], pFar = [bbx - Math.cos(phase) * cr, bby - Math.sin(phase) * cr];
  var kf = ik(hipX, hipY, pFar[0], pFar[1], 11, 10);
  p.line(hipX, hipY, kf[0], kf[1], '#a81000', 4); p.line(kf[0], kf[1], pFar[0], pFar[1], '#a81000', 3); p.r(pFar[0] - 2, pFar[1] - 1, 4, 2, '#000000');
  wheel(p, rx, ay, 8, phase * 1.3, C); wheel(p, fx, ay, 8, phase * 1.3, C);
  p.line(rx, ay, bbx, bby, C.frame2, 2); p.line(bbx, bby, 21, 27, C.frame, 3); p.line(21, 27, 36, 29, C.frame, 2); p.line(bbx, bby, 37, 30, C.frame, 2);
  p.line(37, 28, fx, ay, C.frame2, 2); p.line(36, 27, 35, 19, C.frame2, 1); p.line(33, 19, 38, 19, C.frame2, 2);
  p.r(17, 24, 9, 3, '#503000');
  // basket with a clipboard
  p.r(38, 22, 9, 7, '#ac7c00'); for (var b = 0; b < 4; b++) p.r(39 + b * 2, 23, 1, 5, '#503000'); p.r(38, 22, 9, 1, '#f8b800');
  p.r(41, 17, 5, 6, '#fcfcfc'); p.r(42, 16, 3, 1, '#7c7c7c'); p.r(42, 19, 3, 1, '#000000'); p.r(42, 21, 2, 1, '#000000');
  var kn = ik(hipX, hipY, pNear[0], pNear[1], 11, 10);
  p.line(hipX, hipY, kn[0], kn[1], '#f83800', 5); p.line(kn[0], kn[1], pNear[0], pNear[1], '#f83800', 4);
  p.line(hipX + 1, hipY - 1, kn[0] + 1, kn[1], '#fcfcfc', 1); p.line(kn[0] + 1, kn[1], pNear[0] + 1, pNear[1] - 1, '#fcfcfc', 1);
  p.r(pNear[0] - 2, pNear[1] - 1, 5, 3, '#000000');
  // big torso
  p.ell(25, 18, 7, 9, '#f83800'); p.ell(27, 20, 4, 6, '#f83800');
  p.line(24, 10, 24, 26, '#fcfcfc', 1); p.r(20, 24, 11, 2, '#a81000');
  // arms: one on the bars, one pointing ahead when yelling
  p.line(shX, shY + 2, 33, 18, '#f83800', 4); p.line(33, 18, 35, 19, '#fca044', 3); p.line(shX + 1, shY + 1, 33, 17, '#fcfcfc', 1);
  if (yell) { p.line(shX + 1, shY, 38, shY - 6, '#f83800', 4); p.r(38, shY - 9, 3, 4, '#fca044'); p.r(39, shY - 12, 1, 3, '#fca044'); }
  // head: cap, mustache, whistle
  p.disc(hdX, hdY + 2, 4, '#fca044'); p.r(hdX + 3, hdY + 1, 2, 3, '#fca044');
  p.ell(hdX - 1, hdY - 1, 5, 2, '#0058f8'); p.r(hdX + 2, hdY, 6, 1, '#0058f8'); p.r(hdX - 4, hdY, 3, 1, '#0000bc');
  p.r(hdX + 2, hdY + 2, 1, 1, '#000000'); p.r(hdX + 1, hdY + 1, 3, 1, '#503000');
  p.r(hdX + 1, hdY + 4, 5, 1, '#503000');
  if (yell && Math.floor(t * 6) % 2) p.r(hdX + 3, hdY + 5, 2, 2, '#881400'); else p.r(hdX + 3, hdY + 5, 2, 1, '#881400');
  p.line(hdX, hdY + 6, hdX + 2, hdY + 10, '#bcbcbc', 1); p.r(hdX + 2, hdY + 10, 3, 2, '#f8b800');
}
function bubble(p, x, y, word) {
  var w = word.length * 4 + 5;
  p.r(x, y, w, 11, '#000000'); p.r(x + 1, y + 1, w - 2, 9, '#fcfcfc'); p.r(x + 3, y + 10, 3, 3, '#000000'); p.r(x + 4, y + 10, 1, 2, '#fcfcfc');
  p.text(word, x + 3, y + 3, '#f83800');
}
/* Storm Valley's chaser: a living thundercloud that drags rain behind it */
function drawStorm(p, x, t, near) {
  var y = G - 58 + Math.round(Math.sin(t * 1.5) * 2), s = 1 + near * 0.25;
  // rain curtain
  for (var i = 0; i < 26; i++) { var rx = x - 26 + i * 2.2 + ((t * 40 + i * 5) % 4); var ry = y + 10 + ((t * 90 + i * 17) % (G - y - 8)); p.line(rx, ry, rx - 1, ry + 4, 'rgba(160,190,255,0.75)'); }
  var shapes = [[-16, 2, 16, 8], [6, -2, 18, 10], [-4, -6, 14, 9], [20, 4, 12, 7], [-26, 6, 10, 6]];
  for (var k = 0; k < shapes.length; k++) { var q = shapes[k]; p.ell(x + q[0] * s, y + q[1] + 2, q[2] * s, q[3] * s, '#151824'); }
  for (k = 0; k < shapes.length; k++) { q = shapes[k]; p.ell(x + q[0] * s, y + q[1], q[2] * s - 1, q[3] * s - 1, '#2c3142'); }
  for (k = 0; k < shapes.length; k++) { q = shapes[k]; p.ell(x + q[0] * s - 2, y + q[1] - 3, q[2] * s * 0.6, q[3] * s * 0.45, '#454c62'); }
  // face
  var ex = x + 8 * s, ey = y + 2;
  p.r(ex - 7, ey, 5, 3, '#f4f4ff'); p.r(ex + 2, ey, 5, 3, '#f4f4ff');
  p.r(ex - 4, ey + 1, 2, 2, '#ff2a2a'); p.r(ex + 5, ey + 1, 2, 2, '#ff2a2a');
  p.line(ex - 8, ey - 3, ex - 2, ey - 1, '#0c0e16', 2); p.line(ex + 1, ey - 1, ex + 7, ey - 3, '#0c0e16', 2);
  p.r(ex - 4, ey + 6, 9, 2, '#0c0e16'); p.r(ex - 3, ey + 6, 1, 1, '#f4f4ff'); p.r(ex + 1, ey + 6, 1, 1, '#f4f4ff'); p.r(ex + 3, ey + 6, 1, 1, '#f4f4ff');
  // lightning, more often when it is close
  if (Math.floor(t * 7) % Math.max(3, Math.round(10 - near * 7)) === 0) {
    var lx = x + 22 * s, ly = y + 8;
    p.line(lx, ly, lx + 6, ly + 14, '#fff7a0', 2); p.line(lx + 6, ly + 14, lx + 2, ly + 16, '#fff7a0', 2); p.line(lx + 2, ly + 16, lx + 10, G, '#fff7a0', 2);
    p.line(lx + 1, ly, lx + 7, ly + 14, '#ffffff', 1);
  }
}
/* Neon city's chaser: an original hover cruiser with a light bar and a searchlight */
function drawHover(p, x, t, near) {
  // a dark police-style hover cruiser: solid black outline, light bar, searchlight on the rider
  var c = p.c, y = G - 30 + Math.round(Math.sin(t * 3) * 1.5);
  var hull = [[-26, 2], [14, 0], [28, 5], [30, 10], [-24, 12]], cab = [[-8, 1], [0, -7], [14, -7], [20, 2]];
  function poly(pts, dx, dy, grow, col) {
    c.fillStyle = col; c.beginPath();
    pts.forEach(function (q, k) { var px = x + q[0] + dx + (q[0] < 0 ? -grow : grow), py = y + q[1] + dy + (q[1] < 5 ? -grow : grow); if (k) c.lineTo(px, py); else c.moveTo(px, py); });
    c.closePath(); c.fill();
  }
  // searchlight cone and the glow it throws on the road
  c.fillStyle = 'rgba(200,240,255,' + (0.10 + near * 0.14).toFixed(2) + ')'; c.beginPath(); c.moveTo(x + 26, y + 8); c.lineTo(x + 100, G + 14); c.lineTo(x + 62, G + 14); c.closePath(); c.fill();
  p.ell(x + 2, G + 5, 26, 2, 'rgba(255,63,210,0.45)');
  // thruster flames
  for (var f = 0; f < 3; f++) p.r(x - 32 - f * 3 - ((t * 30) % 3), y + 5 + f * 2, 5, 1, f % 2 ? '#ff8a3c' : '#ffe600');
  // outline first, then the body on top of it
  poly(cab, 0, 0, 1, '#000000'); poly(hull, 0, 0, 1, '#000000');
  poly(hull, 0, 0, 0, '#2c2c44');
  p.r(x - 24, y + 8, 52, 2, '#44446a'); p.r(x - 24, y + 11, 50, 1, '#ff3fd2');
  p.r(x - 22, y + 5, 46, 1, '#ffffff');
  poly(cab, 0, 0, 0, '#22e6ff'); p.r(x + 1, y - 6, 7, 1, '#e8fdff'); p.r(x + 9, y - 6, 1, 7, '#0a6a8a');
  p.r(x + 26, y + 6, 3, 2, '#fff3c0');
  p.r(x - 28, y + 1, 4, 9, '#000000'); p.r(x - 27, y + 2, 2, 7, '#30304a');
  // light bar
  var blink = Math.floor(t * 6) % 2;
  p.r(x, y - 10, 15, 3, '#000000'); p.r(x + 1, y - 9, 6, 1, blink ? '#ff2b4a' : '#5a1020'); p.r(x + 8, y - 9, 6, 1, blink ? '#1a2a6a' : '#3c6cff');
  c.fillStyle = blink ? 'rgba(255,43,74,0.22)' : 'rgba(60,108,255,0.22)'; c.fillRect(x + (blink ? -4 : 6), y - 16, 14, 10);
}

/* ---------- scenery props ---------- */
var DECOR = {
  tree: { w: 22, h: 30, draw: function (p, D) { p.r(10, 18, 3, 12, D.trunk); p.r(10, 18, 1, 12, D.leafSh); p.disc(11, 11, 9, D.leafSh); p.disc(10, 10, 8, D.leaf); p.disc(7, 7, 4, D.leafHi); p.disc(14, 13, 3, D.leaf); p.r(5, 5, 2, 1, D.leafHi); p.r(13, 8, 2, 2, D.leafHi); } },
  bush: { w: 18, h: 10, draw: function (p, D) { p.ell(9, 6, 8, 4, D.leafSh); p.ell(8, 5, 7, 4, D.leaf); p.r(4, 3, 3, 1, D.leafHi); p.r(10, 2, 2, 1, D.leafHi); } },
  pine: { w: 18, h: 34, draw: function (p, D) { p.r(8, 28, 3, 6, D.trunk); for (var i = 0; i < 4; i++) { p.tri(9, 30 - i * 7, 8 - i * 1.5, 10, D.leafSh); p.tri(8, 29 - i * 7, 6 - i * 1.5, 9, D.leaf); p.r(5 - i * 0 + i, 27 - i * 7, 2, 1, D.leafHi); } } },
  deadtree: { w: 18, h: 26, draw: function (p, D) { p.line(9, 26, 9, 6, D.trunk, 2); p.line(9, 14, 3, 8, D.trunk, 1); p.line(9, 11, 15, 4, D.trunk, 1); p.line(4, 9, 2, 4, D.trunk, 1); p.line(13, 6, 16, 6, D.trunk, 1); } },
  rock: { w: 12, h: 7, draw: function (p, D) { p.ell(6, 4, 5, 3, '#5a5660'); p.ell(5, 3, 4, 2, '#7a7680'); p.r(3, 2, 2, 1, '#a09ca6'); } },
  boulder: { w: 20, h: 14, draw: function (p, D) { p.ell(10, 8, 9, 6, '#4a3a34'); p.ell(9, 7, 8, 5, '#6a5650'); p.ell(7, 5, 4, 2, '#8a7268'); p.r(12, 10, 4, 1, '#3a2a24'); } },
  puddle: { w: 20, h: 4, draw: function (p, D) { p.ell(10, 2, 9, 1, '#56607a'); p.r(5, 2, 4, 1, '#8a94aa'); } },
  lamp: { w: 10, h: 36, draw: function (p, D) { p.r(4, 6, 2, 30, D.metal); p.r(3, 33, 4, 3, D.metal); p.r(2, 3, 6, 5, D.metal); p.r(3, 4, 4, 3, '#f8d878'); p.r(4, 1, 2, 2, D.metal); } },
  bench: { w: 16, h: 9, draw: function (p, D) { p.r(1, 0, 14, 2, D.wood); p.r(1, 4, 14, 2, D.wood); p.r(2, 6, 1, 3, D.metal); p.r(13, 6, 1, 3, D.metal); p.r(2, 2, 1, 2, D.metal); p.r(13, 2, 1, 2, D.metal); } },
  hydrant: { w: 8, h: 10, draw: function (p, D) { p.r(2, 2, 4, 8, '#f83800'); p.r(1, 4, 6, 2, '#f83800'); p.r(2, 0, 4, 2, '#a81000'); p.r(3, 3, 1, 6, '#f87858'); } },
  newsbox: { w: 8, h: 12, draw: function (p, D) { p.r(0, 0, 8, 9, '#0058f8'); p.r(1, 2, 6, 3, '#a4e4fc'); p.r(1, 9, 1, 3, '#000000'); p.r(6, 9, 1, 3, '#000000'); } },
  sign: { w: 18, h: 30, draw: function (p, D) { p.r(8, 6, 2, 24, '#7c7c7c'); p.r(0, 0, 18, 7, '#00a800'); p.r(1, 1, 16, 5, '#00a800'); p.text('LOOP', 1, 1, '#fcfcfc'); } },
  planter: { w: 14, h: 10, draw: function (p, D) { p.r(1, 5, 12, 5, '#ac7c00'); p.r(1, 5, 12, 1, '#f8b800'); p.ell(7, 3, 6, 3, D.leaf); p.r(3, 1, 1, 1, '#f83800'); p.r(7, 0, 1, 1, '#f8d878'); p.r(10, 2, 1, 1, '#d800cc'); } },
  flowerbed: { w: 22, h: 6, draw: function (p, D) { p.ell(11, 4, 10, 2, D.leaf); for (var i = 0; i < 7; i++) p.r(2 + i * 3, 1 + (i % 2), 2, 1, ['#f83800', '#f8d878', '#d800cc', '#fcfcfc'][i % 4]); } },
  farmhouse: { w: 32, h: 26, draw: function (p, D) { p.r(3, 10, 26, 16, '#b8402e'); p.r(3, 10, 2, 16, '#8a2a20'); for (var i = 0; i < 4; i++) p.r(5, 12 + i * 4, 24, 1, '#9a3426'); p.tri(16, 11, 15, 10, '#5a3a3a'); p.tri(16, 10, 13, 8, '#7a4a44'); p.r(12, 16, 8, 10, '#f4e4c8'); p.line(12, 16, 19, 25, '#b8402e'); p.line(19, 16, 12, 25, '#b8402e'); p.r(6, 13, 4, 4, '#ffe9a8'); p.r(23, 13, 4, 4, '#ffe9a8'); } },
  fence: { w: 24, h: 8, draw: function (p, D) { for (var i = 0; i < 5; i++) { p.r(1 + i * 5, 0, 2, 8, D.wood); p.r(1 + i * 5, 0, 1, 8, '#c8905a'); } p.r(0, 2, 24, 1, D.wood); p.r(0, 5, 24, 1, D.wood); } },
  wheat: { w: 16, h: 12, draw: function (p, D) { for (var i = 0; i < 7; i++) { var h = 8 + (i * 5) % 4; p.r(1 + i * 2, 12 - h, 1, h, '#c8a040'); p.r(1 + i * 2, 12 - h, 1, 3, '#f0d070'); } } },
  flowers: { w: 18, h: 6, draw: function (p, D) { for (var i = 0; i < 6; i++) { p.r(1 + i * 3, 3, 1, 3, D.leaf); p.r(i * 3, 1 + (i % 2), 3, 2, ['#ff6b9a', '#ffd24a', '#ffffff', '#c77dff'][i % 4]); p.r(1 + i * 3, 1 + (i % 2), 1, 1, '#fff7c0'); } } },
  palm: { w: 30, h: 42, draw: function (p, D) {
    for (var i = 0; i < 32; i++) { var tx = 13 + Math.sin(i / 32 * 1.6) * 3, ty = 42 - i; p.r(tx, ty, 3, 1, D.trunk); if (i % 4 === 0) p.r(tx, ty, 3, 1, D.leafHi); }
    var cx = 16, cy = 10, F = [[-13, 0.5], [-9, 0.9], [-4, 1.4], [5, 1.4], [10, 0.9], [14, 0.5]];
    for (var k = 0; k < F.length; k++) {
      var dx = F[k][0], up = F[k][1];
      for (var s = 0; s <= 12; s++) { var u = s / 12, x = cx + dx * u, y = cy - up * 6 * u + 9 * u * u; p.r(x, y, 2, 1, D.trunk); if (s % 2 === 0) p.r(x, y + 1, 1, 1 + (s > 4 ? 1 : 0), D.trunk); if (s % 3 === 1) p.r(x, y - 1, 1, 1, D.leafHi); }
    }
    p.disc(cx, cy + 1, 2, D.trunk);
  } },
  lightpole: { w: 14, h: 44, draw: function (p, D) { p.r(6, 4, 2, 40, D.metal); p.r(6, 2, 7, 2, D.metal); p.r(10, 4, 3, 1, D.leafHi); p.r(6, 4, 1, 40, D.leafHi); } },
  barrier: { w: 18, h: 8, draw: function (p, D) { p.r(0, 2, 18, 6, D.metal); for (var i = 0; i < 4; i++) p.r(1 + i * 5, 3, 3, 4, D.leafHi); p.r(0, 2, 18, 1, D.leafHi); } }
};
var ANIM = {
  wheel: function (p, x, t) {
    var cx = x, cy = G - 34, R = 28;
    p.line(cx, cy, cx - 14, G, '#fcfcfc', 2); p.line(cx, cy, cx + 14, G, '#fcfcfc', 2);
    p.ring(cx, cy, R, '#fcfcfc'); p.ring(cx, cy, R - 1, '#f83800'); p.ring(cx, cy, R - 8, '#fcfcfc');
    for (var s = 0; s < 12; s++) {
      var a = s / 12 * Math.PI * 2 + t * 0.25; p.line(cx, cy, cx + Math.cos(a) * R, cy + Math.sin(a) * R, '#bcbcbc');
      var gx = cx + Math.cos(a) * (R + 1), gy = cy + Math.sin(a) * (R + 1);
      p.r(gx - 2, gy, 5, 4, ['#f83800', '#f8b800', '#0058f8', '#00a800'][s % 4]); p.r(gx - 2, gy, 5, 1, '#fcfcfc');
    }
    p.disc(cx, cy, 3, '#f8b800');
  },
  flags: function (p, x, t) { p.r(x, G - 30, 1, 30, '#fcfcfc'); var w = Math.floor(t * 6) % 2; p.r(x + 1, G - 30, 8, 5, '#a4e4fc'); p.r(x + 1, G - 28, 8, 1, '#fcfcfc'); p.r(x + 3 + w, G - 29, 1, 1, '#f83800'); p.r(x + 6 - w, G - 29, 1, 1, '#f83800'); p.r(x + 9, G - 30 + w, 1, 4, '#a4e4fc'); },
  windmill: function (p, x, t) { p.tri(x, G, 6, 26, '#e8e0d0'); p.tri(x, G, 5, 25, '#fff8ea'); p.r(x - 2, G - 6, 4, 6, '#7a4a28'); var cy = G - 26; for (var b = 0; b < 4; b++) { var a = t * 1.2 + b * Math.PI / 2; p.line(x, cy, x + Math.cos(a) * 14, cy + Math.sin(a) * 14, '#a0683a', 2); p.line(x + Math.cos(a) * 4, cy + Math.sin(a) * 4, x + Math.cos(a) * 14 + Math.cos(a + 1.57) * 3, cy + Math.sin(a) * 14 + Math.sin(a + 1.57) * 3, '#f4e4c8', 2); } p.disc(x, cy, 2, '#5a3a1a'); },
  neonsign: function (p, x, t, D) { p.r(x, G - 22, 2, 22, D.metal); var on = Math.floor(t * 3 + x) % 7 !== 0, col = (x % 2) ? '#ff3fd2' : '#22e6ff'; p.r(x - 8, G - 34, 18, 12, '#0d0220'); if (on) { p.c.strokeStyle = col; p.c.lineWidth = 1; p.c.strokeRect(x - 7.5, G - 33.5, 17, 11); p.text('OPEN', x - 7, G - 31, col); } },
  jogger: function (p, x, t) { var ph = t * 9, k = Math.sin(ph); p.line(x, G - 9, x + 3 * k, G, '#000000', 2); p.line(x, G - 9, x - 3 * k, G, '#545454', 2); p.r(x - 2, G - 16, 4, 7, '#f8b800'); p.line(x, G - 14, x + 3 * k, G - 10, '#fca044', 1); p.disc(x, G - 19, 2, '#fca044'); p.r(x - 2, G - 21, 4, 1, '#d800cc'); }
};
var decorCache = {};
function decorSprite(type, D, key, outline, glow) {
  var k = key + ':' + type, s = decorCache[k];
  if (s) return s;
  var d = DECOR[type]; s = new Sprite(d.w + 2, d.h + 2);
  s.ctx.save(); s.ctx.translate(1, 1); d.draw(s.p, D); s.ctx.restore();
  if (outline) s.outline(outline, glow);
  decorCache[k] = s; return s;
}

/* ---------- destinations ---------- */
function drawDest(p, kind, x, t, done) {
  if (x < -120 || x > W + 120) return;
  if (kind === 'finish') {
    // Buckingham-style fountain behind the arch
    var fx = x + 58;
    p.ell(fx, G - 3, 26, 4, '#f87858'); p.ell(fx, G - 4, 24, 3, '#3cbcfc'); p.ell(fx, G - 12, 14, 3, '#f87858'); p.ell(fx, G - 13, 12, 2, '#3cbcfc');
    p.r(fx - 6, G - 22, 12, 9, '#fce0a8'); p.r(fx - 6, G - 22, 12, 1, '#f87858'); p.ell(fx, G - 23, 8, 2, '#f87858'); p.r(fx - 2, G - 30, 4, 7, '#fce0a8');
    for (var j = 0; j < 9; j++) { var hgt = 10 + ((t * 26 + j * 7) % 9); p.r(fx - 16 + j * 4, G - 6 - hgt, 1, hgt - 2, '#a4e4fc'); }
    var top = 26 + Math.round(Math.sin(t * 4) * 2); p.r(fx, G - 30 - top, 1, top, '#fcfcfc'); p.r(fx - 1, G - 30 - top, 3, 2, '#a4e4fc');
    // the arch
    p.r(x - 30, G - 44, 6, 44, '#fcfcfc'); p.r(x + 24, G - 44, 6, 44, '#fcfcfc'); p.r(x - 30, G - 44, 2, 44, '#bcbcbc'); p.r(x + 24, G - 44, 2, 44, '#bcbcbc');
    p.r(x - 32, G - 52, 64, 12, '#0058f8'); p.r(x - 32, G - 52, 64, 1, '#3cbcfc');
    p.text('FINISH', x - 12, G - 49, '#fcfcfc');
    for (var cq = 0; cq < 32; cq++) p.r(x - 32 + cq * 2, G - 40 + (cq % 2), 2, 1, cq % 2 ? '#fcfcfc' : '#000000');
    for (var bl = 0; bl < 4; bl++) { var bx = x - 36 + bl * 24, by = G - 60 - Math.round(Math.sin(t * 2 + bl) * 2); p.disc(bx, by, 3, ['#f83800', '#3cbcfc', '#f8b800', '#00a800'][bl]); p.r(bx, by + 3, 1, 6, '#fcfcfc'); }
    if (done) for (var cf = 0; cf < 24; cf++) p.r(x - 40 + ((cf * 37 + t * 20) % 80), G - 70 + ((t * 30 + cf * 13) % 64), 2, 1, ['#f83800', '#f8b800', '#58d854', '#3cbcfc'][cf % 4]);
  } else if (kind === 'hut') {
    p.r(x - 22, G - 22, 44, 22, '#6a4026'); for (var i = 0; i < 6; i++) p.r(x - 22, G - 21 + i * 4, 44, 1, '#4a2a18'); for (i = 0; i < 6; i++) p.r(x - 22 + (i % 2) * 2, G - 20 + i * 4, 3, 2, '#8a5a36');
    p.tri(x, G - 21, 27, 16, '#3a2a2a'); p.tri(x, G - 22, 25, 14, '#7a3a2e'); p.r(x - 25, G - 23, 50, 2, '#e8e8f0');
    p.r(x + 10, G - 44, 6, 14, '#6a6a72'); p.r(x + 10, G - 44, 6, 2, '#8a8a92');
    for (var s = 0; s < 4; s++) p.ell(x + 13 + s * 2 + Math.sin(t + s) * 2, G - 48 - ((t * 8 + s * 6) % 22), 3, 2, 'rgba(230,230,240,0.75)');
    p.r(x - 14, G - 16, 7, 7, '#ffe08a'); p.r(x - 11, G - 16, 1, 7, '#6a4026'); p.r(x + 2, G - 14, 8, 14, '#3a2010'); p.r(x + 8, G - 7, 1, 1, '#ffd24a');
    p.r(x - 30, G - 30, 1, 30, '#c8c8d0'); p.r(x - 29, G - 30 + Math.round(Math.sin(t * 5)), 10, 6, '#e8384a'); p.r(x - 29, G - 28 + Math.round(Math.sin(t * 5)), 10, 1, '#ffffff');
    if (done) for (var cf2 = 0; cf2 < 18; cf2++) p.r(x - 40 + ((cf2 * 41 + t * 16) % 80), G - 70 + ((t * 26 + cf2 * 11) % 60), 2, 1, ['#e8384a', '#ffd23f', '#ffffff', '#58d854'][cf2 % 4]);
  } else if (kind === 'arcade') {
    p.r(x - 20, G - 80, 40, 80, '#140028'); p.r(x - 20, G - 80, 40, 2, '#ff3fd2'); p.r(x - 20, G - 80, 2, 80, '#b14cff'); p.r(x + 18, G - 80, 2, 80, '#b14cff');
    var cols = ['#ff3fd2', '#22e6ff', '#ffe600', '#7cff4a'];
    for (var r = 0; r < 11; r++) for (var cc = 0; cc < 4; cc++) if ((r * 3 + cc + Math.floor(t * 2)) % 5) p.r(x - 15 + cc * 8, G - 72 + r * 6, 5, 3, cols[(r + cc) % 4]);
    p.r(x - 28, G - 98, 56, 14, '#0d0220'); p.c.strokeStyle = cols[Math.floor(t * 3) % 4]; p.c.strokeRect(x - 27.5, G - 97.5, 55, 13);
    var word = 'ARCADE'; for (var li = 0; li < 6; li++) p.text(word[li], x - 13 + li * 5, G - 93, cols[(li + Math.floor(t * 4)) % 4]);
    p.r(x - 8, G - 14, 16, 14, '#22e6ff'); p.r(x - 7, G - 13, 14, 13, '#0d0220'); p.r(x - 1, G - 13, 2, 13, '#22e6ff');
    if (done) for (var fw = 0; fw < 3; fw++) { var ft = (t * 0.8 + fw * 0.33) % 1, fxx = x - 40 + fw * 40, fyy = G - 110 + fw * 8; for (var a = 0; a < 12; a++) { var an = a / 12 * Math.PI * 2; p.r(fxx + Math.cos(an) * ft * 16, fyy + Math.sin(an) * ft * 16, 2, 2, cols[(a + fw) % 4]); } }
  }
}
function drawTrain(p, x) {
  var ty = G - 34 - 13;
  for (var car = 0; car < 4; car++) {
    var cx0 = x + car * 46;
    p.r(cx0, ty, 44, 13, '#bcbcbc'); p.r(cx0, ty, 44, 1, '#fcfcfc'); p.r(cx0, ty + 12, 44, 1, '#545454');
    p.r(cx0, ty + 8, 44, 2, '#0058f8'); p.r(cx0, ty + 10, 44, 1, '#f83800');
    for (var w = 0; w < 6; w++) p.r(cx0 + 3 + w * 7, ty + 3, 5, 4, '#000000'), p.r(cx0 + 3 + w * 7, ty + 3, 2, 1, '#3cbcfc');
    if (car === 0) { p.r(cx0, ty + 2, 3, 6, '#000000'); p.r(cx0 + 1, ty + 9, 1, 1, '#f8d878'); p.text('L', cx0 + 4, ty - 0, '#f83800'); }
  }
}
/* ---------- Chicago street props ---------- */
DECOR.lstop = { w: 14, h: 34, draw: function (p) {
  p.r(6, 9, 2, 25, '#545454'); p.r(6, 9, 1, 25, '#7c7c7c'); p.r(4, 32, 6, 2, '#000000');
  p.r(0, 0, 14, 10, '#000000'); p.r(1, 1, 12, 8, '#0058f8'); p.text('L', 5, 2, '#fcfcfc');
  p.r(1, 11, 4, 2, '#f83800'); p.r(5, 11, 4, 2, '#00a800'); p.r(9, 11, 4, 2, '#503000');
} };
DECOR.hotdog = { w: 28, h: 30, draw: function (p) {
  p.r(13, 6, 1, 12, '#7c7c7c');
  for (var u = 0; u < 7; u++) { var bump = Math.round(Math.sin((u + 0.5) / 7 * Math.PI) * 4); p.r(1 + u * 3.6, 6 - bump, 4, 3 + bump, u % 2 ? '#f8d878' : '#f83800'); }
  p.r(2, 17, 24, 10, '#fcfcfc'); p.r(2, 17, 24, 2, '#f83800'); p.r(2, 25, 24, 1, '#bcbcbc');
  p.r(6, 20, 15, 4, '#f8b800'); p.ell(13, 22, 6, 1, '#c84c0c'); p.r(8, 21, 11, 1, '#f8d878');
  p.disc(6, 27, 2, '#000000'); p.disc(22, 27, 2, '#000000'); p.r(26, 18, 2, 1, '#7c7c7c');
} };
DECOR.bean = { rare: true, w: 48, h: 22, draw: function (p) {
  p.ell(24, 12, 23, 9, '#7c7c7c'); p.ell(24, 11, 22, 8, '#bcbcbc'); p.ell(24, 8, 19, 5, '#a4e4fc'); p.ell(23, 6, 14, 2, '#fcfcfc');
  for (var i = 0; i < 9; i++) { var bx = 8 + i * 3.6, bh = 2 + Math.floor((i * 7) % 4); p.r(bx, 12 - bh, 2, bh, i % 3 ? '#545454' : '#7c7c7c'); }
  p.r(6, 13, 36, 1, '#fcfcfc'); p.ell(24, 21, 8, 3, '#545454'); p.ell(24, 21, 6, 2, '#000000');
  p.r(36, 6, 4, 1, '#fcfcfc'); p.r(9, 15, 3, 1, '#fcfcfc');
} };
DECOR.watertower = { rare: true, w: 26, h: 50, draw: function (p) {
  var s = '#fce0a8', s2 = '#e4c890', d = '#ac7c00';
  p.r(2, 32, 22, 18, s); p.r(2, 32, 2, 18, s2); p.r(2, 31, 22, 1, d);
  for (var k = 0; k < 6; k++) p.r(2 + k * 4, 29, 2, 2, s);
  p.r(0, 26, 4, 24, s2); p.r(22, 26, 4, 24, s2); p.r(0, 24, 4, 2, d); p.r(22, 24, 4, 2, d); p.r(1, 22, 2, 2, s2); p.r(23, 22, 2, 2, s2);
  p.r(10, 40, 6, 10, '#503000'); p.ell(13, 40, 3, 2, '#503000');
  p.r(8, 12, 10, 20, s); p.r(8, 12, 2, 20, s2); for (var w = 0; w < 3; w++) p.r(12, 15 + w * 6, 2, 3, '#503000');
  p.r(7, 10, 12, 2, d); for (k = 0; k < 4; k++) p.r(7 + k * 3, 8, 2, 2, s);
  p.r(10, 2, 6, 8, s); p.r(10, 2, 1, 8, s2); p.tri(13, 3, 3, 4, '#7c7c7c'); p.r(12, 4, 2, 3, '#503000');
} };
DECOR.bikedock = { w: 32, h: 13, draw: function (p) {
  p.r(0, 11, 32, 2, '#7c7c7c'); p.r(0, 11, 32, 1, '#bcbcbc');
  for (var b = 0; b < 3; b++) { var x = 2 + b * 10; p.ring(x + 2, 8, 3, '#000000'); p.ring(x + 8, 8, 3, '#000000'); p.line(x + 2, 8, x + 5, 4, '#3cbcfc', 1); p.line(x + 5, 4, x + 8, 8, '#3cbcfc', 1); p.line(x + 4, 8, x + 5, 4, '#3cbcfc', 1); p.r(x + 4, 3, 3, 1, '#000000'); p.r(x + 7, 2, 1, 3, '#545454'); p.r(x + 8, 4, 2, 2, '#3cbcfc'); }
} };
ANIM.chiflag = function (p, x, t) {
  p.r(x, G - 36, 1, 36, '#bcbcbc'); p.r(x - 1, G - 37, 3, 1, '#f8b800');
  for (var c = 0; c < 14; c++) {
    var dy = Math.round(Math.sin(t * 5 - c * 0.5) * 1.2), fx = x + 1 + c, fy = G - 36 + dy;
    p.r(fx, fy, 1, 9, '#fcfcfc'); p.r(fx, fy + 1, 1, 1, '#3cbcfc'); p.r(fx, fy + 7, 1, 1, '#3cbcfc');
    if (c === 3 || c === 6 || c === 9 || c === 12) { p.r(fx, fy + 3, 1, 3, '#f83800'); p.r(fx - 1, fy + 4, 3, 1, '#f83800'); }
  }
};
/* ---------- Chicago river crossing: the link between areas ---------- */
/* the bridge railing along the far edge of the road, shown where the link is */
function drawLinkRail(p, blocks, riderWorld, riderX, kx, pScroll, L, maxTZ) {
  var c = cs(L.rail.c), hi = cs(L.rail.hi), dk = cs(L.rail.sh || L.rail.c);
  for (var sx = 0; sx < W; sx++) {
    var w = linkW(sceneAt(blocks, riderWorld + (sx - riderX) * kx, maxTZ), L);
    if (w <= 0) continue;
    var u = Math.floor(pScroll + sx);
    for (var y = G - 11; y < G; y++) {
      if (w < 1 && bay(sx, y) >= w) continue;
      var dy = y - (G - 11), col = null;
      if (md(u, 36) < 2) col = dy === 0 ? hi : c;
      else if (dy === 0) col = hi; else if (dy === 1 || dy === 10) col = c;
      else if (md(u + dy, 9) === 0 || md(u - dy, 9) === 0) col = dk;
      if (col) p.r(sx, y, 1, 1, col);
    }
  }
}
/* a limestone bridge house with a copper roof at each end of the bridge */
function bridgeHouse(p, x, t, side) {
  var s = '#fce0a8', s2 = '#e4c890', d = '#ac7c00', cu = '#00a800', cu2 = '#005800', y = G;
  p.r(x - 11, y - 30, 22, 30, s); p.r(x - 11, y - 30, 3, 30, s2); p.r(x + 9, y - 30, 2, 30, s2);
  for (var k = 0; k < 4; k++) p.r(x - 11, y - 25 + k * 7, 22, 1, s2);
  p.r(x - 13, y - 32, 26, 3, d); p.r(x - 12, y - 33, 24, 1, s);
  p.tri(x, y - 46, 12, 13, cu); p.r(x - 12, y - 34, 24, 1, cu2); p.r(x - 1, y - 50, 2, 5, cu2); p.r(x - 2, y - 52, 4, 2, '#f8b800');
  for (var w = 0; w < 2; w++) { p.r(x - 7 + w * 9, y - 26, 5, 8, '#0058f8'); p.r(x - 7 + w * 9, y - 26, 5, 1, d); p.r(x - 5 + w * 9, y - 26, 1, 8, s); }
  p.r(x - 3, y - 12, 6, 12, '#503000'); p.ell(x, y - 12, 3, 2, '#503000'); p.r(x + 1, y - 7, 1, 1, '#f8b800');
  // the bridge's lift seam and its warning light
  p.r(side ? x + 13 : x - 15, y - 3, 2, 3, '#000000');
  p.r(side ? x + 12 : x - 14, y - 36, 2, 2, md(Math.floor(t * 2), 2) ? '#f83800' : '#881400');
}
/* an architecture tour boat on the river */
function drawBoat(p, x, t) {
  var y = G - 19 + Math.round(Math.sin(t * 2) * 0.6);
  p.r(x, y + 4, 44, 4, '#fcfcfc'); p.r(x + 2, y + 8, 40, 1, '#0058f8'); p.r(x + 44, y + 5, 3, 3, '#fcfcfc'); p.r(x - 2, y + 4, 2, 2, '#fcfcfc');
  p.r(x + 6, y, 30, 4, '#0058f8'); p.r(x + 6, y, 30, 1, '#3cbcfc');
  for (var k = 0; k < 7; k++) p.r(x + 8 + k * 4, y + 2 + (k % 2), 2, 2, ['#f83800', '#fca044', '#f8b800', '#fcfcfc'][k % 4]);
  p.r(x + 38, y - 4, 1, 4, '#000000'); p.r(x + 39, y - 4, 4, 2, '#f83800');
  for (var w = 0; w < 4; w++) p.r(x - 6 - w * 5, y + 9, 3, 1, '#00e8d8');
}
/* ---------- Neon city props, flying traffic and the hologram ---------- */
var NEONS = ['#ff3fd2', '#22e6ff', '#ffe600', '#ff2b4a'];
function steam(p, x, y, t, n) {
  for (var s = 0; s < n; s++) { var ph = md(t * 0.9 + s / n, 1); p.ell(x + Math.sin(t * 2 + s * 2) * 2 + ph * 3, y - ph * 18, 2 + ph * 3, 1 + ph * 2, 'rgba(220,220,255,' + (0.45 * (1 - ph)).toFixed(2) + ')'); }
}
ANIM.stall = function (p, x, t) {
  var y = G;
  p.r(x - 16, y - 12, 32, 12, '#120a22'); p.r(x - 16, y - 12, 32, 1, '#ff3fd2'); p.r(x - 14, y - 9, 28, 1, '#22e6ff');
  p.r(x - 15, y - 26, 1, 14, '#2a1a40'); p.r(x + 14, y - 26, 1, 14, '#2a1a40');
  for (var a = 0; a < 8; a++) p.r(x - 17 + a * 4.4, y - 28 + (a % 2), 5, 4, a % 2 ? '#ff3fd2' : '#2a0a3a');
  for (var l = 0; l < 3; l++) { var lx = x - 10 + l * 10, sw = Math.round(Math.sin(t * 2 + l) * 0.6); p.r(lx + sw, y - 24, 1, 2, '#2a1a40'); p.ell(lx + sw, y - 20, 3, 2, '#ff2b4a'); p.r(lx + sw - 1, y - 21, 2, 1, '#ffb0a0'); }
  p.r(x - 10, y - 15, 6, 3, '#e8e8f0'); p.r(x + 2, y - 15, 6, 3, '#e8e8f0'); steam(p, x - 7, y - 16, t, 3); steam(p, x + 5, y - 16, t + 0.4, 3);
  p.r(x - 13, y - 6, 3, 6, '#2a1a40'); p.r(x + 10, y - 6, 3, 6, '#2a1a40');
};
ANIM.vent = function (p, x, t) { p.r(x - 5, G - 1, 10, 2, '#2a2a3a'); for (var g = 0; g < 4; g++) p.r(x - 4 + g * 2.5, G - 1, 1, 2, '#05050a'); steam(p, x, G - 2, t, 5); };
ANIM.vsign = function (p, x, t) {
  var seed = Math.floor(x * 0.37), col = NEONS[md(seed, 4)], on = md(Math.floor(t * 4 + seed), 13) !== 0, h = 30;
  p.r(x, G - h, 1, h, '#2a1a40');
  p.r(x + 1, G - h - 4, 7, 28, '#0d0220'); if (on) { p.c.strokeStyle = col; p.c.lineWidth = 1; p.c.strokeRect(x + 1.5, G - h - 3.5, 6, 27); }
  for (var c = 0; c < 4; c++) for (var gy = 0; gy < 5; gy++) for (var gx = 0; gx < 3; gx++) if (on && glyphOn(seed * 11 + c, gx, gy)) p.r(x + 3 + gx, G - h - 2 + c * 6 + gy, 1, 1, '#ffffff');
};
ANIM.drone = function (p, x, t) {
  var y = G - 44 + Math.round(Math.sin(t * 3 + x) * 2);
  p.r(x - 3, y, 7, 2, '#2a2a3a'); p.r(x - 6, y - 1, 4, 1, '#5a5a6a'); p.r(x + 3, y - 1, 4, 1, '#5a5a6a');
  p.r(x, y + 2, 1, 1, md(Math.floor(t * 4), 2) ? '#ff2b4a' : '#22e6ff');
  p.c.fillStyle = 'rgba(34,230,255,0.12)'; p.c.beginPath(); p.c.moveTo(x, y + 2); p.c.lineTo(x - 8, G); p.c.lineTo(x + 9, G); p.c.closePath(); p.c.fill();
};
DECOR.vending = { w: 12, h: 22, draw: function (p) {
  p.r(0, 0, 12, 22, '#1a1030'); p.r(0, 0, 12, 1, '#22e6ff'); p.r(1, 2, 7, 12, '#0a2a3a');
  for (var r = 0; r < 4; r++) for (var c = 0; c < 3; c++) p.r(2 + c * 2, 3 + r * 3, 1, 2, NEONS[(r + c) % 4]);
  p.r(9, 4, 2, 3, '#ffe600'); p.r(9, 8, 2, 1, '#22e6ff'); p.r(2, 16, 8, 3, '#05050a'); p.r(0, 21, 12, 1, '#ff3fd2');
} };
/* hover cars crossing the sky in lanes, nearer ones bigger and faster */
function drawTraffic(p, t, scroll, wgt) {
  var n = Math.round(4 * wgt);
  for (var i = 0; i < n; i++) {
    var depth = 0.35 + hsh(i + 5) * 0.65, dir = i % 2 ? 1 : -1, sp = (30 + hsh(i + 2) * 60) * depth;
    var x = md(hsh(i + 9) * 460 + dir * t * sp - scroll * 0.35 * depth, 460) - 100, y = Math.round(14 + hsh(i * 1.7) * 52 + Math.sin(t + i) * 1);
    var w = depth > 0.7 ? 9 : 6, h = depth > 0.7 ? 3 : 2, tail = NEONS[i % 4];
    p.c.fillStyle = 'rgba(255,43,74,' + (0.25 + depth * 0.2).toFixed(2) + ')';
    if (dir > 0) p.c.fillRect(Math.round(x - 10 * depth - 6), y + 1, Math.round(10 * depth + 6), 1); else p.c.fillRect(Math.round(x + w), y + 1, Math.round(10 * depth + 6), 1);
    p.r(x, y, w, h, '#1a1030'); p.r(x + 1, y, w - 2, 1, tail);
    p.r(dir > 0 ? x + w - 1 : x, y + 1, 1, 1, '#fff7d0'); p.r(dir > 0 ? x : x + w - 1, y + 1, 1, 1, '#ff2b4a');
  }
}
/* a giant holographic koi swimming over the city, drawn on alternate rows like a projection */
function holoRow(p, cx, cy, r, col, hi) { for (var yy = -r; yy <= r; yy++) { var ry = Math.round(cy + yy); var hw = Math.sqrt(Math.max(0, r * r - yy * yy)) * 0.8; p.r(Math.round(cx - hw), ry, Math.round(hw * 2) + 1, 1, (ry & 1) ? col : hi); } }
function drawKoi(p, t, wgt) {
  var c = p.c, x = md(t * 14, W + 220) - 80, y = 38 + Math.sin(t * 0.6) * 6;
  c.save(); c.globalAlpha = 0.55 * wgt;
  c.fillStyle = 'rgba(34,230,255,0.08)'; c.beginPath(); c.moveTo(x - 14, y + 6); c.lineTo(x - 40, G - 24); c.lineTo(x + 8, G - 24); c.closePath(); c.fill();
  var segs = [];
  for (var s = 0; s <= 12; s++) segs.push([x - s * 2.6, y + Math.sin(t * 3 - s * 0.45) * 2.6 * (s / 12)]);
  var tl = segs[12], fy = Math.sin(t * 3 - 6) * 3;
  c.fillStyle = '#9ff8ff'; c.beginPath(); c.moveTo(tl[0] + 2, tl[1]); c.lineTo(tl[0] - 9, tl[1] - 7 + fy); c.lineTo(tl[0] - 5, tl[1] + fy * 0.3); c.lineTo(tl[0] - 9, tl[1] + 7 + fy); c.closePath(); c.fill();
  var f = segs[3]; c.beginPath(); c.moveTo(f[0], f[1] + 3); c.lineTo(f[0] - 6, f[1] + 9 + Math.sin(t * 4) * 1.5); c.lineTo(f[0] - 3, f[1] + 3); c.closePath(); c.fill();
  c.beginPath(); c.moveTo(f[0] + 1, f[1] - 4); c.lineTo(f[0] - 7, f[1] - 9); c.lineTo(f[0] - 5, f[1] - 4); c.closePath(); c.fill();
  for (var s = 12; s >= 0; s--) {
    var r = s < 2 ? 5 + s : Math.max(1.5, 7 - (s - 2) * 0.55);
    var spot = (s === 2 || s === 3 || s === 7 || s === 8);
    holoRow(p, segs[s][0], segs[s][1], r, spot ? '#ff3fd2' : '#22e6ff', spot ? '#ff9be8' : '#9ff8ff');
  }
  p.r(Math.round(x + 1), Math.round(y - 2), 2, 2, '#ffffff'); p.r(Math.round(x + 3), Math.round(y + 2), 2, 1, '#062a33');
  if (md(Math.floor(t * 9), 17) === 0) { c.globalAlpha = 0.35 * wgt; p.r(x - 50, y - 8 + md(Math.floor(t * 40), 16), 60, 1, '#ffffff'); }
  c.restore();
}
/* ---------- Japanese street life: torii, yatai, lanterns, petals, maglev ---------- */
function torii(p, x, h, w, red, glow, beam) {
  var y = G, half = Math.floor(w / 2);
  p.r(x - half + 3, y - h + 6, 3, h - 6, red); p.r(x + half - 6, y - h + 6, 3, h - 6, red);
  p.r(x - half + 2, y - 3, 5, 3, beam); p.r(x + half - 7, y - 3, 5, 3, beam);
  p.r(x - half, y - h + 1, w, 3, red); p.r(x - half - 2, y - h - 1, w + 4, 2, beam); p.r(x - half - 3, y - h - 2, 3, 1, beam); p.r(x + half, y - h - 2, 3, 1, beam);
  p.r(x - half + 1, y - h + 8, w - 2, 2, red); p.r(x - 1, y - h + 4, 2, 4, red);
  if (glow) { p.r(x - half, y - h + 4, w, 1, glow); p.r(x - half + 5, y - h + 10, 1, h - 10, glow); p.r(x + half - 4, y - h + 10, 1, h - 10, glow); }
}
ANIM.torii = function (p, x, t) { torii(p, x, 34, 26, '#c01020', md(Math.floor(t * 3 + x), 11) ? '#ff2b4a' : null, '#1a0a10'); };
function chochin(p, x, y, col, lit) { p.r(x - 1, y - 3, 3, 1, '#1a0a10'); p.ell(x, y, 2, 2, col); p.r(x - 1, y, 3, 1, lit); p.r(x - 1, y + 3, 3, 1, '#1a0a10'); }
ANIM.yatai = function (p, x, t) {
  var y = G;
  p.r(x - 15, y - 11, 30, 9, '#6a3a1a'); p.r(x - 15, y - 11, 30, 1, '#a86a3a'); p.r(x - 13, y - 8, 26, 1, '#4a2410');
  p.r(x - 14, y - 30, 2, 19, '#4a2410'); p.r(x + 12, y - 30, 2, 19, '#4a2410');
  p.r(x - 17, y - 32, 34, 3, '#2a1a10'); p.r(x - 16, y - 33, 32, 1, '#6a3a1a');
  for (var n = 0; n < 4; n++) { p.r(x - 12 + n * 6.5, y - 29, 6, 8, '#c01020'); p.r(x - 10 + n * 6.5, y - 27, 2, 3, '#ffffff'); }
  chochin(p, x - 17, y - 24 + Math.round(Math.sin(t * 2) * 0.5), '#ff2b4a', '#ffd0a0'); chochin(p, x + 17, y - 24 + Math.round(Math.sin(t * 2 + 1) * 0.5), '#ff2b4a', '#ffd0a0');
  p.r(x - 6, y - 14, 5, 3, '#e8e8f0'); p.r(x + 2, y - 14, 5, 3, '#1a1a1a'); steam(p, x - 4, y - 15, t, 3);
  p.disc(x - 9, y - 1, 1, '#2a1a10'); p.disc(x + 9, y - 1, 1, '#2a1a10'); p.r(x - 11, y - 5, 4, 1, '#c01020'); p.r(x + 7, y - 5, 4, 1, '#c01020');
};
/* strings of paper lanterns across the top of the street, two depths */
function drawLanterns(p, t, scroll, wgt) {
  var c = p.c; c.save(); c.globalAlpha = Math.min(1, wgt);
  [[0.9, 12, 96]].forEach(function (L, li) {
    var span = L[2], off = md(scroll * L[0], span);
    for (var x0 = -off - span; x0 < W + span; x0 += span) {
      for (var k = 0; k <= span; k += 2) { var u = k / span * 2 - 1, yy = L[1] + Math.round((1 - u * u) * 7); p.r(x0 + k, yy, 2, 1, '#1a0a10'); }
      for (var j = 1; j < 4; j++) {
        var kk = j * span / 4, uu = kk / span * 2 - 1, ly = L[1] + Math.round((1 - uu * uu) * 7) + 4 + Math.round(Math.sin(t * 2 + j + x0) * 0.6);
        chochin(p, Math.round(x0 + kk), ly, (j + li) % 3 ? '#ff2b4a' : '#ffffff', (j + li) % 3 ? '#ffd0a0' : '#ffe8c0');
      }
    }
  });
  c.restore();
}
function drawSakura(p, t, wgt) {
  var n = Math.round(22 * wgt);
  for (var i = 0; i < n; i++) {
    var sp = 10 + hsh(i * 3.1) * 14, x = md(hsh(i) * 320 - t * sp * 1.4 + Math.sin(t * 1.5 + i) * 6, 320) - 30, y = md(hsh(i * 2.3) * 170 + t * sp, 170) - 14;
    p.r(x, y, md(Math.floor(t * 5 + i), 3) ? 2 : 1, 1, i % 3 ? '#ffb0d8' : '#ff80c0');
  }
}
/* a sleek maglev sliding along the skyway */
function drawMaglev(p, x, y, t) {
  var len = 150, c = p.c;
  c.fillStyle = 'rgba(34,230,255,0.18)'; c.fillRect(Math.round(x - 4), y + 8, len + 18, 2);
  p.r(x, y, len, 8, '#f0f4ff'); p.r(x, y + 6, len, 2, '#b8c0d8');
  for (var k = 0; k < 10; k++) { p.r(x + k, y + 8 - Math.min(8, k + 2), 1, Math.min(8, k + 2), '#05010a'); }
  p.r(x + 1, y + 1, 14, 4, '#f0f4ff'); p.r(x + 4, y + 2, 8, 2, '#0a1a30');
  p.r(x + 12, y + 2, len - 14, 2, '#0a1a30'); for (var w = 16; w < len - 2; w += 4) p.r(x + w, y + 2, 2, 2, md(w + Math.floor(t * 2), 9) ? '#fff3c0' : '#22e6ff');
  p.r(x + 6, y + 5, len - 6, 1, '#22e6ff'); for (var cz = 48; cz < len; cz += 48) p.r(x + cz, y, 1, 8, '#8a92a8');
  p.r(x + 1, y + 4, 2, 1, '#fff3c0');
}
/* each area's way out to the link and the next area's way in */
function drawGate(p, key, x, t, side, S) {
  if (CITY_GATE[key]) { CITY_GATE[key](p, x, t, side); return; }
  if (key === 'chicago') { bridgeHouse(p, x, t, side); return; }
  if (key === 'neon') {
    var acc = S && S.ground && S.ground.r1 ? cs(S.ground.r1) : '#ff2b4a';
    torii(p, x, 56, 46, '#d01828', '#ff2b4a', '#12060a');
    // a hanging plaque of made-up glyphs, lit in the colour of the area it belongs to
    p.r(x - 4, G - 46, 9, 16, '#0d0220'); p.c.strokeStyle = acc; p.c.lineWidth = 1; p.c.strokeRect(x - 3.5, G - 45.5, 8, 15);
    for (var cc = 0; cc < 2; cc++) for (var gy = 0; gy < 5; gy++) for (var gx = 0; gx < 3; gx++) if (glyphOn(side * 31 + cc + 7, gx, gy)) p.r(x - 1 + gx, G - 44 + cc * 7 + gy, 1, 1, '#ffffff');
    // stone lanterns either side
    [-30, 30].forEach(function (dx) {
      var lx = x + dx; p.r(lx - 4, G - 3, 9, 3, '#3a3a4a'); p.r(lx - 1, G - 12, 3, 9, '#3a3a4a'); p.r(lx - 4, G - 19, 9, 7, '#2a2a3a');
      p.r(lx - 2, G - 17, 5, 3, md(Math.floor(t * 5 + dx), 7) ? '#ffd27a' : '#ff9a3c'); p.tri(lx, G - 24, 6, 5, '#3a3a4a'); p.r(lx, G - 26, 1, 2, '#3a3a4a');
    });
  }
}

/* ---------- the riders you can pick ---------- */
var NES_PAL = ['#7c7c7c', '#0000fc', '#0000bc', '#4428bc', '#940084', '#a80020', '#a81000', '#881400', '#503000', '#007800', '#006800', '#005800', '#004058', '#000000',
  '#bcbcbc', '#0078f8', '#0058f8', '#6844fc', '#d800cc', '#e40058', '#f83800', '#e45c10', '#ac7c00', '#00b800', '#00a800', '#00a844', '#008888',
  '#f8f8f8', '#3cbcfc', '#6888fc', '#9878f8', '#f878f8', '#f85898', '#f87858', '#fca044', '#f8b800', '#b8f818', '#58d854', '#58f898', '#00e8d8', '#787878',
  '#fcfcfc', '#a4e4fc', '#b8b8f8', '#d8b8f8', '#f8b8f8', '#f8a4c0', '#f0d0b0', '#fce0a8', '#f8d878', '#d8f878', '#b8f8b8', '#b8f8d8', '#00fcfc', '#545454'];
function snapNes(c) {
  if (typeof c !== 'string' || c[0] !== '#') return c;
  var a = hx(c), best = c, bd = 1e9;
  for (var i = 0; i < NES_PAL.length; i++) {
    var b = hx(NES_PAL[i]), dr = a[0] - b[0], dg = a[1] - b[1], db = a[2] - b[2], d = 3 * dr * dr + 4 * dg * dg + 2 * db * db;
    if (d < bd) { bd = d; best = NES_PAL[i]; }
  }
  return best;
}
var RIDERS = [
  { key: 'redteam', name: 'Red team', about: 'Red team kit with white bands, on a blue road bike', bike: 'road', head: 'aero', stripes: true,
    pal: { jersey: '#d42a2a', jersey2: '#ffffff', accent: '#ffffff', shorts: '#141414', skin: '#f0c49a', skin2: '#c8906a', helmet: '#ffffff', helmet2: '#b0b0b8', frame: '#2a5a9a', frame2: '#16305a', tire: '#101010', rim: '#d8d8d8', shoe: '#ffffff' } },
  { key: 'beard', name: 'Bearded rouleur', about: 'Orange and navy kit, red beard, green bike', bike: 'road', head: 'aero', face: 'beard',
    pal: { jersey: '#f07020', jersey2: '#ffc890', accent: '#1f3a8a', shorts: '#1f3a8a', skin: '#ffd0a8', skin2: '#d89a70', hair: '#7a3a14', helmet: '#1f3a8a', helmet2: '#10204a', frame: '#30c080', frame2: '#18704a', tire: '#101010', rim: '#d8d8d8', shoe: '#1f3a8a' } },
  { key: 'champ', name: 'National champ', about: 'White and red skinsuit on a black time trial bike with a disc wheel', bike: 'tt', head: 'tt', pose: 'tt', stripes: true,
    pal: { jersey: '#ffffff', jersey2: '#e02020', accent: '#e02020', shorts: '#ffffff', skin: '#ffd5b8', skin2: '#e0a080', helmet: '#e02020', helmet2: '#901010', visor: '#ffd23f', frame: '#1a1a1e', frame2: '#40444c', tire: '#000000', rim: '#40444c', disc: '#1a1a1e', shoe: '#ffffff' } },
  { key: 'sprinter', name: 'Sprinter', about: 'Big legs, rainbow-band jersey, gold bike', bike: 'road', head: 'aero', build: 1, bands: true,
    pal: { jersey: '#ffffff', jersey2: '#e0e0e0', accent: '#101010', shorts: '#101010', skin: '#6b4226', skin2: '#4a2c18', helmet: '#101010', helmet2: '#4a4a4a', frame: '#f8c838', frame2: '#a88010', tire: '#000000', rim: '#101010', shoe: '#ffffff' } },
  { key: 'goldbot', name: 'Gold bot', about: 'Gold robot with a blue visor, on a black bike', bike: 'road', head: 'robot',
    pal: { jersey: '#e8b830', jersey2: '#fff0a0', accent: '#30a0ff', shorts: '#8a6a10', skin: '#c89a20', skin2: '#8a6a10', helmet: '#e8b830', helmet2: '#8a6a10', eye: '#30c8ff', frame: '#1a1a1a', frame2: '#3a3a3a', tire: '#000000', rim: '#3a3a3a', shoe: '#8a6a10' } },
  { key: 'lakefront', name: 'Lakefront kit', about: 'White kit with Chicago flag blue bands and a red star, on a navy bike', bike: 'road', head: 'aero', stripes: true, emblem: true,
    pal: { jersey: '#ffffff', jersey2: '#41b6e6', accent: '#e4002b', shorts: '#0b1f3a', skin: '#f0c49a', skin2: '#c8906a', helmet: '#e4002b', helmet2: '#8a0018', frame: '#0b1f3a', frame2: '#26466e', tire: '#101010', rim: '#d8d8d8', shoe: '#ffffff' } },
  { key: 'climber', name: 'Polka dot climber', about: 'White jersey with red dots, light and quick, on a red bike', bike: 'road', head: 'aero', slim: true, dots: true,
    pal: { jersey: '#ffffff', jersey2: '#f2f2f2', accent: '#e01020', shorts: '#141414', skin: '#ffd5b8', skin2: '#e0a080', helmet: '#ffffff', helmet2: '#c8c8d0', frame: '#e01020', frame2: '#8a0810', tire: '#101010', rim: '#d8d8d8', shoe: '#e01020' } },
  { key: 'bleu', name: 'Montréal bleu', about: 'Deep blue kit with white bands and a red trim, on a white bike', bike: 'road', head: 'aero', stripes: true, socks: true,
    pal: { jersey: '#003da5', jersey2: '#ffffff', accent: '#e4002b', shorts: '#001a4a', skin: '#f0c49a', skin2: '#c8906a', helmet: '#003da5', helmet2: '#001a4a', frame: '#ffffff', frame2: '#b0b0b8', tire: '#101010', rim: '#003da5', shoe: '#ffffff', sock: '#ffffff' } },
  { key: 'champion', name: 'Grant Park gold', about: 'All-gold finisher kit with a red cape, on a gold bike', bike: 'road', head: 'aero', cape: true, emblem: true,
    pal: { jersey: '#f8c838', jersey2: '#fff0a0', accent: '#e01020', shorts: '#a87810', skin: '#f0c49a', skin2: '#c8906a', helmet: '#f8c838', helmet2: '#a87810', frame: '#f8c838', frame2: '#a87810', tire: '#101010', rim: '#fff0a0', shoe: '#f8c838', cape: '#e01020', cape2: '#8a0810' } },
];
function riderSpec(key) { for (var i = 0; i < RIDERS.length; i++) if (RIDERS[i].key === key) return RIDERS[i]; return RIDERS[0]; }
var riderColCache = {};
function riderColors(R, th) {
  var k = th.key + ':' + R.key;
  if (riderColCache[k]) return riderColCache[k];
  var C = {}, base = th.rider, n;
  for (n in base) C[n] = base[n];
  if (!R.theme) for (n in R.pal) C[n] = th.mode === 'nes' ? snapNes(R.pal[n]) : R.pal[n];
  var def = { visor: C.accent, cap: C.helmet, cap2: C.helmet2, hair: '#3a2414', bag: C.accent, bag2: C.shorts, strap: '#101010', pack: C.accent, pack2: C.shorts, sock: '#ffffff', cape: C.accent, cape2: C.shorts, eye: C.accent, disc: C.frame2, bottle: '#e8e8e8' };
  for (n in def) if (C[n] === undefined) C[n] = th.mode === 'nes' ? snapNes(def[n]) : def[n];
  riderColCache[k] = C; return C;
}
function bandAcross(p, hx0, hy0, x1, y1, u, half, col) {
  var dx = x1 - hx0, dy = y1 - hy0, len = Math.sqrt(dx * dx + dy * dy) || 1, nx = -dy / len, ny = dx / len;
  var cx = hx0 + dx * u, cy = hy0 + dy * u;
  p.line(cx - nx * half, cy - ny * half, cx + nx * half, cy + ny * half, col, 1);
}
/* the player, facing right. phase = crank angle; hard = on the drops; done = coasting, arms up; R = which rider */
function drawRider(p, C, phase, hard, done, t, R) {
  R = R || RIDERS[0];
  var rx = 12, fx = 35, ay = 35, bbx = 22, bby = 36, cr = 4, big = R.build ? 1 : 0, torsoW = R.slim ? 5 : 6 + big;
  var bob = hard ? Math.round(Math.sin(phase * 2) * 0.6) : 0;
  var hipX = 19, hipY = 20 + bob, shX, shY, hdX, hdY, handX, handY;
  if (R.pose === 'tt') { shX = 31; shY = 17 + bob; hdX = 35; hdY = 13 + bob; handX = 40; handY = 20; }
  else if (R.pose === 'upright') { shX = hard ? 29 : 27; shY = (hard ? 13 : 11) + bob; hdX = hard ? 32 : 30; hdY = (hard ? 8 : 6) + bob; handX = 34; handY = 18; }
  else { shX = hard ? 30 : 28; shY = (hard ? 16 : 13) + bob; hdX = hard ? 34 : 32; hdY = (hard ? 12 : 9) + bob; handX = hard ? 36 : 35; handY = hard ? 25 : 22; }
  if (done) { shX = 26; shY = 11; hdX = 29; hdY = 6; }
  var pNear = [bbx + Math.cos(phase) * cr, bby + Math.sin(phase) * cr], pFar = [bbx - Math.cos(phase) * cr, bby - Math.sin(phase) * cr];
  // cape, behind everything
  if (R.cape) {
    var reach = done ? 9 : hard ? 18 : 13, spd = hard ? 16 : 8;
    for (var ck = 0; ck < 5; ck++) {
      var wv = Math.sin(t * spd - ck * 0.8) * (hard ? 2.2 : 1.4);
      p.line(shX - 1, shY + ck, shX - reach - ck, shY + 2 + ck * 1.3 + wv + (done ? 6 : 0), ck < 4 ? C.cape : C.cape2, 2);
    }
  }
  // far leg
  var kf = ik(hipX, hipY, pFar[0], pFar[1], 11, 11);
  p.line(hipX, hipY, kf[0], kf[1], C.shorts2 || C.shorts, 3 + big); p.line(kf[0], kf[1], pFar[0], pFar[1] - 1, C.skin2, 2 + big);
  if (R.socks) p.line(kf[0] + (pFar[0] - kf[0]) * 0.6, kf[1] + (pFar[1] - kf[1]) * 0.6, pFar[0], pFar[1] - 1, C.sock, 2);
  p.r(pFar[0] - 1, pFar[1] - 1, 3, 2, C.shoe2 || C.frame2);
  // bike
  drawBike(p, C, R.bike, phase, rx, fx, ay, bbx, bby);
  // near leg + crank
  p.line(bbx, bby, pNear[0], pNear[1], '#303030', 1);
  var kn = ik(hipX, hipY, pNear[0], pNear[1], 11, 11);
  p.line(hipX, hipY, kn[0], kn[1], C.shorts, 4 + big); p.line(kn[0], kn[1], pNear[0], pNear[1] - 1, C.skin, 3 + big);
  if (R.pose === 'upright' && !done) p.line(hipX, hipY + 1, kn[0] - 1, kn[1] + 1, C.shorts, 5); // baggy shorts
  p.r(kn[0] - 1, kn[1] + 2, 3, 1, C.skin2);
  if (R.socks) p.line(kn[0] + (pNear[0] - kn[0]) * 0.55, kn[1] + (pNear[1] - kn[1]) * 0.55, pNear[0], pNear[1] - 1, C.sock, 3);
  p.r(pNear[0] - 2, pNear[1] - 2, 5, 3, C.shoe);
  // torso and what is printed on it
  p.line(hipX - 1, hipY, shX, shY, C.jersey, torsoW);
  p.line(hipX + 1, hipY - 3, shX + 1, shY + 1, C.jersey2, 1);
  p.line(hipX - 2, hipY + 1, shX - 2, shY + 2, C.accent, 1);
  if (R.stripes) { bandAcross(p, hipX, hipY, shX, shY, 0.55, 3, C.jersey2); bandAcross(p, hipX, hipY, shX, shY, 0.72, 3, C.jersey2); }
  if (R.bands) { var bc = R.bandCols || ['#1f5fd8', '#e02020', '#101010', '#f8d020', '#20a040']; for (var bi = 0; bi < 5; bi++) bandAcross(p, hipX, hipY, shX, shY, 0.5 + bi * 0.07, 3, bc[bi]); }
  if (R.dots) { var du = [[0.25, -1], [0.45, 1.5], [0.6, -1.5], [0.8, 1]]; for (var di = 0; di < du.length; di++) { var ddx = shX - hipX, ddy = shY - hipY; p.r(hipX + ddx * du[di][0] + du[di][1], hipY + ddy * du[di][0] + du[di][1] * 0.5, 2, 2, C.accent); } }
  if (R.emblem) { var ex0 = hipX + (shX - hipX) * 0.7, ey0 = hipY + (shY - hipY) * 0.7; p.r(ex0, ey0, 3, 3, C.accent); p.r(ex0 + 1, ey0 + 1, 1, 1, C.jersey); }
  p.r(hipX - 3, hipY - 1, 5, 4, C.shorts);
  var tdx = shX - hipX, tdy = shY - hipY, tl = Math.sqrt(tdx * tdx + tdy * tdy) || 1, bnx = tdy / tl, bny = -tdx / tl;
  if (R.pack) { var pcx = hipX + tdx * 0.55 + bnx * 4, pcy = hipY + tdy * 0.55 + bny * 4; p.r(pcx - 3, pcy - 4, 6, 8, C.pack); p.r(pcx - 3, pcy - 4, 6, 1, C.pack2); p.r(pcx - 2, pcy + 1, 4, 2, C.pack2); }
  if (R.bag) { p.line(shX - 1, shY + 1, hipX + 3, hipY + 1, C.strap, 1); var bgx = hipX - 6 + bnx * 2, bgy = hipY - 4 + bny * 2; p.r(bgx, bgy, 7, 6, C.bag); p.r(bgx, bgy, 7, 2, C.bag2); p.r(bgx + 3, bgy + 2, 1, 1, '#101010'); }
  // arms
  var armW = 3 + big;
  if (done) {
    p.line(shX, shY, shX + 3, shY - 7, C.jersey, armW); p.line(shX + 3, shY - 7, shX + 4, shY - 12, C.skin, 2);
    p.line(shX - 1, shY, shX - 5, shY - 7, C.jersey, armW); p.line(shX - 5, shY - 7, shX - 6, shY - 12, C.skin, 2);
  } else if (R.pose === 'tt') {
    p.line(shX, shY, 33, 21, C.jersey, armW); p.line(33, 21, handX, handY, C.jersey, 2); p.r(handX - 1, handY - 1, 2, 2, C.skin);
  } else {
    var elX = (shX + handX) / 2 + 1, elY = (shY + handY) / 2 + 2;
    p.line(shX, shY, elX, elY, C.jersey, armW); p.line(elX, elY, handX, handY, C.skin, 2); p.r(handX - 1, handY - 1, 2, 2, C.glove || C.jersey2);
  }
  drawHead(p, C, R, hdX, hdY, hard, t);
}
function drawBike(p, C, kind, phase, rx, fx, ay, bbx, bby) {
  var wa = phase * 1.6, k;
  if (kind === 'tt') {
    p.disc(rx, ay, 7, C.tire); p.disc(rx, ay, 5, C.disc); p.r(rx - 3, ay - 3, 2, 1, C.rim); p.r(rx - 1, ay - 1, 2, 2, C.frame2);
    p.ring(fx, ay, 7, C.tire); p.ring(fx, ay, 6, C.tire); p.ring(fx, ay, 5, C.rim); p.ring(fx, ay, 4, C.rim);
    for (k = 0; k < 3; k++) { var a0 = wa + k * 2.094; p.line(fx, ay, fx + Math.cos(a0) * 3, ay + Math.sin(a0) * 3, C.rim); }
  } else if (kind === 'mtb') {
    wheel(p, rx, ay, 7, wa, C); wheel(p, fx, ay, 7, wa, C);
    for (k = 0; k < 10; k++) { var a1 = wa * 0.5 + k * 0.628; p.r(rx + Math.cos(a1) * 7.6, ay + Math.sin(a1) * 7.6, 1, 1, C.tire); p.r(fx + Math.cos(a1) * 7.6, ay + Math.sin(a1) * 7.6, 1, 1, C.tire); }
  } else if (kind === 'fixie') {
    wheel(p, rx, ay, 7, wa, C); wheel(p, fx, ay, 7, wa, C); p.ring(rx, ay, 4, C.rim); p.ring(fx, ay, 4, C.rim);
  } else { wheel(p, rx, ay, 7, wa, C); wheel(p, fx, ay, 7, wa, C); }
  var th = kind === 'steel' ? 1 : 2;
  p.line(rx, ay, bbx, bby, C.frame2, th); p.line(rx, ay, 19, 22, C.frame2, 1);
  if (kind === 'mtb') {
    p.line(bbx, bby, 18, 21, C.frame, 2); p.line(18, 24, 31, 20, C.frame, 2); p.line(bbx, bby, 32, 25, C.frame, 3);
    p.line(31, 20, 32, 25, C.frame, 2); p.line(32, 25, fx, ay, '#5a5a5a', 3); p.line(32, 25, fx, ay, '#8a8a8a', 1);
    p.r(15, 19, 6, 2, '#202020');
    p.line(31, 20, 33, 17, '#303030', 1); p.r(32, 16, 4, 2, '#303030');
  } else {
    p.line(bbx, bby, 18, 21, C.frame, th); p.line(18, 22, 31, 23, C.frame, th); p.line(bbx, bby, 32, 27, C.frame, th);
    p.line(31, 22, 33, 28, C.frame, th); p.line(33, 28, fx, ay, C.frame2, th);
    p.r(15, 19, 6, 2, '#202020');
    if (kind === 'tt') { p.line(31, 21, 35, 21, '#303030', 1); p.line(33, 20, 41, 19, '#303030', 1); p.r(32, 20, 3, 1, '#505050'); }
    else if (kind === 'fixie') { p.line(31, 21, 35, 20, '#303030', 1); p.line(35, 20, 37, 18, '#303030', 1); }
    else { p.line(31, 21, 34, 20, '#303030', 1); p.line(34, 20, 36, 21, '#303030', 2); p.line(36, 21, 36, 24, '#303030', 1); p.line(36, 24, 34, 25, '#303030', 1); }
    if (kind === 'steel') { p.r(25, 29, 2, 4, C.bottle); p.r(25, 28, 2, 1, '#505050'); }
  }
  p.disc(bbx, bby, 3, C.frame2); p.disc(bbx, bby, 2, C.rim);
}
function drawHead(p, C, R, hdX, hdY, hard, t) {
  var h = R.head || 'aero';
  if (h === 'robot') {
    p.r(hdX - 3, hdY - 3, 7, 7, C.helmet); p.r(hdX - 3, hdY - 3, 7, 1, C.jersey2); p.r(hdX - 3, hdY + 3, 7, 1, C.helmet2);
    p.r(hdX, hdY - 1, 5, 3, '#14141c'); var ep = Math.floor(t * 4) % 3; p.r(hdX + 1 + ep, hdY, 2, 1, C.eye);
    p.r(hdX - 1, hdY - 6, 1, 3, C.helmet2); p.r(hdX - 2, hdY - 7, 3, 1, Math.floor(t * 2) % 2 ? C.eye : C.helmet2);
    p.r(hdX - 1, hdY + 4, 3, 2, C.skin2);
    return;
  }
  // face, ear and neck
  p.disc(hdX, hdY + 1, 3, C.skin); p.r(hdX + 2, hdY + 1, 2, 3, C.skin); p.r(hdX + 3, hdY + 3, 1, 1, C.skin2);
  p.r(hdX - 2, hdY + 1, 2, 2, C.skin2); p.r(hdX - 1, hdY + 3, 2, 1, C.skin2);
  if (R.face === 'beard') { p.r(hdX, hdY + 3, 4, 2, C.hair); p.r(hdX - 1, hdY + 2, 2, 2, C.hair); }
  if (R.face === 'moustache') p.r(hdX + 2, hdY + 2, 3, 1, C.hair);
  if (R.hair === 'ponytail') { var w = Math.round(Math.sin(t * (hard ? 14 : 8))); p.line(hdX - 4, hdY, hdX - 7, hdY + 3 + w, C.hair, 2); p.line(hdX - 7, hdY + 3 + w, hdX - 9, hdY + 6 + w, C.hair, 1); p.r(hdX - 4, hdY - 1, 2, 2, C.accent); }
  if (h === 'capback' || h === 'casquette') {
    p.r(hdX + 2, hdY + 1, 1, 1, '#101018');
    p.ell(hdX - 1, hdY - 1, 4, 2, C.cap); p.r(hdX - 5, hdY, 9, 1, C.cap);
    if (h === 'capback') { p.r(hdX - 8, hdY, 4, 1, C.cap2); p.r(hdX - 1, hdY - 3, 2, 1, C.cap2); }
    else { p.r(hdX - 4, hdY - 1, 8, 1, C.cap2); p.r(hdX + 3, hdY - 2, 3, 1, C.cap); p.r(hdX + 3, hdY - 1, 3, 1, C.cap2); }
    return;
  }
  // glasses or mask
  if (h === 'mask') { p.r(hdX - 1, hdY, 6, 2, '#101018'); p.r(hdX + 2, hdY, 1, 1, '#ffffff'); }
  else if (h !== 'tt') { p.r(hdX + 1, hdY, 4, 2, '#101018'); p.r(hdX + 3, hdY, 1, 1, '#7fd8ff'); }
  if (h === 'tt') {
    p.ell(hdX - 2, hdY - 2, 5, 3, C.helmet); p.line(hdX - 5, hdY - 3, hdX - 11, hdY + 1, C.helmet, 2); p.line(hdX - 5, hdY - 1, hdX - 10, hdY + 2, C.helmet2, 1);
    p.r(hdX - 3, hdY - 4, 4, 1, C.accent); p.r(hdX, hdY - 1, 6, 3, C.visor); p.r(hdX + 1, hdY - 1, 4, 1, '#ffffff');
  } else if (h === 'aero') {
    p.ell(hdX - 1, hdY - 2, 4, 2, C.helmet); p.r(hdX - 6, hdY - 2, 3, 2, C.helmet); p.r(hdX - 7, hdY - 1, 2, 1, C.helmet2);
    p.r(hdX + 3, hdY - 2, 2, 1, C.helmet); p.r(hdX - 5, hdY - 1, 9, 1, C.helmet2);
    p.r(hdX - 3, hdY - 4, 2, 1, C.accent); p.r(hdX + 1, hdY - 4, 2, 1, C.accent); p.r(hdX - 1, hdY - 3, 1, 1, C.helmet2);
  } else {
    // round helmet; the mountain one has a peak
    p.ell(hdX - 1, hdY - 2, 4, 3, C.helmet); p.r(hdX - 5, hdY - 1, 9, 1, C.helmet2);
    p.r(hdX - 3, hdY - 4, 1, 1, C.helmet2); p.r(hdX, hdY - 5, 1, 1, C.helmet2); p.r(hdX - 2, hdY - 4, 1, 1, '#ffffff');
    if (h === 'mtb') { p.r(hdX + 2, hdY - 2, 5, 1, C.helmet2); p.r(hdX + 3, hdY - 3, 3, 1, C.helmet); }
  }
  if (hard && Math.floor(t * 3) % 4 === 0) p.r(hdX - 4, hdY - 6, 1, 2, '#9fdfff');
}

/* ---------- the near layer, in front of the rider ---------- */
var FG = { chicago: ['tuft', 'bollard', 'tuft', 'hydrant'], storm: ['tuft', 'fern', 'tuft', 'stone'], neon: ['pylon', 'tuft', 'pylon'],
  nyc: ['hydrant', 'tuft', 'bollard'], montreal: ['cone', 'tuft', 'hydrant'], london: ['pbollard', 'tuft', 'pbollard'], paris: ['potelet', 'tuft', 'potelet'],
  berlin: ['poller', 'tuft', 'poller'], tokyo: ['ypost', 'tuft', 'cone'], boston: ['granite', 'tuft', 'hydrant'] };
var FG_RED = { nyc: 1, montreal: 1, boston: 1 };
function fgSlot(i) { return hsh(i * 3.7) <= 0.55; }
// what stands in near slot i: never the same thing as the one just before it
function fgKind(i, kl, depth) {
  var ki = Math.floor(hsh(i * 9.1) * kl.length), kind = kl[ki];
  if (depth > 6) return kind;
  for (var pj = i - 1; pj >= i - 6; pj--) if (fgSlot(pj)) { var pk = fgKind(pj, kl, depth + 1); for (var n = 1; kind === pk && n < kl.length; n++) kind = kl[(ki + n) % kl.length]; break; }
  return kind;
}
function drawForeground(p, th, blocks, riderWorld, riderX, scroll, t, maxTZ, destX, done, kx) {
  kx = kx || 1;
  var kinds = FG[th.key] || FG.chicago, fs = scroll * 1.7, slot = 46;
  var first = Math.floor((fs - 30) / slot), last = first + Math.ceil(W / slot) + 2;
  for (var i = first; i <= last; i++) {
    var tall = false && hsh(i * 5.3 + 1) > 0.97 && hsh((i - 1) * 5.3 + 1) <= 0.97 && hsh((i - 2) * 5.3 + 1) <= 0.97, x = Math.round(i * slot + hsh(i * 2.1) * 20 - fs);
    if (!tall && hsh(i * 3.7) > 0.55) continue;
    if (x < -20 || x > W + 20) continue;
    var sc = sceneAt(blocks, riderWorld + (x - riderX) * kx, maxTZ), S = sc.f > 0.5 && sc.b ? sc.b : sc.a, Gd = S.ground;
    var dark = th.glow ? hx('#05010f') : mix(Gd.edge, [0, 0, 0], 0.5), mid = th.glow ? hx('#140828') : mix(Gd.bandC || Gd.c, [0, 0, 0], 0.35), hi = th.glow ? Gd.edge : (Gd.band2 || Gd.hi || Gd.c);
    var by = STRIP;
    if (tall) {
      // a post right by the camera, gone in a blink
      p.r(x, 0, 5, by, dark); p.r(x + 1, 0, 1, by, mid); if (th.glow) { p.r(x + 4, 0, 1, by, hi); p.r(x - 1, 20, 7, 3, hi); }
      else { p.r(x - 1, by - 6, 7, 6, dark); p.r(x - 1, 18, 7, 2, mid); }
      continue;
    }
    var kl = S.fg || kinds, kind = fgKind(i, kl, 0);
    if (kind === 'tuft') {
      for (var b = 0; b < 6; b++) { var bh = 6 + Math.floor(hsh(i * 13 + b) * 7), sway = Math.round(Math.sin(t * 3 + b + i) * 1); p.line(x + b * 2, by, x + b * 2 + sway + (b < 3 ? -1 : 1), by - bh, b % 2 ? dark : mid, 2); }
      if (th.glow) p.r(x + 4, by - 10, 2, 1, hi); else p.r(x + 5, by - 9, 1, 2, hi);
    } else if (kind === 'bollard') {
      p.r(x, by - 14, 6, 14, dark); p.r(x + 1, by - 14, 1, 14, mid); p.r(x - 1, by - 15, 8, 2, hi); p.r(x, by - 9, 6, 1, hi);
    } else if (kind === 'hydrant') {
      var hb = FG_RED[th.key] ? hx('#881400') : dark, hm = FG_RED[th.key] ? hx('#a81000') : mid;
      p.r(x + 1, by - 12, 6, 12, hb); p.r(x, by - 9, 8, 3, hb); p.r(x + 2, by - 14, 4, 2, hm); p.r(x + 2, by - 11, 1, 9, hm);
      if (FG_RED[th.key]) { p.r(x + 1, by - 12, 6, 1, hx('#bcbcbc')); p.r(x + 3, by - 8, 2, 1, hx('#f8b800')); }
    } else if (kind === 'flowers') {
      for (var fb = 0; fb < 5; fb++) { var fh = 4 + Math.floor(hsh(i * 7 + fb) * 5); p.line(x + fb * 2, by, x + fb * 2 + (fb < 2 ? -1 : 1), by - fh, mid, 1); p.r(x + fb * 2 + (fb < 2 ? -1 : 1), by - fh - 1, 2, 2, hx(fb % 2 ? '#f83800' : '#f8d878')); }
    } else if (kind === 'pbollard') {
      var k0 = hx('#101010'), k1 = hx('#383838'), gd = hx('#ac7c00');
      p.r(x + 1, by - 13, 5, 13, k0); p.r(x + 2, by - 13, 1, 13, k1); p.r(x, by - 15, 7, 2, k0); p.r(x + 2, by - 17, 3, 2, k0); p.r(x + 1, by - 10, 5, 1, gd); p.r(x, by - 2, 7, 2, k0);
    } else if (kind === 'potelet') {
      var b0 = hx('#3a2412'), b1 = hx('#6a4a2a');
      p.r(x + 2, by - 14, 3, 14, b0); p.r(x + 2, by - 14, 1, 14, b1); p.disc(x + 3.5, by - 15.5, 2.2, b0); p.r(x + 2, by - 17, 1, 1, b1); p.r(x + 1, by - 5, 5, 1, b0);
    } else if (kind === 'poller') {
      var pr0 = hx('#881400'), pw = hx('#bcbcbc');
      p.r(x + 1, by - 14, 5, 14, pr0); p.r(x + 1, by - 11, 5, 2, pw); p.r(x + 1, by - 6, 5, 2, pw); p.r(x + 2, by - 14, 1, 14, hx('#a81000')); p.r(x, by - 15, 7, 1, dark);
    } else if (kind === 'cone') {
      var co = hx('#c84c0c'), cw = hx('#bcbcbc');
      p.tri(x + 3.5, by - 1, 4, 12, co); p.r(x + 2, by - 8, 4, 2, cw); p.r(x - 1, by - 2, 10, 2, dark); p.r(x + 3, by - 12, 1, 9, hx('#e45c10'));
    } else if (kind === 'ypost') {
      var y0 = hx('#ac7c00'), y1 = hx('#f8b800');
      p.r(x + 1, by - 14, 4, 14, y0); p.r(x + 1, by - 14, 1, 14, y1); p.r(x + 1, by - 10, 4, 2, hx('#101010')); p.r(x, by - 15, 6, 1, dark);
    } else if (kind === 'granite') {
      var g0 = hx('#545454'), g1 = hx('#7c7c7c');
      p.r(x, by - 11, 8, 11, g0); p.r(x + 1, by - 12, 6, 1, g1); p.r(x + 1, by - 11, 2, 10, g1); p.r(x + 3, by - 7, 1, 1, dark); p.r(x + 6, by - 4, 1, 1, dark);
    } else if (kind === 'fern') {
      for (var f = 0; f < 5; f++) { var a = -2.6 + f * 0.55, len = 9 + (f % 2) * 3; p.line(x + 6, by, x + 6 + Math.cos(a) * len, by + Math.sin(a) * len + Math.sin(t * 2 + f) * 0.6, f % 2 ? mid : dark, 2); }
    } else if (kind === 'stone') {
      p.ell(x + 6, by - 3, 7, 4, dark); p.ell(x + 5, by - 4, 5, 2, mid); p.r(x + 3, by - 6, 2, 1, hi);
    } else if (kind === 'pylon') {
      p.r(x + 1, by - 16, 3, 16, dark); p.r(x, by - 18, 5, 3, hi); p.r(x + 4, by - 15, 1, 15, hi); p.r(x - 2, by - 2, 9, 2, dark);
    }
  }
}
/* ---------- world cities: street props (original pixel art) ---------- */
DECOR.taxi = { w: 28, h: 12, draw: function (p) {
  p.r(1, 5, 26, 5, '#f8b800'); p.r(6, 1, 14, 5, '#f8b800'); p.r(8, 2, 4, 3, '#a4e4fc'); p.r(13, 2, 5, 3, '#a4e4fc'); p.r(11, 0, 4, 1, '#fcfcfc');
  p.r(1, 7, 26, 1, '#000000'); for (var i = 0; i < 6; i++) p.r(3 + i * 4, 8, 2, 1, i % 2 ? '#000000' : '#fcfcfc');
  p.r(26, 5, 1, 2, '#fcfcfc'); p.r(1, 5, 1, 2, '#f83800'); p.disc(7, 10, 2, '#000000'); p.disc(21, 10, 2, '#000000'); p.r(7, 10, 1, 1, '#bcbcbc'); p.r(21, 10, 1, 1, '#bcbcbc');
} };
DECOR.subway = { w: 22, h: 22, draw: function (p) {
  p.r(2, 6, 1, 16, '#005800'); p.r(19, 6, 1, 16, '#005800'); p.disc(2, 4, 2, '#58d854'); p.disc(19, 4, 2, '#58d854'); p.r(1, 3, 1, 1, '#fcfcfc'); p.r(18, 3, 1, 1, '#fcfcfc');
  p.r(3, 14, 16, 1, '#005800'); for (var i = 0; i < 5; i++) p.r(4 + i * 3, 15, 1, 7, '#005800');
  p.r(6, 8, 10, 5, '#000000'); p.r(7, 9, 8, 3, '#fcfcfc'); p.r(8, 10, 6, 1, '#000000');
} };
DECOR.nycart = { w: 24, h: 28, draw: function (p) {
  p.r(11, 6, 1, 12, '#7c7c7c');
  for (var u = 0; u < 6; u++) { var b = Math.round(Math.sin((u + 0.5) / 6 * Math.PI) * 4); p.r(1 + u * 3.7, 6 - b, 4, 3 + b, u % 2 ? '#fcfcfc' : '#0058f8'); }
  p.r(2, 16, 20, 10, '#bcbcbc'); p.r(2, 16, 20, 1, '#fcfcfc'); p.r(4, 18, 16, 4, '#f8b800'); p.ell(8, 20, 3, 1, '#ac7c00'); p.ell(15, 20, 3, 1, '#ac7c00');
  p.disc(5, 26, 2, '#000000'); p.disc(19, 26, 2, '#000000');
} };
DECOR.fireescape = { w: 20, h: 40, draw: function (p) {
  for (var f = 0; f < 4; f++) { var y = 4 + f * 10; p.r(0, y, 20, 1, '#000000'); for (var i = 0; i < 6; i++) p.r(1 + i * 3, y - 4, 1, 4, '#000000'); p.line(4, y + 1, 15, y + 9, '#545454'); }
  p.r(0, 0, 1, 40, '#000000');
} };
DECOR.metromtl = { w: 12, h: 30, draw: function (p) {
  p.r(5, 10, 2, 20, '#545454'); p.r(0, 0, 12, 11, '#0058f8'); p.r(1, 1, 10, 9, '#0058f8');
  p.r(3, 2, 6, 1, '#fcfcfc'); p.r(5, 3, 2, 4, '#fcfcfc'); p.r(4, 6, 4, 1, '#fcfcfc'); p.r(5, 7, 2, 1, '#fcfcfc');
} };
DECOR.arret = { w: 12, h: 30, draw: function (p) {
  p.r(5, 10, 2, 20, '#7c7c7c'); p.disc(6, 6, 6, '#fcfcfc'); p.disc(6, 6, 5, '#f83800'); p.r(1, 5, 10, 3, '#f83800');
  p.r(2, 5, 1, 3, '#fcfcfc'); p.r(4, 5, 1, 3, '#fcfcfc'); p.r(6, 5, 1, 3, '#fcfcfc'); p.r(8, 5, 2, 1, '#fcfcfc'); p.r(9, 5, 1, 3, '#fcfcfc');
} };
DECOR.cone = { w: 8, h: 12, draw: function (p) {
  p.tri(4, 0, 3, 10, '#f87800'); p.r(2, 4, 5, 2, '#fcfcfc'); p.r(0, 10, 9, 2, '#f87800'); p.r(4, 0, 1, 1, '#fca044');
} };
DECOR.stairs = { w: 18, h: 26, draw: function (p) {
  // a Montréal outdoor staircase, curling up to a second-floor door
  for (var s = 0; s < 8; s++) { p.r(8 - s, 25 - s * 3, 4, 1, '#000000'); p.r(6 + s, 24 - s * 3, 1, 3, '#000000'); }
  p.line(3, 1, 13, 25, '#545454'); p.r(1, 0, 16, 1, '#000000'); for (var i = 0; i < 5; i++) p.r(2 + i * 3, 0, 1, 4, '#000000');
} };
DECOR.redbus = { w: 44, h: 32, draw: function (p) {
  p.r(1, 2, 42, 27, '#d81010'); p.r(1, 2, 42, 2, '#f83800'); p.r(1, 15, 42, 2, '#fce0a8');
  for (var w = 0; w < 6; w++) { p.r(3 + w * 7, 6, 6, 6, '#000000'); p.r(3 + w * 7, 6, 3, 2, '#a4e4fc'); p.r(3 + w * 7, 19, 6, 5, '#000000'); p.r(3 + w * 7, 19, 3, 1, '#a4e4fc'); }
  p.r(36, 19, 6, 9, '#000000'); p.r(1, 27, 42, 2, '#881400'); p.disc(9, 29, 3, '#000000'); p.disc(35, 29, 3, '#000000'); p.r(9, 29, 1, 1, '#bcbcbc'); p.r(35, 29, 1, 1, '#bcbcbc');
} };
DECOR.phonebox = { w: 10, h: 26, draw: function (p) {
  p.r(1, 2, 8, 24, '#d81010'); p.r(0, 1, 10, 2, '#d81010'); p.r(2, 0, 6, 1, '#d81010'); p.r(2, 3, 6, 2, '#000000'); p.r(3, 3, 4, 1, '#fcfcfc');
  for (var r = 0; r < 4; r++) for (var c = 0; c < 2; c++) p.r(2 + c * 3, 7 + r * 4, 2, 3, '#a4e4fc'); p.r(1, 24, 8, 2, '#881400');
} };
DECOR.postbox = { w: 8, h: 14, draw: function (p) {
  p.r(1, 2, 6, 12, '#d81010'); p.ell(4, 2, 3, 2, '#d81010'); p.r(1, 2, 6, 1, '#000000'); p.r(2, 5, 4, 1, '#000000'); p.r(3, 8, 2, 2, '#f8b800'); p.r(1, 12, 6, 2, '#000000');
} };
DECOR.blackcab = { w: 26, h: 13, draw: function (p) {
  p.r(1, 6, 24, 5, '#101018'); p.r(5, 1, 15, 6, '#101018'); p.r(7, 2, 5, 3, '#7c7c9c'); p.r(13, 2, 5, 3, '#7c7c9c'); p.r(10, 0, 4, 1, '#f8b800');
  p.r(24, 7, 1, 2, '#fcfcfc'); p.disc(6, 11, 2, '#000000'); p.disc(20, 11, 2, '#000000'); p.r(1, 8, 24, 1, '#3a3a4a');
} };
DECOR.morris = { w: 12, h: 28, draw: function (p) {
  p.r(2, 6, 8, 20, '#1a6a3a'); p.ell(6, 5, 5, 3, '#1a6a3a'); p.r(5, 0, 2, 3, '#1a6a3a'); p.r(1, 25, 10, 3, '#0a3a1a');
  p.r(3, 9, 6, 6, '#f8d878'); p.r(3, 16, 6, 7, '#f87858'); p.r(4, 10, 4, 1, '#881400'); p.r(4, 18, 4, 2, '#fcfcfc');
} };
DECOR.cafe = { w: 26, h: 20, draw: function (p) {
  p.r(12, 4, 1, 16, '#7c7c7c'); for (var u = 0; u < 6; u++) { var b = Math.round(Math.sin((u + 0.5) / 6 * Math.PI) * 3); p.r(1 + u * 4, 4 - b, 4, 2 + b, u % 2 ? '#fcfcfc' : '#a81000'); }
  p.ell(12, 12, 5, 1, '#fcfcfc'); p.r(12, 13, 1, 7, '#000000'); p.r(10, 19, 5, 1, '#000000'); p.r(10, 10, 2, 2, '#ac7c00'); p.r(14, 10, 1, 2, '#fcfcfc');
  [3, 21].forEach(function (cx) { p.r(cx, 12, 1, 8, '#503000'); p.r(cx, 14, 4, 1, '#503000'); p.r(cx + 3, 14, 1, 6, '#503000'); p.r(cx, 15, 4, 1, '#ac7c00'); });
} };
DECOR.wallace = { w: 10, h: 18, draw: function (p) {
  p.r(1, 16, 8, 2, '#0a3a1a'); for (var c = 0; c < 4; c++) p.r(1 + c * 2.3, 6, 1, 10, '#1a6a3a'); p.ell(5, 5, 5, 2, '#1a6a3a'); p.r(4, 0, 2, 4, '#1a6a3a');
  p.r(4, 8, 2, 8, '#a4e4fc'); p.r(4, 15, 2, 1, '#fcfcfc');
} };
DECOR.bouquiniste = { w: 26, h: 10, draw: function (p) {
  p.r(0, 2, 12, 8, '#1a6a3a'); p.r(14, 2, 12, 8, '#1a6a3a'); p.r(0, 2, 12, 1, '#58d854'); p.r(14, 2, 12, 1, '#58d854');
  p.r(1, 0, 10, 2, '#0a3a1a'); for (var b = 0; b < 4; b++) p.r(15 + b * 3, 3, 2, 5, ['#f83800', '#f8d878', '#0058f8', '#fcfcfc'][b]);
} };
DECOR.metroparis = { w: 20, h: 26, draw: function (p) {
  p.line(2, 26, 2, 8, '#1a6a3a', 2); p.line(18, 26, 18, 8, '#1a6a3a', 2); p.line(2, 8, 6, 3, '#1a6a3a', 2); p.line(18, 8, 14, 3, '#1a6a3a', 2);
  p.disc(6, 3, 2, '#f87858'); p.disc(14, 3, 2, '#f87858'); p.r(5, 6, 10, 4, '#f8d878'); p.r(6, 7, 8, 2, '#1a6a3a');
  for (var i = 0; i < 4; i++) p.r(4 + i * 4, 18, 1, 8, '#1a6a3a'); p.r(3, 18, 15, 1, '#1a6a3a');
} };
DECOR.ampel = { w: 8, h: 28, draw: function (p) {
  p.r(3, 12, 2, 16, '#545454'); p.r(0, 0, 8, 13, '#202020'); p.disc(4, 3, 2, '#5a1010'); p.disc(4, 9, 3, '#103a10');
  p.r(3, 7, 2, 1, '#58f898'); p.r(3, 8, 2, 2, '#58f898'); p.r(2, 9, 1, 1, '#58f898'); p.r(5, 8, 1, 1, '#58f898'); p.r(3, 10, 1, 2, '#58f898'); p.r(5, 10, 1, 2, '#58f898'); p.r(2, 7, 4, 1, '#58f898');
} };
DECOR.litfass = { w: 12, h: 24, draw: function (p) {
  p.r(1, 4, 10, 18, '#e4c890'); p.ell(6, 3, 6, 2, '#1a3a2a'); p.r(5, 0, 2, 2, '#1a3a2a'); p.r(0, 22, 12, 2, '#1a3a2a');
  p.r(2, 6, 4, 7, '#f83800'); p.r(6, 6, 4, 5, '#0058f8'); p.r(2, 14, 8, 6, '#f8d878'); p.r(3, 16, 6, 1, '#000000'); p.r(7, 12, 3, 1, '#fcfcfc');
} };
DECOR.imbiss = { w: 28, h: 24, draw: function (p) {
  p.r(1, 6, 26, 18, '#fcfcfc'); p.r(1, 4, 26, 3, '#f83800'); for (var s = 0; s < 7; s++) p.r(1 + s * 4, 4, 2, 3, '#f8d878');
  p.r(3, 9, 22, 7, '#000000'); p.r(5, 10, 4, 5, '#ac7c00'); p.r(6, 10, 2, 5, '#c84c0c'); p.r(11, 10, 12, 2, '#f8d878'); p.r(11, 13, 8, 1, '#fcfcfc');
  p.r(1, 16, 26, 2, '#bcbcbc'); p.r(3, 18, 1, 6, '#545454'); p.r(24, 18, 1, 6, '#545454');
} };
DECOR.bear = { w: 14, h: 20, draw: function (p) {
  p.r(1, 18, 12, 2, '#7c7c7c'); p.ell(7, 11, 5, 6, '#f8b800'); p.disc(7, 4, 3, '#f8b800'); p.r(4, 1, 2, 2, '#f8b800'); p.r(9, 1, 2, 2, '#f8b800');
  p.line(3, 9, 0, 4, '#f8b800', 2); p.line(11, 9, 13, 4, '#f8b800', 2); p.r(4, 15, 2, 3, '#f8b800'); p.r(8, 15, 2, 3, '#f8b800');
  p.r(5, 9, 4, 2, '#0058f8'); p.r(6, 12, 2, 2, '#f83800'); p.r(6, 3, 1, 1, '#000000'); p.r(8, 3, 1, 1, '#000000'); p.r(7, 5, 1, 1, '#000000');
} };
DECOR.trabi = { w: 24, h: 11, draw: function (p) {
  p.r(1, 5, 22, 4, '#58b8a8'); p.r(5, 1, 12, 5, '#58b8a8'); p.r(6, 2, 4, 3, '#a4e4fc'); p.r(11, 2, 5, 3, '#a4e4fc'); p.r(1, 7, 22, 1, '#fcfcfc');
  p.disc(6, 9, 2, '#000000'); p.disc(18, 9, 2, '#000000'); p.r(22, 5, 1, 1, '#f8d878');
} };
DECOR.jihanki = { w: 12, h: 22, draw: function (p) {
  p.r(0, 0, 12, 22, '#fcfcfc'); p.r(0, 0, 12, 2, '#0058f8'); p.r(1, 3, 10, 8, '#a4e4fc');
  for (var r = 0; r < 2; r++) for (var c = 0; c < 4; c++) p.r(2 + c * 2.3, 4 + r * 4, 1, 3, ['#f83800', '#f8d878', '#00a800', '#0058f8'][(r + c) % 4]);
  p.r(2, 13, 8, 2, '#000000'); p.r(8, 16, 2, 3, '#545454'); p.r(1, 19, 10, 2, '#000000');
} };
DECOR.sakura = { w: 24, h: 30, draw: function (p) {
  p.r(11, 16, 3, 14, '#503000'); p.line(12, 18, 6, 12, '#503000', 2); p.line(13, 17, 18, 11, '#503000', 2);
  p.disc(12, 10, 9, '#f8a8c8'); p.disc(6, 12, 5, '#f8a8c8'); p.disc(18, 12, 5, '#f8a8c8'); p.disc(10, 7, 4, '#fce0ec'); p.r(15, 6, 2, 2, '#fcfcfc'); p.r(5, 10, 2, 1, '#fcfcfc');
  p.r(4, 16, 2, 1, '#d86890'); p.r(19, 15, 2, 1, '#d86890');
} };
DECOR.postjp = { w: 8, h: 14, draw: function (p) {
  p.r(1, 3, 6, 9, '#f83800'); p.r(0, 1, 8, 3, '#f83800'); p.r(1, 0, 6, 1, '#f83800'); p.r(2, 5, 4, 1, '#000000'); p.r(3, 8, 2, 1, '#fcfcfc'); p.r(3, 12, 2, 2, '#545454');
} };
DECOR.lanternjp = { w: 10, h: 20, draw: function (p) {
  p.r(4, 0, 2, 3, '#000000'); p.ell(5, 9, 5, 6, '#f83800'); p.r(0, 4, 10, 1, '#000000'); p.r(0, 14, 10, 1, '#000000'); p.r(3, 7, 4, 4, '#fcfcfc'); p.r(4, 15, 2, 5, '#545454');
} };
ANIM.dtorii = function (p, x, t) { torii(p, x, 30, 24, '#d82818', '#f85838', '#000000'); };
DECOR.gaslamp = { w: 8, h: 30, draw: function (p) {
  p.r(3, 9, 2, 21, '#101010'); p.r(2, 28, 4, 2, '#101010'); p.r(1, 2, 6, 7, '#101010'); p.r(2, 3, 4, 5, '#f8d878'); p.tri(4, 0, 3, 2, '#101010'); p.r(3, 5, 2, 2, '#fcfcfc');
} };
DECOR.swanboat = { w: 30, h: 16, draw: function (p) {
  p.r(2, 10, 26, 4, '#fcfcfc'); p.r(2, 13, 26, 1, '#bcbcbc'); p.r(4, 7, 16, 3, '#0058f8'); for (var b = 0; b < 3; b++) p.r(5 + b * 5, 6, 4, 1, '#3cbcfc');
  p.line(25, 10, 24, 3, '#fcfcfc', 3); p.r(23, 1, 4, 3, '#fcfcfc'); p.r(27, 2, 2, 1, '#f87800'); p.r(25, 2, 1, 1, '#000000');
  p.r(24, 6, 3, 1, '#fcfcfc'); p.ell(26, 9, 3, 2, '#fcfcfc');
} };
DECOR.ducks = { w: 26, h: 8, draw: function (p) {
  for (var d = 0; d < 5; d++) { var x = 1 + d * 5, s = d === 0 ? 1 : 0; p.ell(x + 2, 6 - s, 2 + s, 2, '#ac7c00'); p.disc(x + 4, 3 - s * 2, 1 + s, '#ac7c00'); p.r(x + 5 + s, 3 - s * 2, 1, 1, '#503000'); }
} };
DECOR.tsign = { w: 12, h: 30, draw: function (p) {
  p.r(5, 10, 2, 20, '#545454'); p.disc(6, 5, 5, '#000000'); p.disc(6, 5, 4, '#fcfcfc'); p.r(3, 2, 6, 2, '#000000'); p.r(5, 2, 2, 7, '#000000');
} };
ANIM.eye = function (p, x, t) {
  var cx = x, cy = G - 40, R = 34;
  p.line(cx, cy, cx - 16, G, '#fcfcfc', 2); p.line(cx, cy, cx - 22, G, '#bcbcbc', 1);
  p.ring(cx, cy, R, '#fcfcfc'); p.ring(cx, cy, R - 2, '#bcbcbc');
  for (var s = 0; s < 16; s++) {
    var a = s / 16 * Math.PI * 2 + t * 0.08; p.line(cx, cy, cx + Math.cos(a) * R, cy + Math.sin(a) * R, '#bcbcbc');
    var gx = cx + Math.cos(a) * (R + 2), gy = cy + Math.sin(a) * (R + 2); p.ell(gx, gy, 2, 1, '#fcfcfc'); p.r(gx - 1, gy, 2, 1, '#a4e4fc');
  }
  p.disc(cx, cy, 3, '#bcbcbc');
};

/* ---------- each city's way in and out of its link ---------- */
function cityGate(p, key, x, t, side) {
  var g = CITY_GATE[key]; if (g) g(p, x, t, side);
}
var CITY_GATE = {
  nyc: function (p, x) { // a stone bridge tower with two pointed arches
    p.r(x - 14, G - 58, 28, 58, '#a89878'); p.r(x - 14, G - 58, 3, 58, '#7c6c54'); p.r(x - 16, G - 60, 32, 3, '#7c6c54');
    [-7, 5].forEach(function (dx) { p.r(x + dx - 3, G - 46, 6, 46, '#3cbcfc'); p.tri(x + dx, G - 52, 3, 6, '#3cbcfc'); });
    p.r(x - 14, G - 20, 28, 2, '#7c6c54');
  },
  montreal: function (p, x) { // a steel bridge pylon, painted green
    p.r(x - 3, G - 60, 6, 60, '#1a6a3a'); p.r(x - 3, G - 60, 2, 60, '#58a878'); p.r(x - 12, G - 60, 24, 3, '#1a6a3a');
    for (var i = 0; i < 6; i++) { p.line(x - 12, G - 57 + i * 9, x - 3, G - 48 + i * 9, '#1a6a3a'); p.line(x + 12, G - 57 + i * 9, x + 3, G - 48 + i * 9, '#1a6a3a'); }
    p.r(x - 1, G - 66, 2, 6, '#1a6a3a'); p.r(x - 1, G - 68, 2, 2, '#f83800');
  },
  london: function (p, x) { // a gothic tower with a pale blue walkway stub
    p.r(x - 12, G - 60, 24, 60, '#d8c8a0'); p.r(x - 12, G - 60, 3, 60, '#a89878'); p.tri(x, G - 74, 12, 14, '#3a4a6a'); p.r(x - 1, G - 78, 2, 4, '#f8b800');
    [-14, 12].forEach(function (dx) { p.tri(x + dx + 1, G - 66, 2, 8, '#3a4a6a'); });
    p.r(x - 5, G - 40, 10, 40, '#2a2a3a'); p.tri(x, G - 46, 5, 6, '#2a2a3a'); p.r(x - 12, G - 52, 24, 3, '#3cbcfc');
  },
  paris: function (p, x) { // a lamp post on a stone bridge, gilded
    p.r(x - 12, G - 8, 24, 8, '#d8c8a0'); p.r(x - 12, G - 8, 24, 1, '#fcfcfc'); p.r(x - 2, G - 46, 4, 38, '#1a3a2a'); p.r(x - 4, G - 50, 8, 4, '#f8b800');
    [-8, 8].forEach(function (dx) { p.line(x, G - 40, x + dx, G - 44, '#1a3a2a', 2); p.r(x + dx - 2, G - 50, 4, 6, '#f8d878'); p.r(x + dx - 2, G - 51, 4, 1, '#1a3a2a'); });
    p.disc(x, G - 54, 3, '#f8b800');
  },
  berlin: function (p, x) { // a brick bridge tower with a green copper top
    p.r(x - 10, G - 50, 20, 50, '#a83820'); p.r(x - 10, G - 50, 3, 50, '#782010'); for (var r = 0; r < 8; r++) p.r(x - 10, G - 46 + r * 6, 20, 1, '#782010');
    p.r(x - 3, G - 30, 6, 30, '#2a1010'); p.tri(x - 3 + 3, G - 36, 3, 6, '#2a1010');
    p.tri(x, G - 64, 11, 14, '#3a8a6a'); p.r(x - 1, G - 68, 2, 4, '#3a8a6a');
  },
  tokyo: function (p, x) { torii(p, x, 52, 44, '#d82818', '#f85838', '#000000'); },
  boston: function (p, x) { // a white cable-stay tower leg
    p.line(x - 10, G, x - 2, G - 64, '#fcfcfc', 4); p.line(x + 10, G, x + 2, G - 64, '#fcfcfc', 4); p.r(x - 3, G - 74, 6, 12, '#fcfcfc');
    for (var c = 0; c < 4; c++) { p.line(x, G - 70 + c * 4, x + 60, G - 6, '#bcbcbc'); p.line(x, G - 70 + c * 4, x - 60, G - 6, '#bcbcbc'); }
  }
};
ANIM.eye.rare = true; DECOR.redbus.rare = true; DECOR.swanboat.rare = true;
/* ---------- Neon's chasers: original designs, drawn on a sprite that gets a black then a bright outline ---------- */
var CHASERS = [
  { key: 'cruiser', name: 'Hover cruiser', about: 'White and black police-style hover car with a light bar' },
  { key: 'oni', name: 'Oni rider', about: 'Masked rider on a red hoverbike, white hair streaming back' },
  { key: 'spider', name: 'Spider mech', about: 'Four-legged security robot with one big red eye' },
  { key: 'dragon', name: 'Neon dragon', about: 'Gold and teal sky dragon weaving after you' },
  { key: 'neko', name: 'Lucky cat mech', about: 'Giant beckoning-cat robot rolling on one wheel' },
  { key: 'neko_gold', name: 'Golden lucky cat', about: 'Solid gold beckoning cat with a red collar and a glowing halo', ol: '#fff3c0',
    V: { body: '#f8c838', sh: '#c8901c', hi: '#fff0a0', ear: '#e05030', eye: '#22e6ff', collar: '#e01020', bell: '#ffffff', coin: '#fff3c0', coin2: '#e8b830', wheel: '#e01020', halo: '255,200,60', mouth: '#a0601c' } },
  { key: 'neko_calico', name: 'Calico lucky cat', about: 'Classic white cat with orange and black patches, red collar, gold coin', ol: '#fff3c0',
    V: { body: '#fbfbf4', sh: '#c8c8d4', hi: '#ffffff', ear: '#ff8ab0', eye: '#58f898', collar: '#e01020', bell: '#f8c838', coin: '#f8c838', coin2: '#c89a18', wheel: '#e01020', halo: '255,240,220', patch: '#f08a30', patch2: '#2a2a2a', mouth: '#4a4a5a' } },
  { key: 'neko_lantern', name: 'Lantern cat', about: 'Paper lantern cat that glows from inside, red with gold bands', ol: '#ffd27a',
    V: { body: '#e8302a', sh: '#a01818', hi: '#ffb050', ear: '#f8c838', eye: '#fff3c0', collar: '#f8c838', bell: '#fff3c0', coin: '#f8c838', coin2: '#c89a18', wheel: '#f8c838', halo: '255,140,60', bands: '#f8c838', rib: '#5a0c0c', mouth: '#5a0c0c', glow: true } },
  { key: 'neko_chrome', name: 'Chrome cat bot', about: 'Polished silver robot cat with cyan light lines and a red visor', ol: '#9ff8ff',
    V: { body: '#c8d0e0', sh: '#7a8498', hi: '#ffffff', ear: '#22e6ff', eye: '#ff2b4a', collar: '#22e6ff', bell: '#ffffff', coin: '#22e6ff', coin2: '#0a6a8a', wheel: '#22e6ff', halo: '34,230,255', panel: '#22e6ff', visor: true, mouth: '#3a4458' } },
  { key: 'neko_neon', name: 'Neon sign cat', about: 'A cat made of glowing tubes, like a shop sign come to life', ol: '#ff3fd2',
    V: { body: '#1a0a2e', sh: '#0c0418', hi: '#ff3fd2', ear: '#ff3fd2', eye: '#ffe600', collar: '#22e6ff', bell: '#ffe600', coin: '#ffe600', coin2: '#ff8a3c', wheel: '#22e6ff', halo: '255,63,210', tube: '#ff3fd2', tube2: '#22e6ff', mouth: '#ff3fd2' } }
];
function drawNeko(p, x, gy, t, V) {
  var S = 1.2, q = function (v) { return Math.round(v * S); };
  var ny = gy - q(15), wob = Math.round(Math.sin(t * 6) * 1), paw = Math.sin(t * 5) * 0.6, k;
  var hx0 = x + q(2), hy0 = ny - q(24) + wob;
  // wheel
  p.disc(x, gy - q(7), q(7), '#1a1a24'); p.disc(x, gy - q(7), q(4), V.wheel); p.disc(x, gy - q(7), q(2), '#1a1a24');
  var sp = t * 8; p.r(x + Math.round(Math.cos(sp) * q(5)), gy - q(7) + Math.round(Math.sin(sp) * q(5)), 2, 2, '#ffffff');
  // body
  p.ell(x, ny - q(6) + wob, q(14), q(11), V.sh); p.ell(x - 1, ny - q(7) + wob, q(13), q(10), V.body);
  p.ell(x + q(2), ny - q(4) + wob, q(9), q(6), V.sh === V.body ? V.hi : V.sh); p.ell(x + q(2), ny - q(5) + wob, q(8), q(5), V.body);
  // head
  p.disc(hx0, hy0, q(12), V.sh); p.disc(hx0 - 1, hy0 - 1, q(12), V.body);
  p.tri(x - q(7), ny - q(37) + wob, q(4), q(7), V.body); p.tri(x + q(11), ny - q(37) + wob, q(4), q(7), V.body);
  p.r(x - q(8), ny - q(33) + wob, q(2), q(3), V.ear); p.r(x + q(10), ny - q(33) + wob, q(2), q(3), V.ear);
  if (V.patch) { p.disc(hx0 + q(7), hy0 - q(7), q(4), V.patch); p.disc(x - q(6), ny - q(10) + wob, q(5), V.patch2); p.disc(x + q(6), ny - q(2) + wob, q(4), V.patch); p.r(x - q(9), ny - q(35) + wob, q(3), q(3), V.patch2); }
  if (V.bands) { for (k = 0; k < 3; k++) p.r(x - q(12), ny - q(14) + wob + k * q(5), q(24), 1, V.rib); p.r(hx0 - q(10), hy0 + q(5), q(20), 1, V.rib); p.r(hx0 - q(9), hy0 - q(8), q(18), 1, V.rib); p.r(x - q(10), ny + q(3), q(20), q(2), V.bands); p.r(hx0 - q(6), hy0 - q(13), q(12), q(2), V.bands); }
  if (V.glow) { var gl = 0.5 + 0.5 * Math.sin(t * 4); p.ell(hx0 - q(2), hy0 - q(2), q(6), q(4), gl > 0.5 ? V.hi : V.body); p.ell(x - q(3), ny - q(8) + wob, q(6), q(4), V.hi); }
  if (V.panel) { p.r(x - q(11), ny - q(8) + wob, q(22), 1, V.panel); p.r(x - 1, ny - q(16) + wob, 1, q(16), V.panel); p.r(hx0 - q(11), hy0 + q(1), q(4), 1, V.panel); p.r(hx0 + q(8), hy0 + q(1), q(4), 1, V.panel); }
  if (V.tube) {
    p.ring(hx0, hy0, q(11), V.tube); p.line(x - q(7), ny - q(37) + wob, x - q(10), ny - q(30) + wob, V.tube); p.line(x - q(7), ny - q(37) + wob, x - q(3), ny - q(33) + wob, V.tube);
    p.line(x + q(11), ny - q(37) + wob, x + q(7), ny - q(33) + wob, V.tube); p.line(x + q(11), ny - q(37) + wob, x + q(14), ny - q(30) + wob, V.tube);
    p.c.strokeStyle = cs(V.tube2); p.c.lineWidth = 1; p.c.beginPath(); p.c.ellipse(x - 0.5, ny - q(6) + wob + 0.5, q(13), q(10), 0, 0, Math.PI * 2); p.c.stroke();
  }
  p.r(hx0 - q(6), hy0 - q(9), q(3), 1, V.hi);
  // face
  if (V.visor) { p.r(x - q(4), hy0 - q(3), q(14), q(4), '#1a1a24'); p.r(x - q(3), hy0 - q(2), q(12), q(2), V.eye); var sw = Math.floor(t * 3) % 10; p.r(x - q(3) + sw, hy0 - q(2), q(2), q(2), '#ffffff'); }
  else { p.r(x - q(3), hy0 - q(3), q(3), q(3), V.eye); p.r(x + q(6), hy0 - q(3), q(3), q(3), V.eye); p.r(x - q(2), hy0 - q(3), 1, 1, '#ffffff'); p.r(x + q(7), hy0 - q(3), 1, 1, '#ffffff'); }
  p.r(x + q(2), hy0 + q(2), q(2), 1, V.ear); p.r(x + q(1), hy0 + q(3), 1, 1, V.mouth); p.r(x + q(4), hy0 + q(3), 1, 1, V.mouth);
  p.line(x - q(6), hy0 + q(1), x - q(12), hy0, V.tube || '#8a8a9a'); p.line(x + q(10), hy0 + q(1), x + q(16), hy0, V.tube || '#8a8a9a');
  // collar and bell
  p.r(x - q(9), ny - q(14) + wob, q(22), q(3), V.collar); p.disc(x + q(2), ny - q(10) + wob, q(3), V.bell); p.r(x + q(1), ny - q(10) + wob, q(2), 1, V.sh);
  // beckoning paw
  var ax = x + q(13), ay = ny - q(12) + wob, ex = ax + q(3) + Math.round(paw * 3), ey = ay - q(12) + Math.round(Math.abs(paw) * 3);
  p.line(ax, ay, ex, ey, V.sh, q(5) + 1); p.line(ax, ay, ex, ey, V.body, q(5)); p.disc(ex, ey - 1, q(3), V.body); p.r(ex - 1, ey - 2, 2, 1, V.ear);
  if (V.tube) { p.ring(ex, ey - 1, q(3), V.tube); }
  // coin held in the other paw
  p.disc(x - q(12), ny - q(6) + wob, q(5), V.coin2); p.disc(x - q(12), ny - q(6) + wob, q(4), V.coin); p.r(x - q(13), ny - q(9) + wob, q(2), q(5), V.coin2);
  var tw = Math.floor(t * 5) % 6; if (tw === 0) { p.r(x - q(15), ny - q(11) + wob, 1, 3, '#ffffff'); p.r(x - q(16), ny - q(10) + wob, 3, 1, '#ffffff'); }
}
function chaserSpec(key) { for (var i = 0; i < CHASERS.length; i++) if (CHASERS[i].key === key) return CHASERS[i]; return CHASERS[0]; }
var CH_W = 96, CH_H = 80, CH_CX = 48, CH_GY = 74;
function polyAt(c, pts, x, y, col) { c.fillStyle = cs(col); c.beginPath(); pts.forEach(function (q, k) { if (k) c.lineTo(x + q[0], y + q[1]); else c.moveTo(x + q[0], y + q[1]); }); c.closePath(); c.fill(); }
function drawChaserSprite(p, key, t, near) {
  var c = p.c, x = CH_CX, gy = CH_GY, k;
  if (key === 'oni') {
    var y = gy - 16 + Math.round(Math.sin(t * 4) * 1);
    // hair streaming back
    for (k = 0; k < 5; k++) { var wv = Math.sin(t * 9 + k) * 2; p.line(x - 2, y - 18 + k, x - 18 - k * 2, y - 20 + k * 2 + wv, k % 2 ? '#d8d8e8' : '#ffffff', 2); }
    // hoverbike
    polyAt(c, [[-30, 2], [-6, -2], [18, -4], [30, 2], [26, 8], [-26, 8]], x, y, '#8a0c1a');
    p.r(x - 26, y + 2, 52, 2, '#e02030'); p.r(x - 22, y + 6, 44, 1, '#ffc828');
    polyAt(c, [[16, -4], [28, -10], [30, -8], [22, -2]], x, y, '#2a2a3a');
    p.r(x + 26, y, 4, 2, '#fff3c0');
    // rider crouched over the bars
    polyAt(c, [[-10, -2], [-6, -16], [6, -18], [14, -10], [8, -2]], x, y, '#1a1a24');
    p.line(x + 4, y - 14, x + 20, y - 6, '#1a1a24', 3);
    // oni mask: red face, small horns, fangs
    p.disc(x + 6, y - 21, 5, '#d01020'); p.r(x + 3, y - 23, 3, 1, '#ffe600'); p.r(x + 8, y - 23, 3, 1, '#ffe600');
    p.r(x + 2, y - 28, 2, 3, '#ffffff'); p.r(x + 9, y - 28, 2, 3, '#ffffff');
    p.r(x + 4, y - 18, 5, 1, '#000000'); p.r(x + 4, y - 17, 1, 1, '#ffffff'); p.r(x + 8, y - 17, 1, 1, '#ffffff');
    // thrusters
    for (k = 0; k < 3; k++) p.r(x - 34 - k * 3 - ((t * 30) % 3), y + 3 + k, 5, 1, k % 2 ? '#ff8a3c' : '#22e6ff');
  } else if (key === 'spider') {
    var by = gy - 26 + Math.round(Math.abs(Math.sin(t * 6)) * -2);
    // legs: two pairs, stepping in turn
    for (k = 0; k < 4; k++) {
      var side = k < 2 ? -1 : 1, ph = t * 6 + (k % 2) * Math.PI, lift = Math.max(0, Math.sin(ph)) * 5, sw = Math.cos(ph) * 6;
      var hx = x + side * 8 + (k % 2 ? 4 : -4), kx = hx + side * 12 + sw * 0.5, ky = by - 6, fx = hx + side * 18 + sw, fy = gy - lift;
      p.line(hx, by + 4, kx, ky, '#3a3e4c', 3); p.line(kx, ky, fx, fy, '#5a5e70', 2); p.r(fx - 1, fy - 1, 3, 2, '#ffe600');
    }
    p.ell(x, by + 2, 16, 11, '#2a2e3c'); p.ell(x, by, 15, 9, '#4a5064'); p.r(x - 12, by - 6, 20, 1, '#8a90a8');
    p.r(x - 14, by + 6, 28, 2, '#ffe600'); p.r(x - 14, by + 6, 3, 2, '#1a1a1a'); p.r(x - 6, by + 6, 3, 2, '#1a1a1a'); p.r(x + 2, by + 6, 3, 2, '#1a1a1a'); p.r(x + 10, by + 6, 3, 2, '#1a1a1a');
    p.disc(x + 8, by, 5, '#1a0004'); p.disc(x + 8, by, 3, '#ff2b4a'); p.r(x + 8, by - 2, 2, 1, '#ffd0d0');
    p.r(x - 4, by - 15, 1, 6, '#8a90a8'); p.r(x - 5, by - 17, 3, 2, Math.floor(t * 4) % 2 ? '#ff2b4a' : '#5a1020');
  } else if (key === 'dragon') {
    var hy = gy - 30, segs = [];
    for (k = 0; k <= 16; k++) segs.push([x + 22 - k * 4, hy + Math.sin(t * 4 - k * 0.55) * 6 * Math.min(1, k / 4)]);
    for (k = 16; k >= 1; k--) { var sg = segs[k], r = k > 12 ? 4 - (k - 12) * 0.6 : 5; p.disc(sg[0], sg[1], r, k % 2 ? '#e8b830' : '#2ab0a0'); p.r(sg[0] - 1, sg[1] - r, 3, 1, '#fff0a0'); if (k % 3 === 0) p.r(sg[0] - 1, sg[1] - r - 2, 2, 2, '#e02030'); }
    // legs
    [4, 11].forEach(function (k2) { var sg2 = segs[k2]; p.line(sg2[0], sg2[1] + 4, sg2[0] + 3, sg2[1] + 10, '#e8b830', 2); p.r(sg2[0] + 2, sg2[1] + 10, 3, 1, '#ffffff'); });
    // head with horns, mane, open jaw
    var h0 = segs[0];
    p.r(h0[0] - 6, h0[1] - 5, 10, 8, '#e8b830'); p.r(h0[0] + 4, h0[1] - 3, 7, 4, '#e8b830'); p.r(h0[0] + 4, h0[1] + 2, 6, 2, '#e8b830');
    p.r(h0[0] + 4, h0[1] + 1, 7, 1, '#80000c'); p.r(h0[0] + 5, h0[1] + 1, 1, 1, '#ffffff'); p.r(h0[0] + 9, h0[1] + 1, 1, 1, '#ffffff');
    p.r(h0[0] + 1, h0[1] - 3, 2, 2, '#ff2b4a'); p.r(h0[0] + 1, h0[1] - 3, 1, 1, '#ffffff');
    p.line(h0[0] - 2, h0[1] - 5, h0[0] - 8, h0[1] - 12, '#fff0a0', 1); p.line(h0[0] + 1, h0[1] - 5, h0[0] - 3, h0[1] - 13, '#fff0a0', 1);
    for (k = 0; k < 4; k++) p.line(h0[0] - 6, h0[1] - 3 + k * 2, h0[0] - 12 - k, h0[1] - 2 + k * 2 + Math.sin(t * 8 + k), '#e02030', 1);
    p.line(h0[0] + 10, h0[1] - 1, h0[0] + 16, h0[1] - 6 + Math.sin(t * 5) * 2, '#fff0a0', 1);
  } else if (key.indexOf('neko_') === 0) {
    drawNeko(p, x, gy, t, chaserSpec(key).V);
  } else if (key === 'neko') {
    var ny = gy - 14, wob = Math.round(Math.sin(t * 6) * 1), paw = Math.sin(t * 5) * 0.6;
    // wheel
    p.disc(x, gy - 7, 7, '#1a1a24'); p.disc(x, gy - 7, 4, '#ff3fd2'); p.disc(x, gy - 7, 2, '#1a1a24');
    // body and head
    p.ell(x, ny - 6 + wob, 14, 11, '#f4f4f8'); p.ell(x + 2, ny - 4 + wob, 10, 7, '#e0e0ea');
    p.disc(x + 2, ny - 24 + wob, 12, '#f4f4f8');
    p.tri(x - 7, ny - 37 + wob, 4, 7, '#f4f4f8'); p.tri(x + 11, ny - 37 + wob, 4, 7, '#f4f4f8'); p.r(x - 8, ny - 33 + wob, 2, 3, '#ff8ab0'); p.r(x + 10, ny - 33 + wob, 2, 3, '#ff8ab0');
    // glowing eyes, whiskers, mouth
    p.r(x - 3, ny - 26 + wob, 3, 3, '#22e6ff'); p.r(x + 6, ny - 26 + wob, 3, 3, '#22e6ff'); p.r(x - 2, ny - 26 + wob, 1, 1, '#ffffff'); p.r(x + 7, ny - 26 + wob, 1, 1, '#ffffff');
    p.r(x + 2, ny - 21 + wob, 2, 1, '#ff8ab0'); p.r(x + 1, ny - 20 + wob, 1, 1, '#4a4a5a'); p.r(x + 4, ny - 20 + wob, 1, 1, '#4a4a5a');
    p.line(x - 6, ny - 22 + wob, x - 12, ny - 23 + wob, '#8a8a9a'); p.line(x + 10, ny - 22 + wob, x + 16, ny - 23 + wob, '#8a8a9a');
    // red collar and gold bell
    p.r(x - 9, ny - 14 + wob, 22, 3, '#e01020'); p.disc(x + 2, ny - 10 + wob, 3, '#f8c838'); p.r(x + 1, ny - 10 + wob, 2, 1, '#806010');
    // beckoning paw
    var ax = x + 13, ay = ny - 12 + wob, ex = ax + 3 + Math.round(paw * 2), ey = ay - 12 + Math.round(Math.abs(paw) * 3);
    p.line(ax, ay, ex, ey, '#f4f4f8', 5); p.disc(ex, ey - 1, 3, '#f4f4f8'); p.r(ex - 1, ey - 2, 2, 1, '#ff8ab0');
    // gold coin held in the other paw
    p.disc(x - 12, ny - 6 + wob, 4, '#f8c838'); p.r(x - 13, ny - 8 + wob, 2, 4, '#c89a18');
    p.r(x - 8, ny + 3, 18, 2, '#ff3fd2');
  } else {
    // police-style hover cruiser in white and black
    var cy = gy - 24 + Math.round(Math.sin(t * 3) * 1);
    var hull = [[-28, 2], [12, 0], [28, 5], [30, 11], [-26, 13]], cab = [[-8, 1], [0, -7], [14, -7], [20, 2]];
    polyAt(c, hull, x, cy, '#1a1a26');
    polyAt(c, [[-28, 2], [12, 0], [28, 5], [29, 7], [-27, 7]], x, cy, '#eef0f8');
    p.r(x - 26, cy + 7, 54, 1, '#22e6ff'); p.r(x - 24, cy + 12, 50, 1, '#ff3fd2');
    p.r(x - 10, cy + 3, 14, 2, '#1a1a26'); p.r(x + 8, cy + 3, 2, 2, '#ffe600');
    polyAt(c, cab, x, cy, '#22e6ff'); p.r(x + 1, cy - 6, 7, 1, '#e8fdff'); p.r(x + 9, cy - 6, 1, 7, '#0a6a8a');
    p.r(x + 26, cy + 5, 3, 2, '#fff3c0'); p.r(x - 30, cy + 1, 4, 10, '#1a1a26');
    var bl = Math.floor(t * 6) % 2;
    p.r(x, cy - 10, 15, 3, '#1a1a26'); p.r(x + 1, cy - 9, 6, 1, bl ? '#ff2b4a' : '#5a1020'); p.r(x + 8, cy - 9, 6, 1, bl ? '#1a2a6a' : '#3c6cff');
    for (k = 0; k < 3; k++) p.r(x - 36 - k * 3 - ((t * 30) % 3), cy + 5 + k * 2, 5, 1, k % 2 ? '#ff8a3c' : '#ffe600');
  }
}
/* glows that sit on the scene itself, under the sprite */
function drawChaserGlow(p, key, x, t, near) {
  var c = p.c;
  if (key === 'cruiser') {
    var cy = G - 24;
    c.fillStyle = 'rgba(200,240,255,' + (0.10 + near * 0.14).toFixed(2) + ')'; c.beginPath(); c.moveTo(x + 26, cy + 8); c.lineTo(x + 100, G + 14); c.lineTo(x + 62, G + 14); c.closePath(); c.fill();
    var bl = Math.floor(t * 6) % 2; c.fillStyle = bl ? 'rgba(255,43,74,0.22)' : 'rgba(60,108,255,0.22)'; c.fillRect(x + (bl ? -6 : 6), cy - 18, 16, 12);
  } else if (key === 'spider') {
    c.fillStyle = 'rgba(255,43,74,' + (0.10 + near * 0.12).toFixed(2) + ')'; c.beginPath(); c.moveTo(x + 10, G - 26); c.lineTo(x + 80, G + 14); c.lineTo(x + 46, G + 14); c.closePath(); c.fill();
  }
  var V = chaserSpec(key).V;
  if (V && V.halo) {
    var pulse = 0.22 + 0.1 * Math.sin(t * 4) + near * 0.12, cy = G - 34, gr = c.createRadialGradient(x + 2, cy, 4, x + 2, cy, 40);
    gr.addColorStop(0, 'rgba(' + V.halo + ',' + pulse.toFixed(2) + ')'); gr.addColorStop(1, 'rgba(' + V.halo + ',0)');
    c.fillStyle = gr; c.fillRect(x - 40, cy - 40, 84, 80);
    p.ell(x + 2, G + 5, 28, 3, 'rgba(' + V.halo + ',0.45)'); return;
  }
  p.ell(x + 2, G + 5, 26, 2, key === 'dragon' ? 'rgba(232,184,48,0.4)' : key === 'neko' ? 'rgba(255,63,210,0.4)' : key === 'oni' ? 'rgba(224,32,48,0.45)' : 'rgba(255,63,210,0.45)');
}
/* ---------- Chicago's coach: chunky boxing-game style, 64x64, facing right ---------- */
var COACHES = [
  { key: 'sarge', name: 'Sarge', about: 'Flat-top drill sergeant in a red tracksuit, with a megaphone',
    skin: '#c8804c', skin2: '#8a4a24', hair: '#2a1a10', top: '#c01020', top2: '#800810', pants: '#c01020', pants2: '#800810', shoe: '#ffffff',
    trackStripe: '#ffffff', zip: '#ffffff', frame: '#1a1a1e', frame2: '#40444c', look: 'flattop', prop: 'megaphone', tags: true },
  { key: 'sarge_gold', name: 'Golden Sarge', about: 'Sarge in a gold tracksuit with black stripes, same megaphone',
    skin: '#c8804c', skin2: '#8a4a24', hair: '#2a1a10', top: '#f8c838', top2: '#a87810', pants: '#f8c838', pants2: '#a87810', shoe: '#ffffff',
    trackStripe: '#101010', zip: '#101010', frame: '#1a1a1e', frame2: '#40444c', look: 'flattop', prop: 'megaphone', tags: true,
    keep: { top: '#f8c838', top2: '#a87810', pants: '#f8c838', pants2: '#a87810', trackStripe: '#101010', zip: '#101010' } }
];
/* the same coach, dressed for each city: a theme's coachOutfit is laid over the coach's own spec */
function coachLook(key, th) { var base = coachSpec(key), o = th && th.coachOutfit; if (!o) return base; var r = {}; for (var a in base) r[a] = base[a]; for (var b in o) r[b] = o[b]; if (base.keep) for (var c in base.keep) r[c] = base.keep[c]; return r; }
function coachSpec(key) { for (var i = 0; i < COACHES.length; i++) if (COACHES[i].key === key) return COACHES[i]; return COACHES[0]; }
function fatWheel(p, cx, cy, r, ang, rim) {
  p.ring(cx, cy, r, '#101010'); p.ring(cx, cy, r - 1, '#101010'); p.ring(cx, cy, r - 2, '#2a2a2a'); p.ring(cx, cy, r - 3, rim);
  for (var s = 0; s < 4; s++) { var a = ang + s * Math.PI / 4; p.line(cx - Math.cos(a) * (r - 3), cy - Math.sin(a) * (r - 3), cx + Math.cos(a) * (r - 3), cy + Math.sin(a) * (r - 3), '#bcbcbc'); }
  p.disc(cx, cy, 2, '#7c7c7c'); p.r(cx - 1, cy - 2, 1, 1, '#fcfcfc');
  p.r(cx - r + 1, cy - 2, 1, 3, '#545454');
}
/* a limb: a thick line with a lighter top edge, so it reads as rounded */
function limb(p, x0, y0, x1, y1, w, c, c2) {
  p.line(x0, y0, x1, y1, c2, w); p.line(x0, y0 - 1, x1, y1 - 1, c, Math.max(1, w - 1));
}
var CAMO_DOTS = [[-6,-6],[3,-8],[-2,-1],[5,0],[-7,4],[1,5],[6,7],[-3,9],[2,-4],[-5,-10]];
function camo(p, cx, cy, K, n) { for (var i = 0; i < (n || CAMO_DOTS.length); i++) { var d = CAMO_DOTS[i]; p.r(cx + d[0], cy + d[1], 3 + (i % 2), 2, i % 3 === 0 ? K.camo3 : (i % 3 === 1 ? K.camo2 : K.camo1)); } }
function alongDots(p, x0, y0, x1, y1, K) { for (var i = 1; i < 4; i++) { var u = i / 4; p.r(Math.round(x0 + (x1 - x0) * u) - 1, Math.round(y0 + (y1 - y0) * u) - 1, 2, 2, i % 2 ? K.camo2 : K.camo3); } }
function star6(p, x, y, col) { p.r(x, y - 1, 1, 3, col); p.r(x - 1, y, 3, 1, col); }
function drawCoach2(p, K, phase, yell, t) {
  var ay = 52, rx = 13, fx = 49, bbx = 30, bby = 52, cr = 5, wr = 10;
  var bob = Math.round(Math.sin(phase * 2) * 0.7);
  var hipX = 23, hipY = 33 + bob, shX = 33, shY = 16 + bob, hdX = 39, hdY = 8 + bob;
  var pNear = [bbx + Math.cos(phase) * cr, bby + Math.sin(phase) * cr], pFar = [bbx - Math.cos(phase) * cr, bby - Math.sin(phase) * cr];
  var legC = K.shorts ? K.skin : K.pants, legC2 = K.shorts ? K.skin2 : K.pants2;
  // far leg
  var kf = ik(hipX, hipY, pFar[0], pFar[1], 13, 12);
  limb(p, hipX, hipY, kf[0], kf[1], 5, K.pants2, K.pants2); limb(p, kf[0], kf[1], pFar[0], pFar[1], 4, legC2, legC2);
  p.r(pFar[0] - 3, pFar[1] - 1, 6, 3, '#101010');
  // bike: fat cruiser, or the hot dog trike with its cart
  fatWheel(p, rx, ay, wr, phase * 1.2, K.frame); fatWheel(p, fx, ay, wr, phase * 1.2, K.frame);
  p.line(rx, ay, bbx, bby, K.frame2, 3); p.line(bbx, bby, 22, 35, K.frame, 4); p.line(22, 36, 42, 38, K.frame, 3); p.line(bbx, bby, 43, 40, K.frame, 3);
  p.line(43, 36, fx, ay, K.frame2, 3); p.line(42, 37, 41, 27, K.frame2, 2); p.line(38, 27, 46, 27, '#545454', 2);
  p.r(15, 31, 13, 4, '#3a2010'); p.r(15, 31, 13, 1, '#6a4020');
  p.disc(bbx, bby, 3, '#545454');
  if (K.cart) {
    // cart box over the front wheel, with an umbrella
    p.r(42, 30, 21, 15, '#fcfcfc'); p.r(42, 30, 21, 2, '#e01020'); p.r(42, 43, 21, 2, '#bcbcbc');
    p.r(45, 34, 15, 6, '#f8b800'); p.r(46, 35, 13, 1, '#e01020'); p.ell(52, 37, 6, 1, '#c86a20'); p.r(47, 37, 10, 1, '#f8d020');
    p.r(52, 6, 1, 24, '#7c7c7c');
    for (var u = 0; u < 7; u++) p.r(38 + u * 3.3, 6 - Math.round(Math.sin((u + 0.5) / 7 * Math.PI) * 5), 4, 4 + Math.round(Math.sin((u + 0.5) / 7 * Math.PI) * 5), u % 2 ? '#f8d020' : '#e01020');
  }
  // near leg
  var kn = ik(hipX, hipY, pNear[0], pNear[1], 13, 12);
  limb(p, hipX, hipY, kn[0], kn[1], 6, K.pants, K.pants2); limb(p, kn[0], kn[1], pNear[0], pNear[1], 5, legC, legC2);
  if (K.camoPants) { alongDots(p, hipX, hipY, kn[0], kn[1], K); if (!K.shorts) alongDots(p, kn[0], kn[1], pNear[0], pNear[1], K); }
  if (K.trackStripe && !K.shorts) { p.line(hipX, hipY - 2, kn[0], kn[1] - 2, K.trackStripe, 1); p.line(kn[0], kn[1] - 2, pNear[0] - 1, pNear[1] - 3, K.trackStripe, 1); }
  if (K.socks) { var sx0 = kn[0] + (pNear[0] - kn[0]) * 0.55, sy0 = kn[1] + (pNear[1] - kn[1]) * 0.55; p.line(sx0, sy0, pNear[0], pNear[1] - 1, '#ffffff', 4); p.line(sx0, sy0 + 1, sx0 + 1, sy0 + 2, '#e01020', 2); }
  p.r(pNear[0] - 3, pNear[1] - 2, 7, 4, K.shoe); p.r(pNear[0] - 3, pNear[1] + 1, 7, 1, '#101010');
  // torso: big barrel chest
  var tw = K.slim ? 8 : 10, belly = K.belly ? 3 : 0;
  p.ell(28, 24 + bob, tw, 12, K.top2); p.ell(29, 23 + bob, tw - 1, 11, K.top); p.ell(31 + belly, 29 + bob, 5 + belly, 6, K.top);
  p.ell(24, 26 + bob, 3, 7, K.top2); p.ell(31, 16 + bob, 7, 4, K.top); p.r(26, 13 + bob, 10, 1, K.top2);
  if (K.camoTop) camo(p, 29, 23 + bob, K);
  if (K.sleeveless) { p.r(33, 11 + bob, 4, 4, K.skin); p.r(24, 12 + bob, 4, 3, K.skin); p.r(27, 13 + bob, 7, 2, K.top2); }
  if (K.zip) { p.line(36, 14 + bob, 33, 34 + bob, K.zip, 1); p.r(24, 31 + bob, 14, 2, K.zip); }
  if (K.stripes) for (var st = 0; st < 5; st++) p.r(21, 15 + st * 4 + bob, 17 + (st > 2 ? belly : 0), 2, K.stripes);
  if (K.pin) for (var pn = 0; pn < 6; pn++) p.line(22 + pn * 3, 14 + bob, 21 + pn * 3, 33 + bob, K.pin, 1);
  if (K.hockey) { p.r(20, 25 + bob, 19, 3, K.hockey); p.r(20, 26 + bob, 19, 1, K.hockey2); p.r(30, 14 + bob, 6, 2, K.hockey); }
  if (K.tweed) for (var tw2 = 0; tw2 < 14; tw2++) p.r(22 + (tw2 * 7) % 16, 15 + ((tw2 * 5) % 17) + bob, 1, 1, K.tweed);
  if (K.lapel) { p.line(36, 14 + bob, 31, 24 + bob, K.lapel, 2); p.r(30, 24 + bob, 2, 8, K.lapel); }
  if (K.trim) { p.line(36, 13 + bob, 31, 33 + bob, K.trim, 2); p.line(34, 13 + bob, 26, 15 + bob, K.trim, 2); p.r(23, 20 + bob, 5, 5, K.trim); p.r(24, 21 + bob, 3, 3, K.top); p.r(25, 22 + bob, 1, 1, K.trim); }
  if (K.flag) { p.r(20, 20 + bob, 19, 2, '#ffffff'); p.r(20, 26 + bob, 19, 2, '#ffffff'); star6(p, 26, 23 + bob, '#e01020'); star6(p, 30, 23 + bob, '#e01020'); star6(p, 34, 23 + bob, '#e01020'); }
  if (K.bib) { p.r(27, 21 + bob, 9, 7, '#ffffff'); p.text('26', 27, 22 + bob, '#101010'); }
  if (K.cart) { p.r(26, 25 + bob, 9 + belly, 11, '#ffffff'); p.r(26, 25 + bob, 9 + belly, 1, '#c0c0c8'); }
  if (K.tags) { p.line(36, 14 + bob, 34, 21 + bob, '#bcbcbc', 1); p.r(33, 21 + bob, 2, 3, '#fcfcfc'); }
  if (!K.shorts) p.r(20, 33 + bob, 14, 3, '#101010'); else p.r(19, 32 + bob, 13, 4, K.pants);
  // near arm on the bars, big fist
  var armC = K.sleeveless ? K.skin : K.top, armC2 = K.sleeveless ? K.skin2 : K.top2;
  limb(p, shX, shY + 2, 41, 25 + bob, 6, armC, armC2);
  if (K.trackStripe) p.line(shX, shY, 41, 23 + bob, K.trackStripe, 1);
  if (K.camoTop) alongDots(p, shX, shY + 2, 41, 25 + bob, K);
  if (K.hockey) { p.line(38, 21 + bob, 40, 24 + bob, K.hockey, 3); p.line(38, 22 + bob, 40, 25 + bob, K.hockey2, 1); }
  if (K.trim) p.line(39, 23 + bob, 41, 26 + bob, K.trim, 2);
  if (K.shortSleeve) { limb(p, shX + 4, shY + 4, 41, 25 + bob, 5, K.skin, K.skin2); }
  limb(p, 41, 25 + bob, 44, 28, 5, K.skin, K.skin2);
  p.disc(45, 28, 3, K.skin); p.r(44, 29, 3, 1, K.skin2);
  // other arm: pumping, or out front with the prop when yelling
  var hx0 = shX + 1, hy0 = shY, ex, ey, fxp, fyp;
  if (yell) { ex = 46; ey = shY - 2; fxp = 54; fyp = shY - 7 + Math.round(Math.sin(t * 14) * 1.5); }
  else { ex = 39; ey = shY + 8; fxp = 44; fyp = 27 + bob; }
  limb(p, hx0, hy0, ex, ey, 6, armC, armC2); if (K.trackStripe) p.line(hx0, hy0 - 2, ex, ey - 2, K.trackStripe, 1); limb(p, ex, ey, fxp, fyp, 5, K.skin, K.skin2);
  p.disc(fxp, fyp, 3, K.skin); p.r(fxp - 1, fyp + 1, 3, 1, K.skin2);
  if (yell) {
    if (K.prop === 'megaphone') { p.r(fxp - 2, fyp - 1, 4, 3, '#545454'); for (var mg = 0; mg < 7; mg++) p.r(fxp + 2 + mg, fyp - 1 - Math.floor(mg / 2), 1, 3 + Math.floor(mg / 2) * 2, mg === 6 ? '#fcfcfc' : (mg % 3 ? '#e01020' : '#f87858')); }
    else if (K.prop === 'stopwatch') { p.disc(fxp + 1, fyp - 4, 3, '#bcbcbc'); p.disc(fxp + 1, fyp - 4, 2, '#fcfcfc'); p.r(fxp + 1, fyp - 6, 1, 2, '#101010'); p.r(fxp, fyp - 8, 2, 1, '#bcbcbc'); }
    else if (K.prop === 'clipboard') { p.r(fxp - 1, fyp - 9, 8, 10, '#a87830'); p.r(fxp, fyp - 8, 6, 8, '#fcfcfc'); for (var cl = 0; cl < 3; cl++) p.r(fxp + 1, fyp - 6 + cl * 2, 4, 1, '#545454'); p.r(fxp + 2, fyp - 10, 3, 2, '#7c7c7c'); }
    else if (K.prop === 'hotdog') { p.ell(fxp + 3, fyp - 3, 7, 2, '#f0c070'); p.ell(fxp + 3, fyp - 4, 7, 1, '#c84a20'); for (var m = 0; m < 5; m++) p.r(fxp - 2 + m * 2, fyp - 5 + (m % 2), 1, 1, '#f8d020'); p.r(fxp, fyp - 6, 2, 1, '#20a040'); }
  }
  // head: big jaw, heavy brow, small fierce eyes
  var h = K;
  p.r(hdX - 6, hdY - 4, 12, 12, h.skin); p.ell(hdX, hdY - 3, 6, 5, h.skin); p.r(hdX - 5, hdY + 6, 12, 4, h.skin);
  p.r(hdX - 6, hdY + 4, 2, 5, h.skin2); p.r(hdX - 4, hdY + 9, 11, 1, h.skin2);
  p.r(hdX - 5, hdY - 1, 3, 4, h.skin2); p.r(hdX - 5, hdY, 2, 2, h.skin); // ear
  p.r(hdX + 5, hdY + 1, 3, 3, h.skin); p.r(hdX + 7, hdY + 3, 1, 1, h.skin2); // nose
  if (h.prop === 'stopwatch' && h.key === 'tony') p.r(hdX + 6, hdY + 1, 2, 3, '#e05050');
  // brow and eye
  var angry = yell ? 1 : 0;
  p.r(hdX + 1, hdY - 2 - angry, 6, 2, h.hair); if (angry) p.r(hdX + 5, hdY - 1, 2, 1, h.hair);
  p.r(hdX + 2, hdY, 4, 2, '#fcfcfc'); p.r(hdX + 4 + (yell ? 1 : 0), hdY, 2, 2, '#101010');
  if (h.shades) { p.r(hdX + 1, hdY - 1, 7, 3, '#101010'); p.r(hdX - 4, hdY, 5, 1, '#101010'); p.r(hdX + 2, hdY - 1, 2, 1, '#7c7c9c'); }
  // mouth
  if (yell) {
    var op = Math.floor(t * 8) % 2;
    p.r(hdX + 1, hdY + 5, 7, 3 + op, '#5a0808'); p.r(hdX + 1, hdY + 5, 7, 1, '#fcfcfc'); p.r(hdX + 2, hdY + 7 + op, 5, 1, '#e05050');
  } else { p.r(hdX + 2, hdY + 6, 6, 1, h.skin2); p.r(hdX + 7, hdY + 5, 1, 1, h.skin2); }
  if (h.stache) { p.r(hdX + 1, hdY + 4, 8, 2, h.hair); p.r(hdX, hdY + 5, 2, 2, h.hair); }
  if (h.beard) { p.r(hdX - 4, hdY + 5, 5, 5, h.hair); p.r(hdX - 4, hdY + 9, 12, 2, h.hair); if (!yell) p.r(hdX + 1, hdY + 8, 7, 2, h.hair); }
  // hair and hats
  switch (h.look) {
    case 'flattop': p.r(hdX - 6, hdY - 9, 12, 5, h.hair); p.r(hdX - 6, hdY - 9, 12, 1, '#4a3420'); p.r(hdX - 6, hdY - 4, 2, 4, h.hair); break;
    case 'flatcap': p.ell(hdX, hdY - 5, 7, 4, h.cap); p.r(hdX - 7, hdY - 5, 14, 2, h.cap); p.r(hdX + 4, hdY - 4, 6, 2, h.cap2); p.r(hdX - 6, hdY - 8, 8, 1, '#9a9aa0'); p.r(hdX - 7, hdY - 3, 3, 4, h.hair); break;
    case 'visor': p.r(hdX - 6, hdY - 8, 11, 5, h.hair); p.r(hdX - 6, hdY - 5, 13, 2, h.cap); p.r(hdX + 3, hdY - 4, 7, 2, h.cap2);
      var pt = Math.sin(t * 9) * 1.5; p.line(hdX - 6, hdY - 5, hdX - 12, hdY + 1 + pt, h.hair, 3); p.r(hdX - 7, hdY - 6, 2, 3, h.cap); break;
    case 'mullet': p.r(hdX - 6, hdY - 9, 12, 6, h.hair); p.ell(hdX - 1, hdY - 8, 6, 2, h.hair); p.r(hdX - 8, hdY - 4, 4, 13, h.hair); p.r(hdX - 6, hdY - 5, 13, 2, h.band); break;
    case 'ballcap': p.ell(hdX - 1, hdY - 5, 7, 5, h.cap); p.r(hdX - 7, hdY - 5, 13, 2, h.cap); p.r(hdX + 4, hdY - 4, 8, 2, h.cap2); p.r(hdX - 1, hdY - 9, 2, 1, h.cap2); if (h.capMark) p.r(hdX, hdY - 7, 3, 2, h.capMark); p.r(hdX - 7, hdY - 3, 2, 4, h.hair); break;
    case 'toque': p.ell(hdX - 1, hdY - 5, 7, 5, h.cap); p.r(hdX - 7, hdY - 5, 13, 3, h.cap); p.r(hdX - 7, hdY - 3, 13, 2, h.cap2); p.r(hdX - 6, hdY - 7, 10, 1, h.cap2); p.disc(hdX - 6, hdY - 9, 2, h.pom); p.r(hdX - 7, hdY - 1, 2, 2, h.hair); break;
    case 'beret': p.r(hdX - 6, hdY - 6, 12, 3, h.hair); p.ell(hdX - 2, hdY - 6, 8, 3, h.cap); p.r(hdX - 9, hdY - 6, 15, 2, h.cap); p.r(hdX - 2, hdY - 10, 1, 2, h.cap); p.r(hdX - 6, hdY - 4, 2, 4, h.hair); break;
    case 'short': p.r(hdX - 6, hdY - 7, 12, 3, h.hair); p.ell(hdX - 1, hdY - 6, 6, 2, h.hair); p.r(hdX - 6, hdY - 4, 2, 3, h.hair); break;
    case 'hachimaki': p.r(hdX - 6, hdY - 9, 12, 5, h.hair); p.ell(hdX, hdY - 8, 6, 2, h.hair); p.r(hdX - 6, hdY - 5, 13, 2, '#fcfcfc'); p.disc(hdX + 2, hdY - 4, 1, '#e01020');
      var hk = Math.sin(t * 9) * 1.5; p.line(hdX - 6, hdY - 4, hdX - 11, hdY + hk, '#fcfcfc', 2); p.line(hdX - 6, hdY - 4, hdX - 12, hdY - 3 + hk, '#fcfcfc', 1); p.r(hdX - 7, hdY - 3, 2, 3, h.hair); break;
    case 'paperhat': p.r(hdX - 6, hdY - 9, 12, 5, '#fcfcfc'); p.r(hdX - 6, hdY - 6, 12, 1, '#e01020'); p.r(hdX - 5, hdY - 11, 10, 2, '#fcfcfc'); p.r(hdX - 6, hdY - 4, 2, 3, h.hair); break;
  }
  if (h.scarf) { var sw = Math.sin(t * 8) * 1.5; p.r(hdX - 6, hdY + 9, 12, 3, h.scarf); p.r(hdX - 6, hdY + 10, 12, 1, h.scarf2); p.line(hdX - 6, hdY + 10, hdX - 13, hdY + 14 + sw, h.scarf, 3); p.r(hdX - 14, hdY + 13 + sw, 2, 3, h.scarf2); }
  // whistle on a cord, towel on the shoulders
  if (h.towel) { p.r(25, 12 + bob, 14, 4, '#fcfcfc'); p.r(25, 13 + bob, 14, 1, '#e01020'); p.r(25, 12 + bob, 3, 12, '#fcfcfc'); p.r(25, 18 + bob, 3, 1, '#e01020'); }
  else if (h.key !== 'hank' && !h.scarf) { p.line(hdX - 1, hdY + 10, 35, 20 + bob, '#bcbcbc', 1); p.r(34, 20 + bob, 3, 2, '#f8b800'); }
  // sweat when it is close
  if (yell && Math.floor(t * 3) % 2) { p.r(hdX - 8, hdY - 6, 1, 2, '#a4e4fc'); p.r(hdX - 9, hdY - 3, 1, 2, '#a4e4fc'); }
}
/* the coach is drawn at 64 px and shrunk, so he stands only a little taller than the rider */
var COACH_PX = 46;

/* ---------- the game ---------- */
var KIND_COL = { warm: '#22c55e', hard: '#ef4444', easy: '#38bdf8', cool: '#a78bfa' };
function Game(ctx, themeKey, opts) {
  opts = opts || {};
  this.ctx = ctx; this.p = new P(ctx);
  this.img = ctx.createImageData(W, H);
  for (var i = 3; i < this.img.data.length; i += 4) this.img.data[i] = 255;
  this.buf = new Buf(); this.buf.d = this.img.data;
  this.rider = new Sprite(48, 46); this.coachBig = new Sprite(64, 64); this.coach = new Sprite(COACH_PX, COACH_PX);
  this.pxPerSec = opts.pxPerSec || 24; this.maxTZ = opts.maxTZ || 3 * W; this.strip = opts.strip !== false;
  this.phase = 0; this.coachPhase = 0; this.lastAnim = null;
  this.scroll = 0; this.cam = 0; this.lastT = null; this.worldRate = 0; this.kx = 0;
  this.riderKey = opts.rider || 'redteam';
  this.coachKey = opts.coach || 'sarge'; this.chaserKey = opts.chaser || 'neko_gold'; this.chaseAll = !!opts.chaseAll; this.chaserSpr = new Sprite(CH_W, CH_H);
  this.setTheme(themeKey);
}
Game.prototype.setRider = function (key) { this.riderKey = key; };
Game.prototype.setCoach = function (key) { this.coachKey = key; };
/* which prop stands in slot i: never the same kind as one of the last three, never overlapping the one before */
var ANIM_W = { chiflag: 16, stall: 30, vent: 12, vsign: 14, drone: 16, torii: 30, yatai: 32, dtorii: 28, eye: 78, steam: 14 };
function propW(type) { return DECOR[type] ? DECOR[type].w : (ANIM_W[type] || 16); }
Game.prototype.propAt = function (i, slot, pScroll, riderWorld, riderX, kx, depth) {
  var C = this._pc, hit = C[i];
  if (hit !== undefined) return hit;
  var off = Math.floor(hsh(i) * 12), sx = Math.round(i * slot + off - pScroll), dwx = riderWorld + (sx - riderX) * kx, r = null;
  if (dwx >= 0) {
    var sc = sceneAt(this.blocks, dwx, this.maxTZ), S = (sc.b && hsh(i * 1.7) < sc.f) ? sc.b : sc.a, list = S.decor;
    if (list && list.length && (S.every || hsh(i + 3) <= 1 - (S.sparse || 0.3))) {
      var recent = [], edge = -1e9;
      if (depth < 6) for (var j = i - 1; j >= i - 6; j--) {
        var q = this.propAt(j, slot, pScroll, riderWorld, riderX, kx, depth + 1);
        if (!q) continue;
        if (recent.length < 3) recent.push(q.type);
        edge = Math.max(edge, j * slot + q.off + q.w / 2);
      }
      var start = Math.floor(hsh(i + 7) * list.length), type = null;
      for (var k = 0; k < list.length; k++) { var ty = list[(start + k) % list.length]; if (recent.indexOf(ty) < 0) { type = ty; break; } }
      if (type && (type === 'wheel' || (DECOR[type] && DECOR[type].rare) || (ANIM[type] && ANIM[type].rare)) && md(i, 5)) type = null;
      if (type) { var w = propW(type); if (i * slot + off - w / 2 >= edge + 5) r = { type: type, w: w, off: off, S: S }; }
    }
  }
  if (depth === 0 || r === null) { C[i] = r; this._pcN++; }
  return r;
};
Game.prototype.setChaser = function (key) { this.chaserKey = key; };
Game.prototype.setTheme = function (key) {
  this.theme = THEMES.filter(function (t) { return t.key === key; })[0] || THEMES[0];
  if (this.steps) this.setSession(this.steps);
};
/* steps: [{kind:'warm'|'hard'|'easy'|'cool', seconds}] in order */
Game.prototype.setSession = function (steps) {
  this._pc = null;
  this.steps = steps;
  var blocks = [], acc = 0, seen = {}, th = this.theme;
  for (var i = 0; i < steps.length; i++) {
    var k = steps[i].kind, s = steps[i].seconds, last = blocks[blocks.length - 1];
    if (last && last.kind === k) { last.end += s * this.pxPerSec; last.sec += s; }
    else {
      var n = seen[k] = (seen[k] === undefined ? 0 : seen[k] + 1), list = th.scenes[k] || th.scenes.easy;
      blocks.push({ kind: k, start: acc * this.pxPerSec, end: (acc + s) * this.pxPerSec, sec: s, scene: list[n % list.length] });
    }
    acc += s;
  }
  blocks.link = th.link || null;
  this.blocks = blocks; this.session = acc; this.worldEnd = acc * this.pxPerSec;
};
/* state: {t: session seconds done, anim: clock seconds, gap: 0 caught .. 1 far, cadence: rpm, under: bool} */
Game.prototype.draw = function (state) {
  var th = this.theme, p = this.p, ctx = this.ctx, t = state.anim, sess = this.session;
  var dt = this.lastAnim === null ? 0 : Math.max(0, Math.min(0.2, t - this.lastAnim)); this.lastAnim = t;
  var done = state.t >= sess, ts = Math.min(state.t, sess);
  var riderWorld = ts * this.pxPerSec, riderX = 96;
  var here = sceneAt(this.blocks, riderWorld, this.maxTZ), main = here.f > 0.5 && here.b ? here.b : here.a;
  var kind = this.blocks[here.f > 0.5 && here.b ? here.i + (riderWorld > this.blocks[here.i].end ? 0 : 0) : here.i].kind;
  for (var bi = 0; bi < this.blocks.length; bi++) if (riderWorld < this.blocks[bi].end) { kind = this.blocks[bi].kind; break; }
  var hard = kind === 'hard' && !done;

  // the camera runs at its own pace, so the layers slide past at a speed you can feel,
  // faster on the hard parts, and stops when the session is paused or done
  if (this.lastT !== null && dt > 0) {
    var rate = Math.max(0, riderWorld - this.lastT) / dt;
    if (rate > 0) this.worldRate = this.worldRate ? this.worldRate + (rate - this.worldRate) * Math.min(1, dt * 2) : rate;
  }
  var moving = this.lastT !== null && riderWorld > this.lastT;
  this.lastT = riderWorld;
  var cadIn = state.cadence || (hard ? 95 : 82);
  var target = done ? 0 : (moving || dt === 0 ? cadIn * 0.7 * (hard ? 1.35 : 1) : 0);
  this.cam += (target - this.cam) * Math.min(1, dt * 1.5);
  if (this.lastAnim !== null && this.cam > 0 && this.cam < 0.5 && target === 0) this.cam = 0;
  this.scroll += this.cam * dt;
  var scroll = this.scroll;
  // world px per screen px, so scene changes and gates slide with the road, not slower than it
  if (!this.kx) this.kx = this.pxPerSec / 57;
  if (this.cam > 8 && this.worldRate > 0) { var kt = Math.max(0.15, Math.min(4, this.worldRate / this.cam)); this.kx += (kt - this.kx) * Math.min(1, dt * 0.8); }
  var kx = this.kx;

  drawBackground(this.buf, th, this.blocks, riderWorld, riderX, t, this.maxTZ, scroll, kx);
  if (here.a.rainbow || (here.b && here.b.rainbow)) this.rainbow(here);
  ctx.putImageData(this.img, 0, 0);

  // neon perspective grid
  var gridA = here.a.grid, gridB = here.b ? here.b.grid : null;
  if (gridA || gridB) {
    var gc = cs(th.picker.at(gridA || gridB, gridB || gridA, here.f, 0, 0));
    var ph = (scroll * 0.03) % 1;
    for (var k = 0; k < 8; k++) { var gy = G + 2 + Math.round(0.42 * (k + ph) * (k + ph)); if (gy < STRIP) p.r(0, gy, W, 1, gc); }
    var off = (scroll * 0.8) % 24;
    ctx.save(); ctx.beginPath(); ctx.rect(0, G + 1, W, STRIP - G - 1); ctx.clip();
    for (var v = -12; v <= 12; v++) { var x0 = 128 + (v * 32 - off * 1.33) * 0.55, x1 = 128 + (v * 32 - off * 1.33) * 2.2; p.line(x0, G + 1, x1, STRIP + 4, gc); }
    ctx.restore();
  }
  // flying traffic and the hologram over the neon city
  var trW = (here.a.traffic ? 1 - here.f : 0) + (here.b && here.b.traffic ? here.f : 0);
  if (trW > 0.05) drawTraffic(p, t, scroll, trW);
  var hoW = (here.a.holo ? 1 - here.f : 0) + (here.b && here.b.holo ? here.f : 0);
  if (hoW > 0.05) drawKoi(p, t, hoW);
  var laW = (here.a.lanterns ? 1 - here.f : 0) + (here.b && here.b.lanterns ? here.f : 0);
  if (laW > 0.05) drawLanterns(p, t, scroll, laW);
  if (here.a.boats || (here.b && here.b.boats)) { var bw = linkW(here, th.link); if (bw > 0.5) drawBoat(p, Math.round(md(t * 9 - scroll * 0.45, 520) - 100), t); }
  if (main.maglev) drawMaglev(p, W + 40 - ((t * 150) % 900), G - 50, t);
  // L train passing overhead
  if (main.train) drawTrain(p, W + 30 - ((t * 110) % 640));

  // how far ahead the finish is on screen: seconds left at the current pace, times the camera speed
  var destX = riderX + (this.worldEnd - riderWorld) / kx;
  if (done) destX = this.destX === undefined ? riderX : this.destX - this.cam * dt;
  this.destX = destX;
  // props on the far edge of the road slide at the far edge's speed; each takes its scene from where it stands
  var pScroll = scroll * rowSpeed(G), slot = 26, first = Math.floor((pScroll - 40) / slot), last = first + Math.ceil(W / slot) + 4;
  // the link's railing runs along the far edge of the road while it shows
  if (th.link && th.link.rail) drawLinkRail(p, this.blocks, riderWorld, riderX, kx, pScroll, th.link, this.maxTZ);
  // where the gates stand this frame, so no prop sits inside one
  var gateXs = [];
  if (th.link && this.blocks.length > 1) for (var gb = 0; gb < this.blocks.length - 1; gb++) {
    var gbz = this.blocks[gb].end, gtz = zoneTZ(this.blocks, gb, this.maxTZ);
    for (var gside = 0; gside < 2; gside++) gateXs.push(Math.round(riderX + (gbz + (gside ? 0.4 : -0.4) * gtz - riderWorld) / kx));
  }
  if (!this._pc || this._pcN > 4000) { this._pc = {}; this._pcN = 0; }
  for (var i = first; i <= last; i++) {
    var pr = this.propAt(i, slot, pScroll, riderWorld, riderX, kx, 0);
    if (!pr) continue;
    var sx = Math.round(i * slot + pr.off - pScroll);
    if (sx < -60 || sx > W + 60 || sx > destX - 40 - pr.w / 2) continue;
    var nearGate = false; for (var gq = 0; gq < gateXs.length; gq++) if (Math.abs(sx - gateXs[gq]) < 18 + pr.w / 2) nearGate = true;
    if (nearGate) continue;
    var S = pr.S, type = pr.type;
    if (ANIM[type]) { ANIM[type](p, sx, t, S.dp); continue; }
    var spr = decorSprite(type, S.dp, th.key + S.name, th.mode === 'nes' ? '#000000' : (th.glow ? null : cs(th.outline)), false);
    spr.blit(ctx, sx - spr.w / 2, G + 1 - spr.h + 1);
  }
  // things that belong to the road paint: beacons by London's crossings, steam from New York's manholes
  var hereD = (here.a.ground && here.a.ground.decal) || (here.b && here.b.ground && here.b.ground.decal);
  if (hereD && (hereD.beacon || hereD.steam)) {
    var dScroll = scroll * rowSpeed(G + 6), ev = hereD.every, c0 = Math.floor((dScroll - 80) / ev);
    for (var dc = c0; dc <= c0 + Math.ceil(W / ev) + 2; dc++) {
      var cellX = dc * ev - dScroll;
      var dsc = sceneAt(this.blocks, riderWorld + (cellX + ev * 0.5 - riderX) * kx, this.maxTZ), DS = dsc.f > 0.5 && dsc.b ? dsc.b : dsc.a, DD = DS.ground && DS.ground.decal;
      if (!DD) continue;
      if (DD.beacon && hsh(dc * 4.7 + 1.3) < DD.p) { var zx0 = Math.round(cellX + ev * 0.5); drawBeacon(p, zx0 - 4, t); drawBeacon(p, zx0 + (DD.w || 26) + 2, t); }
      if (DD.steam && hsh(dc * 5.9) < 0.8) { var mx = Math.round(cellX + Math.floor(hsh(dc * 2.3) * (ev - 40)) + 8) + 4, my = G + DS.ground.band + DD.hole; if (mx > -20 && mx < W + 20) drawSteam(p, mx, my, t + dc); }
    }
  }
  // each area's way out to the link, and the next area's way in
  if (th.link && this.blocks.length > 1) {
    for (var bk = 0; bk < this.blocks.length - 1; bk++) {
      var bz = this.blocks[bk].end, tzk = zoneTZ(this.blocks, bk, this.maxTZ);
      for (var side = 0; side < 2; side++) {
        var gwx = bz + (side ? 0.4 : -0.4) * tzk, gsx = Math.round(riderX + (gwx - riderWorld) / kx);
        if (gsx > -50 && gsx < W + 50 && gsx < destX - 30) drawGate(p, th.key, gsx, t, side, side ? this.blocks[bk + 1].scene : this.blocks[bk].scene);
      }
    }
  }
  drawDest(p, th.dest, Math.round(destX), t, done);

  // chaser
  var gap = state.gap === undefined ? 1 : state.gap;
  var chX = riderX - 40 - gap * 110;
  if (!done && chX > -70) {
    var near = 1 - gap;
    if (th.chaser === 'coach' && !this.chaseAll) {
      this.coachPhase += dt * (1.6 + near * 1.4) * Math.PI * 2;
      var yell = gap < 0.6;
      this.coachBig.clear(); drawCoach2(this.coachBig.p, coachLook(this.coachKey, th), this.coachPhase, yell, t);
      this.coach.shrinkFrom(this.coachBig); this.coach.outline('#000000');
      this.coach.blit(ctx, chX - COACH_PX / 2, G + 10 - COACH_PX);
      if (yell && Math.floor(t * 2) % 3 !== 2) bubble(p, chX + 6, G - COACH_PX - 14, gap < 0.3 ? 'FASTER!' : 'GO!');
    } else if (th.chaser === 'storm' && !this.chaseAll) drawStorm(p, chX, t, near);
    else {
      var ck = chaserSpec(this.chaserKey).key;
      drawChaserGlow(p, ck, chX, t, near);
      this.chaserSpr.clear(); drawChaserSprite(this.chaserSpr.p, ck, t, near);
      this.chaserSpr.outline('#000000'); this.chaserSpr.outline(chaserSpec(this.chaserKey).ol || '#fff3c0');
      this.chaserSpr.blit(ctx, chX - CH_CX, G - CH_GY);
    }
  }
  // rider
  var cad = done ? 0 : (state.cadence || (hard ? 95 : 82));
  this.phase += dt * cad / 60 * Math.PI * 2;
  var R = riderSpec(this.riderKey), RC = riderColors(R, th);
  this.rider.clear(); drawRider(this.rider.p, RC, this.phase, hard, done, t, R);
  this.rider.outline(th.outline, th.glow);
  this.rider.blit(ctx, riderX - 24, G + 12 - 46);
  // the near layer: things right by the camera rush past in front of the rider
  drawForeground(p, th, this.blocks, riderWorld, riderX, scroll, t, this.maxTZ, destX, done, kx);
  if (hard && state.under) { for (var sl = 0; sl < 4; sl++) p.r(riderX - 34 - ((t * 60 + sl * 9) % 20), G - 10 - sl * 6, 6, 1, 'rgba(255,255,255,0.6)'); }

  var skW = (here.a.sakura ? 1 - here.f : 0) + (here.b && here.b.sakura ? here.f : 0);
  if (skW > 0.05) drawSakura(p, t, skW);
  // weather
  var rainW = (here.a.rain ? 1 - here.f : 0) + (here.b && here.b.rain ? here.f : 0);
  var rainN = (here.a.rain && here.a.rainN) || (here.b && here.b.rain && here.b.rainN) || 70;
  if (rainW > 0.05) for (var r = 0; r < Math.round(rainN * rainW); r++) {
    var rx = (hsh(r) * 300 - t * 70 * (0.8 + hsh(r + 3))) % 300; if (rx < 0) rx += 300;
    var ry = (hsh(r + 9) * 140 + t * 150 * (0.9 + hsh(r + 1) * 0.3)) % (STRIP - 4);
    p.line(rx, ry, rx - 2, ry + 5, 'rgba(170,200,255,0.65)');
    if (ry > STRIP - 12 && r % 3 === 0) p.r(rx - 3, STRIP - 6 - (r % 5), 3, 1, 'rgba(220,235,255,0.7)');
  }
  var spW = (here.a.speed ? 1 - here.f : 0) + (here.b && here.b.speed ? here.f : 0);
  if (spW > 0.05 && hard) for (var l = 0; l < 10; l++) { var lx = W - ((hsh(l) * 300 + t * 260) % 320); p.r(lx, 14 + hsh(l + 1) * 90, 14, 1, 'rgba(255,255,255,' + (0.35 * spW) + ')'); }

  if (this.strip) this.drawStrip(ts);
  return { kind: kind, scene: main.name, done: done };
};
Game.prototype.rainbow = function (here) {
  var w = (here.a.rainbow ? 1 - here.f : 0) + (here.b && here.b.rainbow ? here.f : 0);
  var cols = ['#e8404a', '#f89a3a', '#f8e04a', '#5ac85a', '#4a8ae8', '#8a5ad8'].map(hx), cx = 190, cy = G + 24, d = this.buf;
  for (var y = 10; y < G - 10; y++) for (var x = 100; x < W; x++) {
    var r = Math.sqrt((x - cx) * (x - cx) + (y - cy) * (y - cy)), band = Math.floor((r - 70) / 2.5);
    if (band >= 0 && band < 6 && bay(x, y) < 0.5 * w) {
      var i = (y * W + x) * 4, dd = d.d;
      if (dd[i] > 130 || dd[i + 2] > 180) { var c = cols[band]; dd[i] = (dd[i] + c[0]) >> 1; dd[i + 1] = (dd[i + 1] + c[1]) >> 1; dd[i + 2] = (dd[i + 2] + c[2]) >> 1; }
    }
  }
};
Game.prototype.drawStrip = function (ts) {
  var p = this.p, sess = this.session;
  p.r(0, STRIP, W, H - STRIP, '#0b0b14');
  var acc = 0;
  for (var s = 0; s < this.blocks.length; s++) {
    var b = this.blocks[s], x0 = 4 + Math.round(acc / sess * 236); acc += b.sec;
    var x1 = 4 + Math.round(acc / sess * 236);
    p.r(x0, STRIP + 2, Math.max(1, x1 - x0 - 1), 2, KIND_COL[b.kind]);
  }
  p.r(244, STRIP + 1, 1, 4, '#ffffff'); p.r(245, STRIP + 1, 4, 2, '#ffd24a');
  p.r(4 + Math.round(ts / sess * 236), STRIP, 1, 6, '#ffffff');
};

/* a single rider on a strip of ground, for a picker */
function riderCard(ctx, riderKey, themeKey, state) {
  var th = THEMES.filter(function (x) { return x.key === themeKey; })[0] || THEMES[0];
  var R = riderSpec(riderKey), C = riderColors(R, th), w = ctx.canvas.width, h = ctx.canvas.height, p = new P(ctx);
  var S = th.scenes.warm[0], sky = S.sky;
  ctx.clearRect(0, 0, w, h);
  for (var y = 0; y < h - 8; y++) p.r(0, y, w, 1, sky[Math.min(sky.length - 1, Math.floor(y / (h - 8) * sky.length))]);
  var Gd = S.ground, off = Math.floor((state.scroll || 0));
  for (var gy = h - 8; gy < h; gy++) for (var x = 0; x < w; x++) { var c = groundAt(Gd, x + off * rowSpeed(G + gy - (h - 8)), G + gy - (h - 8), x, state.t || 0); if (c) p.r(x, gy, 1, 1, c); }
  if (!riderCard.spr) riderCard.spr = new Sprite(48, 46);
  var spr = riderCard.spr; spr.clear(); drawRider(spr.p, C, state.phase || 0, !!state.hard, false, state.t || 0, R); spr.outline(th.outline, th.glow);
  spr.blit(ctx, Math.round(w / 2 - 24), h - 8 + 12 - 46);
}

/* the coach on a strip of ground, for a picker */
function coachCard(ctx, coachKey, state) {
  var th = THEMES[0], w = ctx.canvas.width, h = ctx.canvas.height, p = new P(ctx), S = th.scenes.warm[0], sky = S.sky;
  ctx.clearRect(0, 0, w, h);
  for (var y = 0; y < h - 8; y++) p.r(0, y, w, 1, sky[Math.min(sky.length - 1, Math.floor(y / (h - 8) * sky.length))]);
  var off = Math.floor(state.scroll || 0);
  for (var gy = h - 8; gy < h; gy++) for (var x = 0; x < w; x++) { var c = groundAt(S.ground, x + off * rowSpeed(G + gy - (h - 8)), G + gy - (h - 8), x, state.t || 0); if (c) p.r(x, gy, 1, 1, c); }
  if (!coachCard.spr) { coachCard.big = new Sprite(64, 64); coachCard.spr = new Sprite(COACH_PX, COACH_PX); }
  var spr = coachCard.spr; coachCard.big.clear(); drawCoach2(coachCard.big.p, coachLook(coachKey, state.theme ? THEMES.filter(function (x) { return x.key === state.theme; })[0] : null), state.phase || 0, !!state.yell, state.t || 0);
  spr.shrinkFrom(coachCard.big); spr.outline('#000000');
  spr.blit(ctx, Math.round(w / 2 - COACH_PX / 2), h - 8 + 10 - COACH_PX);
  if (state.yell && state.bubble) bubble(p, Math.round(w / 2 - 22), 2, state.bubble);
}

/* a still of one chaser on its own 96x80 sprite, for the app's pictures */
function chaserCard(ctx, key, state) {
  state = state || {};
  var spr = new Sprite(CH_W, CH_H);
  drawChaserSprite(spr.p, chaserSpec(key).key, state.t || 0.3, state.near || 0.6);
  spr.outline('#000000'); spr.outline(chaserSpec(key).ol || '#fff3c0');
  spr.blit(ctx, 0, 0);
}
root.BikeGame = {
  W: W, H: H, chaserCard: chaserCard, THEMES: THEMES, RIDERS: RIDERS.map(function (r) { return { key: r.key, name: r.name, about: r.about }; }),
  riderCard: riderCard, coachCard: coachCard,
  COACHES: COACHES.map(function (c) { return { key: c.key, name: c.name, about: c.about }; }),
  CHASERS: CHASERS.map(function (c) { return { key: c.key, name: c.name, about: c.about }; }),
  create: function (ctx, themeKey, opts) { return new Game(ctx, themeKey, opts); },
  setCanvasFactory: function (f) { makeCanvas = f; }
};
function drawBeacon(p, x, t) {
  if (x < -6 || x > W + 6) return;
  p.r(x - 1, G - 21, 4, 22, '#000000');
  for (var k = 0; k < 10; k++) p.r(x, G - 20 + k * 2, 2, 2, k % 2 ? '#000000' : '#fcfcfc');
  var lit = Math.floor(t * 1.6) % 2 === 0;
  p.disc(x + 1, G - 24, 3.4, '#000000'); p.disc(x + 1, G - 24, 2.6, lit ? '#fca044' : '#c84c0c');
  if (lit) { p.r(x, G - 26, 1, 1, '#fce0a8'); p.r(x - 3, G - 24, 1, 1, '#fca044'); p.r(x + 5, G - 24, 1, 1, '#fca044'); }
}
function drawSteam(p, x, y, t) {
  for (var k = 0; k < 4; k++) {
    var ph = ((t * 0.5 + k / 4) % 1 + 1) % 1, r = 2 + ph * 4, px = x + Math.sin(t * 1.7 + k * 2) * 3 * ph, py = y - 2 - ph * 34;
    p.disc(px, py, r, ph < 0.5 ? '#fcfcfc' : '#bcbcbc');
    if (ph < 0.7) p.disc(px - r * 0.3, py - r * 0.3, r * 0.5, '#fcfcfc');
  }
}
})(typeof window !== 'undefined' ? window : globalThis);
