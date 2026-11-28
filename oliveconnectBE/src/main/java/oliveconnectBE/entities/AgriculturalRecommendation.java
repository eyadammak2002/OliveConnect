package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.time.Instant;

@Table("agricultural_recommendations")
public class AgriculturalRecommendation {

    @PrimaryKey
    private WeatherRecordKey key;

    private Instant generatedAt;
    private String payload;

    public WeatherRecordKey getKey() { return key; }
    public void setKey(WeatherRecordKey key) { this.key = key; }
    public Instant getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(Instant generatedAt) { this.generatedAt = generatedAt; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
}
