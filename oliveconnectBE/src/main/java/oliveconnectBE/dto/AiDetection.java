package oliveconnectBE.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AiDetection(
        @JsonProperty("class_name") String className,
        double confidence,
        double x,
        double y,
        double width,
        double height) {
}
