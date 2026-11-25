package oliveconnectBE.controller;

import oliveconnectBE.dto.PublicOrchardResponse;
import oliveconnectBE.service.interfaces.OrchardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final OrchardService orchardService;

    public PublicController(OrchardService orchardService) {
        this.orchardService = orchardService;
    }

    @GetMapping("/orchards")
    public List<PublicOrchardResponse> findPublicOrchards() {
        return orchardService.findPublic();
    }
}
