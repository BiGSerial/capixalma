# ADR 0004 — Suporte modular a hardware sob demanda

Status: diretriz registrada pelo mantenedor; implementação futura, fora da Sprint 001.

O Capixalma manterá o aplicativo principal enxuto. Componentes opcionais de compatibilidade com câmeras USB/UVC, dispositivos ópticos, rastreadores oculares, switches e outros periféricos serão disponibilizados sob demanda pelo repositório oficial, preferencialmente por releases versionadas, sem incorporar todos os componentes ao APK principal.

## Definição de driver Capixalma
Driver significa interpretador de dispositivo em nível de aplicação, não driver de kernel. O Android fornece o transporte e permissões; o driver Capixalma interpreta protocolos, formatos, sinais e capacidades do periférico e os converte em contratos internos padronizados. O núcleo não depende de fabricante ou protocolo específico. Exemplos: câmera produz Frame; rastreador ocular produz amostras de olhar com timestamp e confiança; switch produz eventos de acionamento. A seleção, calibração e confirmação de ações permanecem nas camadas responsáveis do aplicativo; nenhum driver pode disparar fala diretamente.

Proposta de contratos futuros: DeviceDriver (identidade, capacidades, compatibilidade, ciclo de vida e diagnóstico), CameraProvider, GazeProvider e InputAdapter. Separar transporte, decodificação e interpretação; tratar desconexão, dados inválidos, backpressure e cancelamento. Preferir interpretadores declarativos quando suficientes; código executável opcional somente por mecanismo Android suportado e autenticado. Catálogo oficial de drivers por dispositivo/protocolo, com SDK de integração e testes de conformidade futuros.

Priorizar APIs nativas Android e drivers já presentes no sistema. Distinguir drivers de kernel, bibliotecas de espaço de usuário, adaptadores e firmware. Android comum não permite instalar arbitrariamente drivers de kernel; não exigir root, desbloqueio de bootloader ou desativação de proteções. Avaliar compatibilidade por modelo, VID/PID, ABI, API Android e versão do aplicativo. Quando código adicional for necessário, avaliar módulos compilados ou aplicativos auxiliares assinados e interfaces controladas; não presumir carregamento dinâmico de código permitido pela plataforma ou loja.

Cada componente deverá possuir manifesto de compatibilidade, versão, origem, licença, checksum SHA-256, assinatura verificável, instruções e procedimento de remoção/reversão. Redistribuir somente quando autorizado pela licença. Não incluir firmware proprietário sem autorização. Não executar binários arbitrários baixados do GitHub.

A instalação deverá ser explícita, opcional e limitada ao hardware necessário. Permitir obtenção por outro computador e transferência local para instalação offline, preservando ausência de INTERNET no núcleo. Comunicação essencial deve continuar funcionando sem componentes adicionais, sem rede e após falhas ou remoção do periférico. Nenhuma coleta de imagens por padrão.

A estratégia concreta de empacotamento, assinatura, catálogo e distribuição será definida em sprint futura após PoC no SM-P619 e revisão das restrições Android. Não implementar nesta sprint.
