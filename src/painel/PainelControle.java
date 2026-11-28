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
import java.util.ArrayList;
import java.util.List;

/**
 * Painel textual animado exibido no terminal em intervalo configurável.
 * Centraliza toda a escrita na saída padrão durante a simulação.
 */
public class PainelControle implements Runnable {

    private static final DateTimeFormatter FORMATADOR_RELOGIO = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final char[] SPINNER_ANIMACAO = {'|', '/', '-', '\\'};

    private final ConfiguracaoSimulacao configuracao;
    private final List<Pista> pistas;
    private final List<Aviao> avioes;
    private final TorreControle torreControle;
    private final RegistroEventos registroEventos;
    private final EstatisticasAeroporto estatisticas;
    private final ControleConcorrencia controleConcorrencia;

    private int quadroAnimacao = 0;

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
                renderizarQuadro();
                Thread.sleep(configuracao.getIntervaloAtualizacaoPainelMs());
            }
            // Renderiza um último quadro atualizado antes do encerramento
            renderizarQuadro();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            controleConcorrencia.notificarThreadEncerrada();
        }
    }

    private void renderizarQuadro() {
        char simboloAnimado = SPINNER_ANIMACAO[quadroAnimacao % SPINNER_ANIMACAO.length];
        quadroAnimacao++;

        Duration decorrido = controleConcorrencia.getTempoDecorrido();
        long tempoTotalMs = Math.max(1L, decorrido.toMillis());
        long minutos = decorrido.toMinutes();
        long segundos = decorrido.toSecondsPart();

        TorreControle.RetratoTorre retratoTorre = torreControle.obterRetrato();
        EstatisticasAeroporto.ResumoEstatisticas resumoStats = estatisticas.gerarResumo();
        List<EventoSimulacao> eventosRecentes = registroEventos.obterEventosRecentes();
        List<EventoSimulacao> alertas = registroEventos.obterOcorrenciasCriticas();

        int avioesAtivos = 0;
        List<String> operacoesEmAndamento = new ArrayList<>();
        for (Aviao aviao : avioes) {
            EstadoAviao estado = aviao.getEstadoAtual();
            if (estado != EstadoAviao.ENCERRADO) {
                avioesAtivos++;
            }
            if (estado == EstadoAviao.POUSANDO || estado == EstadoAviao.DECOLANDO) {
                operacoesEmAndamento.add(String.format("%s -> %s (Pista %s | Destino: %s)",
                    aviao.getIdentificador(),
                    estado.getDescricao(),
                    aviao.getPistaAtual(),
                    aviao.getDestinoOperacao()));
            }
        }

        StringBuilder sb = new StringBuilder(2048);
        // Sequência ANSI para limpar tela e posicionar cursor no topo
        sb.append("\033[H\033[2J");
        sb.append("========================================================================================\n");
        sb.append(String.format(" [%c] SIMULADOR DE CONTROLE DE TRÁFEGO AÉREO | %s\n",
            simboloAnimado, configuracao.getNomeCenario()));
        sb.append(String.format(" Hora Atual: %s | Tempo Decorrido: %02d:%02d | Modo Falhas: %s\n",
            LocalTime.now().format(FORMATADOR_RELOGIO),
            minutos,
            segundos,
            configuracao.isModoDemonstracaoFalhas() ? "ATIVADO (DEMONSTRAÇÃO)" : "DESATIVADO (SEGURO)"));
        sb.append(" Política Torre: ").append(configuracao.getPoliticaPrioridade().getDescricao()).append("\n");
        sb.append("========================================================================================\n");

        // Indicadores numéricos
        sb.append(String.format(" Aviões Ativos: %d/%d   | Solicitações Pouso: %d   | Solicitações Decolagem: %d\n",
            avioesAtivos, avioes.size(),
            resumoStats.totalSolicitacoesPouso(), resumoStats.totalSolicitacoesDecolagem()));
        sb.append(String.format(" Pousos Concluídos: %d  | Decolagens Concluídas: %d | Falhas Concorrência: %d\n",
            resumoStats.totalPousosConcluidos(), resumoStats.totalDecolagensConcluidas(),
            controleConcorrencia.getFalhasConcorrenciaDetectadas()));
        sb.append(String.format(" Espera Média Pouso: %.0f ms | Espera Média Decolagem: %.0f ms\n",
            resumoStats.tempoMedioEsperaPousoMs(), resumoStats.tempoMedioEsperaDecolagemMs()));
        sb.append(" Maior Espera Atual na Fila: ").append(retratoTorre.aviaoEsperandoMaisTempo()).append("\n");
        sb.append("----------------------------------------------------------------------------------------\n");

        // Estado das pistas
        sb.append(" ESTADO DAS PISTAS:\n");
        for (Pista pista : pistas) {
            Pista.RetratoPista rp = pista.obterRetrato(tempoTotalMs);
            if (rp.estado() == EstadoPista.LIVRE) {
                sb.append(String.format("  * Pista %s : [ LIVRE   ] | Ocupante: ---     | Operação: ---       | Uso: %5.1f%%\n",
                    rp.identificador(), rp.percentualUtilizacao()));
            } else {
                sb.append(String.format("  * Pista %s : [ OCUPADA ] | Ocupante: %-7s | Operação: %-9s | Uso: %5.1f%%\n",
                    rp.identificador(), rp.aviaoOcupante(), rp.operacaoAtual(), rp.percentualUtilizacao()));
            }
        }
        sb.append("----------------------------------------------------------------------------------------\n");

        // Filas de espera
        sb.append(String.format(" FILA DE POUSOS (%d)     : %s\n",
            retratoTorre.filaPousos().size(),
            retratoTorre.filaPousos().isEmpty() ? "[Vazia]" : String.join(" -> ", retratoTorre.filaPousos())));
        sb.append(String.format(" FILA DE DECOLAGENS (%d) : %s\n",
            retratoTorre.filaDecolagens().size(),
            retratoTorre.filaDecolagens().isEmpty() ? "[Vazia]" : String.join(" -> ", retratoTorre.filaDecolagens())));
        sb.append("----------------------------------------------------------------------------------------\n");

        // Operações em andamento
        sb.append(" OPERAÇÕES EM ANDAMENTO:\n");
        if (operacoesEmAndamento.isEmpty()) {
            sb.append("  (Nenhuma aeronave em pista neste instante)\n");
        } else {
            for (String op : operacoesEmAndamento) {
                sb.append("  > ").append(op).append("\n");
            }
        }
        sb.append("----------------------------------------------------------------------------------------\n");

        // Últimos eventos
        sb.append(" ÚLTIMOS EVENTOS REGISTRADOS:\n");
        if (eventosRecentes.isEmpty()) {
            sb.append("  (Aguardando eventos...)\n");
        } else {
            for (EventoSimulacao ev : eventosRecentes) {
                sb.append("  ").append(ev).append("\n");
            }
        }

        // Ocorrências excepcionais
        if (!alertas.isEmpty()) {
            sb.append("----------------------------------------------------------------------------------------\n");
            sb.append(" OCORRÊNCIAS EXCEPCIONAIS / ALERTAS DE CONCORRÊNCIA (").append(alertas.size()).append("):\n");
            int inicio = Math.max(0, alertas.size() - 3);
            for (int i = inicio; i < alertas.size(); i++) {
                sb.append("  ! ").append(alertas.get(i)).append("\n");
            }
        }

        sb.append("========================================================================================\n");
        sb.append(" Pressione [ENTER] ou [Ctrl+C] para encerrar a simulação com segurança...\n");

        System.out.print(sb);
        System.out.flush();
    }
}