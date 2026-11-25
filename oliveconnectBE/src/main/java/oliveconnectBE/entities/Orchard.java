package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.MaturityStatus;
import oliveconnectBE.entities.enums.OrchardStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Table("orchards")
public class Orchard {

    @PrimaryKey
    private OrchardKey key;

    private String name;
    private String governorate;
    private String delegation;
    private String address;
    private Double latitude;
    private Double longitude;
    private BigDecimal area;

    @Column("olive_varieties")
    private String oliveVarieties;

    @Column("olive_tree_count")
    private Integer oliveTreeCount;

    @Column("orchard_status")
    private OrchardStatus orchardStatus;

    @Column("maturity_status")
    private MaturityStatus maturityStatus;

    @Column("created_at")
    private Instant createdAt;

    @Column("updated_at")
    private Instant updatedAt;

    public OrchardKey getKey() { return key; }
    public void setKey(OrchardKey key) { this.key = key; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getGovernorate() { return governorate; }
    public void setGovernorate(String governorate) { this.governorate = governorate; }
    public String getDelegation() { return delegation; }
    public void setDelegation(String delegation) { this.delegation = delegation; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public BigDecimal getArea() { return area; }
    public void setArea(BigDecimal area) { this.area = area; }
    public String getOliveVarieties() { return oliveVarieties; }
    public void setOliveVarieties(String oliveVarieties) { this.oliveVarieties = oliveVarieties; }
    public Integer getOliveTreeCount() { return oliveTreeCount; }
    public void setOliveTreeCount(Integer oliveTreeCount) { this.oliveTreeCount = oliveTreeCount; }
    public OrchardStatus getOrchardStatus() { return orchardStatus; }
    public void setOrchardStatus(OrchardStatus orchardStatus) { this.orchardStatus = orchardStatus; }
    public MaturityStatus getMaturityStatus() { return maturityStatus; }
    public void setMaturityStatus(MaturityStatus maturityStatus) { this.maturityStatus = maturityStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
