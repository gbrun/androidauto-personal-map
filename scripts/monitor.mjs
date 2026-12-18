// Monitor: lê o site ao vivo com o navegador (o mesmo caminho do plano B do robô, que assim é
// exercitado toda hora) e confere se o feed publicado está em dia. Falha se o site tiver
// operações que o feed não tem — o GitHub avisa por e-mail.
import fs from 'node:fs';
import { fetchHtml } from './lib/fetch.mjs';
import { parseMes, slugMes } from './lib/parse.mjs';
import { agoraSP, compararComSite } from './lib/regras.mjs';

process.env.USE_BROWSER = '1';
const { data } = agoraSP();
const [ano, mes] = data.split('-').map(Number);
const url = 'https://www.leisecarj.rio.br/single-post/' + encodeURI(slugMes(ano, mes));
const feed = JSON.parse(fs.readFileSync(new URL('../data/operacoes.json', import.meta.url), 'utf8'));

const site = parseMes(await fetchHtml(url));
const problema = compararComSite(site, feed);
if (problema) {
  console.log(`::error title=Feed desatualizado::${problema}`);
  process.exit(1);
}
console.log(`OK: site e feed em dia (${site[0].data}, ${site[0].operacoes.length} operações).`);
