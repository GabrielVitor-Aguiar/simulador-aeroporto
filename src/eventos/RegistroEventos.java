package eventos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Centralizador thread-safe de eventos e alertas da simulação.
 * Mantém um buffer circular dos eventos mais recentes e o histórico de ocorrências críticas.
 */
public class RegistroEventos {

    private final int capacidadeMaxima;
    private final Deque<EventoSimulacao> eventosRecentes;
    private final List<EventoSimulacao> ocorrenciasCriticas;
    private final ReentrantLock travaRegistro;

    public RegistroEventos(int capacidadeMaxima) {
        this.capacidadeMaxima = capacidadeMaxima;
        this.eventosRecentes = new ArrayDeque<>(capacidadeMaxima);
        this.ocorrenciasCriticas = new ArrayList<>();
        this.travaRegistro = new ReentrantLock();
    }

    public void registrarInfo(String origem, String mensagem) {
        adicionar(new EventoSimulacao(origem, mensagem, false));
    }

    public void registrarAlerta(String origem, String mensagem) {
        adicionar(new EventoSimulacao(origem, mensagem, true));
    }

    private void adicionar(EventoSimulacao evento) {
        travaRegistro.lock();
        try {
            if (eventosRecentes.size() == capacidadeMaxima) {
                eventosRecentes.removeFirst();
            }
            eventosRecentes.addLast(evento);
            if (evento.isCritico()) {
                ocorrenciasCriticas.add(evento);
            }
        } finally {
            travaRegistro.unlock();
        }
    }

    /**
     * Retorna uma cópia imutável dos eventos recentes para leitura segura pelo painel.
     */
    public List<EventoSimulacao> obterEventosRecentes() {
        travaRegistro.lock();
        try {
            return List.copyOf(eventosRecentes);
        } finally {
            travaRegistro.unlock();
        }
    }

    public List<EventoSimulacao> obterOcorrenciasCriticas() {
        travaRegistro.lock();
        try {
            return List.copyOf(ocorrenciasCriticas);
        } finally {
            travaRegistro.unlock();
        }
    }
}