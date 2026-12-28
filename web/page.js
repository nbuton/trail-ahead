// The page that puts whole regions into the map app of the watch. Everything happens in the browser; see mapfile.js.
import { makePrg, readMap, newKey } from "./mapfile.js";
const TEXT = {
  en: {
    title: "Your maps, always on the watch", intro: "Choose the regions where you are most of the time: this page makes the map file for your watch, and you copy it by USB cable. For trips, the phone app adds other places later, several at once, in a separate space.",
    space: "About 60 MB of fixed maps by USB cable, and 10 MB of changing maps from the phone",
    one: "1. My watch", two: "2. My regions", three: "3. Copy it to the watch", find: "Search for a region or a town", go: "Make the file", mb: " MB", none: "No region chosen", other: "Français",
    count: (n, a, b) => `${n} region${n > 1 ? "s" : ""}: ${a} of ${b}`, full: ", too much: remove one", loading: "Downloading ", making: "Making the file", ready: "Done: copy OFFLINEMAP.PRG to GARMIN/Apps",
    error: "Error: ", net: "could not download ", damaged: "damaged during the download: ", many: "too many maps for this watch", start: "The page could not load its lists. Check the internet connection and load it again.",
    steps: ["Connect the watch with its USB cable.", "<b>Windows:</b> in File Explorer, open the watch, then <b>GARMIN</b>, then <b>Apps</b>. <b>Mac:</b> the same with the free app <a href=\"https://openmtp.ganeshrvel.com/\">OpenMTP</a>. Close Garmin Express first.", "Copy <b>OFFLINEMAP.PRG</b> from your downloads into that folder. The name must stay exactly this: not “OFFLINEMAP (1).PRG”.", "Unplug the watch. The file then disappears from the folder: that is normal.", "<b>To add or change regions, come back whenever you like</b>, in the same browser: your choice is still here. Keep the regions that you still want selected, because the new file replaces the old one. <a href=\"https://github.com/nbuton/trail-ahead/blob/main/docs/install.md#change-your-fixed-maps-later\">More</a>"],
    privacy: "Nothing is sent anywhere: the file is made in your browser, and signed with a key that is made and kept there. First installation, phone and settings: <a href=\"https://github.com/nbuton/trail-ahead/blob/main/docs/install.md\">guide</a>. Not made or endorsed by Garmin. Maps: © OpenStreetMap contributors, Overture Maps Foundation (ODbL). Heights: Copernicus DEM.",
  },
  fr: {
    title: "Vos cartes, toujours sur la montre", intro: "Choisissez les régions où vous êtes la plupart du temps : cette page fabrique le fichier de carte de votre montre, et vous le copiez par câble USB. Pour les voyages, l’application du téléphone ajoute d’autres endroits plus tard, plusieurs à la fois, dans une place séparée.",
    space: "Environ 60 Mo de cartes fixes par câble USB, et 10 Mo de cartes variables par le téléphone",
    one: "1. Ma montre", two: "2. Mes régions", three: "3. Copier sur la montre", find: "Chercher une région ou une ville", go: "Fabriquer le fichier", mb: " Mo", none: "Aucune région choisie", other: "English",
    count: (n, a, b) => `${n} région${n > 1 ? "s" : ""} : ${a} sur ${b}`, full: ", c’est trop : retirez-en une", loading: "Téléchargement : ", making: "Fabrication du fichier", ready: "Terminé : copiez OFFLINEMAP.PRG dans GARMIN/Apps",
    error: "Erreur : ", net: "téléchargement impossible : ", damaged: "carte abîmée pendant le téléchargement : ", many: "trop de cartes pour cette montre", start: "La page n’a pas pu charger ses listes. Vérifiez la connexion internet et rechargez-la.",
    steps: ["Branchez la montre avec son câble USB.", "<b>Windows :</b> dans l’Explorateur de fichiers, ouvrez la montre, puis <b>GARMIN</b>, puis <b>Apps</b>. <b>Mac :</b> pareil avec l’application gratuite <a href=\"https://openmtp.ganeshrvel.com/\">OpenMTP</a>. Fermez d’abord Garmin Express.", "Copiez <b>OFFLINEMAP.PRG</b> de vos téléchargements dans ce dossier. Le nom doit rester exactement celui-ci : pas « OFFLINEMAP (1).PRG ».", "Débranchez la montre. Le fichier disparaît ensuite du dossier : c’est normal.", "<b>Pour ajouter ou changer des régions, revenez quand vous voulez</b>, dans le même navigateur : votre choix y est encore. Gardez cochées les régions à conserver, car le nouveau fichier remplace l’ancien. <a href=\"https://github.com/nbuton/trail-ahead/blob/main/docs/install.fr.md#changer-vos-cartes-fixes-plus-tard\">En savoir plus</a>"],
    privacy: "Rien n’est envoyé : le fichier est fabriqué dans votre navigateur, et signé avec une clé créée et gardée là. Première installation, téléphone et réglages : <a href=\"https://github.com/nbuton/trail-ahead/blob/main/docs/install.fr.md\">guide</a>. Ni fait ni approuvé par Garmin. Cartes : © contributeurs OpenStreetMap, Overture Maps Foundation (ODbL). Altitudes : Copernicus DEM.",
  },
};
const query = new URLSearchParams(location.search), lang = TEXT[query.get("lang")] ? query.get("lang") : navigator.language.startsWith("fr") ? "fr" : "en", T = TEXT[lang];
document.documentElement.lang = lang; document.title = T.title + " · Trail Ahead";
document.querySelectorAll("[data-t]").forEach(e => { e.innerHTML = T[e.dataset.t]; });
document.getElementById("steps").innerHTML = T.steps.map(s => `<li>${s}</li>`).join(""); document.getElementById("find").placeholder = T.find; document.getElementById("go").textContent = T.go;
document.getElementById("space").src = `map-space-${lang}.svg`; document.getElementById("space").alt = T.space;
document.getElementById("lang").textContent = T.other; document.getElementById("lang").href = "?lang=" + (lang === "fr" ? "en" : "fr");
const HOME = "https://raw.githubusercontent.com/nbuton/garmin-maps/main/";
const $ = id => document.getElementById(id), mb = n => (n / 1e6).toLocaleString(lang, { maximumFractionDigits: 1 }) + T.mb;
const get = async (u, how = "json") => { const r = await fetch(u); if (!r.ok) throw new Error(T.net + u); return r[how](); };
const unzip = async b => new Uint8Array(await new Response(b.stream().pipeThrough(new DecompressionStream("gzip"))).arrayBuffer());
const grown = n => n * 4 / 3 * 1.004 + 3e5;                 // a map in the app takes a third more than its file
let picked = new Map(JSON.parse(localStorage.picked || "[]")), rows = [], places = [], busy = false;

