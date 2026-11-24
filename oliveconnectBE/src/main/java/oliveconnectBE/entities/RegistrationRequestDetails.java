package oliveconnectBE.entities;

import oliveconnectBE.entities.enums.AgriculturalStatus;
import org.springframework.data.cassandra.core.mapping.Column;
import org.springframework.data.cassandra.core.mapping.PrimaryKey;
import org.springframework.data.cassandra.core.mapping.Table;

import java.math.BigDecimal;

@Table("registration_request_details")
public class RegistrationRequestDetails {

    @PrimaryKey
    private String email;

    @Column("first_name")
    private String firstName;

    @Column("last_name")
    private String lastName;

    private String phone;

    @Column("agricultural_status")
    private AgriculturalStatus agriculturalStatus;

    @Column("farm_name")
    private String farmName;

    private String governorate;
    private String delegation;

    @Column("farm_address")
    private String farmAddress;

    @Column("total_area_hectares")
    private BigDecimal totalAreaHectares;

    @Column("orchard_count")
    private Integer orchardCount;

    @Column("olive_varieties")
    private String oliveVarieties;

    @Column("olive_tree_count")
    private Integer oliveTreeCount;

    @Column("supporting_document_key")
    private String supportingDocumentKey;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public AgriculturalStatus getAgriculturalStatus() { return agriculturalStatus; }
    public void setAgriculturalStatus(AgriculturalStatus agriculturalStatus) { this.agriculturalStatus = agriculturalStatus; }
    public String getFarmName() { return farmName; }
    public void setFarmName(String farmName) { this.farmName = farmName; }
    public String getGovernorate() { return governorate; }
    public void setGovernorate(String governorate) { this.governorate = governorate; }
    public String getDelegation() { return delegation; }
    public void setDelegation(String delegation) { this.delegation = delegation; }
    public String getFarmAddress() { return farmAddress; }
    public void setFarmAddress(String farmAddress) { this.farmAddress = farmAddress; }
    public BigDecimal getTotalAreaHectares() { return totalAreaHectares; }
    public void setTotalAreaHectares(BigDecimal totalAreaHectares) { this.totalAreaHectares = totalAreaHectares; }
    public Integer getOrchardCount() { return orchardCount; }
    public void setOrchardCount(Integer orchardCount) { this.orchardCount = orchardCount; }
    public String getOliveVarieties() { return oliveVarieties; }
    public void setOliveVarieties(String oliveVarieties) { this.oliveVarieties = oliveVarieties; }
    public Integer getOliveTreeCount() { return oliveTreeCount; }
    public void setOliveTreeCount(Integer oliveTreeCount) { this.oliveTreeCount = oliveTreeCount; }
    public String getSupportingDocumentKey() { return supportingDocumentKey; }
    public void setSupportingDocumentKey(String supportingDocumentKey) { this.supportingDocumentKey = supportingDocumentKey; }
}
