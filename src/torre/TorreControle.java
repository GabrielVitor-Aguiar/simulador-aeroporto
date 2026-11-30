package torre;

import aviao.TipoOperacao;
import concorrencia.ControleConcorrencia;
import configuracao.ConfiguracaoSimulacao;
import eventos.EstatisticasAeroporto;
import eventos.RegistroEventos;
import excecoes.ExcecaoAutorizacaoDuplicada;
import excecoes.ExcecaoConcorrenciaAeroporto;
import excecoes.ExcecaoInconsistenciaEstado;
import pista.Pista;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Coordenadora central (Monitor) do aeroporto.
 * Gerencia as filas de pouso e decolagem, aplica políticas explícitas anti-starvation,
 * aloca pistas livres atomicamente e mantém a consistência global do sistema.
 */
public class TorreControle {

    private final ConfiguracaoSimulacao configuracao;
    private final List<Pista> pistas;
    private final RegistroEventos registroEventos;
    private final EstatisticasAeroporto estatisticas;
    private final ControleConcorrencia controleConcorrencia;

    private final ReentrantLock travaTorre;
    private final Deque<SolicitacaoVoo> filaPousos;
    private final Deque<SolicitacaoVoo> filaDecolagens;
    private final Map<String, String> autorizacoesAtivasPorAviao;

    private long contadorSequencialSolicitacoes;
    private int pousosConsecutivosAtendidos;
    private TipoOperacao ultimoTipoAtendido;

    public TorreControle(
            ConfiguracaoSimulacao configuracao,
            List<Pista> pistas,
            RegistroEventos registroEventos,
            EstatisticasAeroporto estatisticas,
            ControleConcorrencia controleConcorrencia) {
        this.configuracao = configuracao;
        this.pistas = List.copyOf(pistas);
        this.registroEventos = registroEventos;
        this.estatisticas = estatisticas;
        this.controleConcorrencia = controleConcorrencia;

        // Lock justo (fair = true) evita preterição indefinida de threads na entrada do monitor
        this.travaTorre = new ReentrantLock(true);
        this.filaPousos = new ArrayDeque<>();
        this.filaDecolagens = new ArrayDeque<>();
        this.autorizacoesAtivasPorAviao = new HashMap<>();

        this.contadorSequencialSolicitacoes = 0L;
        this.pousosConsecutivosAtendidos = 0;
        this.ultimoTipoAtendido = null;
    }

    /**
     * Registra uma solicitação de pouso ou decolagem e bloqueia o avião de forma
     * eficiente até que uma pista seja alocada ou a simulação seja encerrada.
     *
     * @return A {@link Pista} autorizada para uso exclusivo, ou {@code null} se a simulação foi encerrada.
     */
    public Pista solicitarOperacao(String identificadorAviao, TipoOperacao tipo)
            throws InterruptedException, ExcecaoConcorrenciaAeroporto {

        if (!controleConcorrencia.estaExecutando()) {
            return null;
        }

        // No modo de demonstração acadêmica de falhas, os aviões disputam diretamente
        // a pista sem a proteção coordenada da torre, reproduzindo uma race condition real.
        if (configuracao.isModoDemonstracaoFalhas()) {
            estatisticas.registrarNovaSolicitacao(tipo);
            registroEventos.registrarInfo(
                identificadorAviao,
                "[MODO FALHA] Tentando ocupar Pista 01 diretamente sem trava de despacho"
            );
            Pista pistaAlvo = pistas.get(0);
            while (controleConcorrencia.estaExecutando() && !Thread.currentThread().isInterrupted()) {
                if (pistaAlvo.estaLivre()) {
                    pistaAlvo.ocupar(identificadorAviao, tipo);
                    travaTorre.lock();
                    try {
                        autorizacoesAtivasPorAviao.put(identificadorAviao, pistaAlvo.getIdentificador());
                    } finally {
                        travaTorre.unlock();
                    }
                    estatisticas.registrarAutorizacaoConcedida(identificadorAviao, tipo, 0L);
                    return pistaAlvo;
                }
                Thread.sleep(10);
            }
            return null;
        }

        // PROTEÇÃO DE CONCORRÊNCIA (TorreControle): comentar 'travaTorre.lock()' e 'travaTorre.unlock()'
        // desativa a exclusão mútua das filas e do despacho, provocando IllegalMonitorStateException,
        // ExcecaoAutorizacaoDuplicada ou ExcecaoPistaOcupada.
        travaTorre.lock();
        try {
            if (!controleConcorrencia.estaExecutando()) {
                return null;
            }

            if (autorizacoesAtivasPorAviao.containsKey(identificadorAviao)) {
                String pistaJaAtiva = autorizacoesAtivasPorAviao.get(identificadorAviao);
                throw new ExcecaoAutorizacaoDuplicada(identificadorAviao, pistaJaAtiva, "NOVA_SOLICITACAO");
            }

            contadorSequencialSolicitacoes++;
            SolicitacaoVoo solicitacao = new SolicitacaoVoo(
                contadorSequencialSolicitacoes,
                identificadorAviao,
                tipo,
                travaTorre
            );

            if (tipo == TipoOperacao.POUSO) {
                filaPousos.addLast(solicitacao);
            } else {
                filaDecolagens.addLast(solicitacao);
            }

            estatisticas.registrarNovaSolicitacao(tipo);
            registroEventos.registrarInfo(
                identificadorAviao,
                "Solicitou autorização para " + tipo.getDescricao().toUpperCase()
            );

            // Tenta atender imediatamente caso já exista pista livre
            tentarDespacharProximos();

            // Aguarda em laço protegido contra despertar espúrio (spurious wakeup)
            while (!solicitacao.isAutorizada()
                    && !solicitacao.isCancelada()
                    && controleConcorrencia.estaExecutando()) {
                solicitacao.aguardarSinal();
            }

            if (solicitacao.isAutorizada()) {
                return solicitacao.getPistaDesignada();
            }

            // Remove da fila se ainda estiver pendente devido ao encerramento
            filaPousos.remove(solicitacao);
            filaDecolagens.remove(solicitacao);
            return null;
        } finally {
            travaTorre.unlock();
        }
    }

