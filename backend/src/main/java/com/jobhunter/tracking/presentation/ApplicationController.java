package com.jobhunter.tracking.presentation;

import com.jobhunter.tracking.application.ApplicationDtos.ApplicationUpdate;
import com.jobhunter.tracking.application.ApplicationDtos.ApplicationView;
import com.jobhunter.tracking.application.ApplicationDtos.BoardColumn;
import com.jobhunter.tracking.application.ApplicationDtos.EventView;
import com.jobhunter.tracking.application.ApplicationDtos.FromJobRequest;
import com.jobhunter.tracking.application.ApplicationDtos.ManualApplicationRequest;
import com.jobhunter.tracking.application.ApplicationDtos.NoteRequest;
import com.jobhunter.tracking.application.ApplicationDtos.StatusChange;
import com.jobhunter.tracking.application.ApplicationDtos.StatusOption;
import com.jobhunter.tracking.application.ApplicationService;
import com.jobhunter.tracking.domain.ApplicationStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Candidaturas (Kanban). Só registra o que o usuário fez; nada é enviado automaticamente. */
@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {

    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<ApplicationView> list() {
        return service.list();
    }

    @GetMapping("/board")
    public List<BoardColumn> board() {
        return service.board();
    }

    @GetMapping("/statuses")
    public List<StatusOption> statuses() {
        return Arrays.stream(ApplicationStatus.values())
                .map(s -> new StatusOption(s, s.label(), s.isInterview(), s.isActive()))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApplicationView create(@Valid @RequestBody ManualApplicationRequest request) {
        return service.createManual(request);
    }

    /** Cria (ou devolve, se já existir) a candidatura de uma vaga coletada. */
    @PostMapping("/from-job/{jobId}")
    public ResponseEntity<ApplicationView> fromJob(@PathVariable UUID jobId,
                                                   @Valid @RequestBody(required = false) FromJobRequest request) {
        boolean existed = service.findByJob(jobId).isPresent();
        ApplicationView view = service.createFromJob(jobId, request);
        return ResponseEntity.status(existed ? HttpStatus.OK : HttpStatus.CREATED).body(view);
    }

    @GetMapping("/by-job/{jobId}")
    public ResponseEntity<ApplicationView> byJob(@PathVariable UUID jobId) {
        return service.findByJob(jobId).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}")
    public ApplicationView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    public ApplicationView update(@PathVariable UUID id, @Valid @RequestBody ApplicationUpdate update) {
        return service.update(id, update);
    }

    @PostMapping("/{id}/status")
    public ApplicationView move(@PathVariable UUID id, @Valid @RequestBody StatusChange change) {
        return service.move(id, change);
    }

    @PostMapping("/{id}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    public EventView addNote(@PathVariable UUID id, @Valid @RequestBody NoteRequest note) {
        return service.addNote(id, note.text());
    }

    @GetMapping("/{id}/events")
    public List<EventView> events(@PathVariable UUID id) {
        return service.events(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
