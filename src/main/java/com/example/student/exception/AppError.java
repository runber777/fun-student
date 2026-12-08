package com.example.student.exception;

public record AppError(String type, String code, int status, String message) {
}
