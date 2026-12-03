# Simulador de Aeroporto em Tempo Real (Programação Concorrente)

Projeto em Java que simula o funcionamento concorrente de um aeroporto, com gerenciamento de pistas físicas, controle de filas de pouso e decolagem, políticas de escalonamento anti-starvation, painel de monitoramento em tempo real no terminal e suíte de testes de concorrência.

O objetivo deste README.md é apresentar uma visão geral da arquitetura, dos componentes principais e de como executar o simulador e os testes.

### Membros da Equipe:
- Gabriel Vitor Santos de Aguiar
- Luiz Phellipe De Queiroz Silva
- Nicolas Gabriel Nunes Marques

---

## 1. Arquitetura do Sistema

### Diagrama UML
![Diagrama UML do Simulador de Aeroporto](aeroportoUML.drawio.png)

### Fluxo de Concorrência e Sincronização
```mermaid
flowchart LR
    subgraph Entrada & Configuração
        CLI["Principal.java"] --> CFG["CarregadorConfiguracao"]
        CFG --> PROPS[".properties (Padrão / C1 / C2 / Falha)"]
    end

    subgraph Núcleo Concorrente
        AERO["Aeroporto"] --> TORRE["TorreControle (Monitor)"]
        AERO --> PISTAS["Pista 01..N (ReentrantLock)"]
        AERO --> CTRL["ControleConcorrencia"]
        AERO --> LOG["RegistroEventos & Estatisticas"]
    end

    subgraph Threads Ativas
        AV["Aviao Thread 1..N"] <-->|"Condition individual"| TORRE
        TORRE -->|"ocupar / liberar"| PISTAS
        PAINEL["PainelControle Thread"] -.->|"Snapshots imutáveis"| TORRE
        PAINEL -.->|"Snapshots imutáveis"| PISTAS
    end

    CLI --> AERO
```

### Árvore de Diretórios
```text
simulador-aeroporto/
├── aeroportoUML.drawio.png             # Diagrama UML da arquitetura do sistema
├── UML.drawio                          # Arquivo editável do diagrama UML
├── README.md                           # Documentação principal do projeto
├── config/                             # Perfis externos de simulação (.properties)
│   ├── configuracao.properties         # Configuração padrão (painel a cada 1000 ms)
│   ├── c1.properties                   # Cenário C1: 3 pousos, 3 decolagens, 2 pistas
│   ├── c2.properties                   # Cenário C2: 4 pousos, 0 decolagens, 1 pista
│   └── demonstracao_falha.properties   # Demonstração controlada de race condition
└── src/
    ├── principal/
    │   └── Principal.java              # Ponto de entrada (CLI + ShutdownHook)
    ├── aeroporto/
    │   └── Aeroporto.java              # Orquestrador de threads e relatório final
    ├── torre/
    │   ├── TorreControle.java          # Monitor central, filas e política anti-starvation
    │   ├── SolicitacaoVoo.java         # Requisição com Condition individual por avião
    │   └── PoliticaEscalonamento.java  # Políticas (Aging + Cota, Alternância, FIFO)
    ├── pista/
    │   ├── Pista.java                  # Recurso compartilhado protegido por ReentrantLock
    │   └── EstadoPista.java            # Enum (LIVRE, OCUPADA)
    ├── aviao/
    │   ├── Aviao.java                  # Entidade ativa (Thread) com ciclo pouso/decolagem
    │   ├── EstadoAviao.java            # Enum de estados exibidos no painel
    │   └── TipoOperacao.java           # Enum (POUSO, DECOLAGEM)
    ├── concorrencia/
    │   └── ControleConcorrencia.java   # AtomicBoolean (CAS) + CountDownLatch (shutdown)
    ├── painel/
    │   └── PainelControle.java         # Thread de renderização em tempo real no terminal
    ├── eventos/
    │   ├── RegistroEventos.java        # Buffer circular thread-safe de logs e alertas
    │   ├── EstatisticasAeroporto.java  # Métricas de espera média e uso de pistas
    │   └── EventoSimulacao.java        # Registro imutável de evento
    ├── configuracao/
    │   ├── CarregadorConfiguracao.java # Leitor de arquivos .properties
    │   └── ConfiguracaoSimulacao.java  # Validador de parâmetros, taxas e delays
    ├── excecoes/                       # Exceções personalizadas de falhas concorrentes
    │   ├── ExcecaoConcorrenciaAeroporto.java
    │   ├── ExcecaoPistaOcupada.java
    │   ├── ExcecaoPistaJaLivre.java
    │   ├── ExcecaoOperacaoSemAutorizacao.java
    │   ├── ExcecaoAutorizacaoDuplicada.java
    │   ├── ExcecaoInconsistenciaEstado.java
    │   └── ExcecaoConfiguracaoInvalida.java
    └── testes/
        ├── ExecutorTestes.java         # Suíte com 11 testes concorrentes (sem frameworks)
        └── VerificadorInvariantes.java # Auditoria formal de invariantes com assert
```

