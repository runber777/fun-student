package com.example.student;

import com.example.student.model.Role;
import com.example.student.security.JwtService;
import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = {StudentApplication.class, StudentApplicationTest.FailureController.class}, properties = {
        "spring.datasource.url=jdbc:h2:mem:student-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.jpa.properties.hibernate.default_schema=STUDENTS_SCHEMA",
        "spring.datasource.password=",
        "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
class StudentApplicationTest {
    private static final String AUTH = "/api/v1/auth/login";
    private static final String STUDENTS = "/api/v1/student";
    private static final String USERS = "/api/v1/users";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtService jwtService;
    @Autowired SpringLiquibase liquibase;
    @Autowired JdbcTemplate jdbc;

    @Test
    void migrationRunsOnceAndKeepsExistingData() throws Exception {
        String countMigrations = "select count(*) from databasechangelog where id = '001-initial-schema'";
        String countStudents = "select count(*) from students_schema.students";
        int studentsBefore = jdbc.queryForObject(countStudents, Integer.class);
        assertThat(studentsBefore).isPositive();

        liquibase.afterPropertiesSet();

        assertThat(jdbc.queryForObject(countMigrations, Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject(countStudents, Integer.class)).isEqualTo(studentsBefore);
    }

    @Test
    void servesFrontendWithoutLogin() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
        mvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"login\"")));
        mvc.perform(get("/app.js")).andExpect(status().isOk());
    }

    @Test
    void adminCanManageStudentsAndTeacherCanReadThem() throws Exception {
        String admin = login("admin@example.com", "admin");
        String teacher = login("teacher@example.com", "teacher");
        String created = mvc.perform(post(STUDENTS + "/save").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Anna","surname":"Ivanova","phone_number":"123","email":"anna@example.com"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Anna"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();

        mvc.perform(get(STUDENTS).header("Authorization", teacher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.response").isArray());
        mvc.perform(get(STUDENTS + "/info/" + id).header("Authorization", teacher))
                .andExpect(status().isOk()).andExpect(jsonPath("$.phoneNumber").value("123"));
        mvc.perform(put(STUDENTS + "/" + id).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber":"456","email":"updated@example.com"}
                                """))
                .andExpect(status().isOk());
        mvc.perform(get(STUDENTS + "/" + id).header("Authorization", teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("456"))
                .andExpect(jsonPath("$.email").value("updated@example.com"));

        expectError(mvc.perform(delete(STUDENTS + "/" + id).header("Authorization", teacher)),
                403, "AUTH", "FORBIDDEN");
        mvc.perform(delete(STUDENTS + "/" + id).header("Authorization", admin))
                .andExpect(status().isOk());
        expectError(mvc.perform(get(STUDENTS + "/" + id).header("Authorization", teacher)),
                404, "BUSINESS", "NOT_FOUND");
    }

    @Test
    void superAdminCanCreateUsersAndChangeTheirRolesById() throws Exception {
        String token = login("superadmin@example.com", "superAdmin");
        String body = """
                {"email":"new@example.com","password":"example-password","roles":["TEACHER"]}
                """;
        String created = mvc.perform(post(USERS + "/save").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.password").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();

        expectError(mvc.perform(post(USERS + "/save").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(body)), 409, "BUSINESS", "EMAIL_ALREADY_EXISTS");
        mvc.perform(get(USERS).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responses").isArray());
        mvc.perform(put(USERS + "/" + id).header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"ADMIN\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roles[0]").value("ADMIN"));

        String updatedToken = login("new@example.com", "example-password");
        assertThat(jwtService.extractRoles(updatedToken.substring("Bearer ".length()))).containsExactly(Role.ADMIN);
        mvc.perform(delete(USERS + "/" + id).header("Authorization", token)).andExpect(status().isOk());
        expectError(mvc.perform(get(STUDENTS).header("Authorization", updatedToken)),
                401, "AUTH", "INVALID_TOKEN");
    }

    @Test
    void validatesJsonBodiesAndPathParameters() throws Exception {
        String admin = login("admin@example.com", "admin");
        expectError(mvc.perform(post(STUDENTS + "/save").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}")),
                400, "VALIDATION", "INVALID_INPUT");
        expectError(mvc.perform(post(STUDENTS + "/save").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":")),
                400, "VALIDATION", "INVALID_JSON");
        expectError(mvc.perform(get(STUDENTS + "/0").header("Authorization", admin)),
                400, "VALIDATION", "INVALID_PARAMETER");
        expectError(mvc.perform(get(STUDENTS + "/abc").header("Authorization", admin)),
                400, "VALIDATION", "INVALID_PARAMETER");
        expectError(mvc.perform(put(STUDENTS + "/1").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"invalid\"}")),
                400, "VALIDATION", "INVALID_INPUT");

        String superAdmin = login("superadmin@example.com", "superAdmin");
        expectError(mvc.perform(post(USERS + "/save").header("Authorization", superAdmin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"invalid\",\"roles\":[]}")),
                400, "VALIDATION", "INVALID_INPUT");
        expectError(mvc.perform(put(USERS + "/1").header("Authorization", superAdmin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[]}")),
                400, "VALIDATION", "INVALID_INPUT");
    }

    @Test
    void returnsStructuredAuthenticationErrors() throws Exception {
        expectError(mvc.perform(get(STUDENTS)), 401, "AUTH", "UNAUTHORIZED");
        expectError(mvc.perform(get(STUDENTS).header("Authorization", "Bearer invalid")),
                401, "AUTH", "INVALID_TOKEN");
        expectError(mvc.perform(post(AUTH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@example.com\",\"password\":\"incorrect\"}")),
                401, "AUTH", "UNAUTHORIZED");
    }

    @Test
    void hidesDetailsOfDatabaseAndUnexpectedNullErrors() throws Exception {
        String token = login("admin@example.com", "admin");
        expectError(mvc.perform(get("/test/database").header("Authorization", token)),
                500, "INTERNAL", "DATABASE_ERROR")
                .andExpect(jsonPath("$.message").value("Ошибка при работе с базой данных."));
        expectError(mvc.perform(get("/test/null").header("Authorization", token)),
                500, "INTERNAL", "INTERNAL_ERROR")
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервера."));
    }

    private String login(String email, String password) throws Exception {
        String body = json.writeValueAsString(new LoginCredentials(email, password));
        String result = mvc.perform(post(AUTH).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + json.readTree(result).get("token").asString();
    }

    private ResultActions expectError(ResultActions result, int statusCode, String type, String code) throws Exception {
        return result.andExpect(status().is(statusCode))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.type").value(type))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.status").value(statusCode))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    private record LoginCredentials(String email, String password) {}

    @RestController
    static class FailureController {
        @GetMapping("/test/database")
        void databaseError() {
            throw new DataAccessResourceFailureException("private database details");
        }

        @GetMapping("/test/null")
        void nullError() {
            throw new NullPointerException("private exception details");
        }
    }
}
