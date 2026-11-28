package aviao;

/**
 * Estados possíveis do ciclo de vida de um avião na simulação.
 */
public enum EstadoAviao {
    AGUARDANDO_AUTORIZACAO_POUSO("Aguardando Pouso"),
    POUSANDO("Pousando na Pista"),
    EM_SOLO_PREPARANDO("Em Solo (Preparação)"),
    AGUARDANDO_AUTORIZACAO_DECOLAGEM("Aguardando Decolagem"),
    DECOLANDO("Decolando na Pista"),
    EM_VOO_CRUZEIRO("Em Voo (Rota)"),
    ENCERRADO("Encerrado");

    private final String descricao;

    EstadoAviao(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }
}