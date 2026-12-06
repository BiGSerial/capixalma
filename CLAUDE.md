# Capixalma — instruções de desenvolvimento

Leia integralmente [AGENTS.md](AGENTS.md), README.md, MANIFESTO.md, PRIVACY.md, SECURITY.md, docs/architecture.md, docs/requirements.md, docs/roadmap.md, docs/development.md, todos os ADRs em docs/adr/ e o plano da sprint autorizada (docs/sprint-NNN-plan.md). AGENTS.md é obrigatório.

A Sprint 000 foi concluída (docs/sprint-000.md). As seções abaixo registram as instruções originais dela; o escopo atual é definido pelo plano da sprint autorizada pelo mantenedor.

## Primeira tarefa: Sprint 000
1. Inspecione git status, branch, LICENSE, .gitignore e ambiente. Não descarte alterações existentes.
2. Verifique versões estáveis compatíveis de JDK, Gradle, AGP, Kotlin e Compose em documentação oficial. Registre versões e fontes. Use wrapper e version catalog. Não invente versões.
3. Crie projeto Android nativo mínimo, namespace provisório br.com.capixalma, minSdk 31, interface pt-BR adaptável a tablet. Use DI manual inicialmente; não criar módulos vazios antecipadamente.
4. Implemente somente shell acessível e teste de inicialização; não simule comunicação funcional. Prepare domínio Kotlin puro e testes básicos conforme necessidade.
5. Configure lint, testes, build debug e CI com permissões mínimas. Não incluir segredos, gravações, modelos ou dados pessoais.
6. Documente execução Windows/WSL, Android Studio e ADB. Se SM-P619 conectado, colete getprop ro.product.model, ro.build.version.sdk, ro.product.cpu.abilist, ro.soc.model e memória via /proc/meminfo; não publique identificadores únicos. Caso indisponível, marque homologação física pendente.
7. Execute ./gradlew assembleDebug test lint (ou gradlew.bat). Relate resultados reais, falhas e limitações. Não avance à Sprint 001 sem aprovação.
8. Trabalhe na branch chore/architecture-foundation ou branch derivada autorizada. Não faça merge, push ou release sem autorização explícita. Não adicione Co-authored-by de IA nem altere identidade Git.

## Restrições
Samsung SM-P619 é referência primária. Comunicação essencial offline, sem login, anúncios, assinaturas ou API paga. Não solicitar INTERNET, câmera ou microfone na Sprint 000. IA e visão são futuras e opcionais. Nunca falar texto gerado sem confirmação. Preserve GPL v3 e audite licenças. Não confunda metas de desempenho com medições.

Ao terminar, apresente arquivos modificados, decisões, comandos, resultados e pendências para revisão do mantenedor.
