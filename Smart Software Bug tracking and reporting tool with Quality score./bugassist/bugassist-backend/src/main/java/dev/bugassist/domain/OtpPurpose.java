package dev.bugassist.domain;

/** What a one-time passcode is for. */
public enum OtpPurpose {
    VERIFY_EMAIL,     // confirming a new account's email at registration
    LOGIN_2FA,        // second factor at login
    RESET_PASSWORD    // proving ownership of an email before setting a new password
}
