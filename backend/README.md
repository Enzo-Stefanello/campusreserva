# Backend — CampusReserva

Backend do CampusReserva, aplicação para gerenciamento de reservas de laboratórios universitários e equipamentos físicos individualizados.

## Tecnologias

- Java 25 LTS
- Spring Boot 4.1.2
- Spring MVC, Bean Validation, Spring Data JPA, Spring Security e Actuator
- PostgreSQL 18.6, JDBC e Flyway
- Apache Maven 3.9.16, utilizando Maven Wrapper
- JUnit, Mockito, MockMvc e Testcontainers

## Pré-requisitos

- JDK 25 instalado e configurado.
- Acesso à internet para baixar dependências na primeira execução.
- Docker Desktop com Docker Compose e suporte a contêineres Linux.

O Maven não precisa estar instalado globalmente, pois o projeto inclui o Maven Wrapper.

## Execução local

Na raiz do repositório, copie [`.env.example`](../.env.example) para `.env` (somente se ainda não existir) e preencha a senha localmente. Esse arquivo contém somente as variáveis `POSTGRES_*`, utilizadas pelo Compose.

```powershell
docker compose config --quiet
docker compose up -d --wait postgres
```

O Spring Boot não carrega `.env` automaticamente. Para iniciar a aplicação com `spring-boot:run`, defina `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` somente no ambiente do terminal que iniciará o processo Java. Use o mesmo banco, usuário e senha configurados nas variáveis `POSTGRES_*`; ajuste a porta da URL JDBC caso altere `POSTGRES_PORT`. No PowerShell, a senha pode ser informada sem gravá-la no histórico:

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://127.0.0.1:5432/campusreserva'
$env:SPRING_DATASOURCE_USERNAME = 'campusreserva'
$env:SPRING_DATASOURCE_PASSWORD = Read-Host 'Senha local do PostgreSQL' -MaskInput
cd backend
```

`-MaskInput` requer PowerShell 7. Em outros terminais, configure a variável de senha pelo ambiente de execução da IDE, sem versioná-la.

O banco é publicado somente em `127.0.0.1` e persiste em volume nomeado próprio do projeto. Verifique conflitos de porta com bancos existentes. Alterar as variáveis `POSTGRES_*` não altera usuários ou senhas de um volume já inicializado.

Os comandos abaixo devem ser executados no diretório `backend/`.

**Verificar o ambiente Maven e Java:**

`.\mvnw.cmd -v`

**Compilar, executar os testes e empacotar:**

`.\mvnw.cmd clean verify`

**Iniciar a aplicação:**

`.\mvnw.cmd spring-boot:run`

Após a inicialização, o servidor HTTP estará disponível em `http://localhost:8080`, utilizando a configuração padrão.

Para encerrar a aplicação, pressione `Ctrl + C` no terminal.

## Saúde da aplicação

Com a aplicação e o banco disponíveis, consulte `Invoke-RestMethod http://localhost:8080/actuator/health`. O Spring Boot Actuator retorna HTTP 200 e `{"status":"UP"}` quando saudável, incluindo a verificação da conexão com o banco. Apenas o endpoint HTTP `health` é exposto, sem detalhes ou componentes; a descoberta `/actuator` e as probes liveness/readiness estão desabilitadas. Nenhum controller próprio é necessário.

Os testes com MockMvc no contexto completo verificam o status HTTP 200, a resposta limitada a `status: UP` e a ausência de rotas administrativas e de descoberta. Esses testes continuam integrados à suíte com PostgreSQL temporário e aos quatro testes MVC isolados.

## Testes

Resultado local do 5E: `.\mvnw.cmd clean verify` aprovou **87 testes** (71 anteriores e 16 novos), sem falhas, erros ou ignorados. Os testes de integração usam PostgreSQL temporário via Testcontainers. A suíte foi novamente executada no encerramento do 1F, com os mesmos 87 testes aprovados.

Validação do incremento 5C: `.\mvnw.cmd clean verify` aprovado com Docker ativo — **63 testes, 0 falhas, 0 erros e 0 ignorados**: os 37 anteriores e 26 novos cenários de cadastro. Integrações usam somente PostgreSQL temporário via Testcontainers, sem acesso ao banco de desenvolvimento.

Validação do incremento 5B: `.\mvnw.cmd clean verify` aprovado com Docker ativo — **37 testes, 0 falhas, 0 erros e 0 ignorados**, preservando os 24 anteriores. Nenhum teste acessa o banco de desenvolvimento.

`SessionAuthenticationTests` usa HTTP real em porta aleatória e PostgreSQL temporário para testar login válido/inválido, normalização do e-mail, persistência do SecurityContext entre requisições, troca do identificador da sessão, logout, renovação de CSRF, respostas 401/403 e expiração. Somente a sessão do teste de expiração recebe timeout de um segundo; a configuração da aplicação é verificada como 1800 segundos. Os usuários e senhas são gerados aleatoriamente e removidos após cada teste. Os endpoints de apoio existem exclusivamente no código de teste.