const [watches, countries] = await Promise.all([get("templates/watches.json"), get(HOME + "countries.json")]).catch(e => { $("text").textContent = T.start; throw e; });
const named = new Intl.DisplayNames([lang], { type: "region" });
for (const w of watches) $("watch").add(new Option(w.name, w.id));
if (localStorage.watch) $("watch").value = localStorage.watch;
for (const c of countries) if (c.code !== "XB") $("country").add(new Option(named.of(c.code), c.code));
const watch = () => watches.find(w => w.id === $("watch").value), crcs = new Map(countries.flatMap(c => c.files.map(f => [c.code + "/" + f[0], f[2]])));

function show() {
  const n = [...picked.values()].reduce((a, r) => a + r.bytes, 0), size = n ? grown(n) : 0, max = watch().limit, full = size > max;
  $("text").textContent = picked.size ? T.count(picked.size, mb(size), mb(max)) + (full ? T.full : "") : T.none;
  $("bar").classList.toggle("full", full); $("bar").firstChild.style.width = Math.min(100, 100 * size / max) + "%"; $("go").disabled = busy || full || !picked.size;
  document.querySelectorAll("[data-code]").forEach(e => { const on = picked.has(e.dataset.code); e.classList.toggle("on", on); if (e.type === "checkbox") e.checked = on; });
  localStorage.picked = JSON.stringify([...picked]);
}
function toggle(r) { if (busy) return; picked.has(r.code) ? picked.delete(r.code) : picked.set(r.code, r); show(); }
function draw() {
  const q = $("find").value.trim().toLowerCase(), hit = r => !q || r.label.toLowerCase().includes(q) || places.some(p => p[0].toLowerCase().startsWith(q) && p[2] > r.west && p[2] < r.east && p[1] > r.south && p[1] < r.north);
  $("list").replaceChildren(...rows.filter(hit).map(r => {
    const l = document.createElement("label"), b = document.createElement("input"), t = document.createElement("span"), s = document.createElement("span");
    b.type = "checkbox"; b.dataset.code = r.code; b.onchange = () => toggle(r); t.textContent = r.label; s.textContent = mb(grown(r.bytes) - 3e5); l.append(b, t, s); return l;
  })); show();
}
async function country() {
  const c = $("country").value; rows = await get(`${HOME}${c}/list.json`); places = c === "FR" ? [] : await get(`${HOME}${c}/places.json`).catch(() => []);
  const inside = (p, r) => p[2] > r.west && p[2] < r.east && p[1] > r.south && p[1] < r.north, taken = new Set();
  for (const r of rows) {        // parts of most countries have only a number: name them after their largest towns
    if (!/ \d+$/.test(r.name)) { r.label = c === "FR" ? `${r.code} ${r.name}` : r.name; continue; }
    const towns = places.filter(p => inside(p, r) && !taken.has(p[0])).slice(0, 3).map(p => p[0]); towns.forEach(t => taken.add(t));
    r.label = towns.join(", ") || r.name;
  }
  const k = Math.cos(rows[0].north * Math.PI / 180), W = Math.min(...rows.map(r => r.west)) * k, E = Math.max(...rows.map(r => r.east)) * k, N = Math.max(...rows.map(r => r.north)), S = Math.min(...rows.map(r => r.south));
  $("map").setAttribute("viewBox", `${W} ${-N} ${E - W} ${N - S}`);
  $("map").replaceChildren(...rows.map(r => {
    const e = document.createElementNS("http://www.w3.org/2000/svg", "rect"), t = document.createElementNS("http://www.w3.org/2000/svg", "title");
    for (const [a, v] of Object.entries({ x: r.west * k, y: -r.north, width: (r.east - r.west) * k, height: r.north - r.south, class: "r" })) e.setAttribute(a, v);
    e.dataset.code = r.code; t.textContent = r.label; e.append(t); e.onclick = () => toggle(r); return e;
  })); $("find").value = ""; draw();
}
const TABLE = Array.from({ length: 256 }, (_, n) => { for (let i = 0; i < 8; i++) n = n & 1 ? n >>> 1 ^ 0xedb88320 : n >>> 1; return n >>> 0; });
const crc = b => { let c = ~0; for (let i = 0; i < b.length; i++) c = TABLE[(c ^ b[i]) & 255] ^ c >>> 8; return ~c >>> 0; };

