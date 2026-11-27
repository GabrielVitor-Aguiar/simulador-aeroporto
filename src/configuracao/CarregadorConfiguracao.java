package configuracao;

import excecoes.ExcecaoConfiguracaoInvalida;
import torre.PoliticaEscalonamento;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Responsável por carregar e converter arquivos externos de configuração (.properties)
 * para uma instância validada de {@link ConfiguracaoSimulacao}.
 */
public final class CarregadorConfiguracao {

    private CarregadorConfiguracao() {
        // Classe utilitária sem instanciação
    }

    public static ConfiguracaoSimulacao carregarDeArquivo(String caminhoArquivo) throws ExcecaoConfiguracaoInvalida {
        if (caminhoArquivo == null || caminhoArquivo.isBlank()) {
            throw new ExcecaoConfiguracaoInvalida("O caminho do arquivo de configuração não foi informado.");
        }

        Path caminho = Path.of(caminhoArquivo);
        if (!Files.exists(caminho) || !Files.isRegularFile(caminho)) {
            throw new ExcecaoConfiguracaoInvalida("Arquivo de configuração não encontrado: " + caminho.toAbsolutePath());
        }

        Properties propriedades = new Properties();
        try (InputStreamReader leitor = new InputStreamReader(new FileInputStream(caminho.toFile()), StandardCharsets.UTF_8)) {
            propriedades.load(leitor);
        } catch (IOException e) {
            throw new ExcecaoConfiguracaoInvalida("Falha de leitura no arquivo de configuração: " + caminhoArquivo, e);
        }

        return construirDePropriedades(propriedades);
    }

    public static ConfiguracaoSimulacao construirDePropriedades(Properties propriedades) throws ExcecaoConfiguracaoInvalida {
        String nomeCenario = propriedades.getProperty("cenario.nome", "Cenário Customizado");
        int quantidadePistas = lerInteiroObrigatorio(propriedades, "pistas.quantidade");
        int avioesPousando = lerInteiroObrigatorio(propriedades, "avioes.iniciais.pousando");
        int avioesDecolando = lerInteiroObrigatorio(propriedades, "avioes.iniciais.decolando");
        long intervaloPainelMs = lerLongObrigatorio(propriedades, "painel.intervalo_atualizacao_ms");
        long tempoPousoMs = lerLongObrigatorio(propriedades, "operacao.tempo_pouso_ms");
        long tempoDecolagemMs = lerLongObrigatorio(propriedades, "operacao.tempo_decolagem_ms");
        long intervaloOperacoesMs = lerLongObrigatorio(propriedades, "aviao.intervalo_entre_operacoes_ms");
        long tempoEsperaSolicitacoesMs = lerLongObrigatorio(propriedades, "aviao.tempo_espera_entre_solicitacoes_ms");

        PoliticaEscalonamento politica = lerPolitica(propriedades, "torre.politica_prioridade");
        int limitePousosConsecutivos = lerInteiroOpcional(propriedades, "torre.limite_pousos_consecutivos", 3);
        long tempoAntiStarvationMs = lerLongOpcional(propriedades, "torre.tempo_limite_anti_starvation_ms", 6000L);
        boolean modoFalhas = lerBooleanoOpcional(propriedades, "concorrencia.modo_demonstracao_falhas", false);
        int maxEventos = lerInteiroOpcional(propriedades, "eventos.quantidade_maxima", 12);

        return new ConfiguracaoSimulacao(
            nomeCenario,
            quantidadePistas,
            avioesPousando,
            avioesDecolando,
            intervaloPainelMs,
            tempoPousoMs,
            tempoDecolagemMs,
            intervaloOperacoesMs,
            politica,
            tempoEsperaSolicitacoesMs,
            limitePousosConsecutivos,
            tempoAntiStarvationMs,
            modoFalhas,
            maxEventos
        );
    }

    private static int lerInteiroObrigatorio(Properties props, String chave) throws ExcecaoConfiguracaoInvalida {
        String valor = props.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            throw new ExcecaoConfiguracaoInvalida("Parâmetro obrigatório ausente: '" + chave + "'.");
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            throw new ExcecaoConfiguracaoInvalida("O parâmetro '" + chave + "' deve ser um número inteiro válido. Valor encontrado: '" + valor + "'.", e);
        }
    }

    private static long lerLongObrigatorio(Properties props, String chave) throws ExcecaoConfiguracaoInvalida {
        String valor = props.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            throw new ExcecaoConfiguracaoInvalida("Parâmetro obrigatório ausente: '" + chave + "'.");
        }
        try {
            return Long.parseLong(valor.trim());
        } catch (NumberFormatException e) {
            throw new ExcecaoConfiguracaoInvalida("O parâmetro '" + chave + "' deve ser um número inteiro longo (ms). Valor encontrado: '" + valor + "'.", e);
        }
    }

    private static int lerInteiroOpcional(Properties props, String chave, int padrao) throws ExcecaoConfiguracaoInvalida {
        String valor = props.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            return padrao;
        }
        try {
            return Integer.parseInt(valor.trim());
        } catch (NumberFormatException e) {
            throw new ExcecaoConfiguracaoInvalida("O parâmetro '" + chave + "' deve ser um número inteiro válido. Valor encontrado: '" + valor + "'.", e);
        }
    }

    private static long lerLongOpcional(Properties props, String chave, long padrao) throws ExcecaoConfiguracaoInvalida {
        String valor = props.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            return padrao;
        }
        try {
            return Long.parseLong(valor.trim());
        } catch (NumberFormatException e) {
            throw new ExcecaoConfiguracaoInvalida("O parâmetro '" + chave + "' deve ser um número inteiro longo (ms). Valor encontrado: '" + valor + "'.", e);
        }
    }

    private static boolean lerBooleanoOpcional(Properties props, String chave, boolean padrao) throws ExcecaoConfiguracaoInvalida {
        String valor = props.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            return padrao;
        }
        String limpo = valor.trim().toLowerCase();
        if ("true".equals(limpo) || "false".equals(limpo)) {
            return Boolean.parseBoolean(limpo);
        }
        throw new ExcecaoConfiguracaoInvalida("O parâmetro '" + chave + "' deve ser 'true' ou 'false'. Valor encontrado: '" + valor + "'.");
    }

    private static PoliticaEscalonamento lerPolitica(Properties props, String chave) throws ExcecaoConfiguracaoInvalida {
        String valor = props.getProperty(chave);
        if (valor == null || valor.isBlank()) {
            return PoliticaEscalonamento.PRIORIDADE_POUSO_COM_AGING;
        }
        try {
            return PoliticaEscalonamento.aPartirDeTexto(valor);
        } catch (IllegalArgumentException e) {
            throw new ExcecaoConfiguracaoInvalida(
                "Política inválida em '" + chave + "': '" + valor + "'. Valores aceitos: PRIORIDADE_POUSO_COM_AGING, ALTERNANCIA_EQUILIBRADA, FIFO_ESTRITO.",
                e
            );
        }
    }
}