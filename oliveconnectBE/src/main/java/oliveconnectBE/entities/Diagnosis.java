package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("diagnoses")
public class Diagnosis {

    @PrimaryKey
    private DiagnosisKey key;

    @Column("orchard_id")
    private UUID orchardId;

    @Column("orchard_name")
    private String orchardName;

    @Column("image_type")
    private String imageType;

    @Column("image_key")
    private String imageKey;

    @Column("disease_name")
    private String diseaseName;

    private Double confidence;

    @Column("detection_count")
    private Integer detectionCount;

    @Column("image_width")
    private Integer imageWidth;

    @Column("image_height")
    private Integer imageHeight;

    private String status;

    @Column("predictions_json")
    private String predictionsJson;

    @Column("created_at")
    private Instant createdAt;

    public DiagnosisKey getKey() { return key; }
    public void setKey(DiagnosisKey key) { this.key = key; }
    public UUID getOrchardId() { return orchardId; }
    public void setOrchardId(UUID orchardId) { this.orchardId = orchardId; }
    public String getOrchardName() { return orchardName; }
    public void setOrchardName(String orchardName) { this.orchardName = orchardName; }
    public String getImageType() { return imageType; }
    public void setImageType(String imageType) { this.imageType = imageType; }
    public String getImageKey() { return imageKey; }
    public void setImageKey(String imageKey) { this.imageKey = imageKey; }
    public String getDiseaseName() { return diseaseName; }
    public void setDiseaseName(String diseaseName) { this.diseaseName = diseaseName; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double confidence) { this.confidence = confidence; }
    public Integer getDetectionCount() { return detectionCount; }
    public void setDetectionCount(Integer detectionCount) { this.detectionCount = detectionCount; }
    public Integer getImageWidth() { return imageWidth; }
    public void setImageWidth(Integer imageWidth) { this.imageWidth = imageWidth; }
    public Integer getImageHeight() { return imageHeight; }
    public void setImageHeight(Integer imageHeight) { this.imageHeight = imageHeight; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPredictionsJson() { return predictionsJson; }
    public void setPredictionsJson(String predictionsJson) { this.predictionsJson = predictionsJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
