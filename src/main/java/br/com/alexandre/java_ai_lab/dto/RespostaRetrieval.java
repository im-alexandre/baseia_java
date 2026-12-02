package br.com.alexandre.java_ai_lab.dto;

import java.util.List;

/** Contrato da busca semântica, com contexto separado do texto original de cada ponto. */
public record RespostaRetrieval(String colecao, String pergunta, List<Resultado> resultados) {
    /** Copia os resultados em ordem decrescente de similaridade fornecida pelo Qdrant. */
    public RespostaRetrieval {
        resultados = List.copyOf(resultados);
    }

    /** Trecho recuperado e metadados disponíveis para localizar o dispositivo na fonte. */
    public record Resultado(String id, double score, String documento, String versao, String formato,
                            String texto, List<Nivel> hierarquia, Integer paginaInicial,
                            Integer paginaFinal, String ancora, boolean citacao) {
        /** Conserva os níveis na ordem da raiz até o dispositivo do chunk. */
        public Resultado {
            hierarquia = List.copyOf(hierarquia);
        }
    }

    /** Nível tal como armazenado no payload, sem inventar títulos ou pais ausentes. */
    public record Nivel(String tipo, String marcador, String titulo) { }
}
