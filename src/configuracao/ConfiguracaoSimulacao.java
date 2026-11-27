package configuracao;

import excecoes.ExcecaoConfiguracaoInvalida;
import torre.PoliticaEscalonamento;

/**
 * Encapsula e valida todos os parâmetros configuráveis da simulação do aeroporto.
 * Instâncias válidas são imutáveis e seguras para leitura concorrente entre threads.
 */
public final class ConfiguracaoSimulacao {

    private final String nomeCenario;
    private final int quantidadePistas;
    private final int quantidadeAvioesPousando;
    private final int quantidadeAvioesDecolando;
    private final long intervaloAtualizacaoPainelMs;
    private final long tempoOperacaoPousoMs;
    private final long tempoOperacaoDecolagemMs;
    private final long intervaloEntreOperacoesMs;
    private final PoliticaEscalonamento politicaPrioridade;
    private final long tempoEsperaEntreSolicitacoesMs;
    private final int limiteMaximoPousosConsecutivos;
    private final long tempoLimiteEsperaAntiStarvationMs;
    private final boolean modoDemonstracaoFalhas;
    private final int quantidadeMaximaEventos;

    public ConfiguracaoSimulacao(
            String nomeCenario,
            int quantidadePistas,
            int quantidadeAvioesPousando,
            int quantidadeAvioesDecolando,
            long intervaloAtualizacaoPainelMs,
            long tempoOperacaoPousoMs,
            long tempoOperacaoDecolagemMs,
            long intervaloEntreOperacoesMs,
            PoliticaEscalonamento politicaPrioridade,
            long tempoEsperaEntreSolicitacoesMs,
            int limiteMaximoPousosConsecutivos,
            long tempoLimiteEsperaAntiStarvationMs,
            boolean modoDemonstracaoFalhas,
            int quantidadeMaximaEventos) throws ExcecaoConfiguracaoInvalida {

        this.nomeCenario = (nomeCenario == null || nomeCenario.isBlank()) ? "Cenário Padrão" : nomeCenario.trim();
        this.quantidadePistas = quantidadePistas;
        this.quantidadeAvioesPousando = quantidadeAvioesPousando;
        this.quantidadeAvioesDecolando = quantidadeAvioesDecolando;
        this.intervaloAtualizacaoPainelMs = intervaloAtualizacaoPainelMs;
        this.tempoOperacaoPousoMs = tempoOperacaoPousoMs;
        this.tempoOperacaoDecolagemMs = tempoOperacaoDecolagemMs;
        this.intervaloEntreOperacoesMs = intervaloEntreOperacoesMs;
        this.politicaPrioridade = politicaPrioridade;
        this.tempoEsperaEntreSolicitacoesMs = tempoEsperaEntreSolicitacoesMs;
        this.limiteMaximoPousosConsecutivos = limiteMaximoPousosConsecutivos;
        this.tempoLimiteEsperaAntiStarvationMs = tempoLimiteEsperaAntiStarvationMs;
        this.modoDemonstracaoFalhas = modoDemonstracaoFalhas;
        this.quantidadeMaximaEventos = quantidadeMaximaEventos;

        validar();
    }

