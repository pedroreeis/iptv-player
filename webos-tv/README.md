# PEDROFLIX para LG webOS TV — v1.0.0

Cliente IPTV empacotado para LG webOS TV, sem listas, anúncios, analytics ou retransmissão de vídeo. Use somente fontes às quais você tenha direito de acesso.

## Entrega da v1.0

- Interface PEDROFLIX em 1920×1080 com navbar superior, hero cinematográfico, carrosséis, busca, cards com foco/glow evidente e animação de abertura.
- Navegação por D-pad, OK, Voltar, Magic Remote e teclas físicas Play/Pause/Rewind/Fast-forward quando presentes.
- Fontes Xtream Codes e M3U/M3U8 por URL; seletor de arquivo M3U disponível quando a TV expõe o file picker.
- URLs HTTP e HTTPS permitidas.
- Serviço JavaScript privado para Xtream, M3U e XMLTV, evitando CORS sem retransmitir o vídeo.
- Catálogo normalizado de canais, filmes, séries e episódios; temporadas completas e seleção individual de episódio.
- Home, Filmes, Séries, Meu IPTV, busca global, detalhes, favoritos, histórico e retomada.
- XMLTV/EPG com programa atual, próximo e guia; associação por `tvg-id` e nome de canal.
- Catch-up Xtream e templates M3U; timeshift para streams que expõem uma janela `seekable`.
- Player direto com uma única instância `<video>`, HUD reabrível, saltos de 15 segundos, live edge, buffering, fallback HLS/TS Xtream e faixas expostas pelo webOS.
- Próximo episódio automático ao fim e aviso nos 20 segundos finais.
- Preferências persistentes equivalentes ao APK: retomada de VOD, próximo episódio automático, retomada do último canal e diagnóstico técnico no player.
- Preferência de áudio e legenda reaplicada nas reproduções seguintes quando a TV expõe as faixas ao HTMLMediaElement.
- Busca global por título, categoria, gênero, ano, descrição, elenco e direção, com filtros para canais, filmes, séries e episódios. O índice roda em Web Worker para não travar a interface; busca por voz é oferecida quando o firmware disponibiliza Web Speech.
- Episódios Xtream são armazenados no catálogo local depois do primeiro acesso, passando a participar da busca e da retomada sem novo download a cada abertura.
- Reconexão progressiva preservando a posição de VOD, watchdog de travamento, fallback HLS/TS, botão de nova tentativa e integração Media Session quando disponível.
- Troca rápida de canais pelas teclas Channel Up/Down em controles compatíveis.
- Atualização automática de XMLTV desatualizado em segundo plano e botão dedicado para atualizar apenas o EPG.
- O XMLTV completo permanece no IndexedDB; apenas a janela atual/próxima fica em memória, reduzindo o consumo em guias grandes. O histórico do canal é consultado sob demanda para catch-up.
- Limpeza segura de cache e transferências temporárias sem apagar fontes, favoritos ou histórico.
- IndexedDB para fontes, catálogo, favoritos, histórico, progresso, preferências e EPG.
- Perfil visual reduzido somente quando `deviceMemory` informa 1 GB ou menos; o layout e os recursos permanecem os mesmos.

## Requisitos de desenvolvimento

- Node.js 18 ou superior.
- PowerShell no Windows para regenerar os ícones locais.
- webOS CLI (`@webos-tools/cli`), instalada localmente por `npm install`.
- TV LG com o aplicativo **Developer Mode**, computador e TV na mesma rede.

## Validar e empacotar

```powershell
cd webos-tv
npm install
npm test
npm run check
npm run package:webos
```

O IPK é gerado em `webos-tv/dist/`.

Para regenerar ícone e splash:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/generate-assets.ps1
```

## Conectar e instalar na TV

Na TV:

1. Instale **Developer Mode** pela LG Content Store.
2. Entre com sua conta LG Developer.
3. Ative **Dev Mode Status** e **Key Server**.
4. Anote o IP e a passphrase exibidos.

No computador:

```powershell
npx ares-setup-device
```

Cadastre a TV usando porta `9922` e usuário `prisoner`, depois:

```powershell
npx ares-novacom --device pedroflix-tv --getkey
npx ares-device --system-info --device pedroflix-tv
npx ares-install --device pedroflix-tv dist\com.pedroflix.tv_1.0.0_all.ipk
npx ares-launch --device pedroflix-tv com.pedroflix.tv
```

## Configurar IPTV

Abra **Configurações**:

- Xtream: nome, URL base, usuário e senha.
- M3U: nome e URL da playlist; XMLTV é opcional.
- M3U local: selecione o arquivo se o file picker estiver disponível no modelo.

A sincronização mostra sua etapa atual. O catálogo é salvo antes do XMLTV, que é atualizado em seguida. Nenhuma senha ou URL autenticada é escrita em logs.

## Limitações honestas

- 4K, HDR, HEVC, áudio e contêineres dependem do modelo da TV e do stream.
- O webOS garante melhor cobertura para HLS. Raw TS e formatos menos comuns precisam ser validados no aparelho.
- Timeshift só existe quando a transmissão oferece uma janela DVR pesquisável; o app não grava um canal sem DVR.
- A LG documenta suporte oficial de legendas externas em WebVTT. Legendas embutidas e seleção de faixas variam por modelo/formato.
- Provedores que exigem headers de vídeo personalizados como `Referer` podem falhar porque o `<video>` não permite configurar headers arbitrários.
- Credenciais ficam no banco privado do aplicativo. O webOS TV não oferece ao app o equivalente direto ao Android Keystore; uma futura versão pode adicionar proteção opcional por PIN.
- Busca por voz depende da implementação de reconhecimento de voz exposta pelo modelo/firmware ao aplicativo web. Quando indisponível, o teclado nativo do webOS continua funcional.
- O Developer Mode expira e pode remover apps de teste. Instalação permanente exige aprovação na LG Content Store.

## Arquitetura

```text
app/                      interface empacotada
  js/core.js              modelos, normalização e catch-up
  js/storage.js           IndexedDB e substituição atômica de catálogos
  js/settings.js          preferências persistentes de reprodução
  js/search-worker.js     índice e busca fora da thread de interface
  js/network.js           transporte webOS em blocos
  js/parsers.js           M3U e XMLTV
  js/xtream.js            autenticação, catálogos, VOD e episódios
  js/catalog.js           repositório local e histórico
  js/focus.js             foco espacial para controle remoto
  js/player.js            player, HUD, timeshift e retomada
  js/app.js               telas e navegação
service/                  adaptador privado Node.js/webOS para rede
tests/                    testes unitários sem credenciais
```

## Validação desta entrega

- 12 testes unitários aprovados para normalização, URLs, M3U, XMLTV, catch-up, foco e preferências.
- Verificação sintática de todos os JavaScripts e inspeção estrutural do pacote aprovadas.
- Smoke test a 1920×1080 com fonte Xtream fictícia: 31 conteúdos, XMLTV, temporadas, episódios persistidos, busca filtrada, preferências após reload, retomada do último canal, reconexão e limpeza de cache.
- Nenhum erro ou aviso no console durante o smoke test final.
- A homologação de codecs, 4K/HDR, faixas e estabilidade prolongada ainda precisa ser feita na TV LG real, pois essas capacidades variam por modelo e versão do webOS.
