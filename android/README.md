# App Android Auto — Lei Seca RJ

App de categoria POI (Car App Library 1.7.0). Mostra mapa + lista das operações da noite em andamento
(18h–6h; antes das 6h, ontem continua valendo) e atualiza a cada 5 min enquanto a tela está visível.
Lê `https://gbrun.github.io/androidauto-personal-map/operacoes.json` (cache local para túneis).

## Compilar
O workflow **Compilar app Android** gera o APK de debug (Actions → artefato `leisecarj-debug-apk`).
Ou abra a pasta `android/` no Android Studio.

## Testar
- **Emulador (DHU):** instale o APK no celular/emulador, ative o modo desenvolvedor do Android Auto
  e rode o Desktop Head Unit. Funciona com o APK de debug.
- **No carro de verdade:** apps da Car App Library só aparecem se instalados pela Google Play.
  A opção "fontes desconhecidas" do Android Auto não vale para eles. Caminho: Play Console →
  teste interno (ou Internal App Sharing) com um `.aab` assinado.

## Release assinado (para a Play)
Variáveis lidas pelo Gradle: `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`;
comando: `gradle bundleRelease`.
