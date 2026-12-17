// Leitura do post mensal do #ResumoBOLS (leisecarj.rio.br) -> pontos por dia.
// Trabalha sobre o TEXTO da página, não sobre a estrutura do HTML, para tolerar mudanças de layout.

const MESES_ABREV = { JAN: 1, FEV: 2, MAR: 3, ABR: 4, MAI: 5, JUN: 6, JUL: 7, AGO: 8, SET: 9, OUT: 10, NOV: 11, DEZ: 12 };
export const MESES = ['janeiro', 'fevereiro', 'março', 'abril', 'maio', 'junho', 'julho', 'agosto', 'setembro', 'outubro', 'novembro', 'dezembro'];

const MUNICIPIOS = new Set(`Angra dos Reis|Aperibé|Araruama|Areal|Armação dos Búzios|Arraial do Cabo|Barra do Piraí|Barra Mansa|Belford Roxo|Bom Jardim|Bom Jesus do Itabapoana|Cabo Frio|Cachoeiras de Macacu|Cambuci|Campos dos Goytacazes|Cantagalo|Carapebus|Cardoso Moreira|Carmo|Casimiro de Abreu|Comendador Levy Gasparian|Conceição de Macabu|Cordeiro|Duas Barras|Duque de Caxias|Engenheiro Paulo de Frontin|Guapimirim|Iguaba Grande|Itaboraí|Itaguaí|Italva|Itaocara|Itaperuna|Itatiaia|Japeri|Laje do Muriaé|Macaé|Macuco|Magé|Mangaratiba|Maricá|Mendes|Mesquita|Miguel Pereira|Miracema|Natividade|Nilópolis|Niterói|Nova Friburgo|Nova Iguaçu|Paracambi|Paraíba do Sul|Paraty|Paty do Alferes|Petrópolis|Pinheiral|Piraí|Porciúncula|Porto Real|Quatis|Queimados|Quissamã|Resende|Rio Bonito|Rio Claro|Rio das Flores|Rio das Ostras|Rio de Janeiro|Santa Maria Madalena|Santo Antônio de Pádua|São Fidélis|São Francisco de Itabapoana|São Gonçalo|São João da Barra|São João de Meriti|São José de Ubá|São José do Vale do Rio Preto|São Pedro da Aldeia|São Sebastião do Alto|Sapucaia|Saquarema|Seropédica|Silva Jardim|Sumidouro|Tanguá|Teresópolis|Trajano de Moraes|Três Rios|Valença|Varre-Sai|Vassouras|Volta Redonda`.split('|').map(norm));

export function norm(s) {
  return s.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
}

const ENT = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ', ndash: '–', mdash: '—' };
function decode(s) {
  return s
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(+d))
    .replace(/&([a-z]+);/gi, (m, n) => ENT[n.toLowerCase()] ?? m);
}

export function htmlToText(html) {
  return decode(
    html
      .replace(/<(script|style|noscript)[\s\S]*?<\/\1>/gi, ' ')
      .replace(/<\/(p|div|h[1-6]|li|tr|section|article)>|<br\s*\/?>/gi, '\n')
      .replace(/<[^>]+>/g, '')
  )
    .replace(/[\u200b\u200c\u200d\ufeff]/g, '')
    .split('\n')
    .map((l) => l.replace(/[ \t\u00a0]+/g, ' ').trim())
    .filter(Boolean)
    .join('\n');
}

const RE_HEAD = /#?\s*ResumoBOLS\s*[-–]\s*([A-Za-zÀ-ú][A-Za-zÀ-ú\- ]*?)\s*[-–]\s*(\d{1,2})\/([A-Za-zÇç]{3})\/(\d{4})/gi;
const RE_ITEM = /^(CANCELAD[AO]\s*[-–:]\s*)?(\d{1,2})\s*[-–]\s*(.+?)\s+[–-]\s+(.+)$/i;

/** Devolve [{ data:'YYYY-MM-DD', rotulo:'Quarta-feira', operacoes:[{n,bairro,cidade,texto,cancelada}] }] */
export function parseMes(html) {
  const text = htmlToText(html);
  const heads = [...text.matchAll(RE_HEAD)];
  const dias = new Map();
  heads.forEach((h, i) => {
    const mes = MESES_ABREV[h[3].toUpperCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '')];
    if (!mes) return;
    const data = `${h[4]}-${String(mes).padStart(2, '0')}-${String(h[2]).padStart(2, '0')}`;
    const fim = i + 1 < heads.length ? heads[i + 1].index : text.length;
    const corpo = text.slice(h.index + h[0].length, fim);
    const ops = [];
    for (const linha of corpo.split('\n')) {
      const m = linha.match(RE_ITEM);
      if (!m) continue;
      const { bairro, cidade } = splitLocal(m[3]);
      ops.push({ n: +m[2], bairro, cidade, texto: m[4].replace(/\s+/g, ' ').trim(), cancelada: !!m[1] });
    }
    // se o mesmo dia aparece duas vezes (ex.: prévia), mantém a ocorrência com mais itens
    const atual = dias.get(data);
    if (!atual || ops.length > atual.operacoes.length) dias.set(data, { data, rotulo: h[1].trim(), operacoes: ops });
  });
  return [...dias.values()].sort((a, b) => (a.data < b.data ? 1 : -1));
}

/** "Icaraí-Niterói" -> {bairro:'Icaraí', cidade:'Niterói'}; "Paracambi" -> {bairro:'', cidade:'Paracambi'} */
export function splitLocal(raw) {
  const s = raw.replace(/\s+/g, ' ').trim();
  if (MUNICIPIOS.has(norm(s))) return { bairro: '', cidade: s };
  const i = s.lastIndexOf('-');
  if (i > 0) {
    const a = s.slice(0, i).trim(), b = s.slice(i + 1).trim();
    if (MUNICIPIOS.has(norm(b))) return { bairro: a, cidade: b };
    return { bairro: s, cidade: 'Rio de Janeiro' }; // ex.: "Curicica-Jacarepaguá" (região do Rio)
  }
  return { bairro: s, cidade: 'Rio de Janeiro' };
}

/** Extrai só a via do texto: "Av. X nas duas pistas antes do..." -> "Av. X" */
export function viaDoTexto(texto) {
  const s = texto.replace(/\s+/g, ' ').trim();
  const corte = s.search(/\s(?:nas?|nos?|em frente|esquina|entre|antes|após|apos|depois|atrás|atras|ao lado|sob|sobre|próximo|proximo|parando|sentido)\b|[,(]/i);
  return (corte > 0 ? s.slice(0, corte) : s)
    .replace(/^(?:descida|subida|saída|saida|entrada|acesso|retorno)\s+(?:d[oae]s?|para)\s+/i, '') // "Descida do Viaduto X" -> "Viaduto X"
    .replace(/\s+(?:em|e|ao|a|do|da|de)$/i, '') // texto cortado na origem: "Rua X em"
    .replace(/[.\s]+$/, '');
}

export function slugMes(ano, mes /* 1-12 */) {
  return `resumobols-${MESES[mes - 1]}-${ano}`;
}
