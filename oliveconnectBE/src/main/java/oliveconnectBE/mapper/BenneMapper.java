package oliveconnectBE.mapper;

import org.springframework.stereotype.Component;

import oliveconnectBE.dto.BenneRequest;
import oliveconnectBE.dto.BenneResponse;
import oliveconnectBE.entities.Benne;

@Component
public class BenneMapper {

    public Benne toEntity(BenneRequest request) {
        Benne benne = new Benne();

        benne.setReference(request.reference().trim());
        benne.setType(request.type().trim());
        benne.setCapacity(request.capacity());
        benne.setRegistrationNumber(
            request.registrationNumber() == null
                ? null
                : request.registrationNumber().trim()
        );
        benne.setAvailable(request.available());

        return benne;
    }

    public void apply(Benne benne, BenneRequest request) {
        benne.setReference(request.reference().trim());
        benne.setType(request.type().trim());
        benne.setCapacity(request.capacity());

        benne.setRegistrationNumber(
            request.registrationNumber() == null
                ? null
                : request.registrationNumber().trim()
        );

        if (request.available() != null) {
            benne.setAvailable(request.available());
        }
    }

    public BenneResponse toResponse(Benne benne) {
        return new BenneResponse(
            benne.getId(),
            benne.getReference(),
            benne.getType(),
            benne.getCapacity(),
            benne.getRegistrationNumber(),
            Boolean.TRUE.equals(benne.getAvailable()),
            benne.getCreatedAt()
        );
    }
}