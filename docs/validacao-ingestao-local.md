# Validação da ingestão e do retrieval local — 13/11/2026

Execução real em Windows, Java 21 e aplicação Spring Boot em `http://127.0.0.1:8080/`.
Qdrant local em `http://127.0.0.1:6335`.

## Coleção e configuração

- Coleção física nova: `baseia_normas_leis_openai_20261113_v1` (sem aliases).
- Vetor nomeado `dense`, 1.536 dimensões, distância `Cosine`.
- Embeddings `text-embedding-3-small`, com a chave OpenAI existente no IntelliJ.
- `.env.ingestao.local` guarda somente configuração sem segredo. O script
  `scripts/iniciar-local.ps1` reutiliza a chave do ambiente ou do IntelliJ na memória
  do processo. As variáveis também foram configuradas na Run Configuration existente.
- As requisições HTTPS usam o proxy local `127.0.0.1:18080`; o Qdrant recebe chamadas HTTP diretas.

## Entradas e preparo

Os JSONs de exemplo disponíveis são normas MB. Para a lei foi utilizado o HTML já existente,
sem criar uma conversão artificial para MinerU:

| Documento | Entrada | Nós | Chunks | Alertas | Indexação |
| --- | --- | ---: | ---: | ---: | --- |
| SGM-303 / 7REV | `src/main/resources/exemplos/extracao_mineru_2/SGM-303-Rev7.json` | 1599 | 1253 | 41 | HTTP 200, 1253 pontos, 36.207 s |
| Lei 14.129 / 2021 | `src/test/resources/ingestao/legislacao/lei_14129_2021.html` | 296 | 273 | 0 | HTTP 200, 273 pontos, 12.671 s |

O preparo preservou IDs únicos, pais existentes, hierarquia em todos os chunks e
rastreabilidade dos conteúdos. Nenhum nó de TEXTO, LISTA, ITEM_LISTA, TABELA, EQUACAO,
ALINEA, SUBALINEA, PARAGRAFO ou INCISO não vazio ficou sem cobertura em um chunk.
Capítulos e headings podem existir somente como contexto. As árvores e os chunks completos
estão nos JSONs de preparação.

A norma contém oito capítulos e foi preparada sem anexos permitidos. A lei conserva
14 chunks identificados como redação citada de outras leis; esses trechos não foram
tratados como dispositivos próprios ou consolidação de vigência.

## Revisão dos alertas e correções

A revisão foi estrutural e textual contra os blocos do JSON original. **Não houve conferência
visual com os PDFs originais**, que não integram esta execução. Todos os 41 alertas finais da
norma foram confrontados com os respectivos blocos: o texto dos nós revisados coincide com a
concatenação das origens. A decisão foi preservar os marcadores e textos para esta coleção de
validação local e registrar as pendências. O arquivo `revisao-norma.json` conserva cada alerta,
texto, caminho e origem. A lei não gerou alertas.

| Código | Quantidade | Conclusão |
| --- | ---: | --- |
| OCR_I_OU_L | 13 | Sequências k) / I) / m) exigem conferir I maiúsculo versus l minúsculo no PDF; o parentesco atual pode refletir a ambiguidade da extração. |
| SEQUENCIA_ALINEA | 12 | Saltos k) → m) associados às ambiguidades anteriores; texto preservado. |
| SEQUENCIA_SUBALINEA | 3 | Uma regressão II) → I) e a sequência VIII) → XIX) → X); sem renumeração automática. |
| MARCADOR_REPETIDO | 1 | I) repetido sob o mesmo pai, na página física 48. |
| HIFENIZACAO_AMBIGUA | 12 | Palavras quebradas entre linhas, inclusive termos que podem conservar hífen; grafia preservada. |

Não foram encontrados alertas finais de GLIFO_NAO_MAPEADO, ROMANO_INVALIDO ou
MARCADOR_NAO_CLASSIFICADO. A indexação da norma sem confirmação foi recusada com HTTP 409;
após revisão, foi executada com `confirmarAlertas=true`.

Durante a revisão foram corrigidos dois problemas de código, cobertos por regressões sintéticas:

1. Ordenação de folhas após achatar listas: na página física 35, os índices globais
   6/7/8/9 agora mantêm a sequência a)/b)/c)/d), mesmo com b) fora do contêiner. Isso
   eliminou dois alertas artificiais; o preparo inicial tinha 43 e o final tem 41.
