package dev.bugassist.domain;

// where the bug is in its lifecycle - DUPLICATE gets set when it's linked to an original
// Essential 9: status update workflow
public enum BugStatus { NEW, TRIAGED, IN_PROGRESS, RESOLVED, CLOSED, DUPLICATE }
