# Roadmap do CampusReserva

> Planejamento incremental para um **MVP acadêmico de portfólio**. Uma etapa só estará concluída após verificação de seus critérios de aceite.  
> Referências: [requisitos](./requisitos.md), [RN-01 a RN-20](./regras-de-negocio.md) e [arquitetura](./arquitetura.md).

## Fase 0 — Fundação e planejamento (concluída)

- [x] Definir visão e posicionamento acadêmico do produto.
- [x] Criar documentação inicial do repositório.
- [x] Revisar e consolidar RN-01 a RN-20 como linha de base funcional do MVP.
- [x] Atualizar os requisitos funcionais e separar casos de borda não aprovados.
- [x] Alinhar a proposta de arquitetura e a sequência do roadmap às regras publicadas.
- [x] Selecionar a stack e verificar as ferramentas no Windows 11: Java 25, Maven 3.9.16, WSL 2, Docker/Compose, PostgreSQL 18.6, Git, Node.js/npm e VS Code.
- [x] Validar o PostgreSQL 18.6 em contêiner (healthcheck e consulta SQL por `psql`) e clonar o repositório na branch `main` com árvore de trabalho limpa.
- [x] Confirmar a presença de `arquitetura.md`, `regras-de-negocio.md`, `requisitos.md` e `roadmap.md` na cópia local.
- [x] Registrar escolhas técnicas iniciais: Java 25 LTS, Spring Boot 4.1.2, PostgreSQL 18.6, Maven 3.9.x com Wrapper e autenticação por sessão HTTP com proteção CSRF.
- [x] Documentar que o projeto ainda não possui backend ou frontend executável; testes de autenticação, integrações e concorrência ficam para as fases de implementação.

**Entrega da Fase 0:** baseline funcional aprovada, arquitetura conceitual e roadmap documentados, stack escolhida e ferramentas locais verificadas. **Não foram realizados build do Spring Boot, testes da aplicação ou integração Spring Boot ↔ PostgreSQL.** O Maven Wrapper, as dependências do projeto e a autenticação serão implementados na Fase 1.

## Fase 1 — Backend inicial, banco e acesso seguro (concluída)

- [x] Criar a aplicação Spring Boot com versões verificadas.
  - Backend inicializado com Java 25, Spring Boot 4.1.2 e Maven Wrapper 3.9.16.
  - Build e empacotamento executados com sucesso.
  - Teste de carregamento do contexto Spring aprovado (1 teste, 0 falhas).
  - Inicialização do servidor e comunicação HTTP verificadas localmente.
- [x] Preparar PostgreSQL local (preferencialmente com Docker Compose) e Flyway.
  - PostgreSQL 18.6 configurado no Docker Compose e conexão JDBC validada.
  - Flyway inicializado sem migrações de negócio; a primeira migração fica para o primeiro esquema real.
  - Três testes aprovados com PostgreSQL temporário via Testcontainers: carregamento do contexto, conexão JDBC e inicialização do Flyway (0 falhas, 0 erros).
- [x] Configurar validação de entradas e tratamento padronizado de erros.
  - Jakarta Bean Validation configurado e ProblemDetail nativo habilitado para erros Spring MVC.
  - Quatro testes MVC aprovados, com controller e DTO exclusivamente de teste.
  - Sete testes aprovados no total, incluindo os três testes PostgreSQL/Testcontainers (0 falhas, 0 erros).
  - As validações específicas dos futuros endpoints de negócio ainda serão implementadas.
- [x] Criar endpoint simples de saúde e instruções de execução.
  - Spring Boot Actuator expõe somente `/actuator/health`, sem detalhes ou componentes; descoberta e probes desabilitadas.
  - Resposta HTTP 200 com status `UP` e ausência de rotas administrativas verificadas com MockMvc e PostgreSQL temporário.
  - Nove testes aprovados (0 falhas, 0 erros); instruções de consulta documentadas no README do backend.
- [x] Implementar cadastro e autenticação mínimos com Spring Security por sessões HTTP, logout com invalidação e proteção CSRF.
- [x] Incremento 5A — Persistir usuários com Spring Data JPA e Flyway.
  - Módulo identidade com Usuario, Perfil e UsuarioRepository; id Long, e-mail normalizado e único, hash obrigatório de até 255 caracteres e um perfil por usuário.
  - V1 cria users com BIGINT IDENTITY e restrições de integridade; Hibernate valida o esquema, com open-in-view desabilitado.
  - Vinte e quatro testes aprovados, incluindo 15 casos de persistência e integridade em PostgreSQL 18.6 temporário e os nove testes anteriores.
  - Ao concluir o 5A, cadastro, login, geração de hashes, autorização e provisionamento de administrador permaneciam pendentes; a autenticação é tratada no 5B abaixo.
