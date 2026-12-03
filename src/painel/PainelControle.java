package painel;

import aviao.Aviao;
import aviao.EstadoAviao;
import concorrencia.ControleConcorrencia;
import configuracao.ConfiguracaoSimulacao;
import eventos.EstatisticasAeroporto;
import eventos.EventoSimulacao;
import eventos.RegistroEventos;
import pista.EstadoPista;
import pista.Pista;
import torre.TorreControle;

import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Thread observadora responsável por renderizar o painel textual animado no terminal
 * em intervalo configurável ({@code painel.intervalo_atualizacao_ms}).
 *
 * CONCEITO DE CONCORRÊNCIA (Leitura Consistente via Snapshots Imutáveis):
 * Em vez de travar o aeroporto inteiro durante a impressão em tela (o que prejudicaria
 * a concorrência), o PainelControle consome "retratos" imutáveis (Java Records) gerados
 * sob lock pelas classes Pista, TorreControle e EstatisticasAeroporto, e lê campos
 * {@code volatile} nos aviões. Isso evita dirty reads e ConcurrentModificationException.
 */
public class PainelControle implements Runnable {

    private static final DateTimeFormatter FORMATADOR_HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final char[] QUADROS_ANIMACAO = {'|', '/', '-', '\\'};

    private final ConfiguracaoSimulacao configuracao;
    private final List<Pista> pistas;
    private final List<Aviao> avioes;
    private final TorreControle torreControle;
    private final RegistroEventos registroEventos;
    private final EstatisticasAeroporto estatisticas;
    private final ControleConcorrencia controleConcorrencia;

    private int indiceAnimacao = 0;

    public PainelControle(
            ConfiguracaoSimulacao configuracao,
            List<Pista> pistas,
            List<Aviao> avioes,
            TorreControle torreControle,
            RegistroEventos registroEventos,
            EstatisticasAeroporto estatisticas,
            ControleConcorrencia controleConcorrencia) {
        this.configuracao = configuracao;
        this.pistas = List.copyOf(pistas);
        this.avioes = List.copyOf(avioes);
        this.torreControle = torreControle;
        this.registroEventos = registroEventos;
        this.estatisticas = estatisticas;
        this.controleConcorrencia = controleConcorrencia;
    }

