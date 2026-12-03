package pista;

import aviao.TipoOperacao;
import excecoes.ExcecaoConcorrenciaAeroporto;
import excecoes.ExcecaoInconsistenciaEstado;
import excecoes.ExcecaoPistaJaLivre;
import excecoes.ExcecaoPistaOcupada;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Representa uma pista física do aeroporto (recurso compartilhado crítico).
 *
 * CONCEITO DE CONCORRÊNCIA (Mutex / Semáforo Binário Justo):
 * O {@link ReentrantLock} configurado com {@code fair = true} atua de forma equivalente
 * a um Semáforo Binário ({@code Semaphore(1, true)}) com política FIFO: apenas 1 thread
 * por vez pode entrar na seção crítica de ocupar/liberar a pista.
 * Diferente de um semáforo genérico, o ReentrantLock garante posse exclusiva por thread
 * ({@code isHeldByCurrentThread()}), evitando que uma thread libere o lock de outra.
 */
public class Pista {

    private final String identificador;
    private final ReentrantLock travaPista;
    private final boolean modoDemonstracaoFalhas;

    private EstadoPista estado;
    private String aviaoOcupante;
    private TipoOperacao operacaoAtual;
    private Instant inicioOcupacaoAtual;
    private long tempoTotalOcupadaMs;
    private long totalOperacoesRealizadas;

    public Pista(String identificador, boolean modoDemonstracaoFalhas) {
        this.identificador = identificador;
        this.travaPista = new ReentrantLock(true);
        this.modoDemonstracaoFalhas = modoDemonstracaoFalhas;
        this.estado = EstadoPista.LIVRE;
        this.aviaoOcupante = null;
        this.operacaoAtual = null;
        this.tempoTotalOcupadaMs = 0L;
        this.totalOperacoesRealizadas = 0L;
    }

