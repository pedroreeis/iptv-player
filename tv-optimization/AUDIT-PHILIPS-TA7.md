# Auditoria de otimização — Philips Google TV TA7

Data: 2026-10-18  
Dispositivo ADB: `adb-AF1A2423056882-vxbU86._adb-tls-connect._tcp`  
Modelo: Philips Google TV TA7 (`PH3M_AL_T32`)  
Fabricante de plataforma: TPV / MediaTek  
Sistema: Android/Google TV 14, API 34  
Build: `Philips/PH3M_LT_T32/PH3M_AL_T32:14/UTT1.250308.001/101000072000:user/release-keys`

## Estado original (antes de qualquer alteração)

- RAM física: 1.907.488 KB (~1,82 GiB).
- RAM disponível (`MemAvailable`): 690.744 KB no primeiro snapshot.
- RAM livre calculada pelo Android (`dumpsys meminfo`): 584.364 KB.
- RAM usada: 1.600.646 KB; ZRAM: 716.796 KB total, 329.336 KB lógicos em uso.
- GPU/DMA-BUF: ~179/209 MB; uma parcela importante da RAM é reservada ao vídeo.
- Armazenamento de dados: 8,0 GB, 4,0 GB usados, 3,8 GB disponíveis.
- Launcher atual: Google TV Home, `com.google.android.apps.tv.launcherx/.home.HomeActivity`.
- Teclado: Gboard/Google TV, `com.google.android.inputmethod.latin`.
- Bluetooth: `com.android.bluetooth` mais overlay do fabricante.
- HDMI: 3 entradas, fornecidas por `com.mediatek.tvinput`; pacote protegido.
- Animações: 1,0x nas três escalas.
- Protetor de tela: ligado, componente Google Ambient Mode (`dreamx`).
- Suspensão de tela: 604.800.000 ms (7 dias), não 5 minutos.
- Pacotes desativados: nenhum.
- Carga observada: Google TV Home chegou a 36% de CPU no intervalo; load average acima de 50 durante o snapshot.

Processos mais relevantes por RSS: Google TV Home ~255 MB + core services ~127 MB; Ambient/Smart Home ~199 MB; Google Assistant/Search ~190 MB; Play Store ~241 MB em dois processos; Netflix ~170 MB. RSS contém páginas compartilhadas e não pode ser somado como consumo exclusivo.

## Regra de segurança

Nenhum pacote desta lista foi desativado ou removido. Pacotes críticos, teclado, Google Play, Bluetooth, HDMI/TV Input, DRM, áudio, rede, atualização e System UI não serão tocados. Toda desativação futura deve usar `pm disable-user --user 0`; a reversão será `pm enable <pacote>`.

## Apps que o usuário declarou usar — manter

- `br.com.pedroflix.tv` — PEDROFLIX.
- `com.netflix.ninja` — Netflix para Android TV.
- `com.google.android.youtube.tv` — YouTube para TV.
- `com.globo.globotv` — Globoplay.

## Apps de usuário/opcionais — somente desativar se o usuário confirmar que não usa

- `br.com.sbt.mais` — +SBT.
- `com.amazon.amazonvideo.livingroom` — Prime Video.
- `com.bandplay.tv` — BandPlay.
- `com.disney.disneyplus` — Disney+.
- `com.google.android.play.games` — Google Play Games para TV.
- `com.google.android.videos` — Google TV/Play Filmes; também registra entradas de prévia no TV Input.
- `com.google.android.youtube.tvmusic` — YouTube Music.
- `com.mercadolibre.android.mplay_tv` — Mercado Play.
- `com.nathnetwork.xciptv` — XCIPTV.
- `com.spotify.tv.android` — Spotify.
- `com.tcl.browser` — navegador TCL instalado como app de usuário.

## Candidatos conservadores de baixo risco

- `br.com.pedroflix.tv.test` — APK de testes instrumentados do PEDROFLIX; não é o aplicativo principal.
- `fusion.android.tv.demo` — modo de demonstração de loja da Philips.
- `com.google.android.feedback` — envio de feedback/relatórios do Google.
- `com.android.tv.feedbackconsent` — tela de consentimento de feedback da TV.
- `com.android.printspooler` — impressão; normalmente sem utilidade numa TV.
- `com.android.dreams.basic` — protetor de tela básico, redundante quando o protetor é desativado.
- `com.android.wallpaperbackup` — backup de wallpaper, dispensável para um launcher estático.
- `com.google.android.syncadapters.calendar` — sincronizador de calendário, se calendário não for usado.
- `com.mstar.android.tv.disclaimercustomization` — personalização de aviso legal inicial da Philips.
- `com.android.tv.tou` — interface de termos de uso já concluídos.