`Utf8BCryptPasswordEncoderTests` verifica identificador, custo, salt e limite UTF-8 sem truncamento. `ProductionSessionCookieTests` verifica o cabeçalho real do cookie com o perfil `prod`; não substitui a validação de uma implantação HTTPS com proxy. Os testes MVC existentes continuam com a configuração de segurança ativa, usuário simulado e CSRF válido, sem carregar banco ou contêineres.

`ValidationProblemDetailTests` usa `@WebMvcTest` e MockMvc para verificar corpo válido, campo obrigatório inválido, JSON malformado e método HTTP não permitido. Controller e DTO existem somente nos testes. Os erros verificam `application/problem+json` e os campos RFC 9457, usando o tratamento nativo habilitado por `spring.mvc.problemdetails.enabled=true`, sem advice próprio. Essa camada verifica a ausência de DataSource, Flyway e contêineres no contexto e não exige Docker. Para executá-la isoladamente: `.\mvnw.cmd -Dtest=ValidationProblemDetailTests test`.

Os testes com `@SpringBootTest` preservam `contextLoads` e verificam a conexão JDBC com `SELECT 1`, V1 aplicada, nenhuma migração pendente e validação do Flyway. `UsuarioRepositoryTests` verifica persistência e consulta após limpar o contexto JPA, normalização e unicidade do e-mail, os três perfis, campos obrigatórios e armazenamento inalterado do hash até 255 caracteres. Restrições também são exercitadas diretamente via JDBC; os dados de teste são revertidos por transação.

Para executar, mantenha o Docker Desktop ativo com contêineres Linux e execute `.\mvnw.cmd clean verify` a partir de `backend/`. São necessários JDK 25 e acesso à internet no primeiro download das dependências e imagens.

O Testcontainers inicia PostgreSQL 18.6 temporário, com porta dinâmica e sem volume de desenvolvimento. O Spring gerencia o ciclo de vida do contêiner; `@ServiceConnection` fornece as conexões JDBC e Flyway com precedência sobre as propriedades do ambiente. Não é necessário iniciar o Compose, criar `.env` ou definir `SPRING_DATASOURCE_*` para os testes; essas variáveis são necessárias apenas para executar a aplicação local. Os testes conferem que ambos os acessos usam a URL do contêiner temporário.

Sem Docker acessível, os testes falham e não são ignorados. A primeira migração real cria a tabela de usuários nos bancos temporários. As validações abaixo são históricas, anteriores à integração JDBC.

Validações realizadas em 04/11/2026, no Windows 11:

- Build Maven concluído com sucesso.
- Teste automatizado executado: 1 teste, 0 falhas.
- Inicialização do servidor Tomcat confirmada.
- Comunicação HTTP verificada na porta 8080.
- Encerramento do servidor verificado.

A rota `/` exige autenticação (401 sem sessão); não há página ou endpoint de domínio nessa rota. O endpoint de saúde permanece público em `/actuator/health`.

## Autenticação por sessão — incremento 5B

Spring Security é gerenciado pelo BOM do Spring Boot 4.1.2 (Security 7.1.2), com os starters `spring-boot-starter-security` e `spring-boot-starter-security-test`, sem versões explícitas.

Fluxo para o futuro React na mesma origem:

1. Consultar `GET /api/auth/csrf`, preservando cookies. A resposta sem cache contém `token`, `headerName` e `parameterName`. O token fica na sessão e usa a proteção nativa contra BREACH.
2. Enviar `POST /api/auth/login` com `Content-Type: application/x-www-form-urlencoded`, parâmetros `email` e `password` (por exemplo, com `URLSearchParams`) e o token no cabeçalho indicado por `headerName`. Não enviar credenciais pela URL. O sucesso retorna 204; credenciais inválidas retornam 401, sem redirecionamentos.
3. Após login, consultar novamente `GET /api/auth/csrf`: o token anterior foi invalidado. Enviar o token atualizado nas operações que alteram estado, mantendo o cookie da sessão (`credentials: 'same-origin'` no fetch).
4. Enviar `POST /api/auth/logout` com CSRF válido. O filtro nativo invalida a sessão, remove o cookie e retorna 204. Antes de outro login, obter novo token em `GET /api/auth/csrf`.

O login consulta `UsuarioRepository`, normaliza o e-mail com `trim` e `Locale.ROOT` e converte o perfil persistido em autoridade `ROLE_<PERFIL>`. O `PasswordEncoder` gera `{bcrypt}` com custo 12; senhas acima de 72 **bytes UTF-8** são rejeitadas, nunca truncadas. No login, essa rejeição também retorna 401. Hashes sem identificador ou incompatíveis não autenticam. O cadastro público do incremento 5C reutiliza esse encoder; não há provisionamento ou geração automática de contas.

