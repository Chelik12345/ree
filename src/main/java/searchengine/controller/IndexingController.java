package searchengine.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import searchengine.service.IndexingService;

@RestController
@RequestMapping("/api/indexing")
public class IndexingController {

    private final IndexingService indexingService;

    public IndexingController(IndexingService indexingService) {
        this.indexingService = indexingService;
    }

    @PostMapping("/start")
    public ResponseEntity<String> startIndexing() {
        try {
            indexingService.startIndexingAll();
            return ResponseEntity.ok("Индексация запущена");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка запуска индексации: " + e.getMessage());
        }
    }

    @PostMapping("/stop")
    public ResponseEntity<String> stopIndexing() {
        indexingService.stopIndexingAll();
        return ResponseEntity.ok("Индексация остановлена");
    }
}
