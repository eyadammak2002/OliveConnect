package oliveconnectBE.entities;

import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

@Table("weather_data")
public class WeatherSnapshot {

    @PrimaryKey
    private WeatherSnapshotKey key;

    private String payload;

    public WeatherSnapshotKey getKey() { return key; }
    public void setKey(WeatherSnapshotKey key) { this.key = key; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
}