O filtro nativo persiste o SecurityContext e troca o identificador da sessão após autenticação. As sessões ficam no servidor, expiram após 30 minutos de inatividade e não têm armazenamento distribuído; reinícios podem invalidá-las. GET de saúde e de CSRF são públicos; as demais rotas exigem autenticação, exceto o POST de cadastro e o processamento nativo de login/logout. Acesso não autenticado retorna 401 e acesso negado retorna 403. Nas requisições inseguras, CSRF ausente/inválido resulta em 403 antes da autenticação. Os erros dos filtros não incluem detalhes internos; ProblemDetail nativo permanece nos erros do Spring MVC.

Cookies usam `HttpOnly` e `SameSite=Lax`. **Em produção, HTTPS e o perfil `prod` são obrigatórios**: defina `SPRING_PROFILES_ACTIVE=prod`; [application-prod.properties](src/main/resources/application-prod.properties) força `Secure`, inclusive quando TLS termina em proxy. Não desabilite essa propriedade em produção. O perfil padrão permite HTTP local. Certificados, terminação TLS e confiança em cabeçalhos do proxy precisam ser configurados e validados na implantação; não foram implantados neste incremento. React e API devem permanecer na mesma origem; CORS entre origens não foi habilitado.

## Cadastro público de estudantes — incremento 5C

Envie `POST /api/auth/register` com `Content-Type: application/json`, contendo **somente** `email` e `password`. Obtenha antes o token em `GET /api/auth/csrf` e envie o cabeçalho indicado na resposta, preservando o cookie da mesma sessão. Atributos extras, inclusive `perfil`, `id` e `passwordHash`, são rejeitados com 400, não ignorados.

- E-mail obrigatório, validado por Bean Validation e limitado a 254 caracteres **após** `trim` e lowercase com `Locale.ROOT`.
- Senha obrigatória e não branca, com pelo menos oito caracteres Unicode (pontos de código) e no máximo 72 bytes UTF-8. Nenhuma normalização é aplicada à senha, inclusive espaços nas extremidades.
- Sucesso: **201**, corpo vazio. O backend atribui exclusivamente `ESTUDANTE` e persiste somente o hash `{bcrypt}` de custo 12.
- E-mail duplicado: **409**, inclusive sob concorrência. Dados inválidos ou atributos extras: **400**. Esses erros usam ProblemDetail sem valores de entrada ou detalhes internos. CSRF ausente/inválido: **403**; tipo de conteúdo incompatível: **415**.
- O cadastro **não autentica**: realize o login explícito pelo fluxo descrito acima. Não há provisionamento administrativo ou atribuição de perfil pelo cliente.

O controller recebe um DTO de entrada; o service transacional reutiliza `UsuarioRepository`, `Usuario` e `PasswordEncoder`. `saveAndFlush` faz a restrição PostgreSQL `uk_users_email` ser verificada dentro da transação; somente essa violação de unicidade é convertida em conflito. Não há verificação prévia usada como garantia de unicidade, nova migração ou mudança nas regras de sessão/login/logout. Um handler local ao controller trata o conflito; os demais erros MVC mantêm o tratamento nativo, sem advice genérico.

`StudentRegistrationTests` usa HTTP real e PostgreSQL 18.6 temporário via Testcontainers. Cobre persistência como estudante, verificação do hash, login posterior, ausência de login automático, normalização, duplicidade sequencial/concorrente, limites e entradas inválidas, CSRF e rejeição de atributos extras. Também verifica que respostas e logs capturados não contêm as senhas e hashes dos testes. O DTO oculta a senha na serialização e em `toString`; não habilite logs de corpos HTTP ou de parâmetros SQL que capturem credenciais. Os testes MVC anteriores continuam isolados do banco e agora selecionam explicitamente seu controller de teste.

## Primeiro administrador — incremento 5D

O provisionamento é explícito, sem servidor HTTP. Execute apenas como operador autorizado, em uma sessão interativa do PowerShell com JDK 25. Confira previamente o **banco-alvo**: revise o host, a porta e o nome do banco na URL JDBC efetiva e confirme que correspondem ao ambiente desejado. Use a configuração de conexão descrita na execução local; não passe credenciais do banco ou da conta como argumentos.

Em `backend/`, com o JAR já empacotado por `.\mvnw.cmd clean verify`:

```powershell
java -jar .\target\campusreserva-0.0.1-SNAPSHOT.jar --provision-first-admin
$LASTEXITCODE
```