$("go").onclick = async () => {
  busy = true; show(); const say = (t, p) => { $("text").textContent = t; $("bar").firstChild.style.width = p * 100 + "%"; };
  try {
    const maps = [], all = [...picked.values()]; let blocks = 0;
    for (const r of all) {
      say(T.loading + r.label, maps.length / all.length * .8); const f = `${r.country}/${r.code}.map`, b = new Uint8Array(await get(HOME + f, "arrayBuffer"));
      if (crc(b) !== crcs.get(f)) throw new Error(T.damaged + r.label);
      maps.push({ ...readMap(b), name: `${r.code}|${r.label}` }); blocks += Math.ceil(maps.at(-1).blocks.length / 2);
    }
    const size = watch().sizes.find(s => s >= blocks); if (!size) throw new Error(T.many);
    say(T.making, .82); const template = await unzip(await get(`templates/${watch().id}-${size}.prg.gz`, "blob"));
    let key = localStorage.signingKey && Uint8Array.from(atob(localStorage.signingKey), c => c.charCodeAt(0));
    if (!key) { key = await newKey(); localStorage.signingKey = btoa(String.fromCharCode(...key)); }     // stays in this browser
    const parts = await makePrg(template, maps, key, p => say(T.making, .82 + .18 * p)), a = document.createElement("a");
    a.href = URL.createObjectURL(new Blob(parts, { type: "application/octet-stream" })); a.download = "OFFLINEMAP.PRG"; a.click();
    setTimeout(() => URL.revokeObjectURL(a.href), 6e4); busy = false; show(); $("text").textContent = T.ready;
  } catch (e) { busy = false; show(); $("text").textContent = T.error + e.message; }
};
$("watch").onchange = () => { localStorage.watch = $("watch").value; show(); }; $("country").onchange = country; $("find").oninput = draw;
await country(); document.body.dataset.ready = 1;
