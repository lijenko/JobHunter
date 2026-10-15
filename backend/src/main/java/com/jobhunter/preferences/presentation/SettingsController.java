package com.jobhunter.preferences.presentation;

import com.jobhunter.job.domain.Seniority;
import com.jobhunter.matching.domain.AffirmativeGroup;
import com.jobhunter.matching.domain.CareerTrack;
import com.jobhunter.preferences.application.JobPreferenceFilter;
import com.jobhunter.preferences.application.SettingsDtos.Option;
import com.jobhunter.preferences.application.SettingsDtos.Options;
import com.jobhunter.preferences.application.SettingsDtos.Preview;
import com.jobhunter.preferences.application.SettingsDtos.SettingsRequest;
import com.jobhunter.preferences.application.SettingsDtos.SettingsView;
import com.jobhunter.preferences.application.UserSettingsService;
import com.jobhunter.preferences.domain.JobPreferences;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

/**
 * Configurações de vagas do usuário: quais níveis, modalidades, cidades, áreas e vagas afirmativas
 * aparecem e são notificadas. Salvar reavalia todas as vagas (as ocultas voltam se passarem a cumprir as regras).
 */
@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final UserSettingsService service;

    public SettingsController(UserSettingsService service) {
        this.service = service;
    }

    @GetMapping
    public SettingsView get() {
        return service.current();
    }

    @PutMapping
    public SettingsView update(@Valid @RequestBody SettingsRequest request) {
        return service.update(request);
    }

    /** Quantas vagas já coletadas ficariam visíveis com estas regras (não grava nada). */
    @PostMapping("/preview")
    public Preview preview(@Valid @RequestBody SettingsRequest request) {
        return service.preview(request);
    }

    /** Opções e rótulos para montar a tela. */
    @GetMapping("/options")
    public Options options() {
        List<Option> seniorities = JobPreferences.CONFIGURABLE_SENIORITIES.stream().sorted()
                .map(s -> new Option(s.name(), JobPreferenceFilter.seniorityLabel(s), seniorityHint(s))).toList();
        List<Option> workModes = List.of(
                new Option("REMOTE", "Remoto", "Trabalho 100% remoto"),
                new Option("HYBRID", "Híbrido", "Parte presencial, nas cidades escolhidas"),
                new Option("ONSITE", "Presencial", "Nas cidades escolhidas"));
        List<Option> scopes = List.of(
                new Option("BRAZIL", "Só no Brasil", "Remotas para empresas/contratação no Brasil"),
                new Option("ANYWHERE", "Qualquer país", "Inclui remotas no exterior"));
        List<Option> groups = Arrays.stream(AffirmativeGroup.values())
                .map(g -> new Option(g.name(), g.label(), null)).toList();
        List<Option> tracks = Arrays.stream(CareerTrack.values())
                .map(t -> new Option(t.name(), t.label(), "Alinhamento DevSecOps " + Math.round(t.alignment() * 100) + "%"))
                .toList();
        return new Options(seniorities, workModes, scopes, groups, tracks, JobPreferences.defaults());
    }

    private static String seniorityHint(Seniority s) {
        return switch (s) {
            case INTERN -> "Estágio e Jovem Aprendiz";
            case TRAINEE -> "Programas de trainee, graduate e early career";
            case JUNIOR -> "Júnior, Jr, nível I, entry level";
            case MID -> "Pleno, nível II";
            case SENIOR -> "Sênior, nível III+";
            default -> null;
        };
    }
}