Informe o e-mail, a senha e a confirmação no prompt do Java. A senha não tem eco e não é aceita por argumentos, variáveis de ambiente ou arquivos. A política é a mesma do cadastro: e-mail normalizado e senha sem normalização, com pelo menos 8 caracteres Unicode e no máximo 72 bytes UTF-8. Não use redirecionamento, pipeline ou uma janela que não ofereça console interativo.

O código de saída 0 indica que a criação foi confirmada; recusas e erros retornam código não zero. O comando funciona com o banco vazio ou com estudantes cadastrados, mas recusa e-mail em uso e não cria outra conta se já houver administrador. Nenhuma conta existente é promovida. Use depois o fluxo de login normal. A inicialização sem a opção não provisiona contas. A suíte verificou o fluxo com PostgreSQL temporário: 71 testes aprovados com Docker ativo, incluindo os 63 anteriores.

O lock transacional serializa execuções do comando no mesmo PostgreSQL. Ele não controla escritas diretas no banco nem registra permanentemente que o provisionamento já ocorreu: se não restar nenhum administrador, o comando poderá ser usado novamente. Em implantação sem terminal interativo, a operação exige uma sessão de manutenção restrita, fora da inicialização normal.

## Gerenciamento seguro de perfis — incremento 5E

`PATCH /api/admin/users/{id}/role` altera o perfil de um usuário. Envie `Content-Type: application/json` e um corpo como `{"perfil":"PROFESSOR"}`. Os perfis são `ESTUDANTE`, `PROFESSOR` e `ADMINISTRADOR`. A requisição exige sessão autenticada com `ROLE_ADMINISTRADOR` e token CSRF válido no cabeçalho indicado por `GET /api/auth/csrf`.

| HTTP | Resultado |
| --- | --- |
| 204 | Perfil atualizado; resposta sem corpo. |
| 400 | Perfil ausente ou inválido, JSON malformado ou ID em formato inválido. |
| 401 | Sessão não autenticada em uma requisição com CSRF válido. |
| 403 | CSRF ausente ou inválido, falta de permissão administrativa ou tentativa de autorrebaixamento. |
| 404 | Usuário-alvo não encontrado. |

Dentro da transação, o serviço confirma no PostgreSQL que o solicitante ainda é administrador. Um lock consultivo transacional serializa as alterações de perfil e as coordena com o provisionamento inicial. Um administrador não pode remover o próprio perfil administrativo; tentativas concorrentes de rebaixamento mútuo não deixam o sistema sem administradores.

Sessões existentes não ganham novas autoridades automaticamente: é preciso fazer novo login para usar o perfil concedido. Se o perfil administrativo for revogado, a sessão antiga não pode alterar perfis, mesmo que ainda carregue a autoridade anterior.

Resultado local: **87 testes aprovados**, incluindo 16 novos casos do 5E com PostgreSQL temporário via Testcontainers.

## Estado atual

A Fase 1 foi concluída em 22/12/2026 após a validação final do 1F (87 testes aprovados, inicialização local e verificações HTTP). Os fluxos de identidade dos incrementos 5A–5E estão implementados. Os testes do backend verificaram `HttpOnly` e `SameSite=Lax` em HTTP local, `Secure` no cabeçalho emitido pelo perfil `prod`, troca do identificador da sessão, expiração por inatividade e logout com invalidação. O teste de `Secure` não usa HTTPS real. A integração React/API e os testes em navegador ficam para a Fase 5; a validação da implantação HTTPS com proxy fica para a Fase 6.

O módulo `identidade` contém `Usuario`, `Perfil` e `UsuarioRepository`. A entidade possui somente `id` Long, `email`, `passwordHash` e um `perfil`. O e-mail é normalizado com `trim` e lowercase independente do locale; consultas por e-mail recebem o valor já normalizado. O hash é obrigatório e armazenado sem alteração, com limite de 255 caracteres. A persistência não gera hashes nem comprova sua validade criptográfica; valores usados nos testes são apenas dados sintéticos.

[V1__create_users.sql](src/main/resources/db/migration/V1__create_users.sql) cria `users` com BIGINT IDENTITY, e-mail único e obrigatório (até 254 caracteres), hash obrigatório e restrição dos perfis ESTUDANTE, PROFESSOR e ADMINISTRADOR. Flyway cria o esquema; Hibernate apenas o valida com `ddl-auto=validate`, e `open-in-view=false`. Não há usuários iniciais ou administrador automático. A V1 foi validada automaticamente em bancos temporários e a inicialização local com PostgreSQL foi confirmada no 1F.

Ainda não foram implementados:

- Entidades e regras de reservas, recursos e movimentações.
- Autorizações específicas das futuras operações de negócio.
- Endpoints REST de domínio.

Essas funcionalidades serão desenvolvidas progressivamente, conforme o [roadmap do projeto](../docs/roadmap.md).
