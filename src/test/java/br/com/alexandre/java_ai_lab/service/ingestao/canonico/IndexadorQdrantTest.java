package br.com.alexandre.java_ai_lab.service.ingestao.canonico;

import br.com.alexandre.java_ai_lab.dto.ElementoNormativo;
import br.com.alexandre.java_ai_lab.dto.PaisNormativos;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Verifica a publicação explícita e a associação dos embeddings em lote aos pontos. */
class IndexadorQdrantTest {
    /** Cria a coleção física ausente e publica o vetor nomeado com texto e hierarquia separados. */
    @Test
    @SuppressWarnings("unchecked")
    void indexaEmbeddingsEmLoteEConservaPayload() {
        var preparacao = preparacao("Conteúdo original.");
        ObjectProvider<EmbeddingModel> modelos = mock(ObjectProvider.class);
        EmbeddingModel modelo = mock(EmbeddingModel.class);
        when(modelos.getIfAvailable()).thenReturn(modelo);
        when(modelo.embed(anyList())).thenReturn(List.of(new float[]{0.2f, 0.4f}));
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("http://qdrant/collections/nova"))
                .andRespond(withResourceNotFound());
        servidor.expect(requestTo("http://qdrant/collections/nova"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json("{\"vectors\":{\"dense\":{\"size\":2,\"distance\":\"Cosine\"}}}"))
                .andRespond(withSuccess());
        servidor.expect(requestTo("http://qdrant/collections/nova/points?wait=true"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Conteúdo original.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"hierarchy\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"dense\"")))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        var indexador = new IndexadorQdrant(modelos, new QdrantPayloadBuilder(), builder,
                "http://qdrant", "nova", "dense");
        assertEquals(1, indexador.indexar(preparacao, false));
        verify(modelo).embed(List.of(preparacao.chunks().getFirst().textoEmbedding()));
        servidor.verify();
    }

    /** Confirmar alertas nunca libera glifos sem mapeamento nem chama o modelo. */
    @Test
    @SuppressWarnings("unchecked")
    void glifoNaoMapeadoBloqueiaMesmoComConfirmacao() {
        ObjectProvider<EmbeddingModel> modelos = mock(ObjectProvider.class);
        var indexador = new IndexadorQdrant(modelos, new QdrantPayloadBuilder(), RestClient.builder(),
                "http://qdrant", "nova", "dense");
        assertThrows(IllegalArgumentException.class, () -> indexador.indexar(preparacao("a\u0013vidades"), true));
        verifyNoInteractions(modelos);
    }

    /** Constrói dados sintéticos sem arquivos de extração ou serviços externos. */
    private ModeloCanonico.Preparacao preparacao(String texto) {
        var capitulo = new ElementoNormativo(ElementoNormativo.Tipo.CAPITULO, "CAPÍTULO 1",
                "CAPÍTULO 1. TESTE", 1, "1-1", 0, List.of(0.1,0.1,0.9,0.2), false, PaisNormativos.vazios());
        var conteudo = new ElementoNormativo(ElementoNormativo.Tipo.TEXTO, null, texto, 1, "1-1", 1,
                List.of(0.1,0.3,0.9,0.4), false,
                new PaisNormativos("CAPÍTULO 1. TESTE", null, null, null, null, null));
        return new PreparadorNormativo(new ConstrutorArvoreNormativa(), new ValidadorArvoreNormativa(),
                new ChunkerContextual()).norma("TESTE", "v1", List.of(capitulo, conteudo));
    }
}
