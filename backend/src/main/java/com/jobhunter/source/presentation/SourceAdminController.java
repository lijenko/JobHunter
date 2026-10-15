package com.jobhunter.source.presentation;

import com.jobhunter.collection.application.CollectionService;
import com.jobhunter.collection.domain.CollectionRun;
import com.jobhunter.collection.infrastructure.CollectionRunRepository;
import com.jobhunter.shared.exception.ResourceNotFoundException;
import com.jobhunter.source.domain.JobSource;
import com.jobhunter.source.domain.SourceType;
import com.jobhunter.source.infrastructure.JobSourceRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/sources")
public class SourceAdminController {

    private final JobSourceRepository sourceRepository;
    private final CollectionRunRepository runRepository;
    private final CollectionService collectionService;

    public SourceAdminController(JobSourceRepository sourceRepository,
                                 CollectionRunRepository runRepository,
                                 CollectionService collectionService) {
        this.sourceRepository = sourceRepository;
        this.runRepository = runRepository;
        this.collectionService = collectionService;
    }

    @GetMapping
    public List<JobSource> list() {
        return sourceRepository.findAll();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobSource create(@Valid @RequestBody CreateSourceRequest request) {
        int interval = request.pollingIntervalSeconds() != null
                ? Math.max(300, request.pollingIntervalSeconds()) // intervalo mínimo de 5 minutos
                : 900;
        JobSource source = new JobSource(request.companyId(), request.name(),
                request.sourceType(), request.endpointUrl(), interval);
        source.setConfiguration(request.configuration());
        return sourceRepository.save(source);
    }

    /** Coleta manual para diagnóstico (RF-004). */
    @PostMapping("/{id}/collect")
    public CollectionRun collectNow(@PathVariable UUID id) {
        JobSource source = sourceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fonte não encontrada: " + id));
        return collectionService.collectSource(source);
    }

    @GetMapping("/{id}/runs")
    public List<CollectionRun> runs(@PathVariable UUID id) {
        return runRepository.findTop20BySourceIdOrderByStartedAtDesc(id);
    }

    public record CreateSourceRequest(
            @NotNull UUID companyId,
            @NotBlank String name,
            @NotNull SourceType sourceType,
            @NotBlank String endpointUrl,
            Integer pollingIntervalSeconds,
            String configuration
    ) {
    }
}

