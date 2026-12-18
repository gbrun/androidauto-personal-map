// Regras puras (sem rede), compartilhadas pelo robô e pelos testes.

const SP = 'America/Sao_Paulo';

/** {data:'AAAA-MM-DD', hora:0..23} no horário de Brasília. */
export function agoraSP(d = new Date()) {
  const data = new Intl.DateTimeFormat('en-CA', { timeZone: SP }).format(d);
  const hora = +new Intl.DateTimeFormat('en-GB', { timeZone: SP, hour: '2-digit', hour12: false }).format(d);
  return { data, hora };
}

export const diaAnterior = (iso) => new Date(Date.parse(iso + 'T12:00:00Z') - 86400_000).toISOString().slice(0, 10);

/** Janela da noite em que o site costuma publicar: 18h–4h. */
export const naJanela = (hora) => hora >= 18 || hora < 4;

/**
 * Na janela, o dia mais novo lido deveria ser o da noite corrente (de madrugada, o dia anterior).
 * Se não for, a página lida pode ser uma cópia em cache: vale tentar com o navegador.
 */
export function copiaPareceAntiga(diaMaisNovo, agora) {
  if (!naJanela(agora.hora)) return false;
  const esperado = agora.hora < 4 ? diaAnterior(agora.data) : agora.data;
  return diaMaisNovo < esperado;
}

/** Valida o contrato do operacoes.json que o site e o app consomem. Devolve a lista de problemas. */
export function validarFeed(f) {
  const erros = [];
  const e = (m) => erros.push(m);
  if (!f || typeof f !== 'object') return ['feed não é um objeto'];
  if (f.versao !== 1) e('versao deve ser 1');
  for (const k of ['geradoEm', 'verificadoEm']) {
    if (f[k] !== undefined && Number.isNaN(Date.parse(f[k]))) e(`${k} não é data ISO`);
  }
  if (Number.isNaN(Date.parse(f.geradoEm))) e('geradoEm ausente ou inválido');
  if (!Array.isArray(f.dias) || !f.dias.length) return [...erros, 'dias vazio'];
  let anterior = '9999-99-99';
  const vistos = new Set();
  for (const d of f.dias) {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(d.data ?? '')) { e(`data inválida: ${d.data}`); continue; }
    if (vistos.has(d.data)) e(`dia repetido: ${d.data}`);
    vistos.add(d.data);
    if (d.data >= anterior) e(`dias fora de ordem (mais novo primeiro): ${d.data}`);
    anterior = d.data;
    if (!Array.isArray(d.operacoes)) { e(`${d.data}: operacoes não é lista`); continue; }
    const ns = new Set();
    for (const o of d.operacoes) {
      const id = `${d.data} #${o.n}`;
      if (!Number.isInteger(o.n) || o.n < 1) e(`${id}: n inválido`);
      if (ns.has(o.n)) e(`${id}: número repetido`);
      ns.add(o.n);
      if (typeof o.texto !== 'string' || !o.texto.trim()) e(`${id}: texto vazio`);
      if (typeof o.cidade !== 'string' || !o.cidade) e(`${id}: cidade vazia`);
      if (typeof o.bairro !== 'string') e(`${id}: bairro deve ser texto (pode ser vazio)`);
      if (typeof o.cancelada !== 'boolean') e(`${id}: cancelada deve ser booleano`);
      const temCoord = o.lat != null || o.lon != null;
      if (temCoord) {
        if (!(o.lat > -23.5 && o.lat < -20.7 && o.lon > -45 && o.lon < -40.9)) e(`${id}: coordenada fora do RJ (${o.lat}, ${o.lon})`);
        if (!['via', 'bairro'].includes(o.precisao)) e(`${id}: precisao deve ser 'via' ou 'bairro'`);
      } else if (o.precisao != null) e(`${id}: precisao sem coordenada`);
    }
  }
  return erros;
}

/**
 * Compara o dia mais novo publicado no site (lido ao vivo) com o feed.
 * Devolve uma descrição do problema, ou null se o feed está em dia.
 */
export function compararComSite(diasSite, feed) {
  if (!diasSite.length) return 'não consegui ler nenhum dia no site ao vivo (layout mudou?)';
  const s = diasSite[0];
  const f = feed.dias.find((d) => d.data === s.data);
  if (!f) return `o site já publicou ${s.data} (${s.operacoes.length} operações), mas o feed não tem esse dia`;
  if (f.operacoes.length < s.operacoes.length) {
    return `em ${s.data} o site tem ${s.operacoes.length} operações e o feed só ${f.operacoes.length}`;
  }
  return null;
}
