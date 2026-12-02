# Registro de alterações — Philips Google TV TA7

Este arquivo registra somente mudanças efetivamente aplicadas à TV. A auditoria e a
classificação completa dos 153 pacotes estão em `AUDIT-PHILIPS-TA7.md`.

## 2026-10-18 — instalação de teste da PedroTv 1.0

Autorização: usuário autorizou explicitamente a instalação em modo de teste.

### Alteração aplicada

- Instalado/atualizado o APK `PedroTv`, pacote `br.com.pedroflix.home`, versão 1.0.0.
- APK: `pedro-home-tv/out/pedrotv-home.apk`.
- SHA-256: `560244BB78ED40FA2CA50C07B91A0801D25D48722F4E0DA0DD4F8161E0946C33`.
- O launcher foi aberto por componente explícito apenas para validação.

### Alterações deliberadamente não aplicadas

- Google TV Home não foi desativado.
- PedroTv não foi definido como HOME padrão.
- Nenhum pacote foi desativado ou removido.
- Animações, protetor de tela, suspensão e demais configurações não foram alterados.
- Google Play, teclado, Bluetooth, HDMI, Google Assistant e roteamento global de teclas
  permaneceram habilitados.

### Validação executada

- HOME antes e depois: `com.google.android.apps.tv.launcherx/.home.HomeActivity`.
- Activity PedroTv abriu e permaneceu em foco.
- Fileira principal exibiu Netflix, PEDROFLIX, YouTube, Globoplay e Google Play Store.
- Biblioteca detectou apps adicionais instalados e expôs o próximo card parcialmente.
- Sete movimentos horizontais consecutivos mantiveram o item focado dentro da tela.
- D-pad para baixo partiu do primeiro favorito para o primeiro app da biblioteca, sem salto.
- Tecla padrão `KEYCODE_ASSIST` abriu o overlay do Assistente do Google.
- `com.google.android.katniss`, o global key overlay MediaTek, Netflix e YouTube continuam habilitados.
- Memória da PedroTv: 45.407 KB PSS; 124.276 KB RSS no snapshot de teste.
- Nenhum crash de `br.com.pedroflix.home` no buffer de crashes.
- Foram observados crashes recorrentes e anteriores de `com.bandplay.tv`; não foram causados
  pela PedroTv e nenhuma ação foi tomada sobre o BandPlay.

### Reversão desta etapa

Como PedroTv ainda não é o HOME padrão, a reversão isolada é:

```powershell
.\adb -s 192.168.15.112:5555 uninstall br.com.pedroflix.home
```

Essa reversão só deve ser executada após nova autorização do usuário.

## 2026-10-18 — otimização de movimento e tentativa de HOME coexistente

Autorização: usuário autorizou definir PedroTv como HOME mantendo Google TV Home habilitado.

### Otimizações instaladas

- Perfil adaptativo considera a RAM física, porque o firmware não declara `ro.config.low_ram`.
- TVs com até 3 GB usam escala de foco de 1,018x e transições de 64–80 ms.
- Removida sombra `translationZ` recalculada durante animações.
- Drawables das bordas normal/focada são reutilizados, evitando alocação a cada tecla.
- Animação concorrente é cancelada antes de iniciar a seguinte.
- Cards são armazenados em camadas de hardware estáveis; custo observado ficou em ~62–72 MB PSS.

Medição com o mesmo percurso de 22 teclas:

| Métrica | Antes | Depois |
|---|---:|---:|
| Mediana | 101 ms | 81 ms |
| p90 | 150 ms | 101 ms |
| p95 | 150 ms | 105 ms |
| p99 | 150 ms | 121 ms |
| Missed Vsync | 76 | 55 |
| Slow UI thread | 40 | 32 |

O driver MediaTek ainda classificou todos os frames como `Slow issue draw commands`; portanto,
não foi declarada fluidez de 60 fps. A melhora acima é real e mensurada, mas há um limite no
pipeline gráfico/firmware da televisão.

### Resultado da tentativa de HOME

- `cmd role add-role-holder` respondeu `Success` e o XML preferencial apontou para PedroTv.
- Mesmo assim, intents HOME e `KEYCODE_HOME` continuaram abrindo Google TV Home.
- Motivo confirmado: launcher Google privilegiado mantém prioridade 2; a prioridade solicitada
  por um app comum é limitada pelo Android a 0.
- Google TV Home permaneceu habilitado e nenhum pacote foi desativado.
- Para a PedroTv assumir efetivamente o HOME nesta TV, será necessário desativar reversivelmente
  `com.google.android.apps.tv.launcherx` após nova autorização.