    /**
     * Libera a pista ocupada pelo avião e imediatamente escalona a próxima aeronave
     * aguardando nas filas. Mantém a hierarquia estrita de locks: TorreControle -> Pista.
     */
    public void liberarPista(String identificadorAviao, Pista pista) throws ExcecaoConcorrenciaAeroporto {
        // PROTEÇÃO DE CONCORRÊNCIA (TorreControle): garante atomicidade entre liberação e próximo despacho.
        travaTorre.lock();
        try {
            String pistaRegistrada = autorizacoesAtivasPorAviao.get(identificadorAviao);
            if (pistaRegistrada == null || !pistaRegistrada.equals(pista.getIdentificador())) {
                throw new ExcecaoInconsistenciaEstado(
                    String.format("Avião %s tentou liberar pista %s, mas registro ativo na torre é %s.",
                        identificadorAviao, pista.getIdentificador(), pistaRegistrada),
                    "Consistência de Autorizações Ativas (TorreControle.liberarPista)"
                );
            }

            pista.liberar(identificadorAviao);
            autorizacoesAtivasPorAviao.remove(identificadorAviao);

            registroEventos.registrarInfo(
                identificadorAviao,
                "Liberou a Pista " + pista.getIdentificador()
            );

            tentarDespacharProximos();
        } finally {
            travaTorre.unlock();
        }
    }

    /**
     * Aloca pistas livres para as próximas solicitações elegíveis de acordo com a política
     * de escalonamento configurada. Deve ser executado com {@code travaTorre} retida.
     */
    private void tentarDespacharProximos() throws ExcecaoConcorrenciaAeroporto {
        assert travaTorre.isHeldByCurrentThread()
            : "Asserção violada na TorreControle: despacho executado sem deter travaTorre.";

        if (!controleConcorrencia.estaExecutando()) {
            return;
        }

        for (Pista pista : pistas) {
            if (filaPousos.isEmpty() && filaDecolagens.isEmpty()) {
                break;
            }
            if (!pista.estaLivre()) {
                continue;
            }

            SolicitacaoVoo proxima = selecionarProximaSolicitacao();
            if (proxima == null) {
                break;
            }

            String aviao = proxima.getIdentificadorAviao();
            if (autorizacoesAtivasPorAviao.containsKey(aviao)) {
                throw new ExcecaoAutorizacaoDuplicada(
                    aviao,
                    autorizacoesAtivasPorAviao.get(aviao),
                    pista.getIdentificador()
                );
            }

            // Ocupa a pista atomicamente antes de liberar o avião para executar a manobra
            pista.ocupar(aviao, proxima.getTipoOperacao());
            autorizacoesAtivasPorAviao.put(aviao, pista.getIdentificador());

            long tempoEsperaMs = proxima.getTempoEsperaAtualMs();
            estatisticas.registrarAutorizacaoConcedida(aviao, proxima.getTipoOperacao(), tempoEsperaMs);

            atualizarContadoresPolitica(proxima.getTipoOperacao());
            proxima.autorizar(pista);

            registroEventos.registrarInfo(
                "TORRE",
                String.format("Autorizou %s para %s na Pista %s (espera: %d ms)",
                    aviao,
                    proxima.getTipoOperacao().getDescricao().toUpperCase(),
                    pista.getIdentificador(),
                    tempoEsperaMs)
            );
        }
    }

