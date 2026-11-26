package oliveconnectBE.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record AiAnalysisResponse(
        List<AiDetection> predictions,
        @JsonProperty("image_width") int imageWidth,
        @JsonProperty("image_height") int imageHeight) {
}