### Estado final seguro desta etapa

- PedroTv 1.0.1 foi instalada/atualizada com sucesso.
- APK: `pedro-home-tv/out/pedrotv-home.apk`.
- SHA-256: `86701E93C52428BD629B450D56804E7B20816C6D9556774915AE24A38352DC94`.
- O papel HOME e a preferência explícita foram restaurados para
  `com.google.android.apps.tv.launcherx/.home.HomeActivity` depois do teste de coexistência.
- A consulta final de pacotes desativados retornou vazia.
- Google Play, teclado, Bluetooth, HDMI e Google Assistant não foram desativados nem alterados.

### Reversão preparada para uma futura troca de HOME

Se o usuário autorizar a desativação temporária do launcher Google, a reversão deverá ocorrer
nesta ordem: habilitar `com.google.android.apps.tv.launcherx`, restaurar seu papel HOME e sua
activity preferencial e somente então enviar `KEYCODE_HOME`.

## 2026-10-18 — tentativa autorizada de ativação da PedroTv como HOME

Autorização: usuário autorizou explicitamente desativar temporariamente somente
`com.google.android.apps.tv.launcherx`.

### Alterações aplicadas

- Papel HOME atribuído a `br.com.pedroflix.home` com resposta `Success`.
- Somente `com.google.android.apps.tv.launcherx` foi desativado para o usuário 0 por
  `pm disable-user`; o pacote não foi desinstalado e seus dados foram preservados.
- Play Store, teclado, Bluetooth, HDMI/TV Input e Google Assistant permaneceram habilitados.

### Resultado observado e estado pendente

- O firmware promoveu `com.google.android.tungsten.setupwraith/.RecoveryActivity`, com
  prioridade 1, em vez da PedroTv, embora PedroTv constasse como titular do papel HOME.
- Nenhum segundo pacote foi desativado, pois a autorização abrangia exclusivamente o launcher
  Google e a auditoria classifica SetupWraith como componente a preservar.
- Durante a reaplicação da preferência, o ADB TCP em `192.168.15.112:5555` ficou offline e as
  portas anteriormente conhecidas passaram a recusar conexão.
- Estado conhecido no momento da perda do canal: Google TV Home desativado para o usuário 0;
  PedroTv titular do papel HOME; SetupWraith exibido como HOME de recuperação.
- É necessário reativar a depuração sem fio na TV e informar a nova porta para validar ou
  executar a reversão segura. O script `pedro-home-tv/undo.sh` restaura o Google TV Home sem
  desinstalar a PedroTv.

### Reversão concluída

- A depuração sem fio foi recuperada em `192.168.15.112:39459`.
- `com.google.android.apps.tv.launcherx` foi reativado para o usuário 0.
- O papel HOME e a activity preferencial foram restaurados para
  `com.google.android.apps.tv.launcherx/.home.HomeActivity`.
- A tecla HOME abriu o Google TV Home e a activity ficou em foco.
- A consulta final de pacotes desativados retornou vazia; PedroTv permaneceu instalada.
- Diagnóstico somente leitura confirmou a ordem de prioridade do firmware: Google TV Home 2,
  `SetupWraith/.RecoveryActivity` 1, PedroTv 0 e FallbackHome -1000.

## 2026-10-18 — teste autorizado da RecoveryActivity com rollback

Autorização: usuário autorizou desativar temporariamente o Google TV Home e somente
`com.google.android.tungsten.setupwraith/.RecoveryActivity`, com rollback imediato.

### Proteção aplicada antes do teste

- Um watchdog isolado foi iniciado na própria TV para restaurar o Google TV Home após 120
  segundos mesmo se a conexão ADB caísse.
- A sobrevivência do mecanismo ao encerramento da sessão ADB foi validada antes do teste real.

### Resultado

- O Android recusou a alteração isolada da `RecoveryActivity` com `SecurityException`:
  o usuário shell não pode mudar o estado desse componente protegido do sistema.
- Como a activity continuou ativa, o resolvedor HOME permaneceu apontando para SetupWraith.
- O teste foi interrompido e não houve tentativa de desativar o pacote SetupWraith inteiro,
  pois isso não fazia parte da autorização.

### Rollback e estado final

- Google TV Home foi imediatamente reativado e restaurado como papel/activity HOME.
- A tecla HOME abriu `com.google.android.apps.tv.launcherx/.home.HomeActivity`, confirmada em foco.
- Nenhum pacote ficou desativado e a PedroTv continua instalada.
- O watchdog e seu arquivo temporário foram removidos após a reversão.
- Sem root/privilégio de sistema, a alternativa restante é desativar reversivelmente o pacote
  `com.google.android.tungsten.setupwraith` inteiro durante o uso da PedroTv, o que exige uma
  autorização nova e específica.

