# Simulador de Aeroporto Concorrente

Projeto em Java que simula o funcionamento concorrente de um aeroporto, com gerenciamento de pistas físicas, controle de filas de pouso e decolagem, políticas de escalonamento anti-*starvation*, painel de monitoramento em tempo real no terminal e suíte de testes de concorrência.

O objetivo deste `README.md` é apresentar uma visão geral da arquitetura, dos componentes principais e de como executar o simulador e os testes.

---

![Diagrama UML](aeroportoUML.drawio.jpg)

---

## Componentes Principais

### Núcleo e Orquestração
* **`Principal`**: Ponto de entrada da aplicação. Carrega o arquivo `.properties` (padrão em `config/configuracao.properties` ou informado via argumento), instancia `Aeroporto`, registra um *shutdown hook* para encerramento seguro via `Ctrl+C`, inicia a simulação e aguarda `ENTER` para finalizar e exibir o relatório consolidado.
* **`Aeroporto`**: Orquestrador central da simulação. Instancia pistas, aviões, torre de controle, painel e estruturas de métricas/concorrência; dispara as threads concorrentes; coordena o *shutdown* controlado e emite o relatório final com estatísticas e gráfico textual de ocupação das pistas.
* **`ControleConcorrencia`**: Centraliza o controle do ciclo de vida da execução (`AtomicBoolean` e `CountDownLatch`), gerencia o encerramento gracioso das threads, contabiliza falhas de concorrência detectadas e mede o tempo total decorrido.

### Recursos, Atores e Controle de Tráfego
* **`Pista`**: Recurso compartilhado crítico protegido por `ReentrantLock` justo (em modo seguro). Controla ocupação e liberação exclusivas, valida invariantes internas de estado, contabiliza tempo de uso e permite expor condições de corrida no modo de demonstração de falhas.
* **`Aviao`**: Representa cada aeronave em sua própria `Thread` (`Runnable`). Solicita autorização à torre, valida a posse da pista antes de operar, executa pouso ou decolagem fora de travas globais (permitindo paralelismo real entre pistas), libera a pista ao concluir e alterna continuamente entre voos e operações em solo.
* **`TorreControle`**: Monitor central do aeroporto. Gerencia as filas de pouso e decolagem, aloca pistas livres de forma atômica, mantém o registro de autorizações ativas e aplica políticas de escalonamento (`PRIORIDADE_POUSO_COM_AGING`, `ALTERNANCIA_EQUILIBRADA` ou `FIFO_ESTRITO`) para evitar *starvation*.

### Interface, Eventos e Métricas
* **`PainelControle`**: Executa em thread dedicada (`Runnable`) renderizando periodicamente um painel textual animado no terminal com o estado das pistas, filas de espera, operações em andamento, indicadores de desempenho, eventos recentes e alertas críticos.
* **`RegistroEventos`, `EstatisticasAeroporto` e `EventoSimulacao`**: Estruturas *thread-safe* responsáveis por armazenar os logs recentes em buffer circular e o histórico de ocorrências críticas (`RegistroEventos` e `EventoSimulacao`), além de consolidar totais e tempos médios/máximos de espera (`EstatisticasAeroporto`).

### Configuração e Exceções
* **`CarregadorConfiguracao` e `ConfiguracaoSimulacao`**: `CarregadorConfiguracao` lê e converte os parâmetros externos de um arquivo `.properties` para construir `ConfiguracaoSimulacao`, que valida todas as regras de domínio e armazena os dados de forma imutável e segura para leitura concorrente.
* **`ExcecaoConfiguracaoInvalida`** *(e demais exceções de concorrência)*: Tratam erros de parâmetros ausentes/inválidos na configuração, além de violações operacionais como pista ocupada, dupla liberação, operação sem autorização e inconsistência de estado.

## Detalhes do Projeto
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

### Uso de IA
Os arquivos envolvendo testes e invariantes junto dos arquivos em config foram completamente gerados por IAs junto de partes código e formatação desse Readme que tiveram ajustes feitos por ela.
As principais ferramentas utilizadas estão entre Claude, Gemini e ChatGPT.