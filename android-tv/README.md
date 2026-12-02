# PEDROFLIX para Android TV — v1.0.0

PEDROFLIX é um cliente IPTV nativo para Android TV e Google TV. Ele não inclui listas, credenciais, anúncios, rastreamento ou servidor de retransmissão: use apenas fontes às quais você tem direito de acesso.

## O que a v1.0 entrega

- Interface Compose para TV com navegação superior (`Buscar`, `Início`, `Filmes`, `Séries`, `Meu IPTV` e `Configurações`), hero cinematográfico, foco com glow evidente e trilhos panorâmicos derivados do catálogo real.
- Animações e acabamento adaptativos ao hardware: TVs capazes recebem sombras suaves e amostragem de imagem superior; aparelhos intermediários preservam transições, escala e glow sólido sem blur caro; apenas dispositivos realmente limitados usam efeitos mais curtos. O layout e as funcionalidades não mudam entre os perfis.
- Home, Filmes e Séries possuem feed vertical contínuo com Continuar assistindo, Minha lista, categorias, gêneros, anos e novidades somente quando esses dados existem. `Meu IPTV` preserva a organização clássica por categorias do provedor.
- Fontes simultâneas M3U/M3U8 por URL, arquivo local e Xtream Codes. Cada fonte pode ser editada, atualizada, removida, ativada ou desativada sem apagar as outras.
- Catálogo real vindo das fontes: canais ao vivo, VOD, séries e episódios quando o provedor Xtream os disponibiliza. O app não preenche seções com conteúdo inventado.
- Séries com seletor horizontal de temporada, lista vertical completa de episódios e foco/rolagem independentes para controle remoto. IDs incluem temporada para tolerar provedores que repetem o número interno dos episódios.
- Parser incremental de M3U: `#EXTINF`, `tvg-id`, `tvg-name`, `tvg-logo`, `group-title`, `#EXTGRP`, `url-tvg`, catch-up e URLs de stream.
- XMLTV/EPG por URL configurada ou descoberta na playlist: programa atual/próximo, guia, associação por `tvg-id` e fallback por nome normalizado do canal.
- Catch-up/replay para programas passados quando a lista declara um formato suportado; URLs Xtream timeshift e templates de catch-up declarados pela fonte são tratados localmente.
- Timeshift/DVR em streams ao vivo pesquisáveis: voltar 30 segundos ou saltar para o ao vivo, sem criar outro player. A janela disponível pertence ao provedor.
- Media3/ExoPlayer com HLS, DASH e MPEG-TS, controles nativos de TV, buffer moderado, áudio/legendas, fullscreen e reutilização de uma só instância por sessão. Cima/baixo reabre o HUD; esquerda/direita salta 15 segundos quando ele está oculto; OK alterna play/pause e exibe os controles; teclas físicas de mídia, rewind e fast-forward também são tratadas. Falhas HTTP acionam recuperação controlada entre perfis Chrome/VLC/web e, em canais Xtream, fallback HLS/MPEG-TS sem recriar o player.
- Metadados Xtream enriquecidos sob demanda para VOD: sinopse, ano, duração, gênero, nota, elenco, direção, pôster e backdrop, conforme disponibilidade no provedor.
- Ícone próprio com monograma `P` e animação de abertura PEDROFLIX, sem uso de logotipo ou ativo proprietário de terceiros.
- Favoritos, "Minha lista", histórico, retomada de filmes/episódios, último canal e preferências persistentes em Room/DataStore.
- Busca global com teclado da TV e acionamento de reconhecimento de voz quando o dispositivo fornece esse serviço.
- Credenciais Xtream cifradas em Android Keystore; URLs e senhas não são registradas pelo app.

## Limitações reais e deliberadas

- HTTP é permitido por solicitação, inclusive para playlist, XMLTV e Xtream. Ele não cifra senha, token ou mídia; prefira HTTPS sempre que a fonte oferecer.
- 4K, MPEG-TS, HDR, áudio, legendas e codecs dependem do stream e do decodificador de hardware da TV. O app não promete reproduzir codec, DRM ou formato que o dispositivo/provedor não suporte, nem faz transcodificação remota.
- Catch-up e timeshift só aparecem quando a fonte expõe metadados/janela de DVR válidos. O app não grava, contorna DRM ou cria replay para um canal que não o oferece.
- Os testes instrumentados de foco ficam separados da instalação normal porque a tarefa `connectedDebugAndroidTest` pode reinstalar/desinstalar o pacote debug e apagar dados locais. O APK release foi validado manualmente em uma TV real por ADB sem remover as fontes cadastradas.

