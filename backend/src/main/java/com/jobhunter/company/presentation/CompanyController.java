package com.jobhunter.company.presentation;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class CompanyController {

    private final CompanyRepository companyRepository;

    public CompanyController(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @GetMapping("/api/v1/companies")
    public List<Company> list() {
        return companyRepository.findAll();
    }

    @PostMapping("/api/v1/admin/companies")
    @ResponseStatus(HttpStatus.CREATED)
    public Company create(@Valid @RequestBody CreateCompanyRequest request) {
        Company company = new Company(request.name(), request.slug(), request.category(),
                request.priority() != null ? request.priority() : 3, request.careersUrl());
        return companyRepository.save(company);
    }

    public record CreateCompanyRequest(
            @NotBlank String name,
            @NotBlank String slug,
            String category,
            Integer priority,
            String careersUrl
    ) {
    }
}

