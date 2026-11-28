package eventos;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Representa um evento registrado durante a execução do simulador.
 */
public final class EventoSimulacao {

    private static final DateTimeFormatter FORMATADOR_HORA = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    private final LocalTime horario;
    private final String origem;
    private final String mensagem;
    private final boolean critico;

    public EventoSimulacao(String origem, String mensagem, boolean critico) {
        this.horario = LocalTime.now();
        this.origem = origem;
        this.mensagem = mensagem;
        this.critico = critico;
    }

    public LocalTime getHorario() {
        return horario;
    }

    public String getOrigem() {
        return origem;
    }

    public String getMensagem() {
        return mensagem;
    }

    public boolean isCritico() {
        return critico;
    }

    @Override
    public String toString() {
        String prefixo = critico ? "[ALERTA] " : "";
        return String.format("[%s] %-10s | %s%s",
            horario.format(FORMATADOR_HORA), origem, prefixo, mensagem);
    }
}