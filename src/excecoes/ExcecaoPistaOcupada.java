package excecoes;

/**
 * Lançada quando um avião tenta ocupar uma pista que já está ocupada por outro avião.
 */
public class ExcecaoPistaOcupada extends ExcecaoConcorrenciaAeroporto {

    public ExcecaoPistaOcupada(String identificadorPista, String aviaoInvasor, String aviaoAtual) {
        super(
            String.format(
                "ERRO DE CONCORRÊNCIA: o avião %s tentou ocupar a pista %s, que já está sendo utilizada pelo avião %s.",
                aviaoInvasor, identificadorPista, aviaoAtual
            ),
            "Exclusão Mútua da Pista (ReentrantLock da Pista / Alocação na TorreControle)"
        );
    }
}