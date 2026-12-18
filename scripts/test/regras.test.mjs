import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { parseMes } from '../lib/parse.mjs';
import { agoraSP, copiaPareceAntiga, naJanela, validarFeed } from '../lib/regras.mjs';

const html17 = fs.readFileSync(new URL('./fixtures/dezembro-17.html', import.meta.url), 'utf8');

test('página no formato real de 17/12: 8 operações, bairros com link e com negrito', () => {
  const dias = parseMes(html17);
  assert.equal(dias[0].data, '2026-12-17');
  assert.equal(dias[0].operacoes.length, 8);
  const [o1, o2, o3] = dias[0].operacoes;
  assert.equal(o1.bairro, 'Recreio dos Bandeirantes');
  assert.match(o1.texto, /^Av\. das Américas/);
  assert.equal(o2.bairro, '');
  assert.equal(o2.cidade, 'São João de Meriti');
  assert.match(o2.texto, /Restaurante Bauru e à Garagem da Viação Flores, parando/);
  assert.equal(o3.bairro, 'Santo Cristo');
  assert.ok(!dias[0].operacoes.some((o) => /Redes Sociais|Instagram/.test(o.texto)), 'rodapé não vira operação');
  assert.equal(dias[1].data, '2026-12-16');
  assert.equal(dias[1].operacoes.length, 2);
});

test('horário de Brasília (UTC-3) a partir de um instante UTC', () => {
  assert.deepEqual(agoraSP(new Date('2026-12-18T00:47:00Z')), { data: '2026-12-17', hora: 21 });
  assert.deepEqual(agoraSP(new Date('2026-12-18T06:59:00Z')), { data: '2026-12-18', hora: 3 });
});

test('janela da noite: 18h às 4h', () => {
  for (const h of [18, 21, 23, 0, 3]) assert.ok(naJanela(h), `${h}h deveria estar na janela`);
  for (const h of [4, 6, 12, 17]) assert.ok(!naJanela(h), `${h}h não deveria estar na janela`);
});

test('detecta cópia antiga do site (o bug de 17/12: às 21h só havia até 16/12)', () => {
  assert.equal(copiaPareceAntiga('2026-12-16', { data: '2026-12-17', hora: 21 }), true);
  assert.equal(copiaPareceAntiga('2026-12-17', { data: '2026-12-17', hora: 21 }), false);
});

test('de madrugada, o dia da noite é o anterior; de dia não há alarme', () => {
  assert.equal(copiaPareceAntiga('2026-12-17', { data: '2026-12-18', hora: 2 }), false);
  assert.equal(copiaPareceAntiga('2026-12-16', { data: '2026-12-18', hora: 2 }), true);
  assert.equal(copiaPareceAntiga('2026-12-16', { data: '2026-12-17', hora: 14 }), false);
});

const op = (o = {}) => ({ n: 1, bairro: 'Leblon', cidade: 'Rio de Janeiro', texto: 'Av. X', cancelada: false, via: 'Av. X', lat: -22.98, lon: -43.22, precisao: 'via', ...o });
const feed = (dias) => ({ versao: 1, geradoEm: '2026-12-18T00:49:09.602Z', dias });

test('contrato do feed: um feed bom passa', () => {
  assert.deepEqual(validarFeed(feed([{ data: '2026-12-17', operacoes: [op(), op({ n: 2, lat: null, lon: null, precisao: null })] }, { data: '2026-12-16', operacoes: [] }])), []);
});

test('contrato do feed: pega os defeitos que quebrariam o site ou o app', () => {
  const casos = [
    [feed([]), /dias vazio/],
    [feed([{ data: '2026-12-16', operacoes: [] }, { data: '2026-12-17', operacoes: [] }]), /fora de ordem/],
    [feed([{ data: '17/12', operacoes: [] }]), /data inválida/],
    [feed([{ data: '2026-12-17', operacoes: [op(), op()] }]), /número repetido/],
    [feed([{ data: '2026-12-17', operacoes: [op({ texto: ' ' })] }]), /texto vazio/],
    [feed([{ data: '2026-12-17', operacoes: [op({ lat: 48.85, lon: 2.35 })] }]), /fora do RJ/],
    [feed([{ data: '2026-12-17', operacoes: [op({ precisao: 'rua' })] }]), /precisao/],
    [{ ...feed([{ data: '2026-12-17', operacoes: [] }]), geradoEm: 'ontem' }, /geradoEm/],
  ];
  for (const [f, re] of casos) {
    const erros = validarFeed(f);
    assert.ok(erros.some((e) => re.test(e)), `esperava ${re}, veio: ${JSON.stringify(erros)}`);
  }
});

test('o feed publicado no repositório cumpre o contrato', () => {
  const f = JSON.parse(fs.readFileSync(new URL('../../data/operacoes.json', import.meta.url), 'utf8'));
  assert.deepEqual(validarFeed(f), []);
});

import { compararComSite } from '../lib/regras.mjs';

test('monitor: feed atrasado em relação ao site é detectado (cenário da noite de 17/12)', () => {
  const site = parseMes(html17);
  const feedVelho = { dias: [{ data: '2026-12-16', operacoes: Array(10).fill({}) }] };
  assert.match(compararComSite(site, feedVelho), /já publicou 2026-12-17 \(8 operações\)/);
  const feedIncompleto = { dias: [{ data: '2026-12-17', operacoes: Array(3).fill({}) }] };
  assert.match(compararComSite(site, feedIncompleto), /site tem 8 operações e o feed só 3/);
  const feedOk = { dias: [{ data: '2026-12-17', operacoes: Array(8).fill({}) }] };
  assert.equal(compararComSite(site, feedOk), null);
  assert.match(compararComSite([], feedOk), /layout mudou/);
});
