package br.com.alexandre.java_ai_lab.service.retrieval;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Verifica o contrato Qdrant: dez vizinhos no vetor correto e hierarquia fiel ao payload. */
class ConsultaQdrantServiceTest {
    /** A busca preserva ordem, tipos legais, âncora HTML e ausência de paginação artificial. */
    @Test
    @SuppressWarnings("unchecked")
    void consultaDezPontosComHierarquiaEProveniencia() {
        ObjectProvider<EmbeddingModel> modelos = mock(ObjectProvider.class);
        EmbeddingModel modelo = mock(EmbeddingModel.class);
        when(modelos.getIfAvailable()).thenReturn(modelo);
        when(modelo.embed("governo digital")).thenReturn(new float[]{0.2f, 0.4f});
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("http://qdrant/collections/teste/points/query"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"query":[0.2,0.4],"using":"dense","limit":10,
                         "with_payload":true,"with_vector":false}
                        """))
                .andRespond(withSuccess("""
                        {"result":{"points":[{"id":"ponto-1","score":0.82,"payload":{
                          "document_id":"LEI-14129","document_version":"2021","document_format":"HTML",
                          "text":"Art. 1º Regra original.","source_anchor":"art1","cited_text":false,
                          "hierarchy":[{"type":"CAPITULO","marker":"I","label":"Disposições gerais"},
                                       {"type":"ARTIGO","marker":"Art. 1º","label":"Art. 1º Regra original."}]}}]}}
                        """, MediaType.APPLICATION_JSON));
        var resposta = new ConsultaQdrantService(modelos, builder, "http://qdrant", "teste", "dense")
                .consultar(" governo digital ");
        assertEquals("teste", resposta.colecao());
        var resultado = resposta.resultados().getFirst();
        assertEquals("Art. 1º Regra original.", resultado.texto());
        assertEquals("CAPITULO", resultado.hierarquia().getFirst().tipo());
        assertEquals("Art. 1º", resultado.hierarquia().getLast().marcador());
        assertEquals("art1", resultado.ancora());
        assertNull(resultado.paginaInicial());
        assertEquals(0.82, resultado.score());
        servidor.verify();
    }

    /** Perguntas vazias ou muito grandes não geram custo de embeddings nem chamadas ao Qdrant. */
    @Test
    @SuppressWarnings("unchecked")
    void validaPerguntaAntesDeChamarDependencias() {
        ObjectProvider<EmbeddingModel> modelos = mock(ObjectProvider.class);
        var servico = new ConsultaQdrantService(modelos, RestClient.builder(), "http://qdrant", "teste", "dense");
        assertThrows(IllegalArgumentException.class, () -> servico.consultar(" "));
        assertThrows(IllegalArgumentException.class, () -> servico.consultar("a".repeat(2001)));
        verifyNoInteractions(modelos);
    }
}