    @Override
    public void run() {
        try {
            while (controleConcorrencia.estaExecutando() && !Thread.currentThread().isInterrupted()) {
                renderizarPainel();
                Thread.sleep(configuracao.getIntervaloAtualizacaoPainelMs());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            controleConcorrencia.notificarThreadEncerrada();
        }
    }

    private void renderizarPainel() {
        Duration decorrido = controleConcorrencia.getTempoDecorrido();
        long tempoTotalMs = Math.max(1L, decorrido.toMillis());
        long minutos = decorrido.toMinutes();
        long segundos = decorrido.toSecondsPart();

        EstatisticasAeroporto.ResumoEstatisticas resumo = estatisticas.gerarResumo();
        TorreControle.RetratoTorre retratoTorre = torreControle.obterRetrato();
        List<EventoSimulacao> eventosRecentes = registroEventos.obterEventosRecentes();

        long avioesAtivos = avioes.stream()
            .filter(a -> a.getEstadoAtual() != EstadoAviao.ENCERRADO)
            .count();

        char quadro = QUADROS_ANIMACAO[indiceAnimacao++ % QUADROS_ANIMACAO.length];
        String modoFalhaTexto = configuracao.isModoDemonstracaoFalhas()
            ? "ATIVADO (DEMONSTRAÇÃO)"
            : "DESATIVADO (SEGURO)";

        // Monta todo o quadro em um único StringBuilder antes de enviar ao terminal,
        // evitando intercalação de linhas e reduzindo cintilação visual.
        StringBuilder sb = new StringBuilder(2048);
        sb.append("\033[H\033[2J");
        sb.append("========================================================================================\n");
        sb.append(String.format(" [%c] SIMULADOR DE CONTROLE DE TRÁFEGO AÉREO | %s%n",
            quadro, configuracao.getNomeCenario()));
        sb.append(String.format(" Hora Atual: %s | Tempo Decorrido: %02d:%02d | Modo Falhas: %s%n",
            LocalTime.now().format(FORMATADOR_HORA), minutos, segundos, modoFalhaTexto));
        sb.append(String.format(" Política Torre: %s | Atualização: %d ms%n",
            configuracao.getPoliticaPrioridade().getDescricao(),
            configuracao.getIntervaloAtualizacaoPainelMs()));
        sb.append("========================================================================================\n");

        sb.append(String.format(" Aviões Ativos: %d/%d   | Solicitações Pouso: %d   | Solicitações Decolagem: %d%n",
            avioesAtivos, avioes.size(), resumo.totalSolicitacoesPouso(), resumo.totalSolicitacoesDecolagem()));
        sb.append(String.format(" Pousos Concluídos: %d  | Decolagens Concluídas: %d | Falhas Concorrência: %d%n",
            resumo.totalPousosConcluidos(), resumo.totalDecolagensConcluidas(),
            controleConcorrencia.getFalhasConcorrenciaDetectadas()));
        sb.append(String.format(" Espera Média Pouso: %.0f ms | Espera Média Decolagem: %.0f ms%n",
            resumo.tempoMedioEsperaPousoMs(), resumo.tempoMedioEsperaDecolagemMs()));
        sb.append(String.format(" Maior Espera Atual na Fila: %s%n", retratoTorre.aviaoEsperandoMaisTempo()));
        sb.append("----------------------------------------------------------------------------------------\n");

        // SEÇÃO 1: ESTADO DAS PISTAS
        sb.append(" ESTADO DAS PISTAS:\n");
        for (Pista pista : pistas) {
            Pista.RetratoPista rp = pista.obterRetrato(tempoTotalMs);
            String status = (rp.estado() == EstadoPista.OCUPADA) ? "OCUPADA" : "LIVRE  ";
            String ocupante = (rp.aviaoOcupante() != null) ? rp.aviaoOcupante() : "---";
            String operacao = (rp.operacaoAtual() != null) ? rp.operacaoAtual().name() : "---";
            sb.append(String.format("  - Pista %s : [ %s ] | Ocupante: %-7s | Operação: %-9s | Uso: %5.1f%%%n",
                rp.identificador(), status, ocupante, operacao, rp.percentualUtilizacao()));
        }
        sb.append("----------------------------------------------------------------------------------------\n");

        // SEÇÃO 2: ESTADO DOS AVIÕES (visão completa de todas as threads ativas)
        sb.append(" ESTADO DOS AVIÕES:\n");
        sb.append(String.format("  %-10s | %-30s | %-8s | %-20s%n",
            "VOO", "ESTADO ATUAL", "PISTA", "DESTINO"));
        sb.append("  -----------+--------------------------------+----------+----------------------\n");
        for (Aviao aviao : avioes) {
            String pistaAtual = (aviao.getPistaAtual() != null) ? "Pista " + aviao.getPistaAtual() : "---";
            sb.append(String.format("  %-10s | %-30s | %-8s | %-20s%n",
                aviao.getIdentificador(),
                aviao.getEstadoAtual().getDescricao(),
                pistaAtual,
                aviao.getDestinoOperacao()));
        }
        sb.append("----------------------------------------------------------------------------------------\n");

        // SEÇÃO 3: FILAS DA TORRE
        String filaPousosTxt = retratoTorre.filaPousos().isEmpty()
            ? "[Vazia]"
            : String.join(" -> ", retratoTorre.filaPousos());
        String filaDecolagensTxt = retratoTorre.filaDecolagens().isEmpty()
            ? "[Vazia]"
            : String.join(" -> ", retratoTorre.filaDecolagens());

        sb.append(String.format(" FILA DE POUSOS (%d)     : %s%n",
            retratoTorre.filaPousos().size(), filaPousosTxt));
        sb.append(String.format(" FILA DE DECOLAGENS (%d) : %s%n",
            retratoTorre.filaDecolagens().size(), filaDecolagensTxt));
        sb.append("----------------------------------------------------------------------------------------\n");

        // SEÇÃO 4: ÚLTIMOS EVENTOS REGISTRADOS
        sb.append(" ÚLTIMOS EVENTOS REGISTRADOS:\n");
        if (eventosRecentes.isEmpty()) {
            sb.append("  (Aguardando eventos...)\n");
        } else {
            for (EventoSimulacao evento : eventosRecentes) {
                sb.append("  ").append(evento).append('\n');
            }
        }
        sb.append("========================================================================================\n");
        sb.append(" Pressione [ENTER] ou [Ctrl+C] para encerrar a simulação com segurança...\n");

        System.out.print(sb);
        System.out.flush();
    }
}