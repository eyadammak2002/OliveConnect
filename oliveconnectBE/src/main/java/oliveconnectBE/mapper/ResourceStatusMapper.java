package oliveconnectBE.mapper;

import oliveconnectBE.entities.Resource;

/** Conversion entre le booléen "available" exposé par l'API et le statut textuel de la table resources. */
final class ResourceStatusMapper {

    private ResourceStatusMapper() {
    }

    static String toStatus(Boolean available, boolean defaultValue) {
        boolean value = available == null ? defaultValue : available;
        return value ? Resource.STATUS_AVAILABLE : Resource.STATUS_UNAVAILABLE;
    }

    static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