## Abrir e compilar

1. Abra a pasta `android-tv` no Android Studio.
2. Selecione JDK 17 para o Gradle (AGP 8.5 não funciona com JDK 25).
3. Instale Android SDK Platform 35.
4. No Windows, execute:

```powershell
set JAVA_HOME=C:\Program Files\Java\jdk-17
gradlew.bat testDebugUnitTest
gradlew.bat assembleDebug
gradlew.bat assembleRelease
```

O APK recomendado para a TV é criado em `app/build/outputs/apk/release/app-release.apk`. Ele usa R8, remoção de recursos não utilizados e, nesta distribuição pessoal, a chave debug local para conseguir atualizar a instalação existente sem apagar listas e histórico. Essa assinatura não é destinada à publicação em loja. O APK de diagnóstico permanece em `app/build/outputs/apk/debug/app-debug.apk`.

## Configurar as fontes

1. Abra **Configurações** e selecione **Listas IPTV**.
2. Para M3U, informe URL HTTP/HTTPS ou escolha **Importar arquivo**; inclua uma URL XMLTV se a playlist não tiver `url-tvg`.
3. Para Xtream, informe URL base do servidor, usuário e senha. A conexão é validada antes de a fonte ser salva; canais, VOD e séries são sincronizados quando esses endpoints existem.
4. Use o interruptor de cada fonte para decidir quais listas participam da Home, busca e catálogos. Use **Editar** para alterar URL/XMLTV ou substituir as credenciais protegidas.

## Instalar e testar em uma TV

```powershell
adb connect IP_DA_TV
adb -s SERIAL_DA_TV install -r app\build\outputs\apk\release\app-release.apk
adb -s SERIAL_DA_TV shell am start -n br.com.pedroflix.tv/.MainActivity
```

Para o teste instrumentado de foco, conecte uma TV/emulador e execute:

```powershell
gradlew.bat connectedDebugAndroidTest
```

Aviso: a tarefa instrumentada pode desinstalar o pacote debug ao terminar e, com isso, apagar os dados locais. Use-a somente com fontes que possam ser cadastradas novamente. Quando o ADB listar a mesma TV por IP e mDNS, defina `ANDROID_SERIAL` ou passe `-s` para evitar `more than one device/emulator`.

## Validação realizada nesta estação

- `:app:compileDebugKotlin`, `:app:compileDebugUnitTestKotlin`, `:app:compileDebugAndroidTestKotlin` e `:app:assembleRelease`: concluídos.
- `:app:testDebugUnitTest`: 42 testes aprovados, zero falhas/erros/ignorados (M3U, XMLTV, Xtream válido/inválido, metadados VOD, IDs normalizados, episódios/temporadas, catch-up, busca, favoritos/histórico Room, fallback de reprodução, comandos do controle no player, categorias convencionais e classificação visual adaptativa).
- Quatro cenários instrumentados de foco compilados: abertura de Configurações, movimento horizontal da navbar, navbar → destaque e destaque → primeiro card. A suíte não é disparada automaticamente para não desinstalar o app e apagar as fontes locais ao final.
- Smoke test real em uma Philips Google TV TA7, Android 14, aproximadamente 1,9 GB de RAM: instalação `-r`, abertura a frio observada entre 0,86 s e 1,24 s, foco inicial na navbar e sequência `baixo → destaque → baixo → primeiro card` confirmados. O trilho ficou integralmente abaixo da navbar após a rolagem.
- Smoke test do player na mesma TV: após o timeout de 4,5 s ocultar os controles, `DPAD_DOWN` restaurou visualmente título, timeline, play/pause, saltos e o botão de áudio/legendas. A captura de teclas permanece ativa no nível da Activity durante a reprodução, mesmo se um filho removido do HUD perder o foco.
- Amostra isolada de 12 movimentos horizontais no APK release: 99 frames, 29/99 classificados como janky pelo `gfxinfo`, percentil 95 de 69 ms e 2 missed-vsync. É uma medição pontual desse aparelho, não uma garantia para outros hardwares.
- Sondagem autorizada da fonte de teste: autenticação Xtream válida; canal, filme e episódio responderam HTTP 200; filme/episódio aceitaram HTTP Range 206. Isso valida o transporte, não todos os itens do catálogo nem todos os codecs/decodificadores da TV.

Veja [MIGRATION_AUDIT.md](MIGRATION_AUDIT.md) para o inventário do fork original e as decisões de migração.