---

## 2. Principais Componentes

### Núcleo e Orquestração
* **`Principal`**: Ponto de entrada da aplicação. Carrega o arquivo `.properties` em `config/configuracao.properties`, instancia `Aeroporto`, registra um *shutdown hook* para encerramento seguro, inicia a simulação e aguarda `ENTER` para finalizar e exibir o relatório consolidado.
* **`Aeroporto`**: Orquestrador central da simulação. Instancia pistas, aviões, torre de controle, painel e estruturas de métricas/concorrência; dispara as threads concorrentes; coordena o *shutdown* controlado e emite o relatório final com estatísticas e gráfico textual de ocupação das pistas.
* **`ControleConcorrencia`**: Centraliza o controle do ciclo de vida da execução, gerencia o encerramento das threads, contabiliza falhas de concorrência detectadas e mede o tempo total decorrido.

### Recursos, Atores e Controle de Tráfego
* **`Pista`**: Recurso compartilhado crítico protegido por `ReentrantLock`. Controla a ocupação e liberação, valida invariantes internas de estado, contabiliza tempo de uso e permite expor condições de corrida no modo de demonstração de falhas.
* **`Aviao`**: Representa cada aeronave em sua própria `Thread` (`Runnable`). Solicita autorização à torre, valida a posse da pista antes de operar, executa pouso ou decolagem fora de travas globais (permitindo paralelismo real entre pistas), libera a pista ao concluir e alterna continuamente entre voos e operações em solo.
* **`TorreControle`**: Monitor central do aeroporto. Gerencia as filas de pouso e decolagem, aloca pistas livres de forma atômica, mantém o registro de autorizações ativas e aplica políticas de escalonamento para evitar *starvation*.

### Interface, Eventos e Métricas
* **`PainelControle`**: Executa em thread dedicada (`Runnable`) renderizando periodicamente um painel textual animado no terminal com o estado das pistas, filas de espera, operações em andamento, indicadores de desempenho, eventos recentes e alertas críticos.
* **`RegistroEventos`, `EstatisticasAeroporto` e `EventoSimulacao`**: Estruturas *thread-safe* responsáveis por armazenar os logs recentes em buffer circular e o histórico de ocorrências críticas (`RegistroEventos` e `EventoSimulacao`), além de consolidar totais e tempos médios/máximos de espera (`EstatisticasAeroporto`).

### Configuração e Exceções
* **`CarregadorConfiguracao` e `ConfiguracaoSimulacao`**: `CarregadorConfiguracao` lê e converte os parâmetros externos de um arquivo `.properties` para construir `ConfiguracaoSimulacao`, que valida todas as regras de domínio e armazena os dados de forma imutável e segura para leitura concorrente.
* **Exceções**: Classes em `src/excecoes` que tratam violações de concorrência herdadas de `ExcecaoConcorrenciaAeroporto`, identificando se o mecanismo de sincronização foi afetado e cobrindo autorização duplicada, operação sem permissão, quebra de invariantes, pista já ocupada e liberação indevida, além de erros em parâmetros na configuração (`ExcecaoConfiguracaoInvalida`).

