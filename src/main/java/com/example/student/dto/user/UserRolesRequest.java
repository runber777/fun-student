package com.example.student.dto.user;

import com.example.student.model.Role;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.Set;

public record UserRolesRequest(@NotEmpty Set<@NotNull Role> roles) {
}
