package az.ingress;

import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Deterministic embeddings for tests (no model server). Texts mentioning {@value #TOPIC} share one direction, texts
 * mentioning {@value #MORTGAGE_TOPIC} another; every other text gets its own direction from its hash — so "vacation"
 * questions find "vacation" chunks, and other questions find nothing (customers search every document, so an unrelated
 * document of another test must not match).
 */
public class FakeEmbeddingModel implements EmbeddingModel {

    public static final String TOPIC = "məzuniyyət";

    /**
     * A topic only one test uses, so its documents are surely within top-k.
     */
    public static final String MORTGAGE_TOPIC = "ipoteka";
    public static final int DIMENSIONS = 1024;

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<String> texts = request.getInstructions();
        return new EmbeddingResponse(IntStream.range(0, texts.size())
                .mapToObj(i -> new Embedding(vector(texts.get(i)), i))
                .toList());
    }

    @Override
    public float[] embed(Document document) {
        return vector(document.getText());
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    private static float[] vector(String text) {
        float[] vector = new float[DIMENSIONS];
        String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
        int direction = lower.contains(TOPIC) ? 0 : lower.contains(MORTGAGE_TOPIC) ? 1 : 2 + Math.floorMod(lower.hashCode(), DIMENSIONS - 2);
        vector[direction] = 1.0f;
        return vector;
    }
}
