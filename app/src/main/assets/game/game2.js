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
  if (L.shape === 'ltrack' || L.shape === 'bridge' || L.shape === 'pier') return G - L.base;
  return G - SHAPES[L.shape](L, coord);
}
function layerColor(L, coord, y, top, t, x) {
  if (!L || L.shape === 'none') return null;
  var dy = y - top;
  switch (L.shape) {
    case 'skyline': if (y < top) return antennaColor(L, coord, y, top, L.pal); return skyColor(L, coord, y, top, L.pal);
    case 'mountains': {
      if (y < top) return null;
      var slope = SHAPES.mountains(L, coord + 1) - SHAPES.mountains(L, coord);
      var hgt = G - top;
      if (L.snow && hgt > L.base + L.amp * 0.62 && dy < 3 + (hgt - L.base - L.amp * 0.62) * 0.6) return slope < 0 && bay(x, y) < 0.5 ? L.snowSh : L.snow;
      if (dy === 0) return L.hi;
      if (slope < 0) return (y > G - 6 && bay(x, y) < 0.5) ? L.c : L.sh;
      return (y > G - 6 && bay(x, y) < 0.3) ? L.sh : L.c;
    }
    case 'water': {
      if (y < top) return null;
      if (dy === 0) return L.hi;
      var rip = hsh(Math.floor((coord + t * 8) / 5) * 31 + y * 7);
      if (rip > 0.86) return L.hi;
      if (L.refl && rip > 0.7 && (y & 1)) return L.refl;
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
      if (y >= G - 6) return (hsh(Math.floor((coord + t * 6) / 4) + y) > 0.85) ? L.hi : (y & 1 ? L.water : L.water2 || L.water);
      return null;
    }
    case 'pier': {
      var u3 = Math.floor(coord) % 14;
      if (dy >= 0 && dy < 2) return dy === 0 ? L.hi : L.c;
      if (dy >= 2 && u3 < 2) return L.sh;
      if (y >= G - 5) return (hsh(Math.floor((coord + t * 6) / 4) + y) > 0.85) ? L.hi : L.water;
      return null;
    }
    default: {
      if (y < top) return null;
      if (dy === 0) return L.hi;
      if (dy === 1 && bay(x, y) < 0.5) return L.hi;
      if (L.sh && y > G - (L.shDepth || 4)) return bay(x, y) < 0.6 ? L.sh : L.c;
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
  if (mode === 'nes') return f < 0.5 ? S.sky[i] : S.sky[i + 1];
  if (mode === 'smooth') { var q = Math.round(f * 6) / 6; return bay(x, y) < (f * 6 - Math.floor(f * 6)) ? mix(S.sky[i], S.sky[i + 1], Math.min(1, q + 1 / 6)) : mix(S.sky[i], S.sky[i + 1], q); }
  // snes: flat band with a 4-row ordered-dither seam into the next band
  return f > 0.72 && bay(x, y) < (f - 0.72) / 0.28 ? S.sky[i + 1] : S.sky[i];
}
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
  switch (Gd.tex) {
    case 'brick': {
      var row = Math.floor(ry / 4), off = row % 2 ? 4 : 0;
      if (ry % 4 === 3 || (u + off) % 8 === 0) return Gd.mortar;
      return ((u + off) % 8 === 1 || ry % 4 === 0) ? Gd.hi : Gd.c;
    }
    case 'path': {
      if (ry === Gd.lineAt) return (Math.floor(wx / 6) % 2 === 0) ? Gd.line : Gd.c;
      var pb = hsh(Math.floor(wx / 3) * 13 + ry * 17);
      if (pb > 0.93) return Gd.hi; if (pb < 0.06) return Gd.sh;
      return ry > 14 ? (bay(x, y) < 0.5 ? Gd.sh : Gd.c) : Gd.c;
    }
    case 'asphalt': {
      if (ry === Gd.lineAt || ry === Gd.lineAt + 1) return (Math.floor(wx / 10) % 2 === 0) ? Gd.line : Gd.c;
      var ab = hsh(Math.floor(wx / 2) * 7 + ry * 11);
      return ab > 0.9 ? Gd.hi : ab < 0.08 ? Gd.sh : Gd.c;
    }
    case 'planks': {
      if (u % 7 === 0) return Gd.sh;
      return ry % 5 === 0 ? Gd.hi : Gd.c;
    }
    case 'neon': {
      return ry > 12 ? Gd.c : (bay(x, y) < ry / 12 ? Gd.c : Gd.sh);
    }
  }
  return Gd.c;
}

/* blocks: [{kind, start, end, scene}] in world px; maxTZ caps how long a transition lasts */
function sceneAt(blocks, wx, maxTZ) {
  var n = blocks.length, i = 0;
  if (wx <= blocks[0].start) return { a: blocks[0].scene, b: null, f: 0, i: 0 };
  while (i < n - 1 && wx >= blocks[i].end) i++;
  var B = blocks[i];
  if (i < n - 1) {
    var tz = Math.min(maxTZ, 0.4 * Math.min(B.end - B.start, blocks[i + 1].end - blocks[i + 1].start));
    if (wx > B.end - tz) return { a: B.scene, b: blocks[i + 1].scene, f: sstep((wx - (B.end - tz)) / (2 * tz)), i: i };
  }
  if (i > 0) {
    var A = blocks[i - 1], tz2 = Math.min(maxTZ, 0.4 * Math.min(A.end - A.start, B.end - B.start));
    if (wx < B.start + tz2) return { a: A.scene, b: B.scene, f: sstep((wx - (B.start - tz2)) / (2 * tz2)), i: i };
  }
  return { a: B.scene, b: null, f: 0, i: i };
}

/* a hazy far-off layer behind the 'far' one, made from the scene itself so every scene gets one */
function backSpec(S) {
  if (S._back !== undefined) return S._back;
  var F = S.far, sky = S.sky[S.sky.length - 1], b = null;
  if (F && F.shape !== 'none') {
    var base = F.shape === 'skyline' ? F.pal.c : F.c;
    var col = mix(base, sky, 0.6), col2 = mix(base, sky, 0.45);
    if (F.shape === 'skyline') b = { kind: 'blocks', top: ((F.base || 10) + (F.amp || 20)) * 1.1, seed: (F.seed || 1) + 5, c: col, hi: col2, win: F.pal.lit > 0.4 || S.stars ? mix(F.pal.win, col, 0.5) : null };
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
function drawBackground(buf, theme, blocks, riderWorld, riderX, t, maxTZ, scroll) {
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
    var wx = riderWorld + (sx - riderX);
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
      if (ca || cb) { var cc = (ca && cb) ? pick.at(ca, cb, sf, sx, y) : (ca ? (bay(sx, y) < 1 - sf ? ca : null) : (bay(sx, y) < sf ? cb : null)); if (cc) c = cc; }
      buf.px(sx, y, c);
    }
    // back + far + mid layers
    var bA = backSpec(A), bB = B ? backSpec(B) : null;
    if (bA || bB) {
      var tA = backTop(bA, backX), tB = bB ? backTop(bB, backX) : tA, top = Math.round(B ? (bA ? tA + (tB - tA) * f : tB) : tA);
      for (var by = top; by < G; by++) {
        var ka = bA ? backColor(bA, backX, by, top) : null, kb = bB ? backColor(bB, backX, by, top) : null;
        var kc = (ka && kb) ? pick.at(ka, kb, f, sx, by) : (ka ? (B && bay(sx, by) < f ? null : ka) : (kb && bay(sx, by) < f ? kb : null));
        if (kc) buf.px(sx, by, kc);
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
    var c = null;
    if (a && b) c = pick.at(a, b, f, sx, y2);
    else if (a) c = (f > 0 && bay(sx, y2) < f) ? null : a;
    else if (b) c = bay(sx, y2) < f ? b : null;
    if (c) buf.px(sx, y2, c);
  }
}

/* ---------- themes ---------- */
var T_CHICAGO = {
  key: 'chicago', name: 'Chicago coach chase', mode: 'nes', pickMode: 'dither', chaser: 'coach', dest: 'finish', outline: '#000000',
  rider: { jersey: '#3cbcfc', jersey2: '#fcfcfc', accent: '#f83800', shorts: '#000000', skin: '#fca044', skin2: '#e45c10', helmet: '#f83800', helmet2: '#a81000', frame: '#fcfcfc', frame2: '#bcbcbc', tire: '#000000', rim: '#bcbcbc', shoe: '#fcfcfc' },
  grid: null,
  scenes: {
    warm: [{
      name: 'Lakefront trail', sky: ['#0078f8', '#3cbcfc', '#a4e4fc', '#a4e4fc'], horizon: 86,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', mid: '#fcfcfc', y: 30, h: 7, w: 22, gap: 76, density: 0.6, spread: 18, seed: 2 },
      far: { shape: 'skyline', base: 12, amp: 26, seed: 1, every: 13, landmarks: { 2: 'hancock', 7: 'trump', 10: 'aon' }, pal: { c: '#7c7c7c', c2: '#0078f8', dark: '#000000', light: '#bcbcbc', hi: '#fcfcfc', sh: '#000000', win: '#a4e4fc', lit: 0.5 } },
      mid: { shape: 'water', base: 9, c: '#0078f8', sh: '#0058f8', hi: '#a4e4fc', refl: '#3cbcfc' },
      ground: { edge: '#007800', band: 3, bandTex: 'grass', bandC: '#00a800', band2: '#58d854', tex: 'path', c: '#bcbcbc', hi: '#fcfcfc', sh: '#7c7c7c', line: '#f8b800', lineAt: 9 },
      decor: ['tree', 'lamp', 'bench', 'tree', 'jogger'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }],
    hard: [{
      name: 'Under the L', sky: ['#0058f8', '#3cbcfc', '#a4e4fc'], horizon: 70, train: true,
      far: { shape: 'skyline', base: 30, amp: 34, seed: 4, every: 11, landmarks: { 3: 'willis', 8: 'aon' }, pal: { c: '#a81000', c2: '#7c7c7c', dark: '#000000', light: '#bcbcbc', hi: '#fcfcfc', sh: '#000000', win: '#f8d878', lit: 0.45 } },
      mid: { shape: 'ltrack', base: 34, c: '#545454', hi: '#7c7c7c', sh: '#000000' },
      ground: { edge: '#000000', band: 3, bandTex: 'curb', bandC: '#bcbcbc', band2: '#fcfcfc', tex: 'asphalt', c: '#545454', hi: '#7c7c7c', sh: '#000000', line: '#f8b800', lineAt: 11 },
      decor: ['hydrant', 'lamp', 'newsbox', 'lamp', 'sign'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }, {
      name: 'Riverwalk', sky: ['#0078f8', '#3cbcfc', '#a4e4fc'], horizon: 74,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#a4e4fc', y: 24, h: 6, w: 20, gap: 90, density: 0.5, spread: 12, seed: 5 },
      far: { shape: 'skyline', base: 22, amp: 30, seed: 7, every: 12, landmarks: { 1: 'marina', 2: 'marina', 6: 'trump', 10: 'willis' }, pal: { c: '#7c7c7c', c2: '#0058f8', dark: '#000000', light: '#fcfcfc', hi: '#fcfcfc', sh: '#000000', win: '#a4e4fc', lit: 0.5 } },
      mid: { shape: 'bridge', base: 16, c: '#a81000', hi: '#f87858', sh: '#881400', water: '#007800', water2: '#00a800' },
      ground: { edge: '#881400', band: 2, bandTex: 'rail', band2: '#000000', tex: 'brick', c: '#e45c10', hi: '#fca044', mortar: '#881400' },
      decor: ['lamp', 'planter', 'bench', 'lamp'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#ac7c00' }
    }],
    easy: [{
      name: 'Navy Pier', sky: ['#3cbcfc', '#a4e4fc', '#fcfcfc'], horizon: 92,
      clouds: { c: '#fcfcfc', hi: '#fcfcfc', sh: '#bcbcbc', y: 34, h: 8, w: 26, gap: 70, density: 0.65, spread: 16, seed: 3 },
      far: { shape: 'skyline', base: 6, amp: 14, seed: 9, every: 9, landmarks: { 4: 'hancock' }, pal: { c: '#a4e4fc', c2: '#a4e4fc', dark: '#3cbcfc', light: '#fcfcfc', hi: '#fcfcfc', sh: '#3cbcfc', win: '#fcfcfc', lit: 0.3 } },
      mid: { shape: 'water', base: 16, c: '#0078f8', sh: '#0058f8', hi: '#fcfcfc', refl: '#3cbcfc' },
      ground: { edge: '#503000', band: 3, bandTex: 'rail', band2: '#fcfcfc', tex: 'planks', c: '#ac7c00', hi: '#f8b800', sh: '#503000' },
      decor: ['flags', 'lamp', 'wheel', 'bench', 'flags'], dp: { leaf: '#00a800', leafHi: '#58d854', leafSh: '#007800', trunk: '#ac7c00', metal: '#000000', wood: '#a81000' }
    }],
    cool: [{
      name: 'Grant Park dusk', sky: ['#881400', '#e45c10', '#fca044', '#f8d878'], horizon: 96,
      sun: { x: 196, y: 80, r: 11, c: '#f8d878', c2: '#fce0a8' },
      far: { shape: 'skyline', base: 18, amp: 30, seed: 11, every: 11, landmarks: { 2: 'willis', 5: 'aon', 8: 'trump' }, pal: { c: '#6844fc', c2: '#881400', dark: '#000000', light: '#9878f8', hi: '#d8b8f8', sh: '#000000', win: '#f8d878', lit: 0.6 } },
      mid: { shape: 'treeline', base: 8, c: '#007800', hi: '#00a800', sh: '#005800' },
      ground: { edge: '#005800', band: 3, bandTex: 'grass', bandC: '#007800', band2: '#00a800', tex: 'path', c: '#fce0a8', hi: '#fcfcfc', sh: '#e45c10', line: '#fce0a8', lineAt: -1 },
      decor: ['tree', 'lamp', 'flowerbed', 'tree'], dp: { leaf: '#007800', leafHi: '#00a800', leafSh: '#005800', trunk: '#503000', metal: '#000000', wood: '#881400' }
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

var T_NEON = {
  key: 'neon', name: 'Neon grid', mode: 'smooth', pickMode: 'lerp', chaser: 'hovercar', dest: 'arcade', outline: '#22e6ff', glow: true, sunGlow: true,
  rider: { jersey: '#ff2bd6', jersey2: '#22e6ff', accent: '#ffe600', shorts: '#140028', skin: '#e8a888', skin2: '#a86a6a', helmet: '#22e6ff', helmet2: '#0a7a9a', frame: '#ffe600', frame2: '#b89a00', tire: '#0a0014', rim: '#22e6ff', shoe: '#ffffff' },
  scenes: {
    warm: [{
      name: 'Downtown dusk', sky: ['#0d0221', '#261447', '#541b5e', '#a6276b', '#ff6a5a'], horizon: 100, grid: '#ff3fd2',
      sun: { x: 140, y: 86, r: 24, c: '#ffd23f', c2: '#ff3f8e', stripes: true },
      far: { shape: 'skyline', base: 14, amp: 34, seed: 2, pal: { c: '#1a0a33', c2: '#24093f', dark: '#0d0220', light: '#2a1050', hi: '#ff3fd2', sh: '#0d0220', win: '#22e6ff', lit: 0.35 } },
      mid: { shape: 'none' },
      ground: { edge: '#ff3fd2', band: 1, tex: 'neon', c: '#120022', sh: '#3a0a5a' },
      decor: ['palm', 'neonsign', 'palm', 'lightpole'], dp: { leaf: '#0d0220', leafHi: '#ff3fd2', trunk: '#0d0220', metal: '#2a1050' }
    }],
    hard: [{
      name: 'Red tunnel', sky: ['#14000c', '#2e0024', '#5c0034', '#a00c40'], horizon: 96, grid: '#ff2b4a', speed: true,
      far: { shape: 'skyline', base: 38, amp: 40, seed: 5, pal: { c: '#2a0018', c2: '#3a0020', dark: '#14000c', light: '#4a0028', hi: '#ff2b4a', sh: '#14000c', win: '#ff8a3c', lit: 0.5 } },
      mid: { shape: 'ltrack', base: 44, c: '#3a0020', hi: '#ff2b4a', sh: '#14000c' },
      ground: { edge: '#ff2b4a', band: 1, tex: 'neon', c: '#140008', sh: '#40001a' },
      decor: ['lightpole', 'barrier', 'lightpole'], dp: { leaf: '#14000c', leafHi: '#ff2b4a', trunk: '#14000c', metal: '#3a0020' }
    }, {
      name: 'Overpass', sky: ['#05010f', '#120530', '#2a0a50', '#5a1070'], horizon: 98, grid: '#b14cff', stars: true, speed: true,
      far: { shape: 'skyline', base: 22, amp: 36, seed: 8, pal: { c: '#0e0626', c2: '#160a36', dark: '#05010f', light: '#22104a', hi: '#22e6ff', sh: '#05010f', win: '#ff3fd2', lit: 0.3 } },
      mid: { shape: 'ltrack', base: 30, c: '#1a0a40', hi: '#b14cff', sh: '#05010f' },
      ground: { edge: '#b14cff', band: 1, tex: 'neon', c: '#0a0418', sh: '#24084a' },
      decor: ['lightpole', 'neonsign', 'barrier'], dp: { leaf: '#05010f', leafHi: '#b14cff', trunk: '#05010f', metal: '#1a0a40' }
    }],
    easy: [{
      name: 'Bay bridge', sky: ['#020818', '#06203a', '#0c3e66', '#167a96'], horizon: 100, grid: '#22e6ff', stars: true,
      sun: { x: 70, y: 34, r: 8, c: '#e8fdff', c2: '#a0f4ff' },
      far: { shape: 'skyline', base: 8, amp: 18, seed: 12, pal: { c: '#06203a', c2: '#082a48', dark: '#020818', light: '#0c3e66', hi: '#22e6ff', sh: '#020818', win: '#9ff8ff', lit: 0.3 } },
      mid: { shape: 'bridge', base: 26, c: '#0a3a5a', hi: '#22e6ff', sh: '#062a40', water: '#04182e', water2: '#06243f' },
      ground: { edge: '#22e6ff', band: 1, tex: 'neon', c: '#020c18', sh: '#06304a' },
      decor: ['palm', 'lightpole', 'palm'], dp: { leaf: '#020818', leafHi: '#22e6ff', trunk: '#020818', metal: '#0a3a5a' }
    }],
    cool: [{
      name: 'Sunrise rooftops', sky: ['#2a0f2e', '#6a1f45', '#c2453f', '#ff9a3c', '#ffd27a'], horizon: 100, grid: '#ff9a3c',
      sun: { x: 176, y: 92, r: 22, c: '#fff3a8', c2: '#ff8a3c', stripes: true },
      far: { shape: 'skyline', base: 16, amp: 30, seed: 15, pal: { c: '#3a1024', c2: '#4a1430', dark: '#2a0a1c', light: '#5a1a38', hi: '#ffb35a', sh: '#2a0a1c', win: '#ffd27a', lit: 0.25 } },
      mid: { shape: 'none' },
      ground: { edge: '#ff9a3c', band: 1, tex: 'neon', c: '#1a0812', sh: '#4a1428' },
      decor: ['palm', 'neonsign', 'palm'], dp: { leaf: '#2a0a1c', leafHi: '#ff9a3c', trunk: '#2a0a1c', metal: '#4a1430' }
    }]
  }
};

/* turn every '#rrggbb' in a theme into [r,g,b] once */
function prep(o, path) {
  if (typeof o === 'string') return o[0] === '#' && path !== 'outline' && path !== 'rider' ? hx(o) : o;
  if (Array.isArray(o)) return o.map(function (v) { return prep(v, path); });
  if (o && typeof o === 'object') { var r = {}; for (var k in o) r[k] = (k === 'rider' || k === 'outline') ? o[k] : prep(o[k], k); return r; }
  return o;
}
var THEMES = [T_CHICAGO, T_STORM, T_NEON].map(function (t) { var p = prep(t, ''); p.picker = new Picker(p.pickMode); return p; });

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
/* Neon grid's chaser: an original hover cruiser with a light bar and a searchlight */
function drawHover(p, x, t, near) {
  var c = p.c, y = G - 34 + Math.round(Math.sin(t * 3) * 2);
  c.fillStyle = 'rgba(255,240,170,' + (0.10 + near * 0.12) + ')'; c.beginPath(); c.moveTo(x + 22, y + 8); c.lineTo(x + 92, G + 14); c.lineTo(x + 52, G + 14); c.closePath(); c.fill();
  p.ell(x + 4, G + 4, 22, 2, 'rgba(34,230,255,0.35)');
  for (var f = 0; f < 3; f++) p.r(x - 22 - f * 3 - ((t * 30) % 3), y + 6 + f, 4, 1, f % 2 ? '#ff8a3c' : '#ffe600');
  // hull
  p.c.fillStyle = '#2a0a4a'; c.beginPath(); c.moveTo(x - 20, y + 4); c.lineTo(x + 22, y + 6); c.lineTo(x + 26, y + 10); c.lineTo(x - 18, y + 11); c.closePath(); c.fill();
  p.r(x - 18, y + 9, 42, 1, '#ff3fd2'); p.r(x - 20, y + 4, 40, 1, '#b14cff');
  p.c.fillStyle = '#22e6ff'; c.beginPath(); c.moveTo(x - 6, y + 4); c.lineTo(x + 2, y - 3); c.lineTo(x + 12, y - 3); c.lineTo(x + 16, y + 5); c.closePath(); c.fill();
  p.r(x + 1, y - 2, 6, 1, '#e8fdff');
  p.r(x - 22, y, 3, 6, '#2a0a4a'); p.r(x - 22, y, 3, 1, '#ff3fd2');
  var blink = Math.floor(t * 8) % 2;
  p.r(x + 2, y - 6, 4, 2, blink ? '#ff2b4a' : '#4a2bff'); p.r(x + 7, y - 6, 4, 2, blink ? '#4a2bff' : '#ff2b4a');
  if (blink) { c.fillStyle = 'rgba(255,43,74,0.25)'; c.fillRect(x - 4, y - 12, 12, 10); } else { c.fillStyle = 'rgba(74,43,255,0.25)'; c.fillRect(x + 4, y - 12, 12, 10); }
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
  { key: 'classic', name: 'Classic', about: 'Road bike in the kit that matches each look', theme: true, bike: 'road', head: 'aero' },
  { key: 'tt', name: 'Time trialist', about: 'Skinsuit, teardrop helmet, disc wheel and aero bars', bike: 'tt', head: 'tt', pose: 'tt',
    pal: { jersey: '#1f6feb', jersey2: '#ffffff', accent: '#ffd23f', shorts: '#1f6feb', skin: '#e0ac7e', skin2: '#b07a50', helmet: '#ffffff', helmet2: '#8a94aa', visor: '#ff9a2e', frame: '#1a1a1a', frame2: '#3a3a44', tire: '#000000', rim: '#4a4a54', disc: '#2a2a34', shoe: '#ffffff' } },
  { key: 'mtb', name: 'Mountain biker', about: 'Baggy shorts, peaked helmet, knobby tyres and a backpack', bike: 'mtb', head: 'mtb', pose: 'upright', pack: true,
    pal: { jersey: '#f28c28', jersey2: '#ffd8a0', accent: '#2a2a2a', shorts: '#4a6a3a', skin: '#8d5a3b', skin2: '#5e3a24', helmet: '#2a2a2a', helmet2: '#5a5a5a', frame: '#2f9f4f', frame2: '#1f6034', tire: '#1a1a1a', rim: '#6a6a6a', shoe: '#5a3a20', pack: '#c0392b', pack2: '#7a1a12' } },
  { key: 'courier', name: 'City courier', about: 'Backwards cap, beard, messenger bag and a pink fixie', bike: 'fixie', head: 'capback', face: 'beard', bag: true,
    pal: { jersey: '#2b2b2b', jersey2: '#5a5a5a', accent: '#e74c3c', shorts: '#2a4a7a', skin: '#f1c27d', skin2: '#c68642', cap: '#e74c3c', cap2: '#a03020', hair: '#5a3a1e', frame: '#ff4fa3', frame2: '#b83377', tire: '#101010', rim: '#ff4fa3', shoe: '#e8e8e8', bag: '#e0b84a', bag2: '#9a7a20', strap: '#101010' } },
  { key: 'retro', name: 'Retro pro', about: 'Wool jersey with chest bands, cotton cap, moustache and a steel bike', bike: 'steel', head: 'casquette', face: 'moustache', stripes: true, socks: true,
    pal: { jersey: '#c0392b', jersey2: '#ffffff', accent: '#1f3a8a', shorts: '#111111', skin: '#ffcc99', skin2: '#d9a066', cap: '#ffffff', cap2: '#1f3a8a', hair: '#3a2414', frame: '#2ab09a', frame2: '#178070', tire: '#202020', rim: '#d8d8d8', shoe: '#111111', sock: '#ffffff', bottle: '#e8e8e8' } },
  { key: 'climber', name: 'Climber', about: 'Slim build, polka-dot jersey and a light white bike', bike: 'road', head: 'round', dots: true, slim: true,
    pal: { jersey: '#ffffff', jersey2: '#e8e8e8', accent: '#e02020', shorts: '#1a1a1a', skin: '#f5d0b0', skin2: '#d09a78', helmet: '#e02020', helmet2: '#901010', frame: '#f4f4f4', frame2: '#bcbcbc', tire: '#101010', rim: '#e02020', shoe: '#ffffff' } },
  { key: 'ponytail', name: 'Ponytail', about: 'Green kit, ponytail bouncing out of the helmet, purple bike', bike: 'road', head: 'round', hair: 'ponytail',
    pal: { jersey: '#2ecc71', jersey2: '#b8f8c8', accent: '#ffffff', shorts: '#1a1a2a', skin: '#ffd5b8', skin2: '#e0a080', helmet: '#ffffff', helmet2: '#b0b0c0', hair: '#9a4a1a', frame: '#8e44ad', frame2: '#5e2d73', tire: '#101010', rim: '#dddddd', shoe: '#2ecc71' } },
  { key: 'sprinter', name: 'Sprinter', about: 'Big legs and shoulders, rainbow-band jersey, black bike', bike: 'road', head: 'aero', build: 1, bands: true,
    pal: { jersey: '#ffffff', jersey2: '#e0e0e0', accent: '#101010', shorts: '#101010', skin: '#6b4226', skin2: '#4a2c18', helmet: '#101010', helmet2: '#4a4a4a', frame: '#1a1a1a', frame2: '#3a3a3a', tire: '#000000', rim: '#f8c838', shoe: '#ffffff' } },
  { key: 'robot', name: 'Robot', about: 'Chrome rider with a glowing visor and an orange frame', bike: 'road', head: 'robot',
    pal: { jersey: '#c8d0dc', jersey2: '#ffffff', accent: '#ff3355', shorts: '#5a6270', skin: '#a0a8b4', skin2: '#6a7280', helmet: '#c8d0dc', helmet2: '#7a8290', eye: '#ff3355', frame: '#ff8c1a', frame2: '#b05e10', tire: '#1a1a1a', rim: '#c8d0dc', shoe: '#5a6270' } },
  { key: 'hero', name: 'Caped hero', about: 'Mask, chest emblem and a cape that flaps harder on the intervals', bike: 'road', head: 'mask', cape: true, emblem: true,
    pal: { jersey: '#2747c9', jersey2: '#6a86ff', accent: '#ffd23f', shorts: '#c0182a', skin: '#f0c49a', skin2: '#c8906a', helmet: '#2747c9', helmet2: '#1a2f8a', cape: '#d0182a', cape2: '#800c1a', frame: '#ffd23f', frame2: '#b8920a', tire: '#101010', rim: '#d8d8d8', shoe: '#c0182a' } }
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
  if (R.bands) { var bc = ['#1f5fd8', '#e02020', '#101010', '#f8d020', '#20a040']; for (var bi = 0; bi < 5; bi++) bandAcross(p, hipX, hipY, shX, shY, 0.5 + bi * 0.07, 3, bc[bi]); }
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
var FG = { chicago: ['tuft', 'bollard', 'tuft', 'hydrant'], storm: ['tuft', 'fern', 'tuft', 'stone'], neon: ['pylon', 'tuft', 'pylon'] };
function drawForeground(p, th, blocks, riderWorld, riderX, scroll, t, maxTZ, destX, done) {
  var kinds = FG[th.key] || FG.chicago, fs = scroll * 1.7, slot = 46;
  var first = Math.floor((fs - 30) / slot), last = first + Math.ceil(W / slot) + 2;
  for (var i = first; i <= last; i++) {
    var tall = !done && hsh(i * 5.3 + 1) > 0.93 && hsh((i - 1) * 5.3 + 1) <= 0.93 && hsh((i - 2) * 5.3 + 1) <= 0.93, x = Math.round(i * slot + hsh(i * 2.1) * 20 - fs);
    if (!tall && hsh(i * 3.7) > 0.55) continue;
    if (x < -20 || x > W + 20) continue;
    var sc = sceneAt(blocks, riderWorld + x - riderX, maxTZ), S = sc.f > 0.5 && sc.b ? sc.b : sc.a, Gd = S.ground;
    var dark = th.glow ? hx('#05010f') : mix(Gd.edge, [0, 0, 0], 0.5), mid = th.glow ? hx('#140828') : mix(Gd.bandC || Gd.c, [0, 0, 0], 0.35), hi = th.glow ? Gd.edge : (Gd.band2 || Gd.hi || Gd.c);
    var by = STRIP;
    if (tall) {
      // a post right by the camera, gone in a blink
      p.r(x, 0, 5, by, dark); p.r(x + 1, 0, 1, by, mid); if (th.glow) { p.r(x + 4, 0, 1, by, hi); p.r(x - 1, 20, 7, 3, hi); }
      else { p.r(x - 1, by - 6, 7, 6, dark); p.r(x - 1, 18, 7, 2, mid); }
      continue;
    }
    var kind = kinds[Math.floor(hsh(i * 9.1) * kinds.length)];
    if (kind === 'tuft') {
      for (var b = 0; b < 6; b++) { var bh = 6 + Math.floor(hsh(i * 13 + b) * 7), sway = Math.round(Math.sin(t * 3 + b + i) * 1); p.line(x + b * 2, by, x + b * 2 + sway + (b < 3 ? -1 : 1), by - bh, b % 2 ? dark : mid, 2); }
      if (th.glow) p.r(x + 4, by - 10, 2, 1, hi); else p.r(x + 5, by - 9, 1, 2, hi);
    } else if (kind === 'bollard') {
      p.r(x, by - 14, 6, 14, dark); p.r(x + 1, by - 14, 1, 14, mid); p.r(x - 1, by - 15, 8, 2, hi); p.r(x, by - 9, 6, 1, hi);
    } else if (kind === 'hydrant') {
      p.r(x + 1, by - 12, 6, 12, dark); p.r(x, by - 9, 8, 3, dark); p.r(x + 2, by - 14, 4, 2, mid); p.r(x + 2, by - 11, 1, 9, mid);
    } else if (kind === 'fern') {
      for (var f = 0; f < 5; f++) { var a = -2.6 + f * 0.55, len = 9 + (f % 2) * 3; p.line(x + 6, by, x + 6 + Math.cos(a) * len, by + Math.sin(a) * len + Math.sin(t * 2 + f) * 0.6, f % 2 ? mid : dark, 2); }
    } else if (kind === 'stone') {
      p.ell(x + 6, by - 3, 7, 4, dark); p.ell(x + 5, by - 4, 5, 2, mid); p.r(x + 3, by - 6, 2, 1, hi);
    } else if (kind === 'pylon') {
      p.r(x + 1, by - 16, 3, 16, dark); p.r(x, by - 18, 5, 3, hi); p.r(x + 4, by - 15, 1, 15, hi); p.r(x - 2, by - 2, 9, 2, dark);
    }
  }
}

/* ---------- the game ---------- */
var KIND_COL = { warm: '#22c55e', hard: '#ef4444', easy: '#38bdf8', cool: '#a78bfa' };
function Game(ctx, themeKey, opts) {
  opts = opts || {};
  this.ctx = ctx; this.p = new P(ctx);
  this.img = ctx.createImageData(W, H);
  for (var i = 3; i < this.img.data.length; i += 4) this.img.data[i] = 255;
  this.buf = new Buf(); this.buf.d = this.img.data;
  this.rider = new Sprite(48, 46); this.coach = new Sprite(54, 54);
  this.pxPerSec = opts.pxPerSec || 24; this.maxTZ = opts.maxTZ || 3 * W; this.strip = opts.strip !== false;
  this.phase = 0; this.coachPhase = 0; this.lastAnim = null;
  this.scroll = 0; this.cam = 0; this.lastT = null; this.worldRate = 0;
  this.riderKey = opts.rider || 'classic';
  this.setTheme(themeKey);
}
Game.prototype.setRider = function (key) { this.riderKey = key; };
Game.prototype.setTheme = function (key) {
  this.theme = THEMES.filter(function (t) { return t.key === key; })[0] || THEMES[0];
  if (this.steps) this.setSession(this.steps);
};
/* steps: [{kind:'warm'|'hard'|'easy'|'cool', seconds}] in order */
Game.prototype.setSession = function (steps) {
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

  drawBackground(this.buf, th, this.blocks, riderWorld, riderX, t, this.maxTZ, scroll);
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
  // L train passing overhead
  if (main.train) drawTrain(p, W + 30 - ((t * 110) % 640));

  // how far ahead the finish is on screen: seconds left at the current pace, times the camera speed
  var wr = this.worldRate || this.pxPerSec, destX = riderX + (this.worldEnd - riderWorld) / wr * Math.max(this.cam, 1);
  if (done) destX = this.destX === undefined ? riderX : this.destX - this.cam * dt;
  this.destX = destX;
  // props on the far edge of the road slide at the far edge's speed; each takes its scene from where it stands
  var pScroll = scroll * rowSpeed(G), slot = 26, first = Math.floor((pScroll - 40) / slot), last = first + Math.ceil(W / slot) + 4;
  for (var i = first; i <= last; i++) {
    if (hsh(i + 3) > 0.7) continue;
    var sx = Math.round(i * slot + Math.floor(hsh(i) * 12) - pScroll);
    if (sx < -40 || sx > W + 40 || sx > destX - 40) continue;
    var dwx = riderWorld + sx - riderX;
    if (dwx < 0) continue;
    var sc = sceneAt(this.blocks, dwx, this.maxTZ), S = (sc.b && hsh(i * 1.7) < sc.f) ? sc.b : sc.a;
    if (!S.decor || !S.decor.length) continue;
    var type = S.decor[Math.floor(hsh(i + 7) * S.decor.length)];
    if (ANIM[type]) { if (type === 'wheel' && i % 5) continue; ANIM[type](p, sx, t, S.dp); continue; }
    var spr = decorSprite(type, S.dp, th.key + S.name, th.mode === 'nes' ? '#000000' : (th.glow ? null : cs(th.outline)), false);
    spr.blit(ctx, sx - spr.w / 2, G + 1 - spr.h + 1);
  }
  drawDest(p, th.dest, Math.round(destX), t, done);

  // chaser
  var gap = state.gap === undefined ? 1 : state.gap;
  var chX = riderX - 40 - gap * 110;
  if (!done && chX > -70) {
    var near = 1 - gap;
    if (th.chaser === 'coach') {
      this.coachPhase += dt * (1.6 + near * 1.4) * Math.PI * 2;
      var yell = gap < 0.6;
      this.coach.clear(); drawCoach(this.coach.p, this.coachPhase, yell, t); this.coach.outline('#000000');
      this.coach.blit(ctx, chX - 27, G + 13 - 54);
      if (yell && Math.floor(t * 2) % 3 !== 2) bubble(p, chX + 6, G - 62, gap < 0.3 ? 'FASTER!' : 'GO!');
    } else if (th.chaser === 'storm') drawStorm(p, chX, t, near);
    else drawHover(p, chX, t, near);
  }
  // rider
  var cad = done ? 0 : (state.cadence || (hard ? 95 : 82));
  this.phase += dt * cad / 60 * Math.PI * 2;
  var R = riderSpec(this.riderKey), RC = riderColors(R, th);
  this.rider.clear(); drawRider(this.rider.p, RC, this.phase, hard, done, t, R);
  this.rider.outline(th.outline, th.glow);
  this.rider.blit(ctx, riderX - 24, G + 12 - 46);
  // the near layer: things right by the camera rush past in front of the rider
  drawForeground(p, th, this.blocks, riderWorld, riderX, scroll, t, this.maxTZ, destX, done);
  if (hard && state.under) { for (var sl = 0; sl < 4; sl++) p.r(riderX - 34 - ((t * 60 + sl * 9) % 20), G - 10 - sl * 6, 6, 1, 'rgba(255,255,255,0.6)'); }

  // weather
  var rainW = (here.a.rain ? 1 - here.f : 0) + (here.b && here.b.rain ? here.f : 0);
  if (rainW > 0.05) for (var r = 0; r < Math.round(70 * rainW); r++) {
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

root.BikeGame = {
  W: W, H: H, THEMES: THEMES, RIDERS: RIDERS.map(function (r) { return { key: r.key, name: r.name, about: r.about }; }),
  riderCard: riderCard,
  create: function (ctx, themeKey, opts) { return new Game(ctx, themeKey, opts); },
  setCanvasFactory: function (f) { makeCanvas = f; }
};
})(typeof window !== 'undefined' ? window : globalThis);
