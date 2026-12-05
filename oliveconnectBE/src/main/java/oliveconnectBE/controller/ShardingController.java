package oliveconnectBE.controller;

import oliveconnectBE.service.impl.ShardingInfoService;
import oliveconnectBE.service.impl.ShardingInfoService.ShardingSnapshot;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Expose les métriques de Replication & Sharding — accès admin uniquement.
 *
 * GET /api/admin/sharding   → snapshot complet : topologie, token ring, partition keys
 */
@RestController
@RequestMapping("/api/admin")
public class ShardingController {

    private final ShardingInfoService shardingInfoService;

    public ShardingController(ShardingInfoService shardingInfoService) {
        this.shardingInfoService = shardingInfoService;
    }

    @GetMapping("/sharding")
    public ResponseEntity<ShardingSnapshot> shardingSnapshot() {
        return ResponseEntity.ok(shardingInfoService.getSnapshot());
    }
}
