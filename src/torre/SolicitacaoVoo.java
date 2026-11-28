package torre;

import aviao.TipoOperacao;
import pista.Pista;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Representa uma solicitação de pouso ou decolagem enfileirada na Torre de Controle.
 * Cada solicitação possui sua própria {@link Condition} para permitir sinalização
 * direcionada apenas ao avião autorizado.
 */
public class SolicitacaoVoo {

    private final long numeroSequencial;
    private final String identificadorAviao;
    private final TipoOperacao tipoOperacao;
    private final Instant instanteCriacao;
    private final Condition condicaoAutorizacao;

    private boolean autorizada;
    private boolean cancelada;
    private Pista pistaDesignada;
    private Instant instanteAutorizacao;

    public SolicitacaoVoo(
            long numeroSequencial,
            String identificadorAviao,
            TipoOperacao tipoOperacao,
            ReentrantLock travaTorre) {
        this.numeroSequencial = numeroSequencial;
        this.identificadorAviao = identificadorAviao;
        this.tipoOperacao = tipoOperacao;
        this.instanteCriacao = Instant.now();
        this.condicaoAutorizacao = travaTorre.newCondition();
        this.autorizada = false;
        this.cancelada = false;
        this.pistaDesignada = null;
    }

    /**
     * Marca a solicitação como autorizada, associa a pista e acorda exclusivamente
     * a thread do avião proprietário desta solicitação.
     * Deve ser chamado enquanto o lock da TorreControle estiver retido.
     */
    public void autorizar(Pista pista) {
        this.autorizada = true;
        this.pistaDesignada = pista;
        this.instanteAutorizacao = Instant.now();
        this.condicaoAutorizacao.signal();
    }

    /**
     * Cancela a solicitação em caso de encerramento da simulação e acorda o avião.
     * Deve ser chamado enquanto o lock da TorreControle estiver retido.
     */
    public void cancelar() {
        this.cancelada = true;
        this.condicaoAutorizacao.signal();
    }

    public void aguardarSinal() throws InterruptedException {
        this.condicaoAutorizacao.await();
    }

    public long getTempoEsperaAtualMs() {
        Instant referencia = (instanteAutorizacao != null) ? instanteAutorizacao : Instant.now();
        return Math.max(0L, Duration.between(instanteCriacao, referencia).toMillis());
    }

    public long getNumeroSequencial() {
        return numeroSequencial;
    }

    public String getIdentificadorAviao() {
        return identificadorAviao;
    }

    public TipoOperacao getTipoOperacao() {
        return tipoOperacao;
    }

    public Instant getInstanteCriacao() {
        return instanteCriacao;
    }

    public boolean isAutorizada() {
        return autorizada;
    }

    public boolean isCancelada() {
        return cancelada;
    }

    public Pista getPistaDesignada() {
        return pistaDesignada;
    }
}