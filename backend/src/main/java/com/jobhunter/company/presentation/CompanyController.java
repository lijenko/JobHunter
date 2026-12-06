package com.jobhunter.company.presentation;

import com.jobhunter.company.domain.Company;
import com.jobhunter.company.infrastructure.CompanyRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
public class CompanyController {

    private final CompanyRepository companyRepository;

    public CompanyController(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @GetMapping("/api/v1/companies")
    public Page<Company> list(@PageableDefault(size = 50, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return companyRepository.findAll(pageable);
    }

    @PostMapping("/api/v1/admin/companies")
    @ResponseStatus(HttpStatus.CREATED)
    public Company create(@Valid @RequestBody CreateCompanyRequest request) {
        Company company = new Company(request.name(), request.slug(), request.category(),
                request.priority() != null ? request.priority() : 3, request.careersUrl());
        return companyRepository.save(company);
    }

    public record CreateCompanyRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 150) String slug,
            @Size(max = 50) String category,
            @Min(1) @Max(5) Integer priority,
            @Size(max = 500) String careersUrl
    ) {
    }
}