---

## 3. Mapeamento de Conceitos de Concorrência no Código

| Conceito Clássico | Implementação no Projeto | Onde Encontrar |
| :--- | :--- | :--- |
| **Mutex / Semáforo Binário Justo** | `ReentrantLock(true)` (equivalente a `Semaphore(1, true)` com checagem de posse) | `Pista.java` |
| **Monitor** | `ReentrantLock(true)` + filas protegidas e despacho atômico | `TorreControle.java` |
| **Semáforo Privado por Thread** | `Condition` individual por solicitação (`await()` / `signal()`, sem *thundering herd*) | `SolicitacaoVoo.java` |
| **Semáforo Contador (N recursos)** | Alocação simultânea de até N pistas com manobra fora do lock (paralelismo real) | `TorreControle.java` / `Aviao.java` |
| **Prevenção de *Starvation*** | Política `PRIORIDADE_POUSO_COM_AGING` (preferência + cota consecutiva + *aging*) | `TorreControle.selecionarProximaSolicitacao()` |
| **Prevenção de *Deadlock*** | Hierarquia estrita e unidirecional de locks (`TorreControle -> Pista`) | `TorreControle.java` |
| **Barreira e Flag *Lock-Free*** | `CountDownLatch` + `AtomicBoolean` (CAS) para encerramento gracioso | `ControleConcorrencia.java` |
| **Verificação Formal** | Asserções nativas (`assert` com `-ea`) em `Pista`, `TorreControle`, `Aviao` e invariantes globais | `VerificadorInvariantes.java` |

---

## 4. Como Compilar e Executar

### Pré-requisitos
* **JDK 17 ou superior** (`javac` e `java` disponíveis no `PATH`). Nenhuma ferramenta externa (Maven/Gradle/JUnit) é necessária.

### 1. Compilar todo o projeto (incluindo testes)
Na raiz do repositório (`simulador-aeroporto/`):

```bash
javac -encoding UTF-8 -d bin -sourcepath src src/excecoes/*.java src/torre/*.java src/configuracao/*.java src/aviao/*.java src/concorrencia/*.java src/eventos/*.java src/pista/*.java src/painel/*.java src/aeroporto/*.java src/principal/*.java src/testes/*.java
```

### 2. Executar a Suíte de 11 Testes Automatizados
A flag **`-ea`** ativa as asserções nativas da JVM (obrigatória para a suíte):

```bash
java -ea -cp bin testes.ExecutorTestes
```

**Cenários validados automaticamente (`T01` a `T11`):**
1. Exclusão mútua de uma pista (`ExcecaoPistaOcupada`).
2. Liberação de pista e proteção contra dupla liberação ou liberação por terceiros (`ExcecaoPistaJaLivre`).
3. Fluxo completo de solicitação e conclusão de pouso.
4. Fluxo completo de solicitação e conclusão de decolagem.
5. Enfileiramento e esvaziamento sincronizado das filas da torre.
6. Aplicação correta da política de prioridade de escalonamento.
7. Estresse concorrente com múltiplos aviões simultâneos e verificação contínua de invariantes (`VerificadorInvariantes`).
8. Reprodução e detecção de *race condition* no modo de demonstração de falhas.
9. Ausência de *starvation* garantida por cota consecutiva e *aging*.
10. Encerramento seguro da simulação (*graceful shutdown*) com todas as pistas liberadas.
11. Carregamento e validação externa dos cenários `C1`, `C2`, delays e taxa de atualização do painel.

### 3. Executar a Simulação ao Vivo (Painel Animado)

* **Configuração Padrão** (painel atualizado a cada 1 segundo — `1000 ms`):
  ```bash
  java -ea -cp bin principal.Principal
  ```
