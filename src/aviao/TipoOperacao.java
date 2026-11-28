package aviao;

/**
 * Representa os tipos de operação crítica realizados por um avião em uma pista.
 */
public enum TipoOperacao {
    POUSO("Pouso"),
    DECOLAGEM("Decolagem");

    private final String descricao;

    TipoOperacao(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }
}