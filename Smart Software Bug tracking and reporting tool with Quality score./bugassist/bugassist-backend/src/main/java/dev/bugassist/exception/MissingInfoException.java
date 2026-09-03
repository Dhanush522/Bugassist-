package dev.bugassist.exception;

import dev.bugassist.dto.BugDtos;

// Desirable 3: ties into the missing-info rate - thrown when a bug report is
// missing required bits, so the submit gets blocked and I can flag those reports.
public class MissingInfoException extends RuntimeException {
    private final BugDtos.MissingInfoResponse response;
    public MissingInfoException(BugDtos.MissingInfoResponse response) {
        super("Missing required information");
        this.response = response;
    }
    public BugDtos.MissingInfoResponse getResponse() { return response; }
}
