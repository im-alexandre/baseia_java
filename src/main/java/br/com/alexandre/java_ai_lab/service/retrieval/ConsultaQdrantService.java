package br.com.alexandre.java_ai_lab.service.retrieval;

import br.com.alexandre.java_ai_lab.dto.RespostaRetrieval;
import br.com.alexandre.java_ai_lab.dto.RespostaRetrieval.Nivel;
import br.com.alexandre.java_ai_lab.dto.RespostaRetrieval.Resultado;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Consulta a mesma coleção e o mesmo vetor nomeado usados pelo indexador normativo. */
@Service
public class ConsultaQdrantService {
    private final ObjectProvider<EmbeddingModel> modelos;
    private final RestClient cliente;
    private final String colecao;
    private final String vetorNome;

    /** Mantém o modelo opcional para que os endpoints de preparo continuem independentes dele. */
    public ConsultaQdrantService(ObjectProvider<EmbeddingModel> modelos, RestClient.Builder builder,
            @Value("${baseia.qdrant.url:http://localhost:6333}") String url,
            @Value("${baseia.qdrant.collection:normas_v1}") String colecao,
            @Value("${baseia.qdrant.vector-name:dense}") String vetorNome) {
        this.modelos = modelos;
        this.cliente = builder.baseUrl(url).build();
        this.colecao = colecao;
        this.vetorNome = vetorNome;
    }

    /** Gera um embedding da pergunta e solicita os dez pontos mais próximos, sem gerar resposta. */
    public RespostaRetrieval consultar(String pergunta) {
        if (pergunta == null || pergunta.isBlank() || pergunta.length() > 2000) {
            throw new IllegalArgumentException("Informe uma pergunta entre 1 e 2.000 caracteres.");
        }
        EmbeddingModel modelo = modelos.getIfAvailable();
        if (modelo == null) throw new IllegalStateException("Configure o modelo de embeddings para consultar.");
        String consulta = pergunta.strip();
        float[] vetor = modelo.embed(consulta);
        if (vetor == null || vetor.length == 0) throw new IllegalStateException("Embedding da pergunta vazio.");
        JsonNode resposta = cliente.post().uri("/collections/{colecao}/points/query", colecao)
                .body(Map.of("query", vetor, "using", vetorNome, "limit", 10,
                        "with_payload", true, "with_vector", false))
                .retrieve().body(JsonNode.class);
        if (resposta == null || !resposta.path("result").path("points").isArray()) {
            throw new IllegalStateException("O Qdrant não retornou uma lista de resultados.");
        }
        List<Resultado> resultados = new ArrayList<>();
        for (JsonNode ponto : resposta.path("result").path("points")) {
            JsonNode payload = ponto.path("payload");
            List<Nivel> hierarquia = new ArrayList<>();
            for (JsonNode nivel : payload.path("hierarchy")) {
                hierarquia.add(new Nivel(texto(nivel, "type"), texto(nivel, "marker"), texto(nivel, "label")));
            }
            resultados.add(new Resultado(ponto.path("id").asText(), ponto.path("score").asDouble(),
                    texto(payload, "document_id"), texto(payload, "document_version"),
                    texto(payload, "document_format"), texto(payload, "text"), hierarquia,
                    numero(payload, "page_start"), numero(payload, "page_end"),
                    texto(payload, "source_anchor"), payload.path("cited_text").asBoolean(false)));
        }
        return new RespostaRetrieval(colecao, consulta, resultados);
    }

    /** Preserva a ausência de metadados opcionais, em vez de expor o texto literal null. */
    private String texto(JsonNode no, String campo) {
        JsonNode valor = no.path(campo);
        return valor.isMissingNode() || valor.isNull() ? null : valor.asText();
    }

    /** HTML não tem páginas físicas; a ausência permanece explícita na resposta. */
    private Integer numero(JsonNode no, String campo) {
        return no.path(campo).isIntegralNumber() ? no.path(campo).asInt() : null;
    }
}
