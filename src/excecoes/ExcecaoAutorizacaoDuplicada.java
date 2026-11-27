package excecoes;

/**
 * Lançada quando um avião recebe uma nova autorização enquanto já possui uma autorização ativa.
 */
public class ExcecaoAutorizacaoDuplicada extends ExcecaoConcorrenciaAeroporto {

    public ExcecaoAutorizacaoDuplicada(String identificadorAviao, String pistaAtual, String novaPista) {
        super(
            String.format(
                "ERRO DE CONCORRÊNCIA: o avião %s recebeu autorização duplicada para a pista %s enquanto já estava autorizado na pista %s.",
                identificadorAviao, novaPista, pistaAtual
            ),
            "Atomicidade do Despacho da Torre (ReentrantLock da TorreControle)"
        );
    }
}  