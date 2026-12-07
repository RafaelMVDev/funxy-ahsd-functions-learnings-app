# Funxy — Aprendizado Gamificado de Funções Matemáticas
<img width="1792" height="592" alt="f43734e4-3151-44e2-bc8a-e0d5723db22d" src="https://github.com/user-attachments/assets/075e58bf-d095-4ff5-b28e-3ccee44c848c" />

Aplicação educacional gamificada inspirada no Duolingo para o ensino de **funções matemáticas**, projetada com foco em estudantes com **Altas Habilidades / Superdotação (AH/SD)**. O projeto combina uma API REST em **Java com Spring Boot**, banco de dados local **H2 (em modo de compatibilidade PostgreSQL)** e um cliente interativo desenvolvido em **Godot 4 (GDScript)**.

---

## Principais Funcionalidades

- **Autenticação e Sessão Segura:** Cadastro e login com hash de senha via **BCrypt**, autenticação stateless com **JWT (Access Token e Refresh Token)**, controle de sessões ativas no banco e rotação/revogação de tokens.
- **Trilhas de Aprendizagem Progressivas:** Organização modular por trilhas divididas em **atividades de leitura** (conceitos teóricos) e **atividades práticas** (resolução de desafios matemáticos e plano cartesiano interativo), com desbloqueio sequencial.
- **Gamificação e Engajamento:** Sistema de **XP**, **moedas virtuais**, **ofensiva diária (streak)**, **conquistas automáticas** por metas atingidas, **loja e passe de batalha** com inventário de itens cosméticos e **ranking global** de jogadores.
- **Personalização e Acessibilidade:** Configurações persistidas por usuário (tema claro/escuro, volume/efeitos sonoros, notificações e privacidade) e upload/gerenciamento de foto de perfil.

---

## Arquitetura e Stack Tecnológica

### Backend (`/src`)
- **Linguagem & Framework:** Java + Spring Boot (Web, Spring Security, Spring Data JPA / Hibernate, Validation)
- **Autenticação:** Stateless JWT (`TokenService`, `JwtFiltroAutenticacao`) + BCrypt
- **Banco de Dados:** H2 Database local configurado em modo **PostgreSQL** (`MODE=PostgreSQL`), permitindo execução imediata sem depender de servidor externo, mantendo compatibilidade com dialeto e scripts SQL PostgreSQL (`src/main/resources/*.sql`).
- **Padrões:** Arquitetura em camadas (`Controller` → `Service` → `Repository` → `Model`), DTOs de entrada e saída e tratamento global de exceções (`ExcecaoApiHandler`).

### Frontend / Cliente (`/fun-xy`)
- **Engine:** Godot 4 (`GDScript`)
- **Camada de Rede e Estado:** `api.gd`, `sessao.gd` e `dados_jogo.gd` responsáveis por requisições HTTP, renovação automática de tokens e sincronização de progresso.

---

## Estrutura do Projeto

```text
funxy-ahsd-functions-learnings-app/
├── pom.xml                                  # Dependências e build Maven do backend
├── src/main/
│   ├── java/br/edu/ifsp/funxyApp/
│   │   ├── controller/                      # Endpoints REST (Auth, Usuario, Progresso, Jogo)
│   │   ├── dto/                             # Contratos de entrada e saída da API
│   │   ├── model/                           # Entidades JPA e Enums
│   │   ├── repository/                      # Interfaces Spring Data JPA
│   │   ├── security/                        # Spring Security, filtro JWT e handler de erros
│   │   └── service/                         # Regras de negócio, progressão e gamificação
│   └── resources/
│       ├── application.properties           # Configurações da aplicação e banco H2 (modo PostgreSQL)
│       ├── modelo_fisico.sql                # Script de criação das tabelas (DDL)
│       ├── insert_atividades_trilhas.sql    # Carga inicial das trilhas e atividades
│       ├── insert_conquistas.sql            # Carga inicial das conquistas
│       ├── insert_itens.sql                 # Carga inicial dos itens da loja/passe
│       └── insert_usuarios.sql              # Usuários de teste
└── fun-xy/                                  # Projeto cliente na engine Godot 4
```

---

## Como Executar o Projeto

### Pré-requisitos
- **Java JDK 17+**
- **Maven 3.8+** (ou o Maven Wrapper `./mvnw` / `mvnw.cmd`, caso incluído no projeto)
- **Godot Engine 4.x** (para executar a interface do jogo)

### 1. Clonar o Repositório

```bash
git clone https://github.com/RafaelMVDev/funxy-ahsd-functions-learnings-app.git
cd funxy-ahsd-functions-learnings-app
```

### 2. Verificar a Configuração do Banco Local (H2 em Modo PostgreSQL)

O projeto utiliza o **H2 Database** local configurado para aceitar a sintaxe e o comportamento do **PostgreSQL** (`MODE=PostgreSQL`), carregando automaticamente a estrutura e os dados iniciais a partir de `src/main/resources/` (`modelo_fisico.sql` e scripts `insert_*.sql`).

Confira em `src/main/resources/application.properties` se a URL e a inicialização estão ativas:

```properties
spring.datasource.url=jdbc:h2:mem:funxy;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH
spring.datasource.driverClassName=org.h2.Driver
spring.datasource.username=sa
spring.datasource.password=

spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console
```

*(Caso utilize banco em arquivo local em vez de memória, basta ajustar a URL para `jdbc:h2:file:./data/funxy;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE`.)*

### 3. Iniciar o Backend (Spring Boot)

Na raiz do projeto, compile e suba a API:

```bash
mvn clean spring-boot:run
```

- **API REST:** `http://localhost:8080`
- **Console Web do H2 (opcional, para inspecionar tabelas):** `http://localhost:8080/h2-console`

### 4. Executar o Cliente (Godot 4)

1. Abra a **Godot Engine 4.x** e importe o arquivo `fun-xy/project.godot`.
2. Verifique em `fun-xy/dados_globais/api.gd` se a URL base da API está apontando para `http://localhost:8080`.
3. Pressione **F5** (ou clique em *Run Project*) para iniciar o aplicativo, cadastrar um usuário ou entrar com os dados iniciais e jogar.

---

## Principais Endpoints da API

| Grupo | Prefixo | Responsabilidade |
| :--- | :--- | :--- |
| **Autenticação** | `/auth` | Registro, login, refresh token e logout |
| **Usuário** | `/usuarios` | Perfil, XP, moedas, foto, conquistas e inventário |
| **Progresso** | `/progresso` | Consulta de trilhas e registro de atividades de leitura e prática |
| **Jogo** | `/jogo` | Ranking global e configurações do jogador |