    /**
     * Valida todas as regras de domínio e limites operacionais da configuração.
     */
    private void validar() throws ExcecaoConfiguracaoInvalida {
        if (quantidadePistas < 1) {
            throw new ExcecaoConfiguracaoInvalida("A quantidade de pistas deve ser pelo menos 1. Valor informado: " + quantidadePistas);
        }
        if (quantidadeAvioesPousando < 0) {
            throw new ExcecaoConfiguracaoInvalida("A quantidade inicial de aviões pousando não pode ser negativa: " + quantidadeAvioesPousando);
        }
        if (quantidadeAvioesDecolando < 0) {
            throw new ExcecaoConfiguracaoInvalida("A quantidade inicial de aviões decolando não pode ser negativa: " + quantidadeAvioesDecolando);
        }
        if ((quantidadeAvioesPousando + quantidadeAvioesDecolando) < 1) {
            throw new ExcecaoConfiguracaoInvalida("A simulação exige pelo menos 1 avião ativo (pousando ou decolando).");
        }
        if (intervaloAtualizacaoPainelMs < 50) {
            throw new ExcecaoConfiguracaoInvalida("O intervalo de atualização do painel deve ser >= 50 ms. Valor informado: " + intervaloAtualizacaoPainelMs);
        }
        if (tempoOperacaoPousoMs < 10) {
            throw new ExcecaoConfiguracaoInvalida("O tempo de operação de pouso deve ser >= 10 ms. Valor informado: " + tempoOperacaoPousoMs);
        }
        if (tempoOperacaoDecolagemMs < 10) {
            throw new ExcecaoConfiguracaoInvalida("O tempo de operação de decolagem deve ser >= 10 ms. Valor informado: " + tempoOperacaoDecolagemMs);
        }
        if (intervaloEntreOperacoesMs < 0) {
            throw new ExcecaoConfiguracaoInvalida("O intervalo entre operações não pode ser negativo: " + intervaloEntreOperacoesMs);
        }
        if (politicaPrioridade == null) {
            throw new ExcecaoConfiguracaoInvalida("A política de prioridade das filas não foi definida.");
        }
        if (tempoEsperaEntreSolicitacoesMs < 0) {
            throw new ExcecaoConfiguracaoInvalida("O tempo de espera entre solicitações não pode ser negativo: " + tempoEsperaEntreSolicitacoesMs);
        }
        if (limiteMaximoPousosConsecutivos < 1) {
            throw new ExcecaoConfiguracaoInvalida("O limite máximo de pousos consecutivos deve ser >= 1: " + limiteMaximoPousosConsecutivos);
        }
        if (tempoLimiteEsperaAntiStarvationMs < 50) {
            throw new ExcecaoConfiguracaoInvalida("O tempo limite de espera anti-starvation deve ser >= 50 ms: " + tempoLimiteEsperaAntiStarvationMs);
        }
        if (quantidadeMaximaEventos < 5) {
            throw new ExcecaoConfiguracaoInvalida("A quantidade máxima de eventos armazenados deve ser >= 5: " + quantidadeMaximaEventos);
        }
    }

    public String getNomeCenario() {
        return nomeCenario;
    }

    public int getQuantidadePistas() {
        return quantidadePistas;
    }

    public int getQuantidadeAvioesPousando() {
        return quantidadeAvioesPousando;
    }

    public int getQuantidadeAvioesDecolando() {
        return quantidadeAvioesDecolando;
    }

    public int getTotalAvioes() {
        return quantidadeAvioesPousando + quantidadeAvioesDecolando;
    }

    public long getIntervaloAtualizacaoPainelMs() {
        return intervaloAtualizacaoPainelMs;
    }

    public long getTempoOperacaoPousoMs() {
        return tempoOperacaoPousoMs;
    }

    public long getTempoOperacaoDecolagemMs() {
        return tempoOperacaoDecolagemMs;
    }

    public long getIntervaloEntreOperacoesMs() {
        return intervaloEntreOperacoesMs;
    }

    public PoliticaEscalonamento getPoliticaPrioridade() {
        return politicaPrioridade;
    }

    public long getTempoEsperaEntreSolicitacoesMs() {
        return tempoEsperaEntreSolicitacoesMs;
    }

    public int getLimiteMaximoPousosConsecutivos() {
        return limiteMaximoPousosConsecutivos;
    }

    public long getTempoLimiteEsperaAntiStarvationMs() {
        return tempoLimiteEsperaAntiStarvationMs;
    }

    public boolean isModoDemonstracaoFalhas() {
        return modoDemonstracaoFalhas;
    }

    public int getQuantidadeMaximaEventos() {
        return quantidadeMaximaEventos;
    }
}