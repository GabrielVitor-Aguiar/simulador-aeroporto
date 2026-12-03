package aviao;

import concorrencia.ControleConcorrencia;
import configuracao.ConfiguracaoSimulacao;
import eventos.EstatisticasAeroporto;
import eventos.RegistroEventos;
import excecoes.ExcecaoConcorrenciaAeroporto;
import excecoes.ExcecaoOperacaoSemAutorizacao;
import pista.Pista;
import torre.TorreControle;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Representa um avião concorrente e independente executado em sua própria thread.
 *
 * CONCEITO DE CONCORRÊNCIA:
 * - Os atributos {@code estadoAtual} e {@code pistaAtual} são declarados {@code volatile}
 *   para garantir visibilidade imediata entre núcleos de CPU quando lidos pelo PainelControle.
 * - O protocolo de uso da pista segue rigorosamente o ciclo:
 *   Solicitar (acquire) -> Operar fora de locks (paralelismo real) -> Liberar no finally (release).
 */
public class Aviao implements Runnable {

    private static final DateTimeFormatter FORMATADOR_HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final String identificador;
    private final String destinoOperacao;
    private final TorreControle torreControle;
    private final ConfiguracaoSimulacao configuracao;
    private final RegistroEventos registroEventos;
    private final EstatisticasAeroporto estatisticas;
    private final ControleConcorrencia controleConcorrencia;

    private volatile EstadoAviao estadoAtual;
    private volatile TipoOperacao proximaOperacao;
    private volatile String pistaAtual;

    private final List<String> historicoOperacoes;
    private final ReentrantLock travaHistorico;

    public Aviao(
            String identificador,
            String destinoOperacao,
            TipoOperacao operacaoInicial,
            TorreControle torreControle,
            ConfiguracaoSimulacao configuracao,
            RegistroEventos registroEventos,
            EstatisticasAeroporto estatisticas,
            ControleConcorrencia controleConcorrencia) {
        this.identificador = identificador;
        this.destinoOperacao = destinoOperacao;
        this.proximaOperacao = operacaoInicial;
        this.torreControle = torreControle;
        this.configuracao = configuracao;
        this.registroEventos = registroEventos;
        this.estatisticas = estatisticas;
        this.controleConcorrencia = controleConcorrencia;

        this.estadoAtual = (operacaoInicial == TipoOperacao.POUSO)
            ? EstadoAviao.AGUARDANDO_AUTORIZACAO_POUSO
            : EstadoAviao.AGUARDANDO_AUTORIZACAO_DECOLAGEM;
        this.pistaAtual = null;
        this.historicoOperacoes = new ArrayList<>();
        this.travaHistorico = new ReentrantLock();
    }

