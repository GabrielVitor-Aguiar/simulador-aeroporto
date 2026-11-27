package excecoes;

/**
 * Lançada quando um avião tenta executar pouso ou decolagem sem autorização válida da torre.
 */
public class ExcecaoOperacaoSemAutorizacao extends ExcecaoConcorrenciaAeroporto {

    public ExcecaoOperacaoSemAutorizacao(String identificadorAviao, String operacaoTentada) {
        super(
            String.format(
                "ERRO DE CONCORRÊNCIA: o avião %s tentou executar %s sem possuir autorização ativa da torre de controle.",
                identificadorAviao, operacaoTentada
            ),
            "Sinalização de Autorização (Condition / SolicitacaoVoo)"
        );
    }
}