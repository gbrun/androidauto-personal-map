// Monitor: abre o site ao vivo num navegador de verdade e confere se o feed publicado está em dia.
// Sai com erro (e o GitHub avisa por e-mail) se o site tiver operações que o feed não tem.
import fs from 'node:fs';
import { chromium } from 'playwright';
import { parseMes, slugMes } from './lib/parse.mjs';
import { agoraSP, compararComSite } from './lib/regras.mjs';

const { data } = agoraSP();
const [ano, mes] = data.split('-').map(Number);
const url = 'https://www.leisecarj.rio.br/single-post/' + encodeURI(slugMes(ano, mes));
const feed = JSON.parse(fs.readFileSync(new URL('../data/operacoes.json', import.meta.url), 'utf8'));

const browser = await chromium.launch();
let html;
try {
  const page = await browser.newPage({ locale: 'pt-BR' });
  await page.goto(url, { waitUntil: 'networkidle', timeout: 60000 });
  await page.waitForSelector('text=ResumoBOLS', { timeout: 30000 });
  html = await page.content();
} finally {
  await browser.close();
}
const site = parseMes(html);
const problema = compararComSite(site, feed);
if (problema) {
  console.log(`::error title=Feed desatualizado::${problema}`);
  process.exit(1);
}
console.log(`OK: site e feed em dia (${site[0].data}, ${site[0].operacoes.length} operações).`);
