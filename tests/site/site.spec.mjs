// Testes da página (site e WebView do celular) com relógio simulado e dados de exemplo.
// Nada sai para a internet: o HTML, o Leaflet, os tiles e o feed são servidos pelos próprios testes.
import { test, expect } from '@playwright/test';
import fs from 'node:fs';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const HTML = fs.readFileSync(new URL('../../site/index.html', import.meta.url), 'utf8');
const LEAFLET_JS = fs.readFileSync(require.resolve('leaflet/dist/leaflet.js'), 'utf8');
const LEAFLET_CSS = fs.readFileSync(require.resolve('leaflet/dist/leaflet.css'), 'utf8');
const ORIGEM = 'https://site.test/';

const op = (n, bairro, extra = {}) => ({ n, bairro, cidade: 'Rio de Janeiro', texto: `${bairro} – Rua ${n}, sentido Centro.`, cancelada: false, via: `Rua ${n}`, lat: -22.9 - n / 100, lon: -43.2 - n / 100, precisao: 'via', ...extra });
const FEED = {
  versao: 1,
  geradoEm: '2026-12-18T00:49:09.602Z', // 21:49 de 17/12 em Brasília
  verificadoEm: '2026-12-18T01:40:18.223Z', // 22:40
  dias: [
    { data: '2026-12-17', rotulo: 'Quinta-feira', operacoes: [op(1, 'Recreio dos Bandeirantes'), op(2, 'Leblon'), op(3, 'Santo Cristo', { precisao: 'bairro' })] },
    { data: '2026-12-16', rotulo: 'Quarta-feira', operacoes: [op(1, 'Barra da Tijuca'), op(2, 'Laranjeiras')] },
    { data: '2026-12-15', rotulo: 'Terça-feira', operacoes: [op(1, 'Centro', { cancelada: true }), op(2, 'Copacabana')] },
  ],
};

async function abrir(page, quando, { feed = FEED, status = 200 } = {}) {
  await page.clock.install({ time: new Date(quando) });
  await page.route('**/*', (r) => {
    const u = r.request().url();
    if (u.startsWith(ORIGEM)) return r.fulfill({ contentType: 'text/html; charset=utf-8', body: HTML });
    if (u.includes('leaflet.min.js')) return r.fulfill({ contentType: 'application/javascript', body: LEAFLET_JS });
    if (u.includes('leaflet.min.css')) return r.fulfill({ contentType: 'text/css', body: LEAFLET_CSS });
    if (u.includes('operacoes.json')) return r.fulfill({ status, contentType: 'application/json', body: JSON.stringify(feed) });
    return r.fulfill({ status: 204, body: '' }); // tiles e o resto
  });
  await page.goto(ORIGEM);
  await expect(page.locator('#sub')).not.toHaveText('Carregando…');
}

const itens = (page) => page.locator('#list .item');

test('noite de 17/12 às 21h50: mostra as 3 operações de hoje, sem abas e sem "voltar"', async ({ page }) => {
  await abrir(page, '2026-12-17T21:50:00-03:00');
  await expect(page.locator('#count')).toHaveText('3 operações · 17/12');
  await expect(itens(page)).toHaveCount(3);
  await expect(itens(page).first()).toContainText('Recreio dos Bandeirantes');
  await expect(page.locator('#tabs button')).toHaveCount(0);
  await expect(page.locator('#voltar')).toBeHidden();
  await expect(page.locator('.leaflet-marker-icon')).toHaveCount(3);
  await expect(page.locator('.pin.apx')).toHaveCount(1); // posição aproximada fica tracejada
});

test('cabeçalho mostra a hora do feed e da verificação, em horário de Brasília', async ({ page }) => {
  await abrir(page, '2026-12-17T22:45:00-03:00');
  await expect(page.locator('#sub')).toHaveText('Feed atualizado em 17/12 às 21:49 · verificado às 22:40 · robô roda das 18:00 às 04:00');
});

test('madrugada de 18/12 às 2h: a noite de 17 continua na tela, com abas Ontem/Hoje', async ({ page }) => {
  await abrir(page, '2026-12-18T02:00:00-03:00');
  await expect(page.locator('#count')).toHaveText('3 operações · 17/12');
  const abas = page.locator('#tabs button');
  await expect(abas).toHaveCount(2);
  await expect(abas.nth(0)).toContainText('Ontem');
  await expect(abas.nth(1)).toContainText('Hoje');
  await expect(page.locator('#voltar')).toBeHidden();
});

test('a partir das 6h a noite anterior vai para o histórico', async ({ page }) => {
  await abrir(page, '2026-12-18T06:01:00-03:00');
  await expect(page.locator('#count')).toHaveText('Nenhuma operação divulgada neste dia');
  await expect(itens(page)).toHaveCount(0);
  await expect(page.locator('#histtabs button')).toHaveCount(3);
  await expect(page.locator('#histtabs button').first()).toContainText('17/12');
});

test('às 5h59 ainda não: a noite de 17 segue ativa', async ({ page }) => {
  await abrir(page, '2026-12-18T05:59:00-03:00');
  await expect(page.locator('#count')).toHaveText('3 operações · 17/12');
});

test('abrir um dia do histórico mostra "Voltar para hoje", que volta para a noite atual', async ({ page }) => {
  await abrir(page, '2026-12-17T21:50:00-03:00');
  await page.locator('#hist summary').click();
  await page.locator('#histtabs button', { hasText: '15/12' }).click();
  await expect(page.locator('#count')).toHaveText('2 operações · 15/12');
  await expect(page.locator('#voltar')).toBeVisible();
  await expect(page.locator('.item.canc')).toHaveCount(1); // cancelada riscada
  await expect(page.locator('.leaflet-marker-icon')).toHaveCount(1); // cancelada não vai ao mapa
  await page.locator('#voltar').click();
  await expect(page.locator('#count')).toHaveText('3 operações · 17/12');
  await expect(page.locator('#voltar')).toBeHidden();
});

test('virada do dia com a página aberta: às 6h troca sozinha para o dia novo', async ({ page }) => {
  await abrir(page, '2026-12-18T05:58:00-03:00');
  await expect(page.locator('#count')).toHaveText('3 operações · 17/12');
  await page.clock.fastForward('05:00'); // passa das 6h; o recarregamento de 5 em 5 min roda
  await expect(page.locator('#count')).toHaveText('Nenhuma operação divulgada neste dia');
});

test('link do Google Maps usa as coordenadas', async ({ page }) => {
  await abrir(page, '2026-12-17T21:50:00-03:00');
  const href = await page.locator('#list .item a').first().getAttribute('href');
  expect(href).toContain(encodeURIComponent(`${FEED.dias[0].operacoes[0].lat},${FEED.dias[0].operacoes[0].lon}`));
});

test('se o feed falha, avisa em vez de ficar carregando', async ({ page }) => {
  await abrir(page, '2026-12-17T21:50:00-03:00', { status: 500 });
  await expect(page.locator('#sub')).toHaveText('Não foi possível carregar os dados.');
});
