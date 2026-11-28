package concorrencia;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Centraliza o controle de execução, encerramento gracioso e a ativação controlada
 * do modo de demonstração de falhas de sincronização.
 */
public class ControleConcorrencia {

    private final AtomicBoolean executando;
    private final AtomicBoolean encerramentoSolicitado;
    private final boolean modoDemonstracaoFalhas;
    private final Instant instanteInicio;
    private final AtomicInteger falhasConcorrenciaDetectadas;
    private volatile CountDownLatch latchThreadsAtivas;

    public ControleConcorrencia(boolean modoDemonstracaoFalhas) {
        this.executando = new AtomicBoolean(true);
        this.encerramentoSolicitado = new AtomicBoolean(false);
        this.modoDemonstracaoFalhas = modoDemonstracaoFalhas;
        this.instanteInicio = Instant.now();
        this.falhasConcorrenciaDetectadas = new AtomicInteger(0);
    }

    /**
     * Inicializa a barreira de contagem regressiva para aguardar o encerramento
     * seguro de todas as threads da simulação.
     */
    public void registrarQuantidadeThreads(int totalThreads) {
        this.latchThreadsAtivas = new CountDownLatch(totalThreads);
    }

    public void notificarThreadEncerrada() {
        CountDownLatch latch = this.latchThreadsAtivas;
        if (latch != null) {
            latch.countDown();
        }
    }

    public boolean aguardarEncerramentoThreads(long timeoutMs) throws InterruptedException {
        CountDownLatch latch = this.latchThreadsAtivas;
        if (latch == null) {
            return true;
        }
        return latch.await(timeoutMs, TimeUnit.MILLISECONDS);
    }

    public boolean estaExecutando() {
        return executando.get();
    }

    public boolean isEncerramentoSolicitado() {
        return encerramentoSolicitado.get();
    }

    /**
     * Sinaliza de forma idempotente e thread-safe o encerramento da simulação.
     */
    public boolean solicitarEncerramento() {
        boolean primeiraChamada = encerramentoSolicitado.compareAndSet(false, true);
        executando.set(false);
        return primeiraChamada;
    }

    public boolean isModoDemonstracaoFalhas() {
        return modoDemonstracaoFalhas;
    }

    public void registrarFalhaConcorrenciaDetectada() {
        falhasConcorrenciaDetectadas.incrementAndGet();
    }

    public int getFalhasConcorrenciaDetectadas() {
        return falhasConcorrenciaDetectadas.get();
    }

    public Duration getTempoDecorrido() {
        return Duration.between(instanteInicio, Instant.now());
    }
}