    @Override
    public void run() {
        registrarHistorico("Iniciou operação no espaço aéreo/pátio com intenção de " + proximaOperacao.getDescricao());

        try {
            while (controleConcorrencia.estaExecutando() && !Thread.currentThread().isInterrupted()) {
                TipoOperacao operacaoCorrente = this.proximaOperacao;

                this.estadoAtual = (operacaoCorrente == TipoOperacao.POUSO)
                    ? EstadoAviao.AGUARDANDO_AUTORIZACAO_POUSO
                    : EstadoAviao.AGUARDANDO_AUTORIZACAO_DECOLAGEM;

                // 1. Solicitar autorização à torre (equivalente ao acquire() / P() de um semáforo)
                // PROTEÇÃO DE CONCORRÊNCIA (Aviao): remover a chamada bloqueante solicitarOperacao()
                // e acessar uma pista diretamente faz ExcecaoOperacaoSemAutorizacao ser lançada.
                Pista pistaAutorizada = torreControle.solicitarOperacao(identificador, operacaoCorrente);

                if (pistaAutorizada == null || !controleConcorrencia.estaExecutando()) {
                    if (pistaAutorizada != null) {
                        torreControle.liberarPista(identificador, pistaAutorizada);
                    }
                    break;
                }

                // 2. Validar posse explícita antes de iniciar a manobra na pista
                validarPossePistaAntesDeOperar(pistaAutorizada, operacaoCorrente);

                this.pistaAtual = pistaAutorizada.getIdentificador();
                this.estadoAtual = (operacaoCorrente == TipoOperacao.POUSO)
                    ? EstadoAviao.POUSANDO
                    : EstadoAviao.DECOLANDO;

                long duracaoOperacaoMs = (operacaoCorrente == TipoOperacao.POUSO)
                    ? configuracao.getTempoOperacaoPousoMs()
                    : configuracao.getTempoOperacaoDecolagemMs();

                registroEventos.registrarInfo(
                    identificador,
                    String.format("Executando %s na Pista %s (destino: %s)",
                        operacaoCorrente.getDescricao().toUpperCase(),
                        pistaAutorizada.getIdentificador(),
                        destinoOperacao)
                );

                // 3. SEÇÃO NÃO-CRÍTICA (Paralelismo Real):
                // A manobra (Thread.sleep) ocorre FORA dos locks da Torre e da Pista.
                // Havendo 2 pistas, dois aviões pousam/decolam simultaneamente em paralelo real.
                try {
                    Thread.sleep(duracaoOperacaoMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    // 4. Equivale ao release() / V() obrigatório: libera a pista mesmo sob interrupção
                    torreControle.liberarPista(identificador, pistaAutorizada);
                    this.pistaAtual = null;
                }

                estatisticas.registrarOperacaoConcluida(operacaoCorrente);
                registrarHistorico(String.format("Concluiu %s na Pista %s",
                    operacaoCorrente.getDescricao(), pistaAutorizada.getIdentificador()));

                if (!controleConcorrencia.estaExecutando() || Thread.currentThread().isInterrupted()) {
                    break;
                }

                // 5. Preparar próxima fase do ciclo contínuo (Pouso -> Solo -> Decolagem -> Voo -> Pouso)
                if (operacaoCorrente == TipoOperacao.POUSO) {
                    this.estadoAtual = EstadoAviao.EM_SOLO_PREPARANDO;
                    this.proximaOperacao = TipoOperacao.DECOLAGEM;
                } else {
                    this.estadoAtual = EstadoAviao.EM_VOO_CRUZEIRO;
                    this.proximaOperacao = TipoOperacao.POUSO;
                }

                long tempoEsperaTotalMs = configuracao.getIntervaloEntreOperacoesMs()
                    + configuracao.getTempoEsperaEntreSolicitacoesMs();

                if (tempoEsperaTotalMs > 0) {
                    try {
                        Thread.sleep(tempoEsperaTotalMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExcecaoConcorrenciaAeroporto e) {
            controleConcorrencia.registrarFalhaConcorrenciaDetectada();
            registroEventos.registrarAlerta(identificador, e.getMessage());
            registrarHistorico("FALHA DE CONCORRÊNCIA DETECTADA: " + e.getMessage());
        } finally {
            this.pistaAtual = null;
            this.estadoAtual = EstadoAviao.ENCERRADO;
            registrarHistorico("Ciclo encerrado com segurança.");
            controleConcorrencia.notificarThreadEncerrada();
        }
    }

    /**
     * Verifica explicitamente que a pista recebida está realmente alocada para este avião.
     */
    private void validarPossePistaAntesDeOperar(Pista pista, TipoOperacao operacao)
            throws ExcecaoOperacaoSemAutorizacao {
        if (pista == null) {
            throw new ExcecaoOperacaoSemAutorizacao(identificador, operacao.getDescricao());
        }
        Pista.RetratoPista retrato = pista.obterRetrato(0L);
        if (!identificador.equals(retrato.aviaoOcupante())) {
            throw new ExcecaoOperacaoSemAutorizacao(identificador, operacao.getDescricao());
        }
        assert identificador.equals(retrato.aviaoOcupante())
            : "Asserção violada no Avião " + identificador + ": manobra iniciada sem posse válida da pista.";
    }

    private void registrarHistorico(String descricao) {
        travaHistorico.lock();
        try {
            historicoOperacoes.add(String.format("[%s] %s", LocalTime.now().format(FORMATADOR_HORA), descricao));
        } finally {
            travaHistorico.unlock();
        }
    }

    public String getIdentificador() {
        return identificador;
    }

    public String getDestinoOperacao() {
        return destinoOperacao;
    }

    public EstadoAviao getEstadoAtual() {
        return estadoAtual;
    }

    public String getPistaAtual() {
        return pistaAtual;
    }

    public List<String> getHistoricoOperacoes() {
        travaHistorico.lock();
        try {
            return List.copyOf(historicoOperacoes);
        } finally {
            travaHistorico.unlock();
        }
    }
}