## Candidatos condicionais — ganho possível, mas exigem lote separado e teste

- `com.google.android.apps.tv.launcherx` — Google TV Home; só desativar depois que PEDRO Home estiver instalado, definido como HOME e validado.
- `com.mediatek.android.leanbacklauncher.partnercustomizer` — customização OEM do Google TV Home; só junto da troca do launcher.
- `com.google.android.apps.tv.dreamx` — Ambient Mode/Smart Home; alto uso observado, mas sua remoção elimina painel/ambiente Google.
- `com.google.android.katniss` — Google Assistant e busca por voz; desativar remove recursos de voz.
- `com.google.android.apps.mediashell` — integração de mídia/Cast; manter inicialmente para não perder transmissão e controles.
- `com.android.adservices.api` — Privacy Sandbox/serviços de anúncios do Android; sistema modular, baixo ganho imediato.
- `com.android.ondevicepersonalization.services` — personalização no dispositivo; alteração de privacidade com dependências de sistema.
- `com.android.federatedcompute.services` — computação federada; dependência de personalização do sistema.
- `com.android.sdksandbox` — sandbox de SDKs; componente modular do Android.
- `com.android.healthconnect.controller` — interface Health Connect, incomum em TV.
- `com.android.health.connect.backuprestore` — backup do Health Connect.
- `com.android.cameraextensions` — extensões de câmera, provavelmente ocioso nesta TV.
- `com.android.dynsystem` — instalação de sistema dinâmico; ferramenta técnica, sem ganho relevante em repouso.
- `com.android.htmlviewer` — visualizador HTML do sistema; pode ser chamado por termos/ajuda.
- `com.mediatek.tv.factory` — serviço de fábrica persistente; não tocar no primeiro ciclo, pois pode participar de calibração/controle OEM.
- `mediatek.factorymenu.ui` — menu de fábrica MediaTek; alto risco operacional, manter inicialmente.
- `org.droidtv.candeebug` — diagnóstico CAN/Philips em execução; ganho possível, dependência OEM ainda não comprovada.
- `org.droidtv.consentcmpapp` — consentimento de privacidade/publicidade Philips; baixo ganho, validar após troca do launcher.
- `org.droidtv.eum` — manual eletrônico da Philips; opcional.
- `org.droidtv.gel` — componente Philips GEL; função interna não suficientemente documentada, manter.
- `org.droidtv.icp` — componente de portal/integração Philips; manter até teste controlado.
- `com.mediatek.opapp` — aplicação de operador MediaTek; dependência regional incerta, manter.

## Componentes essenciais/protegidos — manter

