package excecoes;

/**
 * Lançada quando ocorre tentativa de liberar uma pista já livre ou por um avião não detentor.
 */
public class ExcecaoPistaJaLivre extends ExcecaoConcorrenciaAeroporto {

    public ExcecaoPistaJaLivre(String identificadorPista, String identificadorAviao, String motivo) {
        super(
            String.format(
                "ERRO DE CONCORRÊNCIA: falha ao liberar a pista %s pelo avião %s (%s).",
                identificadorPista, identificadorAviao, motivo
            ),
            "Controle de Propriedade e Liberação de Recurso Compartilhado (Pista)"
        );
    }
}