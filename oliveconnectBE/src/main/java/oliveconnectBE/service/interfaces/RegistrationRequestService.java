package oliveconnectBE.service.interfaces;

import oliveconnectBE.dto.MessageResponse;
import oliveconnectBE.dto.RegistrationDocumentDownload;
import oliveconnectBE.dto.RegistrationRequestResponse;
import oliveconnectBE.dto.RegistrationRequestSubmission;
import oliveconnectBE.dto.UserResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface RegistrationRequestService {
    MessageResponse submit(RegistrationRequestSubmission request, MultipartFile supportingDocument);
    List<RegistrationRequestResponse> findPending();
    RegistrationDocumentDownload getSupportingDocument(String email);
    UserResponse approve(String email);
    MessageResponse reject(String email);
}
