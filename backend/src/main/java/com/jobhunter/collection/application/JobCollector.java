package com.jobhunter.collection.application;

import com.jobhunter.collection.domain.CollectionResult;
import com.jobhunter.source.domain.JobSource;

public interface JobCollector {
    boolean supports(JobSource source);

    CollectionResult collect(JobSource source);
}

