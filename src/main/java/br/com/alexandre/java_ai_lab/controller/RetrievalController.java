package br.com.alexandre.java_ai_lab.controller;

import br.com.alexandre.java_ai_lab.dto.RespostaRetrieval;
import br.com.alexandre.java_ai_lab.service.retrieval.ConsultaQdrantService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** Recebe perguntas do frontend local e expõe somente os trechos e sua hierarquia. */
@RestController
public class RetrievalController {
    private final ConsultaQdrantService consulta;

    /** Conecta a entrada HTTP à busca semântica sem alterar os contratos de ingestão. */
    public RetrievalController(ConsultaQdrantService consulta) {
        this.consulta = consulta;
    }

    /** Devolve até dez pontos; falhas externas recebem mensagem sem credenciais ou vetores. */
    @PostMapping(value = "/retrieval", consumes = MediaType.APPLICATION_JSON_VALUE)
    public RespostaRetrieval consultar(@RequestBody Pergunta entrada) {
        try {
            return consulta.consultar(entrada.pergunta());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Não foi possível consultar o serviço de embeddings ou o Qdrant.", e);
        }
    }

    /** Pergunta digitada pelo usuário; o limite de resultados é fixado no servidor. */
    public record Pergunta(String pergunta) { }
}