2. Seleção de chunks: uma seção numérica contendo prosa com letras minúsculas no próprio
   bloco permanece indexável. Apenas o heading isolado em caixa alta, sem conteúdo textual
   filho, é omitido. Não foi feita separação heurística entre título e prosa dentro de um bloco.

## Conferência da indexação

- Respostas HTTP 200 em ambas as indexações.
- Contagem exata no Qdrant: **1.526 pontos**, sendo 1.253 da SGM-303 e 273 da Lei 14.129.
- Todos os 1.526 pontos foram lidos por scroll e confrontados com o preparo: IDs, texto,
  documento/versão, pai, ancestrais, tipos/marcadores da hierarquia e nós cobertos coincidem.
- `text` e `hierarchy` continuam separados; não há `section_map` embutido no payload.
- A coleção foi criada nesta execução; as requisições de escrita foram dirigidas a ela.

## Retrieval real

A página chama `POST /retrieval`. O servidor gera o embedding da pergunta e solicita dez
vizinhos em `dense`, usando a API de consulta do Qdrant. Não há LLM de geração ou reranker.
As três chamadas abaixo retornaram exatamente dez pontos, em ordem decrescente de score,
com hierarquia disponível em todos eles.

| Pergunta | Resultados | Documentos retornados | Duração |
| --- | ---: | --- | ---: |
| Quais são as responsabilidades do Gestor de Bens Patrimoniais? | 10 | SGM-303: 10 | 0.429 s |
| Quais são os princípios e diretrizes do Governo Digital? | 10 | LEI-14129: 10 | 0.341 s |
| Como deve ser realizado o inventário de bens patrimoniais? | 10 | SGM-303: 10 | 0.319 s |

Exemplo do primeiro resultado para inventário:

```text
Capítulo: 2 — CONTROLE PATRIMONIAL
Seção: 2.8 — CONTROLE DA MOVIMENTAÇÃO PATRIMONIAL
Item: 2.8.5 — Inventário
Alínea: c) — Formalização do Inventário
Subalínea: III) — [rótulo disponível na fonte]
Texto recuperado: III) na realização dos Inventários, os bens eventualmente encontrados
sem nenhuma referência de registro, número patrimonial, símbolo, preço, data de aquisição
ou outro elemento qualquer de identificação, deverão ser submetidos à avaliação da Comissão
de Avaliação de Bens, a fim de serem devidamente registrados;
```

A interface diferencia Seção/Item de normas MB e Artigo/Inciso de leis HTML, mostra score,
documento/versão, páginas físicas ou âncora DOM e sinaliza redações citadas. Ela usa
`textContent` para exibir conteúdo de fonte, sem executar HTML recuperado.

## Validação e limites

- `mvnw.cmd -o --batch-mode --no-transfer-progress package`: **163 testes**, zero falhas,
  erros ou testes ignorados; BUILD SUCCESS. Contagem extraída do build atual, sem somar
  relatórios antigos de classes já removidas.
- JavaScript da página aprovado por `node --check`.
- Página HTTP 200 com conteúdo idêntico ao arquivo fonte empacotado.
- Pergunta vazia, ausente ou acima de 2.000 caracteres recusada com HTTP 400.
- O teste visual do Chrome foi bloqueado pela ferramenta de Computer Use, que não conseguiu
  confirmar a URL ativa no Windows. A interface foi validada por fonte, sintaxe e HTTP; não
  foi comprovada a apresentação visual no navegador.
- OCR, hifenização e grafia suspeita permanecem pendentes de conferência com o PDF. Esta
  execução não comprova fidelidade integral ao documento impresso nem vigência jurídica.
- Reindexação continua sem exclusão automática de pontos obsoletos.

## Evidências locais

Em `artifacts/ingestao-local/` (ignorado pelo Git): `preparacao-norma.json`,
`preparacao-lei.json`, `revisao-norma.json`, `revisao-lei.json`, `indexacao-norma.json`,
`indexacao-lei.json`, `resumo-preparacao.json`, `verificacao-qdrant.json` e
`retrieval-norma.json`, `retrieval-lei.json`, `retrieval-inventario.json`.

Hashes SHA-256 dos arquivos de entrada:

- `SGM-303-Rev7.json`: `5112c8674e601c97ec79f8e674b25d744de517fe3c95671a99860b28ea67a30e`
- `lei_14129_2021.html`: `89fb521e4540a683689b3007fe0fdf884ce3bf7b56650397ba7f9dd1c0016f00`
