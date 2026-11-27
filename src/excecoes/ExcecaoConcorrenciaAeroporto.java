package excecoes;

/**
 * Exceção base para erros de concorrência, sincronização e violação de invariantes
 * no simulador do aeroporto.
 */
public class ExcecaoConcorrenciaAeroporto extends Exception {

    private final String mecanismoRelacionado;

    public ExcecaoConcorrenciaAeroporto(String mensagem, String mecanismoRelacionado) {
        super(mensagem);
        this.mecanismoRelacionado = mecanismoRelacionado;
    }

    public ExcecaoConcorrenciaAeroporto(String mensagem, String mecanismoRelacionado, Throwable causa) {
        super(mensagem, causa);
        this.mecanismoRelacionado = mecanismoRelacionado;
    }

    public String getMecanismoRelacionado() {
        return mecanismoRelacionado;
    }
}