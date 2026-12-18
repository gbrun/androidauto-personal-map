import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { parseMes, splitLocal, viaDoTexto, slugMes } from '../lib/parse.mjs';

const html = fs.readFileSync(new URL('./fixtures/dezembro-16.html', import.meta.url), 'utf8');
const dias = parseMes(html);
const por = Object.fromEntries(dias.map((d) => [d.data, d]));

test('acha os dias, do mais novo ao mais antigo, ignorando o título do mês', () => {
  assert.deepEqual(dias.map((d) => d.data), ['2026-12-16', '2026-12-15', '2026-12-14', '2026-12-12']);
  assert.equal(por['2026-12-16'].rotulo, 'Quarta-feira');
});

test('hoje tem 1 ponto na Barra', () => {
  const [o] = por['2026-12-16'].operacoes;
  assert.equal(o.n, 1);
  assert.equal(o.bairro, 'Barra da Tijuca');
  assert.equal(o.cidade, 'Rio de Janeiro');
  assert.match(o.texto, /^Av\. Embaixador Abelardo Bueno nas duas pistas/);
  assert.equal(viaDoTexto(o.texto), 'Av. Embaixador Abelardo Bueno');
});

test('links, entidades e quebras dentro do item não atrapalham', () => {
  const ops = por['2026-12-15'].operacoes;
  assert.deepEqual(ops.map((o) => o.n), [1, 2, 3, 4, 6, 7, 9]);
  assert.match(ops.find((o) => o.n === 6).texto, /Habib's/);
  assert.equal(ops.find((o) => o.n === 4).bairro, 'São Cristóvão');
  assert.match(ops.find((o) => o.n === 3).texto, /antes da Rua/);
});

test('cidade vem do sufixo quando é município; região do Rio fica no Rio', () => {
  assert.deepEqual(splitLocal('Icaraí-Niterói'), { bairro: 'Icaraí', cidade: 'Niterói' });
  assert.deepEqual(splitLocal('Vilar dos Teles-São João de Meriti'), { bairro: 'Vilar dos Teles', cidade: 'São João de Meriti' });
  assert.deepEqual(splitLocal('Curicica-Jacarepaguá'), { bairro: 'Curicica-Jacarepaguá', cidade: 'Rio de Janeiro' });
  assert.deepEqual(splitLocal('Paracambi'), { bairro: '', cidade: 'Paracambi' });
  assert.deepEqual(splitLocal('Barra da Tijuca'), { bairro: 'Barra da Tijuca', cidade: 'Rio de Janeiro' });
});

test('CANCELADA é marcada e o separador "-" simples funciona', () => {
  const ops = por['2026-12-14'].operacoes;
  assert.equal(ops.find((o) => o.n === 2).cancelada, true);
  assert.equal(ops.find((o) => o.n === 1).cancelada, false);
  const sab = por['2026-12-12'].operacoes;
  assert.equal(sab[0].bairro, '');
  assert.equal(sab[0].cidade, 'Saquarema');
});

test('viaDoTexto corta nos pontos certos', () => {
  assert.equal(viaDoTexto('Av. Mem de Sá esquina da Rua do Senado em frente à X'), 'Av. Mem de Sá');
  assert.equal(viaDoTexto('Rua Henrique Oswald na saída do Túnel Velho, sentido Rua Santa Clara.'), 'Rua Henrique Oswald');
  assert.equal(viaDoTexto('Estrada Paracambi-Vassouras entre o Trem Bão de Minas'), 'Estrada Paracambi-Vassouras');
  assert.equal(viaDoTexto('Av. Padre Leonel Franca, após a Praça Sibélius'), 'Av. Padre Leonel Franca');
  assert.equal(viaDoTexto('Rua Nossa Senhora de Copacabana em frente ao X'), 'Rua Nossa Senhora de Copacabana');
});

test('viaDoTexto tira prefixo de descida/subida e sobra de texto cortado', () => {
  assert.equal(viaDoTexto('Descida do Viaduto Engenheiro Noronha na entrada do Túnel Santa Bárbara, sentido Centro.'), 'Viaduto Engenheiro Noronha');
  assert.equal(viaDoTexto('Rua São João Batista em'), 'Rua São João Batista');
  assert.equal(viaDoTexto('Subida da Av. Niemeyer após o Hotel'), 'Av. Niemeyer');
});

test('slug do mês bate com as URLs do site', () => {
  assert.equal(slugMes(2026, 12), 'resumobols-dezembro-2026');
  assert.equal(slugMes(2026, 3), 'resumobols-março-2026');
});
