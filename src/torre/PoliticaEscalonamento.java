package torre;

/**
 * Políticas de escalonamento disponíveis para a Torre de Controle atender
 * as filas de pouso e decolagem sem provocar starvation.
 */
public enum PoliticaEscalonamento {

    /**
     * Prioriza pousos por segurança operacional, mas garante justiça e ausência
     * de starvation por meio de cota máxima de pousos consecutivos e envelhecimento (aging)
     * baseado no tempo máximo de espera.
     */
    PRIORIDADE_POUSO_COM_AGING("Prioridade para Pouso com Cota e Aging (Anti-Starvation)"),

    /**
     * Alterna estritamente entre uma solicitação de pouso e uma de decolagem
     * sempre que ambas as filas possuírem aviões aguardando.
     */
    ALTERNANCIA_EQUILIBRADA("Alternância Equilibrada (Round-Robin entre Filas)"),

    /**
     * Atende rigorosamente pela ordem global de chegada (timestamp da solicitação),
     * independentemente de ser pouso ou decolagem.
     */
    FIFO_ESTRITO("Ordem Global de Chegada (FIFO Estrito)");

    private final String descricao;

    PoliticaEscalonamento(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }

    public static PoliticaEscalonamento aPartirDeTexto(String valor) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("Política de prioridade não pode ser vazia.");
        }
        return PoliticaEscalonamento.valueOf(valor.trim().toUpperCase());
    }
}