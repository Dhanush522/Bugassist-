package dev.bugassist.domain;

// Extra (OTP): what the otp code is being used for - covers verify, 2FA and password reset
public enum OtpPurpose {
    VERIFY_EMAIL,     // confirming a new account's email at registration
    LOGIN_2FA,        // second factor at login
    RESET_PASSWORD    // proving ownership of an email before setting a new password
}
