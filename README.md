# Operações Lei Seca RJ

Lê o leisecarj.rio.br, geocodifica os pontos e publica um JSON + uma página com mapa no GitHub Pages.
O app Android Auto consome o mesmo JSON.

## Como funciona

- `.github/workflows/atualizar.yml` roda a cada 10 min entre 18h e 4h (horário de Brasília) e no botão "Run workflow".
- `scripts/update.mjs` lê o post do mês atual (e do anterior), extrai os pontos de cada dia, geocodifica só os novos
  (cache em `data/geocache.json`) e grava `data/operacoes.json` a cada verificação: `geradoEm` só muda quando os
  dados mudam; `verificadoEm` é sempre a hora da verificação.
- O workflow commita `data/` a cada verificação; só publica `site/` + `operacoes.json` no Pages quando os dados mudam
  (ou quando `site/` muda).
- O site lê o JSON direto do repositório (`raw.githubusercontent.com/.../main/data/operacoes.json`), então o commit basta;
  o app Android ainda lê a cópia do Pages.
- Plano B: se o HTML do site vier sem o conteúdo (montado por JS), o workflow repete a leitura com navegador headless.

## Ligar (uma vez)

1. Repositório **público** (Actions é gratuito em repositório público).
2. Settings → Pages → Source: **GitHub Actions**.
3. (Opcional, melhora a precisão) Settings → Secrets and variables → Actions → `GOOGLE_MAPS_KEY` com uma chave da
   Geocoding API. Sem ela usa o Nominatim/OSM (gratuito, 1 req/s, cache evita repetição).
4. Actions → "Atualizar operações" → **Run workflow** para a primeira publicação.
5. A página fica em `https://<usuario>.github.io/<repositorio>/` e o JSON em `.../operacoes.json`.

Mudar a frequência: edite o `cron` (UTC; Brasília = UTC−3). Ex.: `*/5 21-23,0-6 * * *` para 5 min.
O GitHub pode atrasar agendamentos em horários de pico.

## Formato de `operacoes.json` (contrato para o app)

```json
{
  "versao": 1,
  "fonte": "https://www.leisecarj.rio.br/resumobols-1",
  "geradoEm": "2026-12-17T00:10:03.000Z",
  "dias": [
    {
      "data": "2026-12-16",
      "rotulo": "Quarta-feira",
      "operacoes": [
        {
          "n": 1, "bairro": "Barra da Tijuca", "cidade": "Rio de Janeiro",
          "texto": "Av. Embaixador Abelardo Bueno nas duas pistas ...",
          "cancelada": false, "via": "Av. Embaixador Abelardo Bueno",
          "lat": -22.99, "lon": -43.39, "precisao": "via"
        }
      ]
    }
  ]
}
```

`dias` vem do mais novo ao mais antigo (últimos 7 dias). `precisao`: `"via"` (rua localizada) ou `"bairro"`
(só o bairro/cidade; posição aproximada). `lat`/`lon` ficam `null` se nada foi localizado. Ignore `cancelada: true`.

## Desenvolvimento

```
npm test                       # testa o leitor com uma amostra do site
node scripts/update.mjs        # roda a atualização local (grava data/operacoes.json)
```

Variáveis úteis: `GOOGLE_MAPS_KEY`, `GEOCODER_UA`, `DIAS_JANELA` (padrão 7), `USE_BROWSER=1` (exige `npm i playwright`).

## Cuidados com o site de origem

Uma consulta por rodada (duas páginas), User-Agent identificado. Se o site pedir para parar ou oferecer uma API,
use-a. Os dados são de operações divulgadas publicamente por eles.
