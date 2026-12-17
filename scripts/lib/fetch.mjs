// Busca o HTML da página. Tenta fetch simples; se o conteúdo não vier no HTML
// (site montado por JavaScript), cai para um navegador headless (Playwright), quando USE_BROWSER=1.
const UA = 'Mozilla/5.0 (compatible; leisecarj-mapa/1.0; uso pessoal, 1 consulta a cada 10 min)';

export async function fetchHtml(url, { optional = false } = {}) {
  if (process.env.USE_BROWSER !== '1') {
    const r = await fetch(url, { headers: { 'User-Agent': UA, 'Accept-Language': 'pt-BR' }, redirect: 'follow' });
    if (r.status === 404 && optional) return null;
    if (!r.ok) throw new Error(`HTTP ${r.status} em ${url}`);
    const html = await r.text();
    if (!/ResumoBOLS/i.test(html)) {
      const e = new Error(`O HTML de ${url} não contém "ResumoBOLS" (conteúdo montado por JS ou bloqueio?)`);
      e.code = 'SEM_CONTEUDO';
      throw e;
    }
    return html;
  }
  const { chromium } = await import('playwright');
  const browser = await chromium.launch();
  try {
    const page = await browser.newPage({ userAgent: UA, locale: 'pt-BR' });
    const resp = await page.goto(url, { waitUntil: 'networkidle', timeout: 60000 });
    if (resp && resp.status() === 404 && optional) return null;
    await page.waitForSelector('text=ResumoBOLS', { timeout: 30000 });
    return await page.content();
  } finally {
    await browser.close();
  }
}