* **Cenário C1** (3 aviões pousando, 3 decolando, 2 pistas):
  ```bash
  java -ea -cp bin principal.Principal config/c1.properties
  ```
* **Cenário C2** (4 aviões pousando, 0 decolagens, 1 pista):
  ```bash
  java -ea -cp bin principal.Principal config/c2.properties
  ```
* **Demonstração de Falhas de Concorrência (*Race Condition*):**
  ```bash
  java -ea -cp bin principal.Principal config/demonstracao_falha.properties
  ```

> **Encerramento:** Pressione **`ENTER`** ou **`Ctrl+C`** a qualquer momento para finalizar todas as threads com segurança e exibir o Relatório Final com o gráfico textual de utilização das pistas.

---

## 5. Uso de Exceções e Como Desativar a Proteção de Concorrência

O projeto define exceções específicas em `src/excecoes/` (`ExcecaoPistaOcupada`, `ExcecaoPistaJaLivre`, `ExcecaoOperacaoSemAutorizacao`, `ExcecaoAutorizacaoDuplicada`, `ExcecaoInconsistenciaEstado`) com mensagens descritivas indicando exatamente qual avião e pista violaram a exclusão mútua.

Para provocar e observar o disparo dessas exceções:
* **Via configuração (recomendado):** execute com `config/demonstracao_falha.properties` (`concorrencia.modo_demonstracao_falhas=true`).
* **Via modificação direta no código** (trechos sinalizados com o comentário `// PROTEÇÃO DE CONCORRÊNCIA`):
  * **`src/pista/Pista.java`** (método `ocupar`): comentar `travaPista.lock()` desativa a exclusão mútua física da pista e dispara `ExcecaoPistaOcupada`.
  * **`src/torre/TorreControle.java`** (métodos `solicitarOperacao` e `liberarPista`): comentar `travaTorre.lock()` desativa a serialização das filas e do despacho, provocando `ExcecaoAutorizacaoDuplicada` e `ExcecaoPistaOcupada`.
  * **`src/aviao/Aviao.java`** (método `run`): pular `torreControle.solicitarOperacao(...)` e tentar operar diretamente sem titularidade dispara `ExcecaoOperacaoSemAutorizacao`.

---

## 6. Origem do Código e Dependências

Apesar de nenhum código já pronto ter sido utilizado, foram usados de bibliotecas Java ao longo do projeto junto de IA generativa para a escrita e correção de alguns códigos

### Bibliotecas Utilizadas
**Leitura de Arquivo**
* java.io.FileInputStream
* java.io.InputStreamReader
* java.nio.charset.StandardCharsets
* java.nio.file.Files
* java.nio.file.Path

**Concorrência**
* java.util.concurrent.atomic.AtomicBoolean
* java.util.concurrent.atomic.AtomicInteger
* java.util.concurrent.locks.ReentrantLock
* java.util.concurrent.TimeUnit
* java.util.concurrent.CountDownLatch
* java.util.concurrent.locks.Condition

**Utilidades Extras**
* java.io.IOException
* java.util.Properties
* java.util.List
* java.util.ArrayList
* java.util.Deque
* java.util.ArrayDeque
* java.util.Map
* java.util.HashMap
* java.time.Instant
* java.time.Duration
* java.time.LocalTime
* java.time.format.DateTimeFormatter
---

### Uso de IA:

Ferramentas de IA generativa foram utilizadas como apoio na estruturação arquitetural, revisão dos mecanismos de sincronização (`ReentrantLock`/`Condition`), elaboração dos testes automatizados, sugestão e organização da documentação. Todo o código foi compilado, executado, depurado e validado pela equipe. Os arquivos envolvendo testes e invariantes junto dos arquivos em config foram completamente gerados por IA junto de partes código e formatação desse README.
As principais ferramentas utilizadas estão entre Claude, Google Gemini e ChatGPT.
