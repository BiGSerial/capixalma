# ADR 0004 — Suporte modular a hardware sob demanda

Status: diretriz registrada pelo mantenedor; implementação futura, fora da Sprint 001.

O Capixalma manterá o aplicativo principal enxuto. Componentes opcionais de compatibilidade com câmeras USB/UVC, dispositivos ópticos, rastreadores oculares, switches e outros periféricos serão disponibilizados sob demanda pelo repositório oficial, preferencialmente por releases versionadas, sem incorporar todos os componentes ao APK principal.

Priorizar APIs nativas Android e drivers já presentes no sistema. Distinguir drivers de kernel, bibliotecas de espaço de usuário, adaptadores e firmware. Android comum não permite instalar arbitrariamente drivers de kernel; não exigir root, desbloqueio de bootloader ou desativação de proteções. Avaliar compatibilidade por modelo, VID/PID, ABI, API Android e versão do aplicativo. Quando código adicional for necessário, avaliar módulos compilados ou aplicativos auxiliares assinados e interfaces controladas; não presumir carregamento dinâmico de código permitido pela plataforma ou loja.

Cada componente deverá possuir manifesto de compatibilidade, versão, origem, licença, checksum SHA-256, assinatura verificável, instruções e procedimento de remoção/reversão. Redistribuir somente quando autorizado pela licença. Não incluir firmware proprietário sem autorização. Não executar binários arbitrários baixados do GitHub.

A instalação deverá ser explícita, opcional e limitada ao hardware necessário. Permitir obtenção por outro computador e transferência local para instalação offline, preservando ausência de INTERNET no núcleo. Comunicação essencial deve continuar funcionando sem componentes adicionais, sem rede e após falhas ou remoção do periférico. Nenhuma coleta de imagens por padrão.

A estratégia concreta de empacotamento, assinatura, catálogo e distribuição será definida em sprint futura após PoC no SM-P619 e revisão das restrições Android. Não implementar nesta sprint.
