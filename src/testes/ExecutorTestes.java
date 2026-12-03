package testes;

import aeroporto.Aeroporto;
import aviao.Aviao;
import aviao.TipoOperacao;
import concorrencia.ControleConcorrencia;
import configuracao.CarregadorConfiguracao;
import configuracao.ConfiguracaoSimulacao;
import eventos.EstatisticasAeroporto;
import eventos.RegistroEventos;
import excecoes.ExcecaoConcorrenciaAeroporto;
import excecoes.ExcecaoPistaJaLivre;
import excecoes.ExcecaoPistaOcupada;
import pista.EstadoPista;
import pista.Pista;
import torre.PoliticaEscalonamento;
import torre.TorreControle;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Suíte de testes automatizados de concorrência e invariantes do Simulador de Aeroporto.
 * Execute obrigatoriamente com asserções ativadas: java -ea -cp bin testes.ExecutorTestes
 */
public class ExecutorTestes {

    private static int totalPassou = 0;
    private static int totalFalhou = 0;

    public static void main(String[] args) {
        verificarAssercoesHabilitadas();

        System.out.println("==============================================================================");
        System.out.println("  SUÍTE DE TESTES CONCORRENTES - SIMULADOR DE AEROPORTO (assert -ea ativo)    ");
        System.out.println("==============================================================================");
        System.out.printf("  %-4s | %-48s | %-8s | %s%n", "ID", "CENÁRIO DE TESTE", "STATUS", "TEMPO");
        System.out.println("------------------------------------------------------------------------------");

        executar(1, "Exclusão mútua de uma pista", ExecutorTestes::teste1ExclusaoMutuaPista);
        executar(2, "Liberação de pista e proteção dupla liberação", ExecutorTestes::teste2LiberacaoPista);
        executar(3, "Solicitação e conclusão de pouso", ExecutorTestes::teste3SolicitacaoPouso);
        executar(4, "Solicitação e conclusão de decolagem", ExecutorTestes::teste4SolicitacaoDecolagem);
        executar(5, "Funcionamento sincronizado das filas", ExecutorTestes::teste5FuncionamentoFilas);
        executar(6, "Política de prioridade e escalonamento", ExecutorTestes::teste6PoliticaPrioridade);
        executar(7, "Múltiplos aviões concorrentes e invariantes", ExecutorTestes::teste7MultiplosAvioesConcorrentes);
        executar(8, "Detecção de race condition (Modo Falha)", ExecutorTestes::teste8DeteccaoRaceCondition);
        executar(9, "Ausência de starvation em cenário controlado", ExecutorTestes::teste9AusenciaStarvation);
        executar(10, "Encerramento seguro da simulação (shutdown)", ExecutorTestes::teste10EncerramentoSeguro);
        executar(11, "Configuração externa (C1, C2, painel e delays)", ExecutorTestes::teste11ConfiguracaoExternaEDelays);

        System.out.println("------------------------------------------------------------------------------");
        System.out.printf("  RESUMO: %d passaram | %d falharam | Total: %d testes%n",
            totalPassou, totalFalhou, (totalPassou + totalFalhou));
        System.out.println("==============================================================================");

        if (totalFalhou > 0) {
            System.exit(1);
        }
    }

    private static void verificarAssercoesHabilitadas() {
        boolean habilitadas = false;
        assert habilitadas = true;
        if (!habilitadas) {
            throw new IllegalStateException(
                "Execute os testes com a flag -ea habilitada: java -ea -cp bin testes.ExecutorTestes"
            );
        }
    }

    @FunctionalInterface
    private interface CasoTeste {
        void rodar() throws Exception;
    }