- `android` — framework central do Android.
- `android.auto_generated_rro_product__` — recursos/overlay da imagem de produto.
- `android.auto_generated_rro_vendor__` — recursos/overlay do fabricante.
- `android.autoinstalls.config.tpv.device` — configuração de apps iniciais da TPV; inerte após setup, sem benefício em mexer.
- `com.android.backupconfirm` — confirmação segura de backup/restauração.
- `com.android.bluetooth` — Bluetooth, controles e acessórios; protegido.
- `com.android.bluetooth.rro` — recursos Bluetooth do fabricante; protegido.
- `com.android.captiveportallogin` — login em redes Wi-Fi com portal.
- `com.android.certinstaller` — instalação de certificados.
- `com.android.companiondevicemanager` — pareamento de dispositivos/controles.
- `com.android.connectivity.resources` — recursos da pilha de rede.
- `com.android.cts.ctsshim` — compatibilidade certificada do Android.
- `com.android.cts.priv.ctsshim` — compatibilidade privilegiada do Android.
- `com.android.devicelockcontroller` — componente de segurança/bloqueio do sistema.
- `com.android.externalstorage` — acesso a USB/armazenamento externo.
- `com.android.hotspot2.osulogin` — autenticação Wi-Fi Passpoint.
- `com.android.inputdevices` — teclas, controle remoto e dispositivos de entrada.
- `com.android.intentresolver` — seletor de apps/intenções.
- `com.android.keychain` — certificados e chaves.
- `com.android.localtransport` — transporte local de backup.
- `com.android.location.fused` — localização agregada, usada por serviços Google/rede.
- `com.android.managedprovisioning` — provisionamento/recuperação do dispositivo.
- `com.android.nearby.halfsheet` — interface de proximidade e pareamento.
- `com.android.networkstack` — pilha de rede principal.
- `com.android.networkstack.tethering` — módulo de conectividade/tethering.
- `com.android.networkstack.tethering.inprocess.rro` — overlay de tethering.
- `com.android.networkstack.tethering.rro` — overlay de tethering do fabricante.
- `com.android.pacprocessor` — proxy automático de rede.
- `com.android.providers.calendar` — banco de calendário do sistema; manter inicialmente.
- `com.android.providers.contacts` — banco de contas/contatos usado por componentes Google.
- `com.android.providers.downloads` — gerenciador de downloads e atualizações.
- `com.android.providers.media` — provedor legado de mídia.
- `com.android.providers.media.module` — biblioteca/provedor moderno de mídia.
- `com.android.providers.settings` — banco de configurações do Android.
- `com.android.providers.settings.auto_generated_rro_product__` — overlay de configurações de produto.
- `com.android.providers.settings.auto_generated_rro_vendor__` — overlay de configurações do fabricante.
- `com.android.providers.tv` — banco de canais e entradas da TV.
- `com.android.providers.userdictionary` — dicionário do teclado.
- `com.android.proxyhandler` — suporte a proxy de rede.
- `com.android.rkpdapp` — provisionamento remoto de chaves/atestado.
- `com.android.se` — elemento seguro do Android.
- `com.android.settings.intelligence` — pesquisa e inteligência de Configurações.
- `com.android.sharedstoragebackup` — backup de armazenamento compartilhado.
- `com.android.shell` — shell de manutenção/ADB.
- `com.android.statementservice` — verificação de links e associações de apps.
- `com.android.systemui` — interface de sistema, volume e diálogos; protegido.
- `com.android.tv.frameworkpackagestubs` — integração do framework de TV.
- `com.android.tv.mdnsoffloadmanager` — descoberta mDNS/Cast em baixo consumo.
- `com.android.tv.ota` — atualização de firmware; protegido.
- `com.android.tv.overlay.framework` — recursos do framework de TV.
- `com.android.tv.overlay.lowram` — perfil oficial para pouca RAM.
- `com.android.tv.overlay.networkstack` — recursos de rede para TV.
- `com.android.tv.overlay.settingsprovider` — recursos das configurações.
- `com.android.tv.overlay.wifi.resources` — recursos Wi-Fi para TV.
- `com.android.tv.settings` — Configurações e Fallback Home; protegido.
- `com.android.tv.settings.gms.resoverlay` — integração Google nas Configurações.
- `com.android.tv.settings.google.resoverlay` — recursos Google das Configurações.
- `com.android.tv.settings.mediatek.resoverlay` — recursos MediaTek das Configurações.
- `com.android.tv.settings.mediatek.tv.resoverlay` — opções específicas da TV MediaTek.
- `com.android.tv.settings.vendor.resoverlay` — recursos de Configurações do fabricante.
- `com.android.uwb.resources` — recursos modulares de UWB; manter como parte do sistema.
- `com.android.vending` — Google Play Store; protegido por requisito.
- `com.android.virtualmachine.res` — recursos do módulo de virtualização.
- `com.android.vpndialogs` — diálogos de VPN.
- `com.android.wifi.dialog` — diálogos de Wi-Fi.
- `com.android.wifi.resources` — recursos Wi-Fi do Android.
- `com.android.wifi.resources.rro` — recursos Wi-Fi do fabricante.
- `com.dolby.android.audio.service` — Dolby/áudio; protegido.
- `com.easy.oad` — atualização OTA do controle remoto Bluetooth; protegido.
- `com.google.android.ext.services` — serviços Android modulares.
- `com.google.android.ext.shared` — biblioteca compartilhada do sistema.
- `com.google.android.gms` — Google Play Services; protegido.
- `com.google.android.gsf` — Google Services Framework; protegido.
- `com.google.android.inputmethod.latin` — teclado Gboard; protegido.
- `com.google.android.marvin.talkback` — acessibilidade/TalkBack; manter.
- `com.google.android.modulemetadata` — metadados de módulos do sistema.
- `com.google.android.onetimeinitializer` — inicialização de conta/Google TV; manter para recuperação.
- `com.google.android.overlay.googlewebview` — seleção/configuração do WebView.
- `com.google.android.overlay.gtvsconfigx` — configuração certificada do Google TV.
- `com.google.android.overlay.gtvssettingsprovider` — configuração Google do Settings Provider.
- `com.google.android.overlay.modules.ext.services` — overlay de serviços modulares.
- `com.google.android.overlay.modules.modulemetadata.forframework` — overlay de metadados.
- `com.google.android.overlay.modules.permissioncontroller` — overlay do controlador de permissões.
- `com.google.android.overlay.modules.permissioncontroller.forframework` — integração de permissões no framework.
- `com.google.android.packageinstaller` — instalador de APKs.
- `com.google.android.partnersetup` — provisionamento de parceiros Google/Philips.
- `com.google.android.permissioncontroller` — permissões e privacidade; protegido.
- `com.google.android.safetycenter.resources` — recursos da central de segurança.
- `com.google.android.tts` — voz/TTS e entrada por voz; manter.
- `com.google.android.tungsten.setupwraith` — setup e HOME de recuperação; manter.
- `com.google.android.tv.assistant` — serviço/LED do assistente integrado; manter até decisão sobre voz.
- `com.google.android.tv.remote.service` — controle remoto pelo celular; protegido.
- `com.google.android.tv.settings.energymodes.resoverlay` — modos de energia da TV.
- `com.google.android.webview` — WebView do sistema; necessário a vários apps.
- `com.mediatek.android.tv.globalkeyoverlay` — teclas especiais do controle remoto.
- `com.mediatek.android.tv.mdns.offload.overlay` — descoberta de rede em baixo consumo.
- `com.mediatek.autopair` — pareamento automático do controle Bluetooth; protegido.
- `com.mediatek.tv.overlay.setupwraith` — integração do setup Google com a plataforma.
- `com.mediatek.tv.service` — serviço central da televisão MediaTek; protegido.
- `com.mediatek.tvinput` — HDMI, tuner e entradas; protegido.
- `com.mediatek.wwtv.mediaplayer` — player local/USB Philips; manter inicialmente.
- `com.mediatek.wwtv.setupwizard` — configuração de TV/tuner; manter para recuperação.
- `com.mediatek.wwtv.tvcenter` — TV ao vivo e troca de entradas; protegido.
- `org.droidtv` — serviço central Philips; protegido.
- `org.droidtv.ambisvc` — Ambilight/serviço de ambiente Philips; protegido.
- `org.droidtv.ui.strings` — textos/recursos da interface Philips.

