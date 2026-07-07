package dev.bugassist.exception;

import dev.bugassist.dto.BugDtos;

/** Thrown when a bug submission is blocked by missing required fields (req #6). */
public class MissingInfoException extends RuntimeException {
    private final BugDtos.MissingInfoResponse response;
    public MissingInfoException(BugDtos.MissingInfoResponse response) {
        super("Missing required information");
        this.response = response;
    }
    public BugDtos.MissingInfoResponse getResponse() { return response; }
}
