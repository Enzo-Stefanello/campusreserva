# CampusReserva

**Plataforma web para reservas de laboratórios universitários e empréstimos de equipamentos.**

**Projeto de portfólio full-stack** · **Status: Fase 1 concluída — backend inicial validado**

---

## Visão geral

O **CampusReserva** é uma aplicação para centralizar a consulta de disponibilidade e a reserva de **laboratórios** e **equipamentos físicos individualizados** em instituições de ensino.

O projeto é desenvolvido de forma incremental para demonstrar competências em **backend, modelagem e integridade de dados, segurança, testes e arquitetura de software**.

> **Estado atual:** Fase 0 concluída. A Fase 1 foi concluída em 22/12/2026, com o backend integrado ao PostgreSQL e validado no incremento 1F. Frontend, recursos, reservas e movimentações ainda estão planejados.

- **5A:** persistência de usuários com Spring Data JPA e esquema versionado pelo Flyway.
- **5B:** autenticação Spring Security por sessão HTTP, CSRF e logout com invalidação da sessão.
- **5C:** cadastro público exclusivamente como estudante, sem login automático.
- **5D:** provisionamento explícito do primeiro administrador por console interativo, sem servidor HTTP.
- **5E:** alteração administrativa de perfis com autorização revalidada no banco e proteção transacional.

### Escopo aprovado do MVP

- **Estudante:** consulta recursos, reserva equipamentos e gerencia as próprias reservas conforme as regras.
- **Professor:** reserva laboratórios e equipamentos.
- **Administrador:** gerencia recursos, permissões e manutenções; registra retirada/devolução e trata exceções administrativas.
- **Reservas:** confirmação imediata de solicitações válidas, prevenção de conflitos, horários e prazos específicos, cotas e cancelamentos controlados.
- **Equipamentos:** cada unidade física possui identificação e histórico próprios, com controle de empréstimos e devoluções.

**Fora do MVP:** salas de aula convencionais, integrações com sistemas acadêmicos, notificações automáticas, pagamentos e arquitetura de microsserviços.

Os detalhes e casos operacionais de borda estão na [especificação RN-01 a RN-20](docs/regras-de-negocio.md).

## Stack escolhida

| Camada | Tecnologias e decisões |
| --- | --- |
| Backend | **Java 25 LTS**, **Spring Boot 4.1.2**, Spring MVC, Spring Data JPA, Spring Security, Bean Validation e Actuator |
| Banco de dados | **PostgreSQL 18.6**, JDBC e Flyway |
| Build Java | **Maven 3.9.16** e Maven Wrapper — implementados no backend |
| Frontend planejado | React, TypeScript, Vite, Node.js 26 LTS |
| Desenvolvimento local | Docker Desktop, Docker Compose e WSL 2 no Windows |
| Testes | JUnit, Mockito, MockMvc e Testcontainers com PostgreSQL temporário |
| Documentação e CI planejadas | OpenAPI e GitHub Actions |
| Autenticação | **Sessões HTTP com cookies seguros**, proteção CSRF e logout por invalidação de sessão |

## Arquitetura

A solução seguirá um **monólito modular** com uma API REST em Spring Boot, frontend React e PostgreSQL.

Responsabilidades conceituais do backend:

- Identidade, autenticação e autorização.
- Cadastro, consulta e manutenção de recursos.
- Regras de disponibilidade, reserva, cotas e cancelamento.
- Movimentação física de equipamentos e tratamento de exceções.

A proteção contra dupla reserva e violação de cotas será implementada e **testada sob concorrência** no backend/banco, não delegada à interface.

Veja [docs/arquitetura.md](docs/arquitetura.md).

## Organização e documentação

O repositório está organizado para o desenvolvimento incremental da aplicação:

- [`backend/`](backend/) — aplicação Spring Boot inicializada e testada localmente.
- [`frontend/`](frontend/) — área reservada para o frontend planejado.
- [`docs/`](docs/) — requisitos, regras de negócio, arquitetura e planejamento.

Documentação principal:

- [Requisitos funcionais](docs/requisitos.md)
- [Regras de negócio consolidadas — RN-01 a RN-20](docs/regras-de-negocio.md)
- [Arquitetura e decisões técnicas](docs/arquitetura.md)
- [Roadmap incremental e critérios de aceite](docs/roadmap.md)

## Roadmap resumido

- [x] **Fase 0 — Fundação:** regras e documentos consolidados, stack escolhida e ambiente de desenvolvimento verificado.
- [x] **Fase 1 — Base técnica:** backend inicial validado e fase concluída no incremento 1F em 22/12/2026.
- [ ] **Fase 2 — Recursos:** cadastro, consulta e manutenção de laboratórios/equipamentos.
- [ ] **Fase 3 — Reservas:** períodos, cotas, disponibilidade, transações e cancelamentos.
- [ ] **Fase 4 — Empréstimos e exceções:** retirada/devolução, atrasos, análise e histórico.
- [ ] **Fase 5 — Frontend:** experiência web com fluxos para os três perfis.
- [ ] **Fase 6 — Portfólio:** testes, CI, documentação, segurança e demonstração.

O progresso detalhado e os critérios de aceite estão disponíveis no [roadmap do projeto](docs/roadmap.md).

## Execução local

**Pré-requisitos:** JDK 25 e Docker Desktop com contêineres Linux. Para executar a aplicação, prepare o `.env` e as variáveis JDBC conforme o [README do backend](backend/README.md). A suíte automatizada não usa o banco de desenvolvimento.

No Windows, a partir da raiz do repositório:

```powershell
docker compose up -d --wait postgres
Set-Location backend
# Configure SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME e SPRING_DATASOURCE_PASSWORD no terminal.
.\mvnw.cmd spring-boot:run
```

O servidor HTTP inicia, por padrão, em `http://localhost:8080`.

`GET /actuator/health` é público e retorna 200 com `{"status":"UP"}` quando saudável. A raiz `/` não é uma página: sem sessão, retorna 401; com sessão autenticada, retorna 404. As rotas de identidade e o fluxo CSRF estão descritos no [README do backend](backend/README.md).

Para instruções detalhadas, consulte o [README do backend](backend/README.md).

### Validações realizadas

Na validação final do incremento 1F, em 22/12/2026, a suíte foi reexecutada localmente com `.\mvnw.cmd clean verify` em `backend/`: **87 testes aprovados**, 0 falhas, 0 erros e 0 testes ignorados, com `BUILD SUCCESS`. As integrações usaram PostgreSQL temporário via Testcontainers; houve também testes isolados sem banco.

A suíte verificou sessões e atributos de cookies no backend. A integração React/API e o comportamento em navegador ficam para a Fase 5; a validação da implantação com HTTPS e proxy fica para a Fase 6.

---

**Desenvolvimento:** [Enzo Lauxen Stefanello](https://github.com/Enzo-Stefanello) · [LinkedIn](https://www.linkedin.com/in/enzo-lauxen-stefanello/)
