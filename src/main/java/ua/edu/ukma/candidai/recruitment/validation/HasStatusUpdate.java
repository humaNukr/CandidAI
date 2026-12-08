package ua.edu.ukma.candidai.recruitment.validation;

import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

// Shared contract allowing @ValidStatusUpdate to validate both REST payloads and web forms
public interface HasStatusUpdate {

    ApplicationStatus status();

    String comment();
}