    /**
     * Executa cada teste isoladamente, silenciando impressões internas do PainelControle
     * para manter a saída dos testes limpa e tabular no terminal.
     */
    private static void executar(int id, String nome, CasoTeste teste) {
        PrintStream saidaOriginal = System.out;
        PrintStream saidaSilenciosa = new PrintStream(OutputStream.nullOutputStream());
        long inicio = System.currentTimeMillis();

        try {
            System.setOut(saidaSilenciosa);
            teste.rodar();
            System.setOut(saidaOriginal);

            long duracao = System.currentTimeMillis() - inicio;
            totalPassou++;
            System.out.printf("  T%02d  | %-48s | [ OK ]   | %4d ms%n", id, nome, duracao);
        } catch (Throwable e) {
            System.setOut(saidaOriginal);
            long duracao = System.currentTimeMillis() - inicio;
            totalFalhou++;
            System.out.printf("  T%02d  | %-48s | [FALHA]  | %4d ms%n", id, nome, duracao);
            System.out.println("       -> Motivo: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static void teste1ExclusaoMutuaPista() throws Exception {
        Pista pista = new Pista("01", false);
        pista.ocupar("AD 2774", TipoOperacao.POUSO);
        VerificadorInvariantes.verificarEstadoGlobal(List.of(pista), null);

        boolean bloqueouSegundoAviao = false;
        try {
            pista.ocupar("G3 1450", TipoOperacao.DECOLAGEM);
        } catch (ExcecaoPistaOcupada e) {
            bloqueouSegundoAviao = true;
        }
        assert bloqueouSegundoAviao : "Deveria lançar ExcecaoPistaOcupada ao tentar ocupar pista já ocupada.";
        pista.liberar("AD 2774");
        VerificadorInvariantes.verificarEstadoGlobal(List.of(pista), null);
    }

    private static void teste2LiberacaoPista() throws Exception {
        Pista pista = new Pista("01", false);
        pista.ocupar("LA 3301", TipoOperacao.DECOLAGEM);
        assert !pista.estaLivre() : "Pista deveria estar ocupada.";

        boolean bloqueouTerceiro = false;
        try {
            pista.liberar("AD 9999");
        } catch (ExcecaoPistaJaLivre e) {
            bloqueouTerceiro = true;
        }
        assert bloqueouTerceiro : "Não deve permitir que outro avião libere a pista.";

        pista.liberar("LA 3301");
        assert pista.estaLivre() : "Pista deveria retornar ao estado LIVRE.";

        boolean bloqueouDuplaLiberacao = false;
        try {
            pista.liberar("LA 3301");
        } catch (ExcecaoPistaJaLivre e) {
            bloqueouDuplaLiberacao = true;
        }
        assert bloqueouDuplaLiberacao : "Deveria lançar ExcecaoPistaJaLivre na dupla liberação.";
    }

    private static void teste3SolicitacaoPouso() throws Exception {
        ConfiguracaoSimulacao cfg = criarConfiguracaoTeste(1, 1, 0, PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING, 3, 2000, false);
        ControleConcorrencia ctrl = new ControleConcorrencia(false);
        Pista pista = new Pista("01", false);
        TorreControle torre = new TorreControle(cfg, List.of(pista), new RegistroEventos(10), new EstatisticasAeroporto(), ctrl);

        Pista alocada = torre.solicitarOperacao("AD 2774", TipoOperacao.POUSO);
        assert alocada != null && "01".equals(alocada.getIdentificador()) : "Pouso deveria receber a Pista 01.";
        assert alocada.obterRetrato(100).estado() == EstadoPista.OCUPADA : "Pista 01 deveria estar ocupada.";
        torre.liberarPista("AD 2774", alocada);
        assert alocada.estaLivre() : "Pista 01 deveria estar livre após pouso.";
    }

    private static void teste4SolicitacaoDecolagem() throws Exception {
        ConfiguracaoSimulacao cfg = criarConfiguracaoTeste(1, 0, 1, PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING, 3, 2000, false);
        ControleConcorrencia ctrl = new ControleConcorrencia(false);
        Pista pista = new Pista("01", false);
        TorreControle torre = new TorreControle(cfg, List.of(pista), new RegistroEventos(10), new EstatisticasAeroporto(), ctrl);

        Pista alocada = torre.solicitarOperacao("G3 1450", TipoOperacao.DECOLAGEM);
        assert alocada != null && "01".equals(alocada.getIdentificador()) : "Decolagem deveria receber a Pista 01.";
        torre.liberarPista("G3 1450", alocada);
        assert alocada.estaLivre() : "Pista 01 deveria estar livre após decolagem.";
    }

    private static void teste5FuncionamentoFilas() throws Exception {
        ConfiguracaoSimulacao cfg = criarConfiguracaoTeste(1, 2, 2, PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING, 3, 5000, false);
        ControleConcorrencia ctrl = new ControleConcorrencia(false);
        Pista pista = new Pista("01", false);
        TorreControle torre = new TorreControle(cfg, List.of(pista), new RegistroEventos(20), new EstatisticasAeroporto(), ctrl);

        Pista p1 = torre.solicitarOperacao("AD 1001", TipoOperacao.POUSO);

        Thread t2 = new Thread(() -> {
            try {
                Pista p = torre.solicitarOperacao("AD 1002", TipoOperacao.POUSO);
                if (p != null) torre.liberarPista("AD 1002", p);
            } catch (Exception ignored) {}
        });
        Thread t3 = new Thread(() -> {
            try {
                Pista p = torre.solicitarOperacao("G3 2001", TipoOperacao.DECOLAGEM);
                if (p != null) torre.liberarPista("G3 2001", p);
            } catch (Exception ignored) {}
        });

        t2.start();
        t3.start();
        Thread.sleep(80);

        TorreControle.RetratoTorre retrato = torre.obterRetrato();
        assert retrato.filaPousos().size() == 1 : "Deveria haver 1 avião na fila de pousos.";
        assert retrato.filaDecolagens().size() == 1 : "Deveria haver 1 avião na fila de decolagens.";

        torre.liberarPista("AD 1001", p1);
        t2.join(2000);
        t3.join(2000);

        TorreControle.RetratoTorre retratoFinal = torre.obterRetrato();
        assert retratoFinal.filaPousos().isEmpty() && retratoFinal.filaDecolagens().isEmpty()
            : "Ambas as filas deveriam estar vazias após atender todos os aviões.";
    }

    private static void teste6PoliticaPrioridade() throws Exception {
        ConfiguracaoSimulacao cfg = criarConfiguracaoTeste(1, 2, 2, PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING, 3, 5000, false);
        ControleConcorrencia ctrl = new ControleConcorrencia(false);
        Pista pista = new Pista("01", false);
        TorreControle torre = new TorreControle(cfg, List.of(pista), new RegistroEventos(20), new EstatisticasAeroporto(), ctrl);

        Pista ocupada = torre.solicitarOperacao("AD 1000", TipoOperacao.POUSO);
        List<String> ordem = Collections.synchronizedList(new ArrayList<>());

        Thread dec = new Thread(() -> {
            try {
                Pista p = torre.solicitarOperacao("G3 2000", TipoOperacao.DECOLAGEM);
                ordem.add("DECOLAGEM");
                torre.liberarPista("G3 2000", p);
            } catch (Exception ignored) {}
        });

        Thread pouso = new Thread(() -> {
            try {
                Pista p = torre.solicitarOperacao("LA 3000", TipoOperacao.POUSO);
                ordem.add("POUSO");
                torre.liberarPista("LA 3000", p);
            } catch (Exception ignored) {}
        });

        dec.start();
        Thread.sleep(40);
        pouso.start();
        Thread.sleep(40);

        torre.liberarPista("AD 1000", ocupada);
        dec.join(2000);
        pouso.join(2000);

        assert ordem.size() == 2 : "Ambos os aviões deveriam ter sido atendidos.";
        assert "POUSO".equals(ordem.get(0)) : "Política deve priorizar pouso quando dentro da cota.";
    }

    private static void teste7MultiplosAvioesConcorrentes() throws Exception {
        ConfiguracaoSimulacao cfgTeste = new ConfiguracaoSimulacao(
            "Estresse Concorrente",
            2, 4, 4, 5000, 40, 35, 30,
            PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING,
            10, 3, 300, false, 20
        );

        Aeroporto aeroporto = new Aeroporto(cfgTeste);
        aeroporto.iniciarSimulacao();

        for (int i = 0; i < 25; i++) {
            VerificadorInvariantes.verificarEstadoGlobal(aeroporto.getPistas(), aeroporto.getAvioes());
            Thread.sleep(30);
        }

        aeroporto.encerrarSimulacaoComSeguranca();
        VerificadorInvariantes.verificarEstadoGlobal(aeroporto.getPistas(), aeroporto.getAvioes());

        assert aeroporto.getControleConcorrencia().getFalhasConcorrenciaDetectadas() == 0
            : "Nenhuma falha de concorrência deve ocorrer no modo seguro.";
        EstatisticasAeroporto.ResumoEstatisticas resumo = aeroporto.getEstatisticas().gerarResumo();
        assert (resumo.totalPousosConcluidos() + resumo.totalDecolagensConcluidas()) > 0
            : "Operações deveriam ter sido concluídas.";
    }

    private static void teste8DeteccaoRaceCondition() throws Exception {
        Pista pistaSemTrava = new Pista("01", true);
        int totalThreads = 6;
        // CountDownLatch atua como barreira de largada simultânea para forçar colisão real
        CountDownLatch largada = new CountDownLatch(1);
        CountDownLatch fim = new CountDownLatch(totalThreads);
        AtomicInteger colisoesDetectadas = new AtomicInteger(0);

        for (int i = 0; i < totalThreads; i++) {
            final String idAviao = "AD " + (2000 + i);
            new Thread(() -> {
                try {
                    largada.await();
                    pistaSemTrava.ocupar(idAviao, TipoOperacao.POUSO);
                    Thread.sleep(30);
                    pistaSemTrava.liberar(idAviao);
                } catch (ExcecaoConcorrenciaAeroporto e) {
                    colisoesDetectadas.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    fim.countDown();
                }
            }).start();
        }

        largada.countDown();
        assert fim.await(3, TimeUnit.SECONDS) : "Threads do teste de race condition deveriam finalizar.";
        assert colisoesDetectadas.get() > 0
            : "Modo de falha deve reproduzir e detectar pelo menos uma condição de corrida.";
    }

    private static void teste9AusenciaStarvation() throws Exception {
        ConfiguracaoSimulacao cfg = criarConfiguracaoTeste(1, 5, 1, PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING, 2, 150, false);
        ControleConcorrencia ctrl = new ControleConcorrencia(false);
        Pista pista = new Pista("01", false);
        TorreControle torre = new TorreControle(cfg, List.of(pista), new RegistroEventos(30), new EstatisticasAeroporto(), ctrl);

        List<String> historicoAtendimento = Collections.synchronizedList(new ArrayList<>());

        Thread threadDecolagem = new Thread(() -> {
            try {
                Pista p = torre.solicitarOperacao("G3 1450", TipoOperacao.DECOLAGEM);
                historicoAtendimento.add("DECOLAGEM");
                Thread.sleep(25);
                torre.liberarPista("G3 1450", p);
            } catch (Exception ignored) {}
        });

        List<Thread> threadsPouso = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            final String voo = "AD 300" + i;
            threadsPouso.add(new Thread(() -> {
                try {
                    Pista p = torre.solicitarOperacao(voo, TipoOperacao.POUSO);
                    historicoAtendimento.add("POUSO");
                    Thread.sleep(25);
                    torre.liberarPista(voo, p);
                } catch (Exception ignored) {}
            }));
        }

        threadDecolagem.start();
        Thread.sleep(20);
        for (Thread t : threadsPouso) {
            t.start();
            Thread.sleep(10);
        }

        threadDecolagem.join(3000);
        for (Thread t : threadsPouso) {
            t.join(3000);
        }

        assert historicoAtendimento.contains("DECOLAGEM")
            : "Decolagem não pode sofrer starvation mesmo sob rajada contínua de pousos.";
        int indiceDecolagem = historicoAtendimento.indexOf("DECOLAGEM");
        assert indiceDecolagem <= 2
            : "Decolagem deveria ser atendida no máximo após a cota de 2 pousos consecutivos. Posição: " + indiceDecolagem;
    }

    private static void teste10EncerramentoSeguro() throws Exception {
        ConfiguracaoSimulacao cfg = criarConfiguracaoTeste(2, 4, 4, PoliticaEscalonamento.ALTERNANCIA_EQUILIBRADA, 2, 1000, false);
        Aeroporto aeroporto = new Aeroporto(cfg);
        aeroporto.iniciarSimulacao();
        Thread.sleep(250);

        aeroporto.encerrarSimulacaoComSeguranca();

        for (Aviao aviao : aeroporto.getAvioes()) {
            assert aviao.getEstadoAtual().name().equals("ENCERRADO")
                : "Todos os aviões devem alcançar o estado terminal ENCERRADO.";
        }
        for (Pista pista : aeroporto.getPistas()) {
            assert pista.estaLivre()
                : "Todas as pistas devem estar livres após o encerramento gracioso.";
        }
    }

    private static void teste11ConfiguracaoExternaEDelays() throws Exception {
        ConfiguracaoSimulacao padrao = CarregadorConfiguracao.carregarDeArquivo("config/configuracao.properties");
        assert padrao.getIntervaloAtualizacaoPainelMs() >= 50L
            : "Configuração padrão deve definir intervalo de atualização válido (>= 50 ms).";

        ConfiguracaoSimulacao c1 = CarregadorConfiguracao.carregarDeArquivo("config/c1.properties");
        assert c1.getQuantidadePistas() == 2 && c1.getQuantidadeAvioesPousando() == 3 && c1.getQuantidadeAvioesDecolando() == 3
            : "Cenário C1 deve ter 2 pistas, 3 pousos e 3 decolagens.";
        assert c1.getIntervaloEntreOperacoesMs() > 0 && c1.getTempoOperacaoPousoMs() > 0
            : "Delays de operação e intervalo entre operações devem estar configurados no mesmo arquivo.";

        ConfiguracaoSimulacao c2 = CarregadorConfiguracao.carregarDeArquivo("config/c2.properties");
        assert c2.getQuantidadePistas() == 1 && c2.getQuantidadeAvioesPousando() == 4 && c2.getQuantidadeAvioesDecolando() == 0
            : "Cenário C2 deve ter 1 pista, 4 pousos e 0 decolagens.";
    }

    private static ConfiguracaoSimulacao criarConfiguracaoTeste(
            int pistas,
            int pousando,
            int decolando,
            PoliticaEscalonamento politica,
            int limiteConsecutivos,
            long tempoAntiStarvationMs,
            boolean modoFalha) throws Exception {
        return new ConfiguracaoSimulacao(
            "Teste Automatizado",
            pistas,
            pousando,
            decolando,
            5000,
            30,
            30,
            20,
            politica,
            10,
            limiteConsecutivos,
            tempoAntiStarvationMs,
            modoFalha,
            20
        );
    }
}