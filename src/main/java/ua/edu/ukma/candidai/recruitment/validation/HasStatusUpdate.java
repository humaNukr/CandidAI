package ua.edu.ukma.candidai.recruitment.validation;

import ua.edu.ukma.candidai.recruitment.dto.model.ApplicationStatus;

public interface HasStatusUpdate {

    ApplicationStatus status();

    String comment();
}
