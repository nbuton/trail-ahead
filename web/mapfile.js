// Puts chosen maps into the watch app, in the browser: makePrg(template, maps, key) gives the finished .PRG file.
//
// The template is the normal app, compiled by tools/embed.py --slots with empty places for maps. Each place holds a marker number,
// so this file finds them without knowing the compiler's numbering. The maps are the .map files that the phone app downloads too.
// A .PRG is a list of sections: u32 type, u32 length, content, all big-endian. Maps are in the resource section; the signature
// section covers everything before it, so the file is signed again with the user's own key.
const RESOURCES = 0xf00d600d, SIGNATURE = 0xe1c0de12, JSON_TABLE = 0x8005c8;
export const BLOCK = 1000000, PAGE = 2000000, INDEX = 3000000, KEYS = 64;
const text = new TextDecoder(), ascii = new TextEncoder();

export function sections(b) {
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength), out = [];
  for (let at = 0; at + 8 <= b.length;) { const n = v.getUint32(at + 4); out.push({ type: v.getUint32(at), at: at + 8, size: n }); at += 8 + n; }
  return out;
}

// ---- maps
export function readMap(b) {
  const v = new DataView(b.buffer, b.byteOffset, b.byteLength), n = v.getUint32(0), head = JSON.parse(text.decode(b.subarray(4, 4 + n)));
  let at = 4 + n;
  const blocks = head.sizes.map(s => b.subarray(at, at += s));
  if (at !== b.length) throw new Error("damaged map file");
  return { head, blocks };
}
function gather(k) { let x = 0; for (let i = 0; i < 16; i++) x |= (k >>> 2 * i & 1) << i; return x; }

// The same index as tools/embed.py, with the name "code|name" of each map for the list in the phone app: a short one that stays in the watch's memory, and pages of keys.
export function layout(maps) {
  const blocks = [], pages = [], index = [];
  for (const m of maps) {
    if (blocks.length % 2) blocks.push(new Uint8Array(0));       // every map starts with a new resource
    const start = blocks.length, levels = [];
    let n = 0;
    for (const l of m.head.levels) {
      let w = 0, h = 0;
      for (const b of m.blocks.slice(n, n + l.first.length)) {
        const v = new DataView(b.buffer, b.byteOffset, b.byteLength);
        for (let c = v.getUint16(0, true), i = 0; i < c; i++) { const k = v.getUint32(2 + 6 * i, true); w = Math.max(w, gather(k) + 1); h = Math.max(h, gather(k >>> 1) + 1); }
      }
      n += l.first.length;
      const page = pages.length, tops = [];
      for (let i = 0; i < l.first.length; i += KEYS) { tops.push(l.first[i]); pages.push(l.first.slice(i, i + KEYS)); }
      levels.push({ cell: l.cell, ox: l.ox, oy: l.oy, nx: w, ny: h, page, count: l.first.length, tops });
    }
    index.push({ center: m.head.center, start, name: m.name, levels });
    blocks.push(...m.blocks);
  }
  return { blocks, pages, index };
}

// ---- Garmin's binary form of JSON: type 3, u32 length, then the strings and the values, level by level
export function pack(value) {
  const strings = new Map(), names = []; let size = 0;
  const string = s => { if (!strings.has(s)) { strings.set(s, size); const b = ascii.encode(s); names.push(b); size += b.length + 3; } return strings.get(s); };
  const values = [], queue = [value];
  for (let i = 0; i < queue.length; i++) {
    const x = queue[i];
    if (typeof x === "number") values.push([1, x]);
    else if (typeof x === "string") values.push([3, string(x)]);
    else if (Array.isArray(x)) { values.push([5, x.length]); for (const e of x) queue.push(e); }
    else { const k = Object.keys(x); values.push([11, k.length]); for (const e of k) queue.push(e, x[e]); }
  }
  const s = names.length ? 8 + size : 0, n = s + 8 + 5 * values.length, out = new Uint8Array(5 + n), v = new DataView(out.buffer);
  out[0] = 3; v.setUint32(1, n); let at = 5;
  if (s) {
    v.setUint32(at, 0xabcdabcd); v.setUint32(at + 4, size); at += 8;
    for (const b of names) { v.setUint16(at, b.length + 1); out.set(b, at + 2); at += b.length + 3; }
  }
  v.setUint32(at, 0xda7ada7a); v.setUint32(at + 4, 5 * values.length); at += 8;
  for (const [t, x] of values) { out[at] = t; v.setInt32(at + 1, x); at += 5; }
  return out;
}
export function base64(b) {
  let s = ""; for (let i = 0; i < b.length; i += 24000) s += btoa(String.fromCharCode(...b.subarray(i, i + 24000)));
  return s;
}
// The number in a resource that holds only [number], or -1.
function marker(r, at) {
  const v = new DataView(r.buffer, r.byteOffset, r.byteLength);
  return v.getUint32(at + 1) === 18 && v.getUint32(at + 5) === 0xda7ada7a && r[at + 13] === 5 && v.getUint32(at + 14) === 1 && r[at + 18] === 1 ? v.getInt32(at + 19) : -1;
}