    /**
     * Seleciona e remove da fila a próxima solicitação elegível aplicando a política configurada.
     */
    private SolicitacaoVoo selecionarProximaSolicitacao() {
        if (filaPousos.isEmpty() && filaDecolagens.isEmpty()) {
            return null;
        }
        if (filaPousos.isEmpty()) {
            return filaDecolagens.removeFirst();
        }
        if (filaDecolagens.isEmpty()) {
            return filaPousos.removeFirst();
        }

        PoliticaEscalonamento politica = configuracao.getPoliticaPrioridade();

        if (politica == PoliticaEscalonamento.FIFO_ESTRITO) {
            SolicitacaoVoo primeiroPouso = filaPousos.peekFirst();
            SolicitacaoVoo primeiraDecolagem = filaDecolagens.peekFirst();
            return (primeiroPouso.getNumeroSequencial() <= primeiraDecolagem.getNumeroSequencial())
                ? filaPousos.removeFirst()
                : filaDecolagens.removeFirst();
        }

        if (politica == PoliticaEscalonamento.ALTERNANCIA_EQUILIBRADA) {
            if (ultimoTipoAtendido == TipoOperacao.POUSO) {
                return filaDecolagens.removeFirst();
            }
            return filaPousos.removeFirst();
        }

        // Política padrão: PRIORIDADE_POUSO_COM_AGING
        SolicitacaoVoo primeiroPouso = filaPousos.peekFirst();
        SolicitacaoVoo primeiraDecolagem = filaDecolagens.peekFirst();
        long limiteAntiStarvation = configuracao.getTempoLimiteEsperaAntiStarvationMs();

        // Regra 1 (Aging): se a decolagem mais antiga atingiu o tempo máximo de espera
        // e o pouso mais antigo ainda não atingiu, promove a decolagem imediatamente.
        boolean decolagemEmStarvation = primeiraDecolagem.getTempoEsperaAtualMs() >= limiteAntiStarvation;
        boolean pousoEmStarvation = primeiroPouso.getTempoEsperaAtualMs() >= limiteAntiStarvation;

        if (decolagemEmStarvation && !pousoEmStarvation) {
            return filaDecolagens.removeFirst();
        }

        // Regra 2 (Cota máxima consecutiva): impede que uma sequência infinita de pousos
        // bloqueie indefinidamente a fila de decolagens.
        if (pousosConsecutivosAtendidos >= configuracao.getLimiteMaximoPousosConsecutivos()) {
            return filaDecolagens.removeFirst();
        }

        // Regra 3 (Prioridade operacional padrão): pousos têm preferência natural.
        return filaPousos.removeFirst();
    }

    private void atualizarContadoresPolitica(TipoOperacao tipoAtendido) {
        this.ultimoTipoAtendido = tipoAtendido;
        if (tipoAtendido == TipoOperacao.POUSO) {
            this.pousosConsecutivosAtendidos++;
        } else {
            this.pousosConsecutivosAtendidos = 0;
        }
    }

    /**
     * Cancela todas as solicitações aguardando nas filas e acorda as threads
     * para que possam finalizar de maneira limpa durante o shutdown.
     */
    public void despertarTodosParaEncerramento() {
        travaTorre.lock();
        try {
            while (!filaPousos.isEmpty()) {
                filaPousos.removeFirst().cancelar();
            }
            while (!filaDecolagens.isEmpty()) {
                filaDecolagens.removeFirst().cancelar();
            }
        } finally {
            travaTorre.unlock();
        }
    }

    /**
     * Retorna um snapshot consistente do estado atual das filas da torre para o painel.
     */
    public RetratoTorre obterRetrato() {
        travaTorre.lock();
        try {
            List<String> pousos = new ArrayList<>(filaPousos.size());
            String aviaoMaisAntigo = "Nenhum";
            long maiorEsperaFilaMs = 0L;

            for (SolicitacaoVoo s : filaPousos) {
                long espera = s.getTempoEsperaAtualMs();
                pousos.add(String.format("%s (%ds)", s.getIdentificadorAviao(), espera / 1000));
                if (espera >= maiorEsperaFilaMs) {
                    maiorEsperaFilaMs = espera;
                    aviaoMaisAntigo = String.format("%s [Pouso - %.1fs]", s.getIdentificadorAviao(), espera / 1000.0);
                }
            }

            List<String> decolagens = new ArrayList<>(filaDecolagens.size());
            for (SolicitacaoVoo s : filaDecolagens) {
                long espera = s.getTempoEsperaAtualMs();
                decolagens.add(String.format("%s (%ds)", s.getIdentificadorAviao(), espera / 1000));
                if (espera > maiorEsperaFilaMs) {
                    maiorEsperaFilaMs = espera;
                    aviaoMaisAntigo = String.format("%s [Decolagem - %.1fs]", s.getIdentificadorAviao(), espera / 1000.0);
                }
            }

            return new RetratoTorre(
                List.copyOf(pousos),
                List.copyOf(decolagens),
                aviaoMaisAntigo,
                pousosConsecutivosAtendidos
            );
        } finally {
            travaTorre.unlock();
        }
    }

    public record RetratoTorre(
        List<String> filaPousos,
        List<String> filaDecolagens,
        String aviaoEsperandoMaisTempo,
        int pousosConsecutivosAtuais
    ) {}
}