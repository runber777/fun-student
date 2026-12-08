package com.example.student.controller;

import com.example.student.dto.user.UserRequest;
import com.example.student.dto.user.UserResponse;
import com.example.student.dto.user.UserResponseList;
import com.example.student.dto.user.UserRolesRequest;
import com.example.student.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;



@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class UserController {
    private final UserService userService;

    @GetMapping
    public UserResponseList getAllUsers() {
        return userService.findAll();
    }

    @PutMapping("/{id}")
    public UserResponse updateUser(@PathVariable @Positive Long id, @Valid @RequestBody UserRolesRequest request) {
        return userService.updateUser(id, request.roles());
    }

    @PostMapping("/save")
    public UserResponse save(@Valid @RequestBody UserRequest userRequest) {
        return userService.save(userRequest);
    }

    @DeleteMapping("/{id}")
    public void deleteById(@PathVariable @Positive Long id) {
        userService.deleteById(id);
    }
}
