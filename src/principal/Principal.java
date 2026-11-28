package principal;

import aeroporto.Aeroporto;
import configuracao.CarregadorConfiguracao;
import configuracao.ConfiguracaoSimulacao;
import excecoes.ExcecaoConfiguracaoInvalida;

import java.io.IOException;

/**
 * Ponto de entrada principal do Simulador de Aeroporto Concorrente.
 */
public class Principal {

    private static final String CAMINHO_CONFIGURACAO_PADRAO = "config/configuracao.properties";

    public static void main(String[] args) {
        String caminhoConfig = (args.length > 0 && !args[0].isBlank())
            ? args[0]
            : CAMINHO_CONFIGURACAO_PADRAO;

        try {
            ConfiguracaoSimulacao configuracao = CarregadorConfiguracao.carregarDeArquivo(caminhoConfig);
            Aeroporto aeroporto = new Aeroporto(configuracao);

            // Garante encerramento gracioso também via Ctrl+C (SIGINT)
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                aeroporto.encerrarSimulacaoComSeguranca();
                aeroporto.imprimirRelatorioFinal();
            }, "Thread-ShutdownHook"));

            aeroporto.iniciarSimulacao();

            // Aguarda ENTER no terminal para finalizar a execução contínua
            try {
                System.in.read();
            } catch (IOException ignored) {
                // Fluxo de entrada encerrado externamente
            }

            aeroporto.encerrarSimulacaoComSeguranca();
            aeroporto.imprimirRelatorioFinal();
            System.exit(0);

        } catch (ExcecaoConfiguracaoInvalida e) {
            System.err.println("\n[ERRO AO INICIAR SIMULADOR] " + e.getMessage());
            System.err.println("Uso: java -cp bin principal.Principal [caminho/para/arquivo.properties]");
            System.exit(1);
        }
    }
}