package dev.bugassist.exception;

import dev.bugassist.dto.BugDtos;

// blocks submission when required fields are missing
public class MissingInfoException extends RuntimeException {
    private final BugDtos.MissingInfoResponse response;
    public MissingInfoException(BugDtos.MissingInfoResponse response) {
        super("Missing required information");
        this.response = response;
    }
    public BugDtos.MissingInfoResponse getResponse() { return response; }
}