    /**
     * Operação equivalente ao P() / acquire() sobre o recurso físico da pista.
     * No modo normal, adquire {@code travaPista} antes de verificar e alterar o estado
     * (garantindo atomicidade no padrão check-then-act).
     */
    public void ocupar(String identificadorAviao, TipoOperacao operacao) throws ExcecaoConcorrenciaAeroporto {
        // PROTEÇÃO DE CONCORRÊNCIA (Pista): comentar o bloco 'travaPista.lock()' abaixo
        // desativa a exclusão mútua física da pista e faz ExcecaoPistaOcupada ser lançada.
        if (!modoDemonstracaoFalhas) {
            travaPista.lock();
        }
        try {
            validarInvariantesInternas();

            if (this.estado == EstadoPista.OCUPADA || this.aviaoOcupante != null) {
                String ocupante = (this.aviaoOcupante != null) ? this.aviaoOcupante : "DESCONHECIDO";
                throw new ExcecaoPistaOcupada(this.identificador, identificadorAviao, ocupante);
            }

            if (modoDemonstracaoFalhas) {
                // Amplifica artificialmente a janela de corrida entre leitura e escrita
                // exclusivamente quando o modo de demonstração acadêmica está ativo.
                Thread.yield();
                try {
                    Thread.sleep(15);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                if (this.estado == EstadoPista.OCUPADA || this.aviaoOcupante != null) {
                    String ocupante = (this.aviaoOcupante != null) ? this.aviaoOcupante : "DESCONHECIDO";
                    throw new ExcecaoPistaOcupada(this.identificador, identificadorAviao, ocupante);
                }
            }

            assert modoDemonstracaoFalhas || (this.estado == EstadoPista.LIVRE && this.aviaoOcupante == null)
                : "Asserção violada na Pista " + this.identificador + ": tentativa de sobrepor ocupação ativa.";

            this.estado = EstadoPista.OCUPADA;
            this.aviaoOcupante = identificadorAviao;
            this.operacaoAtual = operacao;
            this.inicioOcupacaoAtual = Instant.now();

            validarInvariantesInternas();
        } finally {
            if (!modoDemonstracaoFalhas && travaPista.isHeldByCurrentThread()) {
                travaPista.unlock();
            }
        }
    }

    /**
     * Operação equivalente ao V() / release() sobre o recurso físico da pista.
     * Valida se a pista está ocupada e se quem está liberando é o avião titular.
     */
    public void liberar(String identificadorAviao) throws ExcecaoConcorrenciaAeroporto {
        if (!modoDemonstracaoFalhas) {
            travaPista.lock();
        }
        try {
            validarInvariantesInternas();

            if (this.estado == EstadoPista.LIVRE || this.aviaoOcupante == null) {
                throw new ExcecaoPistaJaLivre(this.identificador, identificadorAviao, "a pista já se encontrava LIVRE");
            }

            if (!this.aviaoOcupante.equals(identificadorAviao)) {
                throw new ExcecaoPistaJaLivre(
                    this.identificador,
                    identificadorAviao,
                    "a pista pertence atualmente ao avião " + this.aviaoOcupante
                );
            }

            if (this.inicioOcupacaoAtual != null) {
                long duracaoMs = Duration.between(this.inicioOcupacaoAtual, Instant.now()).toMillis();
                this.tempoTotalOcupadaMs += Math.max(0L, duracaoMs);
            }

            this.totalOperacoesRealizadas++;
            this.estado = EstadoPista.LIVRE;
            this.aviaoOcupante = null;
            this.operacaoAtual = null;
            this.inicioOcupacaoAtual = null;

            validarInvariantesInternas();
        } finally {
            if (!modoDemonstracaoFalhas && travaPista.isHeldByCurrentThread()) {
                travaPista.unlock();
            }
        }
    }

    public boolean estaLivre() {
        if (!modoDemonstracaoFalhas) {
            travaPista.lock();
        }
        try {
            return this.estado == EstadoPista.LIVRE && this.aviaoOcupante == null;
        } finally {
            if (!modoDemonstracaoFalhas && travaPista.isHeldByCurrentThread()) {
                travaPista.unlock();
            }
        }
    }

    /**
     * Verifica as invariantes estruturais da pista:
     * 1. Pista LIVRE não pode ter avião nem operação associada.
     * 2. Pista OCUPADA deve obrigatoriamente ter avião e operação associados.
     */
    private void validarInvariantesInternas() throws ExcecaoInconsistenciaEstado {
        if (estado == EstadoPista.LIVRE && (aviaoOcupante != null || operacaoAtual != null)) {
            throw new ExcecaoInconsistenciaEstado(
                String.format("Pista %s marcada como LIVRE mas associada ao avião %s (%s).",
                    identificador, aviaoOcupante, operacaoAtual),
                "Invariante de Estado da Pista (Pista.validarInvariantesInternas)"
            );
        }
        if (estado == EstadoPista.OCUPADA && (aviaoOcupante == null || operacaoAtual == null)) {
            throw new ExcecaoInconsistenciaEstado(
                String.format("Pista %s marcada como OCUPADA sem avião (%s) ou operação (%s) válidos.",
                    identificador, aviaoOcupante, operacaoAtual),
                "Invariante de Estado da Pista (Pista.validarInvariantesInternas)"
            );
        }
    }

    public String getIdentificador() {
        return identificador;
    }

    /**
     * Gera um snapshot imutável do estado atual e das métricas da pista para leitura segura pelo painel.
     */
    public RetratoPista obterRetrato(long tempoTotalSimulacaoMs) {
        if (!modoDemonstracaoFalhas) {
            travaPista.lock();
        }
        try {
            long ocupadoEmAndamento = 0L;
            if (estado == EstadoPista.OCUPADA && inicioOcupacaoAtual != null) {
                ocupadoEmAndamento = Math.max(0L, Duration.between(inicioOcupacaoAtual, Instant.now()).toMillis());
            }
            long ocupadoTotal = tempoTotalOcupadaMs + ocupadoEmAndamento;
            double percentualUso = tempoTotalSimulacaoMs <= 0
                ? 0.0
                : Math.min(100.0, (ocupadoTotal * 100.0) / tempoTotalSimulacaoMs);

            return new RetratoPista(
                identificador,
                estado,
                aviaoOcupante,
                operacaoAtual,
                totalOperacoesRealizadas,
                ocupadoTotal,
                percentualUso
            );
        } finally {
            if (!modoDemonstracaoFalhas && travaPista.isHeldByCurrentThread()) {
                travaPista.unlock();
            }
        }
    }

    public record RetratoPista(
        String identificador,
        EstadoPista estado,
        String aviaoOcupante,
        TipoOperacao operacaoAtual,
        long totalOperacoesRealizadas,
        long tempoTotalOcupadaMs,
        double percentualUtilizacao
    ) {}
}