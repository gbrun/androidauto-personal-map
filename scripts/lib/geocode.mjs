// Geocodificação com cache em arquivo. Google (se GOOGLE_MAPS_KEY) ou Nominatim/OSM (gratuito, 1 req/s).
import fs from 'node:fs';

const CACHE_FILE = new URL('../../data/geocache.json', import.meta.url);
const KEY = process.env.GOOGLE_MAPS_KEY;
const UA = process.env.GEOCODER_UA || `leisecarj-mapa (+https://github.com/${process.env.GITHUB_REPOSITORY || 'usuario/leisecarj-mapa'})`;
const RETRY_MISS_MS = 3 * 24 * 3600_000;
// caixa aproximada do estado do RJ: descarta resultados de homônimos em outros estados
const BOX = { latMin: -23.4, latMax: -20.7, lonMin: -44.95, lonMax: -40.9 };

let cache = {};
try { cache = JSON.parse(fs.readFileSync(CACHE_FILE, 'utf8')); } catch {}
let dirty = false;
let ultima = 0;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const dentro = (p) => p && p.lat >= BOX.latMin && p.lat <= BOX.latMax && p.lon >= BOX.lonMin && p.lon <= BOX.lonMax;

async function consultar(q) {
  if (KEY) {
    const u = `https://maps.googleapis.com/maps/api/geocode/json?address=${encodeURIComponent(q)}&components=country:BR&language=pt-BR&key=${KEY}`;
    const j = await (await fetch(u)).json();
    if (j.status === 'ZERO_RESULTS') return null;
    if (j.status !== 'OK') throw new Error(`Google Geocoding: ${j.status}`);
    const r = j.results[0];
    return { lat: r.geometry.location.lat, lon: r.geometry.location.lng, nome: r.formatted_address };
  }
  const espera = 1100 - (Date.now() - ultima);
  if (espera > 0) await sleep(espera);
  ultima = Date.now();
  const u = `${process.env.NOMINATIM_URL || 'https://nominatim.openstreetmap.org/search'}?format=jsonv2&limit=1&countrycodes=br&q=${encodeURIComponent(q)}`;
  const r = await fetch(u, { headers: { 'User-Agent': UA, 'Accept-Language': 'pt-BR' } });
  if (!r.ok) throw new Error(`Nominatim HTTP ${r.status}`);
  const j = await r.json();
  return j[0] ? { lat: +j[0].lat, lon: +j[0].lon, nome: j[0].display_name } : null;
}

export async function geocodificar(q) {
  const k = `${KEY ? 'g' : 'o'}|${q}`;
  const c = cache[k];
  if (c && (!c.miss || Date.now() - c.t < RETRY_MISS_MS)) return c.miss ? null : c;
  try {
    let p = await consultar(q);
    if (p && !dentro(p)) p = null;
    cache[k] = p ? { ...p, t: Date.now() } : { miss: true, t: Date.now() };
    dirty = true;
    return p;
  } catch (e) {
    console.warn(`geocode falhou para "${q}": ${e.message}`); // não grava no cache: tenta de novo na próxima rodada
    return null;
  }
}

export function salvarCache() {
  if (dirty) fs.writeFileSync(CACHE_FILE, JSON.stringify(cache, null, 1));
}
