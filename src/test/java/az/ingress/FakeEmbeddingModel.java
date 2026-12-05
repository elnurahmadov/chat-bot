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
 * Deterministic embeddings for tests (no model server). Texts mentioning {@value #TOPIC} share one direction, all
 * other texts another, orthogonal one — so "vacation" questions find "vacation" chunks and nothing else matches.
 */
public class FakeEmbeddingModel implements EmbeddingModel {

    public static final String TOPIC = "məzuniyyət";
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
        boolean onTopic = text != null && text.toLowerCase(Locale.ROOT).contains(TOPIC);
        vector[onTopic ? 0 : 1] = 1.0f;
        return vector;
    }
}