## Alterações propostas (ainda não executadas)

1. Criar PedroTv como fork auditado e original do `tv-detox`, em Java nativo e sem dependências, com visual inspirado em tvOS/macOS sem copiar marca ou ativos Apple.
2. Instalar o APK sem trocar o HOME; testar Netflix, PEDROFLIX, YouTube, Globoplay, Play Store, Configurações, Assistente e três HDMIs.
3. Definir PedroTv como HOME; validar controle remoto, teclas dedicadas e recuperação.
4. Só então desativar `com.google.android.apps.tv.launcherx` e seu partner customizer.
5. Aplicar o lote conservador aprovado.
6. Em lotes separados, decidir Ambient Mode, Assistant/voz, apps opcionais e diagnósticos OEM.
7. Alterar animações para 0, protetor para 0 e timeout para 300.000 ms.
8. Reiniciar, repetir snapshots de memória/CPU e executar smoke test.

## Reversão prevista

- Reativar pacote: `adb shell pm enable <pacote>`.
- Restaurar animações: `settings put global window_animation_scale 1.0`, `transition_animation_scale 1.0`, `animator_duration_scale 1.0`.
- Restaurar protetor: `settings put secure screensaver_enabled 1`, `screensaver_activate_on_sleep 1`, `screensaver_activate_on_dock 1`, componente `com.google.android.apps.tv.dreamx/.service.Backdrop`.
- Restaurar timeout: `settings put system screen_off_timeout 604800000`.
- Restaurar launcher: reativar Google TV Home, defini-lo como HOME e somente depois remover PedroTv.

O arquivo final de mudanças deverá registrar, para cada pacote, data, comando aplicado, resultado, teste funcional e comando de reversão.
