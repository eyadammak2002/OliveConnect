package oliveconnectBE.entities;

/** Clés de la map {@code resources.attributes}, par catégorie de ressource. */
public final class ResourceAttributes {

    // BENNE
    public static final String BENNE_TYPE = "type";
    public static final String CAPACITY_TONS = "capacityTons";

    // TRACTOR
    public static final String BRAND = "brand";
    public static final String MODEL = "model";
    public static final String POWER_HP = "powerHp";

    // BENNE + TRACTOR
    public static final String REGISTRATION_NUMBER = "registrationNumber";

    // WORKER
    public static final String PHONE = "phone";
    public static final String SPECIALTY = "specialty";

    // EQUIPMENT (stock de filets, vibreurs…)
    public static final String EQUIPMENT_TYPE = "equipmentType";
    public static final String QUANTITY = "quantity";
    public static final String LOW_STOCK_THRESHOLD = "lowStockThreshold";
    public static final String LAST_RESTOCKED_AT = "lastRestockedAt";

    // PRESSOIR
    public static final String DAILY_CAPACITY_KG = "dailyCapacityKg";
    public static final String LATITUDE = "latitude";
    public static final String LONGITUDE = "longitude";
    public static final String ADDRESS = "address";

    private ResourceAttributes() {
    }
}
