package excecoes;

/**
 * Lançada quando uma invariante de estado compartilhado é violada.
 */
public class ExcecaoInconsistenciaEstado extends ExcecaoConcorrenciaAeroporto {

    public ExcecaoInconsistenciaEstado(String descricaoInconsistencia, String mecanismoRelacionado) {
        super(
            "ERRO DE INCONSISTÊNCIA DE ESTADO: " + descricaoInconsistencia,
            mecanismoRelacionado
        );
    }
}