- [x] Incremento 5B — Autenticar usuários com Spring Security e sessão HTTP.
  - Login e logout pelos filtros nativos, sem redirecionamentos; consulta pelo e-mail normalizado e BCrypt com custo 12, identificador {bcrypt} e limite de 72 bytes UTF-8 sem truncamento.
  - Sessões de 30 minutos com proteção contra fixação; CSRF na sessão, endpoint sem cache e renovação após login/logout. Saúde pública, demais rotas protegidas, respostas 401/403.
  - Cookies HttpOnly e SameSite=Lax; perfil prod obriga Secure e deve ser usado com HTTPS em produção.
  - 37 testes aprovados (0 falhas, 0 erros, 0 ignorados): 24 anteriores preservados, nove cenários HTTP de autenticação com PostgreSQL 18.6 temporário, três testes do encoder e um do cookie de produção.
  - Persistência do SecurityContext, fixação, expiração, logout e rejeição de tokens antigos verificados com HTTP real e Spring Security 7.1.2 gerenciado pelo Boot.
  - Ao concluir o 5B, cadastro, provisionamento administrativo, alteração de perfis, autorizações de negócio e validação React/HTTPS implantado permaneciam pendentes; o cadastro é tratado no 5C abaixo.
- [x] Incremento 5C — Cadastrar estudantes publicamente.
  - POST /api/auth/register recebe JSON somente com email e password, exige CSRF e retorna 201 sem credenciais; não realiza login automático e atribui exclusivamente ESTUDANTE no backend.
  - DTO com Bean Validation: e-mail normalizado com trim e Locale.ROOT, válido e limitado a 254 caracteres; senha não normalizada, não branca, com mínimo de oito caracteres Unicode e máximo de 72 bytes UTF-8. Atributos extras são rejeitados com 400.
  - Service transacional reutiliza entidade, repositório e encoder BCrypt custo 12; a restrição UNIQUE existente garante a duplicidade, inclusive concorrente, traduzida em 409 com ProblemDetail. Sem nova migração ou dependência.
  - 63 testes aprovados (0 falhas, 0 erros, 0 ignorados): 37 anteriores e 26 novos, com HTTP real e PostgreSQL 18.6 temporário via Testcontainers. Verificados login após cadastro, hash, concorrência (201/409 e uma conta), CSRF, validação e ausência de senhas/hashes em respostas e logs capturados.
  - O provisionamento inicial é tratado no 5D e a alteração de perfis no 5E; autorizações de negócio e validação React/HTTPS implantado continuam pendentes.
- [x] Incremento 5D — Provisionar com segurança o primeiro administrador.
  - Comando explícito, sem servidor HTTP, com senha e confirmação lidas no console sem eco. A inicialização normal não cria contas.
  - Transação com lock consultivo PostgreSQL recusa administrador já existente e e-mail em uso, sem modificar contas. Sem novas dependências ou migrações.
  - 71 testes aprovados (63 anteriores e 8 novos), sem falhas, erros ou ignorados. PostgreSQL temporário confirmou concorrência, recusas e login posterior.
- [x] Incremento 5E — Gerenciar perfis com segurança.
  - `PATCH /api/admin/users/{id}/role` recebe JSON com `perfil` e exige autenticação, `ROLE_ADMINISTRADOR` e CSRF válido. Respostas: 204 para sucesso, 400 para entrada inválida, 401 sem autenticação com CSRF válido, 403 para acesso negado ou falha de CSRF e 404 para usuário-alvo inexistente.
  - Autorrebaixamento proibido; a autorização administrativa é revalidada no banco dentro da transação. O lock consultivo serializa as alterações concorrentes de perfil.
  - Sessões existentes não recebem novas autoridades automaticamente; sessão antiga com perfil administrativo revogado não pode alterar perfis.
  - Resultado local do 5E: 87 testes aprovados, incluindo 16 novos casos com PostgreSQL temporário via Testcontainers.
- [x] Verificar cookies e sessões no backend.
  - Testes por HTTP verificaram `HttpOnly` e `SameSite=Lax` em ambiente local, `Secure` no cabeçalho com perfil `prod`, proteção contra fixação, logout e expiração por inatividade. O teste do cabeçalho não valida TLS ou proxy; a expiração é exercitada com tempo reduzido em uma sessão de teste.
- [x] Estabelecer perfis `ESTUDANTE`, `PROFESSOR`, `ADMINISTRADOR`, proibir autoatribuição privilegiada e definir inicialização segura do primeiro administrador.
- [x] Testar autenticação, autorização básica, persistência e migrações.
  - Cobertura automatizada de login, rotas protegidas, CSRF, perfis e revogação; persistência e restrições de usuários, conexão JDBC, V1 aplicada e validada e ausência de migrações pendentes.
- [x] Incremento 1F — Validar a revisão final e encerrar a Fase 1.

**Aceite:** backend inicia localmente; banco e migrações funcionam; autenticação e rotas protegidas são testadas; credenciais não são versionadas.

**Encerramento da Fase 1 — 22/12/2026:** a suíte foi reexecutada localmente no 1F: 87 testes aprovados, 0 falhas, 0 erros e 0 testes ignorados, com `BUILD SUCCESS`. PostgreSQL 18.6 local saudável e Spring Boot inicializado com conexão ao PostgreSQL. `GET /actuator/health` retornou HTTP 200 (`UP`) e `GET /` sem autenticação retornou HTTP 401.