## 2026-10-18 — teste autorizado com o pacote SetupWraith

Autorização: usuário autorizou desativar temporariamente
`com.google.android.apps.tv.launcherx` e `com.google.android.tungsten.setupwraith`, com watchdog
e rollback imediato.

### Execução e interrupção

- O watchdog de 180 segundos foi armado na própria TV antes da mudança.
- PedroTv recebeu o papel HOME.
- SetupWraith e Google TV Home responderam `new state: disabled-user`.
- Imediatamente depois, o transporte ADB ficou `offline` antes que
  `cmd package set-home-activity` pudesse ser concluído ou o resolvedor pudesse ser consultado.
- O processo watchdog não restabeleceu a conectividade no prazo, indicando que o firmware
  encerra também a sessão/processos shell quando o SetupWraith é desativado.
- Estado remoto conhecido: os dois pacotes autorizados foram desativados; não houve alteração
  em qualquer terceiro pacote. É necessária nova conexão de depuração sem fio para consultar o
  HOME efetivo e executar a restauração caso a PedroTv não esteja visível.

### Validação final após recuperação do ADB

- O usuário confirmou visualmente que a PedroTv apareceu e conseguiu abrir Ajustes pelo card
  do próprio launcher.
- A depuração foi recuperada e autorizada novamente em `192.168.15.112:5555`.
- O resolvedor HOME apontou para `br.com.pedroflix.home/.MainActivity`, prioridade 0.
- O titular do papel HOME é `br.com.pedroflix.home`.
- Duas pressões consecutivas da tecla HOME mantiveram a PedroTv em foco.
- Exatamente os dois pacotes autorizados permanecem desativados para o usuário 0:
  `com.google.android.apps.tv.launcherx` e `com.google.android.tungsten.setupwraith`.
- Play Store abriu com sucesso e a tecla HOME retornou à PedroTv.
- A tecla Assistant abriu o overlay de voz e retornou à PedroTv.
- A árvore de UI confirmou cards para Play Store, PEDROFLIX, Netflix, YouTube, Globoplay e HDMI.
- Teclado, Bluetooth, HDMI/TV Input, Google Assistant e Play Store continuam habilitados.
- Nenhum crash da PedroTv foi encontrado e os arquivos temporários do teste foram removidos.
- Persistência após reinicialização ainda não foi testada; reiniciar exige autorização separada.

## 2026-10-18 — reboot, memória e PedroTv 1.0.3

Autorização: usuário autorizou reiniciar para validar persistência e medir memória.

### Persistência e boot

- O usuário confirmou que a PedroTv apareceu automaticamente após as telas Philips e Google TV,
  sem abertura manual.
- O sistema registrou fim da animação de boot em 38.028 ms; a activity PedroTv levou cerca de
  5 segundos para o primeiro desenho no build anterior.
- A 1.0.3 passou a exibir o window background e o shell visual antes de descobrir apps e processar
  banners, removendo a tela preta atribuível ao launcher. A duração do firmware (Philips/Google)
  não é controlada pelo aplicativo.
- Após boot limpo: 753.736 KB de RAM disponível, contra 663.276 KB antes do reboot.
- Após boot limpo: PedroTv 53.726 KB PSS e 132.116 KB RSS, contra 90.324 KB PSS e
  175.672 KB RSS no snapshot anterior.

### Botão Ajustes e painel PedroTv

- Diagnóstico confirmou que a Philips envia `KEYCODE_SETTINGS` por broadcast explícito ao
  receiver privilegiado `com.mediatek.tv.service/...GlobalKeyReceiver`; por isso uma Activity
  comum não recebe a tecla quando o Google Home está desativado.
- A PedroTv 1.0.3 adiciona painel rápido lateral com Rede/Wi‑Fi, Bluetooth/controles,
  Aplicativos, Imagem e Configurações completas.
- Painel validado por intent interna: textos presentes, foco inicial, navegação D-pad e Voltar.
- Foi incluído um serviço opcional de Acessibilidade que solicita apenas filtragem de teclas,
  não recupera conteúdo de janelas e ignora todos os eventos de UI.
- O serviço permanece desabilitado no sistema até autorização específica do usuário.
- APK: `pedro-home-tv/out/pedrotv-home.apk`.
- SHA-256: `0C0377C698100B4659444E3FA9593327FB9551C568BE105352FB7185AA88121A`.
