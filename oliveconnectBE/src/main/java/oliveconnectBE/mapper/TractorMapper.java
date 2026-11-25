
package oliveconnectBE.mapper;

import oliveconnectBE.dto.TractorRequest;
import oliveconnectBE.dto.TractorResponse;
import oliveconnectBE.entities.Tractor;
import org.springframework.stereotype.Component;

@Component
public class TractorMapper {

    public Tractor toEntity(TractorRequest request) {
        Tractor tractor = new Tractor();
        apply(request, tractor);
        return tractor;
    }

    public void apply(TractorRequest request, Tractor tractor) {
        tractor.setReference(request.reference().trim());
        tractor.setBrand(request.brand().trim());
        tractor.setModel(request.model().trim());

        tractor.setRegistrationNumber(
                request.registrationNumber() == null
                        ? null
                        : request.registrationNumber().trim()
        );

        if (request.available() != null) {
            tractor.setAvailable(request.available());
        }
    }

    public TractorResponse toResponse(Tractor tractor) {
        return new TractorResponse(
                tractor.getId(),
                tractor.getReference(),
                tractor.getBrand(),
                tractor.getModel(),
                tractor.getRegistrationNumber(),
                tractor.isAvailable(),
                tractor.getCreatedAt()
        );
    }
}
