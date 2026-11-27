package excecoes;

/**
 * Lançada quando o arquivo de configuração contém parâmetros ausentes, inválidos ou inconsistentes.
 */
public class ExcecaoConfiguracaoInvalida extends Exception {

    public ExcecaoConfiguracaoInvalida(String mensagem) {
        super("CONFIGURAÇÃO INVÁLIDA: " + mensagem);
    }

    public ExcecaoConfiguracaoInvalida(String mensagem, Throwable causa) {
        super("CONFIGURAÇÃO INVÁLIDA: " + mensagem, causa);
    }
}