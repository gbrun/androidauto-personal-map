// Lê o #ResumoBOLS, geocodifica o que for novo e grava data/operacoes.json (só se algo mudou).
import fs from 'node:fs';
import { fetchHtml } from './lib/fetch.mjs';
import { parseMes, slugMes, viaDoTexto } from './lib/parse.mjs';
import { geocodificar, salvarCache } from './lib/geocode.mjs';
import { agoraSP, copiaPareceAntiga, validarFeed } from './lib/regras.mjs';

const BASE = process.env.LEISECARJ_BASE || 'https://www.leisecarj.rio.br/single-post/';
const OUT = new URL('../data/operacoes.json', import.meta.url);
const DIAS_JANELA = +process.env.DIAS_JANELA || 7;

// data de hoje em São Paulo (sem horário de verão desde 2019, mas usamos o fuso por segurança)
const hoje = process.env.HOJE || new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Sao_Paulo' }).format(new Date());
const [ano, mes] = hoje.split('-').map(Number);
const anterior = mes === 1 ? [ano - 1, 12] : [ano, mes - 1];
const limite = new Date(Date.parse(hoje + 'T12:00:00Z') - (DIAS_JANELA - 1) * 86400_000).toISOString().slice(0, 10);

const paginas = [
  { url: BASE + encodeURI(slugMes(ano, mes)), optional: false },
  { url: BASE + encodeURI(slugMes(...anterior)), optional: true },
];

const todos = new Map();
for (const p of paginas) {
  const html = await fetchHtml(p.url, { optional: p.optional }).catch((e) => {
    if (e.code === 'SEM_CONTEUDO') { console.error(e.message); process.exit(3); } // sinaliza ao workflow: tentar com navegador
    if (p.optional) { console.warn(e.message); return null; }
    throw e;
  });
  if (!html) continue;
  for (const d of parseMes(html)) if (!todos.has(d.data)) todos.set(d.data, d);
}

const dias = [...todos.values()]
  .filter((d) => d.data >= limite && d.data <= hoje)
  .sort((a, b) => (a.data < b.data ? 1 : -1));
if (!dias.length) { console.error('Nenhum dia encontrado na janela. Layout mudou?'); process.exit(1); }

// Na janela da noite, se a leitura simples não traz o dia corrente, pode ser uma cópia em cache do Wix
// — ou o site ainda não publicou. Tenta o navegador; se ele falhar ou não trouxer nada mais novo,
// segue com o que a leitura simples trouxe (nunca deixa de publicar por causa desta conferência).
if (process.env.USE_BROWSER !== '1' && copiaPareceAntiga(dias[0].data, agoraSP())) {
  console.log(`Leitura simples vai até ${dias[0].data}; conferindo com navegador.`);
  try {
    const nav = parseMes(await fetchHtml(paginas[0].url, { navegador: true }))
      .filter((d) => d.data >= limite && d.data <= hoje);
    const novos = nav.filter((d) => d.data > dias[0].data);
    if (novos.length) {
      console.log(`Navegador trouxe ${novos.map((d) => d.data).join(', ')}.`);
      for (const d of novos) dias.unshift(d);
      dias.sort((x, y) => (x.data < y.data ? 1 : -1));
    } else {
      console.log('Navegador também não tem dia mais novo: o site ainda não publicou.');
    }
  } catch (e) {
    console.warn(`::warning::Navegador falhou (${e.message.split('\n')[0]}); seguindo com a leitura simples.`);
  }
}

for (const d of dias) {
  for (const o of d.operacoes) {
    const cidade = `${o.cidade}, RJ, Brasil`;
    const via = viaDoTexto(o.texto);
    const tentativas = [
      [`${via}, ${[o.bairro, cidade].filter(Boolean).join(', ')}`, 'via'],
      [`${[o.bairro, cidade].filter(Boolean).join(', ')}`, 'bairro'],
    ];
    o.via = via;
    o.lat = o.lon = null;
    o.precisao = null;
    for (const [q, prec] of tentativas) {
      const g = await geocodificar(q);
      if (g) { o.lat = +g.lat.toFixed(6); o.lon = +g.lon.toFixed(6); o.precisao = prec; break; }
    }
  }
}
salvarCache();

let antes = null;
try { antes = JSON.parse(fs.readFileSync(OUT, 'utf8')); } catch {}
const mudou = JSON.stringify(antes?.dias) !== JSON.stringify(dias);
// geradoEm = quando os dados mudaram pela última vez; verificadoEm = esta verificação (gravado sempre).
const agora = new Date().toISOString();
const geradoEm = mudou || !antes?.geradoEm ? agora : antes.geradoEm;
const feed = { versao: 1, fonte: 'https://www.leisecarj.rio.br/resumobols-1', geradoEm, verificadoEm: agora, dias };
const problemas = validarFeed(feed);
if (problemas.length) {
  // não publica um feed quebrado: o site e o app continuam com o último bom
  console.error('Feed inválido, nada gravado:\n- ' + problemas.join('\n- '));
  process.exit(1);
}
fs.writeFileSync(OUT, JSON.stringify(feed, null, 1));
const total = dias.reduce((s, d) => s + d.operacoes.length, 0);
const semCoord = dias.flatMap((d) => d.operacoes).filter((o) => o.lat == null).length;
console.log(`${dias.length} dias, ${total} pontos, ${semCoord} sem coordenada. ${mudou ? 'ATUALIZADO' : 'sem mudanças'}`);
if (process.env.GITHUB_OUTPUT) fs.appendFileSync(process.env.GITHUB_OUTPUT, `changed=${mudou}\n`);
