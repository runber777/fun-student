package com.example.student.controller;

import com.example.student.dto.user.UserRequest;
import com.example.student.dto.user.UserResponse;
import com.example.student.dto.user.UserResponseList;
import com.example.student.dto.user.UserRolesRequest;
import com.example.student.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;



@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Slf4j
public class UserController {
    private final UserService userService;

    @GetMapping
    public UserResponseList getAllUsers() {
        log.debug("Запрошен список пользователей");
        return userService.findAll();
    }

    @PutMapping("/{id}")
    public UserResponse updateUser(@PathVariable @Positive Long id, @Valid @RequestBody UserRolesRequest request) {
        var user = userService.updateUser(id, request.roles());
        log.info("Обновлены роли пользователя id={}", id);
        return user;
    }

    @PostMapping("/save")
    public UserResponse save(@Valid @RequestBody UserRequest userRequest) {
        var user = userService.save(userRequest);
        log.info("Добавлен пользователь id={}", user.getId());
        return user;
    }

    @DeleteMapping("/{id}")
    public void deleteById(@PathVariable @Positive Long id) {
        userService.deleteById(id);
        log.info("Удалён пользователь id={}", id);
    }
}
