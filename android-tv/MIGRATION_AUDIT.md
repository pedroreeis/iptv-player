# Auditoria do fork e migração para PEDROFLIX Android TV

## Inventário confirmado no repositório web

| Área | Evidência no fork | Implementação nativa v1.0 |
|---|---|---|
| Stack | Node.js 18+, Express, JavaScript, SQLite (`better-sqlite3`), `sax`/`xml2js` e FFmpeg opcional | Kotlin, Room, DataStore, parsers streaming e Media3; Node/FFmpeg não são executados no dispositivo. |
| UI | SPA em `public/`, com Home, Live, Movies, Series, Guide, Watch e Settings | Compose para TV, estética própria PEDROFLIX inspirada em plataformas de streaming, sem marca ou logotipo Netflix. |
| Fontes | `routes/sources.js`, `m3uParser.js`, `xtreamApi.js` | M3U URL/arquivo e Xtream com CRUD, atualização, seleção por fonte e credenciais cifradas. |
| Catálogo | categorias/live/VOD/séries Xtream, `series_info` e `vod_info` | Canais, filmes, séries e episódios normalizados em modelos Kotlin e persistidos em Room. |
| EPG | `epgParser.js` e `epg_programs` XMLTV | Parser XMLTV streaming, cache Room, `tvg-id` + fallback por nome de canal normalizado e guia por canal. |
| Persistência | fontes, favoritos, histórico, EPG em SQLite | Room para fontes/conteúdo/EPG/histórico; DataStore para opções de reprodução e último canal. |
| Player | HLS.js no navegador, proxy, probe/remux/transcode e sessões FFmpeg | ExoPlayer direto para HLS/DASH e formatos suportados. Proxy, remux e transcode de servidor não são migrados. |
| Imagens | URLs, placeholder e proxy | Coil direto e limpeza de cache local; nenhum proxy próprio. |
| Login próprio | JWT, Passport e OIDC | Não migrado: cliente pessoal local não exige uma conta PEDROFLIX. |

## Comportamentos preservados e adaptações

- O parser M3U continua tolerante e linha a linha para não reter playlists grandes em memória como uma única string estruturada.
- Xtream é chamado diretamente somente no servidor escolhido pelo usuário. A resposta é convertida para modelos internos, sem acoplamento da UI a JSON do provedor.
- XMLTV é lido em streaming, inclusive quando a resposta vem gzip. Somente canais/programas necessários são persistidos.
- Catch-up é construído exclusivamente de metadados declarados pela fonte. Não há gravação, coleta de listas comerciais ou tentativa de burlar autenticação/DRM.
- O player mantém sua instância ao trocar controles dentro da mesma sessão; ao sair, listeners, player e decodificadores são liberados.

## Riscos e limites conhecidos

- A escolha de permitir HTTP é global na configuração de rede Android porque fontes IPTV privadas frequentemente oferecem apenas HTTP. Isto reduz a proteção de tráfego; HTTPS é a recomendação.
- Codecs, contêineres, resolução e HDR dependem do hardware. Não existe fallback de transcodificação no app e não há promessa de compatibilidade universal.
- Alguns provedores anunciam uma categoria/VOD/EPG, mas não disponibilizam o endpoint ou usam formatos proprietários. A v1 mantém os dados que efetivamente consegue validar e apresenta estado vazio/erro para o restante.
- É necessário validar troca de canal, 4K, sessão longa e navegação física na TV alvo para medir desempenho. Não foram declaradas metas de desempenho sem medição.
