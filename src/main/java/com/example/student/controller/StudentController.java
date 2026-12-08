package com.example.student.controller;

import com.example.student.dto.*;
import com.example.student.service.StudentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/student")
@Slf4j
public class StudentController {
    private final StudentService studentService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'TEACHER')")
    public StudentResponseList findAll() {
        log.debug("Запрошен список студентов");
        return studentService.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TEACHER')")
    public StudentFullResponse findStudentById(@PathVariable @Positive Long id) {
        log.debug("Запрошена карточка студента id={}", id);
        return studentService.findById(id);
    }

    @GetMapping("info/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TEACHER')")
    public StudentFullResponse getFullInfoById(@PathVariable @Positive Long id) {
        log.debug("Запрошена карточка студента id={}", id);
        return studentService.findById(id);
    }

    @PostMapping("/save")
    @PreAuthorize("hasRole('ADMIN')")
    public StudentResponse createStudent(@Valid @RequestBody StudentRequest studentRequest) {
        var student = studentService.save(studentRequest);
        log.info("Добавлен студент id={}", student.getId());
        return student;
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public StudentResponse updateStudent(@PathVariable @Positive Long id, @Valid @RequestBody StudentUpdateRequest request) {
        var student = studentService.update(id, request);
        log.info("Обновлены контакты студента id={}", id);
        return student;
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteStudentById(@PathVariable @Positive Long id) {
        studentService.deleteById(id);
        log.info("Удалён студент id={}", id);
    }
}
