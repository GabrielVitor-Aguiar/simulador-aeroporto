package aeroporto;

import aviao.Aviao;
import aviao.TipoOperacao;
import concorrencia.ControleConcorrencia;
import configuracao.ConfiguracaoSimulacao;
import eventos.EstatisticasAeroporto;
import eventos.EventoSimulacao;
import eventos.RegistroEventos;
import painel.PainelControle;
import pista.Pista;
import torre.TorreControle;
import java.util.concurrent.atomic.AtomicBoolean;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Orquestrador principal do aeroporto: instancia recursos compartilhados,
 * dispara as threads concorrentes de aviões e painel, gerencia o shutdown
 * controlado e emite o relatório consolidado da simulação.
 */
public class Aeroporto {

    private static final String[] PREFIXOS_COMPANHIAS = {"AD", "G3", "LA"};
    private static final String[] DESTINOS_BRASIL = {
        "GRU (Guarulhos)", "CGH (Congonhas)", "GIG (Galeão)",
        "BSB (Brasília)", "REC (Recife)", "CNF (Confins)",
        "POA (Porto Alegre)", "SSA (Salvador)", "CWB (Curitiba)"
    };

    private final ConfiguracaoSimulacao configuracao;
    private final ControleConcorrencia controleConcorrencia;
    private final RegistroEventos registroEventos;
    private final EstatisticasAeroporto estatisticas;
    private final List<Pista> pistas;
    private final TorreControle torreControle;
    private final List<Aviao> avioes;
    private final List<Thread> threadsExecucao;
    private final PainelControle painelControle;
    private final AtomicBoolean relatorioJaImpresso = new AtomicBoolean(false);

    public Aeroporto(ConfiguracaoSimulacao configuracao) {
        this.configuracao = configuracao;
        this.controleConcorrencia = new ControleConcorrencia(configuracao.isModoDemonstracaoFalhas());
        this.registroEventos = new RegistroEventos(configuracao.getQuantidadeMaximaEventos());
        this.estatisticas = new EstatisticasAeroporto();

        this.pistas = criarPistas(configuracao);
        this.torreControle = new TorreControle(
            configuracao,
            this.pistas,
            this.registroEventos,
            this.estatisticas,
            this.controleConcorrencia
        );
        this.avioes = criarAvioes(configuracao);
        this.painelControle = new PainelControle(
            configuracao,
            this.pistas,
            this.avioes,
            this.torreControle,
            this.registroEventos,
            this.estatisticas,
            this.controleConcorrencia
        );
        this.threadsExecucao = new ArrayList<>();
    }

    private List<Pista> criarPistas(ConfiguracaoSimulacao cfg) {
        List<Pista> lista = new ArrayList<>(cfg.getQuantidadePistas());
        for (int i = 1; i <= cfg.getQuantidadePistas(); i++) {
            String idPista = String.format("%02d", i);
            lista.add(new Pista(idPista, cfg.isModoDemonstracaoFalhas()));
        }
        return lista;
    }

    private List<Aviao> criarAvioes(ConfiguracaoSimulacao cfg) {
        List<Aviao> lista = new ArrayList<>(cfg.getTotalAvioes());
        int indiceVoo = 0;

        for (int i = 0; i < cfg.getQuantidadeAvioesPousando(); i++) {
            lista.add(instanciarAviao(indiceVoo++, TipoOperacao.POUSO));
        }
        for (int i = 0; i < cfg.getQuantidadeAvioesDecolando(); i++) {
            lista.add(instanciarAviao(indiceVoo++, TipoOperacao.DECOLAGEM));
        }
        return lista;
    }

    private Aviao instanciarAviao(int indice, TipoOperacao operacaoInicial) {
        String cia = PREFIXOS_COMPANHIAS[indice % PREFIXOS_COMPANHIAS.length];
        int numeroVoo = 1450 + (indice * 317) % 8000;
        String codigoVoo = String.format("%s %04d", cia, numeroVoo);
        String destino = DESTINOS_BRASIL[indice % DESTINOS_BRASIL.length];

        return new Aviao(
            codigoVoo,
            destino,
            operacaoInicial,
            torreControle,
            configuracao,
            registroEventos,
            estatisticas,
            controleConcorrencia
        );
    }

    /**
     * Inicia todas as threads da simulação (aviões e painel de controle).
     */
    public void iniciarSimulacao() {
        int totalThreads = avioes.size() + 1; // aviões + painel
        controleConcorrencia.registrarQuantidadeThreads(totalThreads);

        registroEventos.registrarInfo("AEROPORTO", "Iniciando simulação: " + configuracao.getNomeCenario());

        for (Aviao aviao : avioes) {
            Thread threadAviao = new Thread(aviao, "Thread-Aviao-" + aviao.getIdentificador());
            threadsExecucao.add(threadAviao);
            threadAviao.start();
        }

        Thread threadPainel = new Thread(painelControle, "Thread-PainelControle");
        threadsExecucao.add(threadPainel);
        threadPainel.start();
    }

