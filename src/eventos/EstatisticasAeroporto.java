package eventos;

import aviao.TipoOperacao;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Coletor thread-safe de estatísticas operacionais da simulação.
 */
public class EstatisticasAeroporto {

    private final ReentrantLock travaMetricas = new ReentrantLock();

    private long totalSolicitacoesPouso;
    private long totalSolicitacoesDecolagem;
    private long totalPousosConcluidos;
    private long totalDecolagensConcluidas;

    private long somaTempoEsperaPousoMs;
    private long somaTempoEsperaDecolagemMs;
    private long maiorTempoEsperaRegistradoMs;
    private String aviaoMaiorEsperaRegistrada = "Nenhum";

    public void registrarNovaSolicitacao(TipoOperacao tipo) {
        travaMetricas.lock();
        try {
            if (tipo == TipoOperacao.POUSO) {
                totalSolicitacoesPouso++;
            } else {
                totalSolicitacoesDecolagem++;
            }
        } finally {
            travaMetricas.unlock();
        }
    }

    public void registrarAutorizacaoConcedida(String identificadorAviao, TipoOperacao tipo, long tempoEsperaMs) {
        travaMetricas.lock();
        try {
            if (tipo == TipoOperacao.POUSO) {
                somaTempoEsperaPousoMs += tempoEsperaMs;
            } else {
                somaTempoEsperaDecolagemMs += tempoEsperaMs;
            }
            if (tempoEsperaMs > maiorTempoEsperaRegistradoMs) {
                maiorTempoEsperaRegistradoMs = tempoEsperaMs;
                aviaoMaiorEsperaRegistrada = identificadorAviao + " (" + tipo.getDescricao() + ")";
            }
        } finally {
            travaMetricas.unlock();
        }
    }

    public void registrarOperacaoConcluida(TipoOperacao tipo) {
        travaMetricas.lock();
        try {
            if (tipo == TipoOperacao.POUSO) {
                totalPousosConcluidos++;
            } else {
                totalDecolagensConcluidas++;
            }
        } finally {
            travaMetricas.unlock();
        }
    }

    public ResumoEstatisticas gerarResumo() {
        travaMetricas.lock();
        try {
            long totalAutorizadosPouso = totalPousosConcluidos;
            long totalAutorizadosDecolagem = totalDecolagensConcluidas;
            double mediaEsperaPouso = totalAutorizadosPouso == 0 ? 0.0 : (double) somaTempoEsperaPousoMs / totalAutorizadosPouso;
            double mediaEsperaDecolagem = totalAutorizadosDecolagem == 0 ? 0.0 : (double) somaTempoEsperaDecolagemMs / totalAutorizadosDecolagem;

            return new ResumoEstatisticas(
                totalSolicitacoesPouso,
                totalSolicitacoesDecolagem,
                totalPousosConcluidos,
                totalDecolagensConcluidas,
                mediaEsperaPouso,
                mediaEsperaDecolagem,
                maiorTempoEsperaRegistradoMs,
                aviaoMaiorEsperaRegistrada
            );
        } finally {
            travaMetricas.unlock();
        }
    }

    public record ResumoEstatisticas(
        long totalSolicitacoesPouso,
        long totalSolicitacoesDecolagem,
        long totalPousosConcluidos,
        long totalDecolagensConcluidas,
        double tempoMedioEsperaPousoMs,
        double tempoMedioEsperaDecolagemMs,
        long maiorTempoEsperaRegistradoMs,
        String aviaoMaiorEsperaRegistrada
    ) {}
}