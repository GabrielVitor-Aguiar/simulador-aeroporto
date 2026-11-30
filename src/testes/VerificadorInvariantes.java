package testes;

import aviao.Aviao;
import aviao.EstadoAviao;
import pista.EstadoPista;
import pista.Pista;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Verifica as invariantes de estado compartilhado entre Pistas e Aviões.
 * Deve ser executado com asserções habilitadas (-ea).
 */
public final class VerificadorInvariantes {

    private VerificadorInvariantes() {
    }

    public static void verificarEstadoGlobal(List<Pista> pistas, List<Aviao> avioes) {
        Set<String> avioesEmPista = new HashSet<>();

        for (Pista pista : pistas) {
            Pista.RetratoPista rp = pista.obterRetrato(1000L);

            if (rp.estado() == EstadoPista.OCUPADA) {
                assert rp.aviaoOcupante() != null && !rp.aviaoOcupante().isBlank()
                    : "Invariante violada: Pista " + rp.identificador() + " OCUPADA sem avião associado.";
                assert rp.operacaoAtual() != null
                    : "Invariante violada: Pista " + rp.identificador() + " OCUPADA sem operação associada.";
                assert avioesEmPista.add(rp.aviaoOcupante())
                    : "Invariante violada: Avião " + rp.aviaoOcupante() + " associado simultaneamente a duas pistas.";
            } else {
                assert rp.aviaoOcupante() == null
                    : "Invariante violada: Pista " + rp.identificador() + " LIVRE com avião associado (" + rp.aviaoOcupante() + ").";
                assert rp.operacaoAtual() == null
                    : "Invariante violada: Pista " + rp.identificador() + " LIVRE com operação associada.";
            }
        }

        if (avioes != null) {
            Set<String> avioesOperandoNaPista = new HashSet<>();
            for (Aviao aviao : avioes) {
                EstadoAviao estado = aviao.getEstadoAtual();
                String pistaAviao = aviao.getPistaAtual();

                if (estado == EstadoAviao.POUSANDO || estado == EstadoAviao.DECOLANDO) {
                    assert pistaAviao != null
                        : "Invariante violada: Avião " + aviao.getIdentificador() + " operando sem pista associada.";
                    assert avioesOperandoNaPista.add(aviao.getIdentificador())
                        : "Invariante violada: Avião " + aviao.getIdentificador() + " duplicado em operação.";
                }
            }
        }
    }
}