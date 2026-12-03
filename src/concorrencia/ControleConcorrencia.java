package concorrencia;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Coordena o ciclo de vida global da simulação e o encerramento gracioso das threads.
 *
 * CONCEITOS DE CONCORRÊNCIA:
 * - {@link AtomicBoolean} ({@code executando}): flag atômica lock-free baseada em
 *   Compare-And-Swap (CAS), garantindo visibilidade imediata entre threads sem lock.
 * - {@link CountDownLatch} ({@code barreiraEncerramento}): atua como uma barreira de
 *   sincronização (análogo a um semáforo de conclusão), fazendo a thread principal
 *   aguardar até que todas as threads trabalhadoras executem seus blocos {@code finally}
 *   e liberem as pistas antes de imprimir o relatório final.
 */
public class ControleConcorrencia {

    private final AtomicBoolean executando;
    private final AtomicLong falhasConcorrenciaDetectadas;
    private final boolean modoDemonstracaoFalhas;
    private final Instant instanteInicio;

    private volatile CountDownLatch barreiraEncerramento;

    public ControleConcorrencia(boolean modoDemonstracaoFalhas) {
        this.executando = new AtomicBoolean(true);
        this.falhasConcorrenciaDetectadas = new AtomicLong(0L);
        this.modoDemonstracaoFalhas = modoDemonstracaoFalhas;
        this.instanteInicio = Instant.now();
    }

    public void registrarQuantidadeThreads(int totalThreads) {
        this.barreiraEncerramento = new CountDownLatch(totalThreads);
    }

    public boolean estaExecutando() {
        return executando.get();
    }

    /**
     * Transição idempotente via CAS (Compare-And-Swap): apenas a primeira chamada
     * retorna true e dispara o fluxo de shutdown, evitando encerramento duplicado.
     */
    public boolean solicitarEncerramento() {
        return executando.compareAndSet(true, false);
    }

    public void notificarThreadEncerrada() {
        CountDownLatch latch = this.barreiraEncerramento;
        if (latch != null) {
            latch.countDown();
        }
    }

    public boolean aguardarEncerramentoThreads(long tempoMaximoMs) throws InterruptedException {
        CountDownLatch latch = this.barreiraEncerramento;
        if (latch == null) {
            return true;
        }
        return latch.await(tempoMaximoMs, TimeUnit.MILLISECONDS);
    }

    public void registrarFalhaConcorrenciaDetectada() {
        falhasConcorrenciaDetectadas.incrementAndGet();
    }

    public long getFalhasConcorrenciaDetectadas() {
        return falhasConcorrenciaDetectadas.get();
    }

    public boolean isModoDemonstracaoFalhas() {
        return modoDemonstracaoFalhas;
    }

    public Duration getTempoDecorrido() {
        return Duration.between(instanteInicio, Instant.now());
    }
}