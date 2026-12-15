package com.campusflow.common.security;

import com.campusflow.common.web.ApiException;

public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static void validate(String password) {
        if (password == null || password.length() < 10) throw ApiException.badRequest("Password must be at least 10 characters");
        int classes = 0;
        if (password.chars().anyMatch(Character::isUpperCase)) classes++;
        if (password.chars().anyMatch(Character::isLowerCase)) classes++;
        if (password.chars().anyMatch(Character::isDigit)) classes++;
        if (password.chars().anyMatch(c -> !Character.isLetterOrDigit(c))) classes++;
        if (classes < 3) throw ApiException.badRequest("Use at least three of: upper case, lower case, digits, symbols");
    }
}