    /**
     * Executa o encerramento controlado e gracioso da simulação:
     * 1. Sinaliza parada via AtomicBoolean.
     * 2. Acorda threads bloqueadas nas filas da torre.
     * 3. Interrompe sleeps ociosos.
     * 4. Aguarda finalização via CountDownLatch.
     */
    public void encerrarSimulacaoComSeguranca() {
        if (!controleConcorrencia.solicitarEncerramento()) {
            return; // Já encerrado anteriormente
        }

        registroEventos.registrarInfo("AEROPORTO", "Encerramento solicitado pelo operador. Finalizando operações...");
        torreControle.despertarTodosParaEncerramento();

        for (Thread t : threadsExecucao) {
            t.interrupt();
        }

        try {
            long tempoMaximoEsperaMs = Math.max(
                configuracao.getTempoOperacaoPousoMs(),
                configuracao.getTempoOperacaoDecolagemMs()
            ) + 3000L;
            controleConcorrencia.aguardarEncerramentoThreads(tempoMaximoEsperaMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Exibe o relatório consolidado pós-execução com métricas e gráfico textual das pistas.
     */
    public void imprimirRelatorioFinal() {
        if (!relatorioJaImpresso.compareAndSet(false, true)) {
            return;
        }   
        Duration duracaoTotal = controleConcorrencia.getTempoDecorrido();
        long tempoTotalMs = Math.max(1L, duracaoTotal.toMillis());
        EstatisticasAeroporto.ResumoEstatisticas resumo = estatisticas.gerarResumo();
        List<EventoSimulacao> alertas = registroEventos.obterOcorrenciasCriticas();

        System.out.println("\n========================================================================================");
        System.out.println(" RELATÓRIO FINAL DA SIMULAÇÃO DO AEROPORTO");
        System.out.println("========================================================================================");
        System.out.printf(" Cenário Executado            : %s%n", configuracao.getNomeCenario());
        System.out.printf(" Duração Total                : %.2f segundos%n", tempoTotalMs / 1000.0);
        System.out.printf(" Política de Escalonamento    : %s%n", configuracao.getPoliticaPrioridade().getDescricao());
        System.out.printf(" Total de Pousos Concluídos   : %d (Solicitações: %d)%n",
            resumo.totalPousosConcluidos(), resumo.totalSolicitacoesPouso());
        System.out.printf(" Total de Decolagens Concl.   : %d (Solicitações: %d)%n",
            resumo.totalDecolagensConcluidas(), resumo.totalSolicitacoesDecolagem());
        System.out.printf(" Tempo Médio Espera (Pouso)   : %.2f ms%n", resumo.tempoMedioEsperaPousoMs());
        System.out.printf(" Tempo Médio Espera (Decol.)  : %.2f ms%n", resumo.tempoMedioEsperaDecolagemMs());
        System.out.printf(" Maior Espera Registrada      : %d ms (%s)%n",
            resumo.maiorTempoEsperaRegistradoMs(), resumo.aviaoMaiorEsperaRegistrada());
        System.out.printf(" Falhas de Concorrência       : %d%n",
            controleConcorrencia.getFalhasConcorrenciaDetectadas());
        System.out.println("----------------------------------------------------------------------------------------");
        System.out.println(" UTILIZAÇÃO DAS PISTAS (GRÁFICO TEXTUAL):");

        for (Pista pista : pistas) {
            Pista.RetratoPista rp = pista.obterRetrato(tempoTotalMs);
            String barra = gerarBarraGrafica(rp.percentualUtilizacao(), 30);
            System.out.printf("  Pista %s | %-30s | %5.1f%% (%d operações | %d ms ocupada)%n",
                rp.identificador(), barra, rp.percentualUtilizacao(),
                rp.totalOperacoesRealizadas(), rp.tempoTotalOcupadaMs());
        }

        if (!alertas.isEmpty()) {
            System.out.println("----------------------------------------------------------------------------------------");
            System.out.println(" RESUMO DAS EXCEÇÕES / ALERTAS DE CONCORRÊNCIA DETECTADOS:");
            for (EventoSimulacao alerta : alertas) {
                System.out.println("  * " + alerta);
            }
        }
        System.out.println("========================================================================================\n");
    }

    private String gerarBarraGrafica(double percentual, int largura) {
        int preenchido = (int) Math.round((Math.min(100.0, Math.max(0.0, percentual)) / 100.0) * largura);
        return "#".repeat(preenchido) + "-".repeat(largura - preenchido);
    }

    public List<Pista> getPistas() {
        return pistas;
    }

    public List<Aviao> getAvioes() {
        return avioes;
    }

    public TorreControle getTorreControle() {
        return torreControle;
    }

    public ControleConcorrencia getControleConcorrencia() {
        return controleConcorrencia;
    }

    public EstatisticasAeroporto getEstatisticas() {
        return estatisticas;
    }

    public RegistroEventos getRegistroEventos() {
        return registroEventos;
    }
}