A integração React/API em navegador permanece na Fase 5; a validação HTTPS/proxy e o CI permanecem na Fase 6.

## Fase 2 — Recursos e disponibilidade básica

- [ ] Modelar laboratórios e equipamentos físicos individualizados.
- [ ] Implementar listagem, cadastro, atualização e desativação controlada de recursos.
- [ ] Implementar grade acadêmica de laboratórios e horários de equipamentos.
- [ ] Expor consulta inicial de disponibilidade com validação no servidor.
- [ ] Adicionar manutenção por tempo indeterminado com liberação administrativa.
- [ ] Testar cadastro, identificação única, horários e autorização administrativa.

**Aceite:** recursos são persistidos e consultados; equipamentos distintos permanecem independentes; manutenção bloqueia novas reservas; operações administrativas são protegidas.

**Antes do fluxo de desativação com reservas futuras:** resolver o caso de borda documentado nas RN.

## Fase 3 — Reservas e cancelamentos

- [ ] Criar reserva de laboratório com blocos de 45 ou 90 minutos e cota de professor.
- [ ] Criar reserva de equipamento com duração, início e antecedências aprovadas.
- [ ] Aplicar confirmação imediata, disponibilidade transacional e proteção contra conflitos.
- [ ] Aplicar cotas independentes e permitir equipamentos diferentes no mesmo horário.
- [ ] Implementar consulta de reservas próprias e cancelamento nas condições da RN-10.
- [ ] Testar limites temporais, horários, perfis, conflito e requisições concorrentes.

**Aceite:** reserva válida confirma; reserva inválida retorna erro compreensível; conflito e cota não são violados por concorrência; cancelamentos liberam horário corretamente.

## Fase 4 — Empréstimos físicos e exceções administrativas

- [ ] Implementar retirada e devolução registradas exclusivamente por administrador.
- [ ] Aplicar tolerância de 15 minutos, expiração por não retirada e bloqueio por atraso.
- [ ] Registrar impedimentos históricos na janela de retirada e encaminhamento a `EM_ANALISE`.
- [ ] Implementar encerramentos `NAO_ATENDIDA` e `ANALISE_INCONCLUSIVA`, com autoria e justificativa.
- [ ] Preservar distinção entre bloqueio de reserva, disponibilidade física e cota.
- [ ] Implementar retificações administrativas permitidas, com histórico antes/depois.
- [ ] Testar transições válidas/inválidas, concorrência, manutenção, expiração e retificações.

**Aceite:** movimentações alteram estados corretamente; não há falso não comparecimento diante de impedimento conhecido; usuários com empréstimos atrasados sofrem as restrições previstas; histórico é rastreável.

**Antes dos casos de borda:** decidir movimentações retrospectivas/fora do expediente, margem entre empréstimos consecutivos e cancelamentos administrativos após início.

## Fase 5 — Frontend e experiência de uso

- [ ] Inicializar React, TypeScript e Vite com versões verificadas.
- [ ] Implementar autenticação, listagem e disponibilidade.
- [ ] Implementar criação, consulta e cancelamento de reservas.
- [ ] Criar interface administrativa mínima para recursos, manutenção, retirada/devolução e análise.
- [ ] Tratar carregamento, sucesso, validação, conflito, acesso negado e estados de reserva.
- [ ] Validar os fluxos integrados mais importantes.
- [ ] Validar a integração React/API na mesma origem e, no navegador, o comportamento dos cookies, a renovação do CSRF e o tratamento de sessões expiradas.

**Aceite:** estudante, professor e administrador conseguem realizar seus fluxos autorizados no navegador; ações proibidas são negadas pelo backend.

## Fase 6 — Qualidade e entrega de portfólio

- [ ] Consolidar testes unitários, integração com PostgreSQL e cenários concorrentes.
- [ ] Configurar GitHub Actions para executar testes reais; não marcar CI como validada quando apenas compila sem testes.
- [ ] Revisar segurança, variáveis de ambiente, mensagens de erro e migrações.
- [ ] Gerar documentação OpenAPI e instruções reproduzíveis.
- [ ] Registrar exemplos de uso e capturas de tela **reais**.
- [ ] Avaliar deploy demonstrável, considerando custo e simplicidade.
- [ ] Validar a implantação HTTPS com proxy, incluindo terminação TLS, cabeçalhos encaminhados e cookie seguro.
- [ ] Revisar README e documentação final, distinguindo implementado de planejado.

**Aceite:** aplicação demonstrável, fluxos testados, documentação coerente com o código e configuração reproduzível.

## Método de execução

1. Trabalhar em **incrementos pequenos e verificáveis**, com objetivo e critério de aceite antes de escrever código.
2. Validar as versões e dependências antes de incluí-las no projeto.
3. Explicar e registrar consequências de mudanças relevantes em código, dependências ou configurações.
4. Não presumir execução ou sucesso de funcionalidades que ainda não foram testadas.
5. Não avançar automaticamente entre etapas sem alinhamento.
