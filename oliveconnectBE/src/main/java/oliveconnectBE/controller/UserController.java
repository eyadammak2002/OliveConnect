package oliveconnectBE.controller;

import jakarta.validation.Valid;
import oliveconnectBE.dto.*;
import oliveconnectBE.service.interfaces.RegistrationRequestService;
import oliveconnectBE.service.interfaces.UserService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final RegistrationRequestService registrationRequestService;

    public UserController(UserService userService, RegistrationRequestService registrationRequestService) {
        this.userService = userService;
        this.registrationRequestService = registrationRequestService;
    }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.create(request));
    }

    @PostMapping("/invitations")
    public ResponseEntity<UserResponse> invite(@Valid @RequestBody UserInvitationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.invite(request));
    }

    @GetMapping("/registration-requests")
    public List<RegistrationRequestResponse> findPendingRegistrationRequests() {
        return registrationRequestService.findPending();
    }

    @GetMapping("/registration-requests/{email}/document")
    public ResponseEntity<byte[]> getRegistrationRequestDocument(@PathVariable String email) {
        var document = registrationRequestService.getSupportingDocument(email);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(document.filename()).build().toString())
                .body(document.content());
    }

    @PostMapping("/registration-requests/{email}/approve")
    public ResponseEntity<UserResponse> approveRegistrationRequest(@PathVariable String email) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(registrationRequestService.approve(email));
    }

    @PostMapping("/registration-requests/{email}/reject")
    public MessageResponse rejectRegistrationRequest(@PathVariable String email) {
        return registrationRequestService.reject(email);
    }

    @GetMapping
    public List<UserResponse> findAll() { return userService.findAll(); }

    @GetMapping("/{id}")
    public UserResponse findById(@PathVariable UUID id) { return userService.findById(id); }

    @PutMapping("/{id}")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }
}