// ---- the file
export function countSlots(template) {
  const s = sections(template).find(s => s.type === RESOURCES), { entries, r } = table(template.subarray(s.at, s.at + s.size));
  const m = entries.map(e => marker(r, e.offset));
  return { blocks: m.filter(x => x >= BLOCK && x < PAGE).length, pages: m.filter(x => x >= PAGE && x < INDEX).length };
}
function table(r) {
  const v = new DataView(r.buffer, r.byteOffset, r.byteLength), kinds = v.getUint16(0); let at = 0;
  for (let i = 0; i < kinds; i++) if (v.getUint32(2 + 8 * i) === JSON_TABLE) at = v.getUint32(6 + 8 * i);
  if (!at) throw new Error("template without maps");
  const entries = [], n = v.getUint16(at);
  for (let i = 0; i < n; i++) entries.push({ place: at + 6 + 8 * i, offset: v.getUint32(at + 6 + 8 * i) });
  return { entries, r, v };
}

export async function makePrg(template, maps, keys, progress = () => {}) {
  const parts = sections(template), res = parts.find(s => s.type === RESOURCES), sig = parts.find(s => s.type === SIGNATURE);
  if (!res || !sig) throw new Error("damaged template");
  const { entries, r } = table(template.subarray(res.at, res.at + res.size));
  const { blocks, pages, index } = layout(maps), order = [...entries].sort((a, b) => a.offset - b.offset);
  let usedBlocks = 0, usedPages = 0;
  const news = order.map((e, i) => {
    const m = marker(r, e.offset), next = i + 1 < order.length ? order[i + 1].offset : -1;
    if (m === INDEX) return () => pack(index);
    if (m >= PAGE && m - PAGE < pages.length) { usedPages++; return () => pack(pages[m - PAGE]); }
    if (m >= BLOCK && m < PAGE && 2 * (m - BLOCK) < blocks.length) { usedBlocks++; return () => pack(blocks.slice(2 * (m - BLOCK), 2 * (m - BLOCK) + 2).map(base64)); }
    const size = new DataView(r.buffer, r.byteOffset).getUint32(e.offset + 1) + 5;
    if (next >= 0 && next !== e.offset + size) throw new Error("unexpected resource order");
    return () => r.subarray(e.offset, e.offset + size);
  });
  if (usedPages !== pages.length || usedBlocks !== Math.ceil(blocks.length / 2)) throw new Error("too many maps for this template");
  const last = order.at(-1), end = last.offset + 5 + new DataView(r.buffer, r.byteOffset).getUint32(last.offset + 1);
  const head = r.slice(0, order[0].offset), hv = new DataView(head.buffer), chunks = [head]; let size = head.length;
  for (let i = 0; i < order.length; i++) {
    const c = news[i](); hv.setUint32(order[i].place, size); chunks.push(c); size += c.length;
    if (i % 100 === 99) { progress(i / order.length); await new Promise(f => setTimeout(f)); }
  }
  // Garmin's compiler fills the section up with zeros to a multiple of 16; keep the same remainder as in the template.
  if (r.subarray(end).some(x => x)) throw new Error("unexpected data after the maps");
  size += ((r.length - size) % 16 + 16) % 16;
  const before = template.subarray(0, res.at), after = template.subarray(res.at + res.size, sig.at - 8), body = new Uint8Array(before.length + size + after.length);
  body.set(before); new DataView(body.buffer).setUint32(res.at - 4, size);
  let at = before.length; for (const c of chunks) { body.set(c, at); at += c.length; }
  body.set(after, before.length + size);
  const s = await sign(body, keys), h = new Uint8Array(8), v = new DataView(h.buffer);
  v.setUint32(0, SIGNATURE); v.setUint32(4, s.length);
  return [body, h, s, new Uint8Array(8)];      // parts of the file, the last one is the end mark
}

// ---- signature: SHA-1 signature, modulus, exponent, SHA-256 signature
const RSA = hash => ({ name: "RSASSA-PKCS1-v1_5", hash });
export async function newKey() {
  const k = await crypto.subtle.generateKey({ ...RSA("SHA-256"), modulusLength: 4096, publicExponent: new Uint8Array([1, 0, 1]) }, true, ["sign", "verify"]);
  return new Uint8Array(await crypto.subtle.exportKey("pkcs8", k.privateKey));
}
async function sign(body, pkcs8) {
  const k1 = await crypto.subtle.importKey("pkcs8", pkcs8, RSA("SHA-1"), false, ["sign"]), k2 = await crypto.subtle.importKey("pkcs8", pkcs8, RSA("SHA-256"), true, ["sign"]);
  const jwk = await crypto.subtle.exportKey("jwk", k2), n = Uint8Array.from(atob(jwk.n.replace(/-/g, "+").replace(/_/g, "/")), c => c.charCodeAt(0));
  if (n.length !== 512 || jwk.e !== "AQAB") throw new Error("the key must be RSA 4096");
  const out = new Uint8Array(1540);
  out.set(new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", k1, body))); out.set(n, 512); out.set([0, 1, 0, 1], 1024);
  out.set(new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", k2, body)), 1028);
  return out;
}
